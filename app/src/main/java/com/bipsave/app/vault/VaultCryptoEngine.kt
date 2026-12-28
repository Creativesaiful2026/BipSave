package com.bipsave.app.vault

import com.google.crypto.tink.subtle.AesGcmHkdfStreaming
import com.google.crypto.tink.subtle.AesGcmJce
import java.io.ByteArrayInputStream
import java.io.ByteArrayOutputStream
import java.io.DataInputStream
import java.io.DataOutputStream
import java.io.InputStream
import java.io.OutputStream
import java.nio.ByteBuffer
import java.nio.channels.FileChannel
import java.nio.channels.ReadableByteChannel
import java.nio.channels.SeekableByteChannel
import java.nio.charset.StandardCharsets
import java.security.GeneralSecurityException
import java.security.SecureRandom
import java.util.Arrays
import java.util.Base64
import javax.crypto.SecretKeyFactory
import javax.crypto.spec.PBEKeySpec

/**
 * Abstraction for the device-bound Keystore KEK layer so pure JVM unit tests can exercise the
 * full double-wrapped key hierarchy without Android Keystore hardware.
 */
interface DeviceKeyWrapper {
  fun wrap(plaintext: ByteArray): WrappedBlob

  fun unwrap(ciphertext: ByteArray, iv: ByteArray): ByteArray
}

data class WrappedBlob(
  val ciphertext: ByteArray,
  val iv: ByteArray,
)

/**
 * Encoded key-wrap record stored inside Room (`vault_config`).
 */
data class VaultKeyEnvelope(
  val kdfSaltBase64: String,
  val kdfIterations: Int,
  val deviceWrappedDekBase64: String,
  val deviceWrapIvBase64: String,
)

/**
 * In-memory decrypted Vault master DEK bundle (`metadataKey` 32B || `fileKey` 32B).
 * Must be zeroed via [zeroize] immediately when locking the Vault.
 */
class VaultDekSession(
  private val metadataKey: ByteArray,
  private val fileKey: ByteArray,
) {
  @Volatile private var closed = false

  private val metadataAead: AesGcmJce by lazy {
    check(!closed) { "Vault session is locked" }
    AesGcmJce(metadataKey)
  }

  private val fileStreamingAead: AesGcmHkdfStreaming by lazy {
    check(!closed) { "Vault session is locked" }
    AesGcmHkdfStreaming(
      fileKey,
      "HmacSha256",
      STREAM_KEY_SIZE_BYTES,
      STREAM_SEGMENT_SIZE_BYTES,
      0,
    )
  }

  fun rawBundleCopy(): ByteArray {
    check(!closed) { "Vault session is locked" }
    return metadataKey + fileKey
  }

  fun encryptMetadata(itemId: String, title: String, originalFileName: String, mimeType: String): String {
    check(!closed) { "Vault session is locked" }
    val out = ByteArrayOutputStream()
    DataOutputStream(out).use { dos ->
      dos.writeByte(METADATA_FORMAT_VERSION)
      writeUtf8Field(dos, title)
      writeUtf8Field(dos, originalFileName)
      writeUtf8Field(dos, mimeType)
    }
    val plaintext = out.toByteArray()
    return try {
      val encrypted = metadataAead.encrypt(plaintext, itemId.toByteArray(StandardCharsets.UTF_8))
      Base64.getEncoder().encodeToString(encrypted)
    } finally {
      Arrays.fill(plaintext, 0.toByte())
    }
  }

  fun decryptMetadata(itemId: String, encryptedMetaBlob: String): Triple<String, String, String> {
    check(!closed) { "Vault session is locked" }
    val ciphertext = Base64.getDecoder().decode(encryptedMetaBlob)
    val plaintext = metadataAead.decrypt(ciphertext, itemId.toByteArray(StandardCharsets.UTF_8))
    return try {
      DataInputStream(ByteArrayInputStream(plaintext)).use { dis ->
        val version = dis.readUnsignedByte()
        if (version != METADATA_FORMAT_VERSION) {
          throw GeneralSecurityException("Unsupported vault metadata version: $version")
        }
        val title = readUtf8Field(dis, plaintext.size).ifBlank { "Encrypted item" }
        val originalFileName = readUtf8Field(dis, plaintext.size).ifBlank { "file" }
        val mimeType = readUtf8Field(dis, plaintext.size).ifBlank { "application/octet-stream" }
        Triple(title, originalFileName, mimeType)
      }
    } finally {
      Arrays.fill(plaintext, 0.toByte())
    }
  }

  private fun writeUtf8Field(dos: DataOutputStream, value: String) {
    val bytes = value.toByteArray(StandardCharsets.UTF_8)
    try {
      dos.writeInt(bytes.size)
      dos.write(bytes)
    } finally {
      Arrays.fill(bytes, 0.toByte())
    }
  }

  private fun readUtf8Field(dis: DataInputStream, maxRemaining: Int): String {
    val len = dis.readInt()
    if (len < 0 || len > maxRemaining) {
      throw GeneralSecurityException("Invalid vault metadata field length")
    }
    val bytes = ByteArray(len)
    return try {
      dis.readFully(bytes)
      String(bytes, StandardCharsets.UTF_8)
    } finally {
      Arrays.fill(bytes, 0.toByte())
    }
  }

  fun encryptStream(
    itemId: String,
    source: InputStream,
    destination: OutputStream,
  ): Long {
    check(!closed) { "Vault session is locked" }
    val aad = itemId.toByteArray(StandardCharsets.UTF_8)
    val buffer = ByteArray(IO_BUFFER_BYTES)
    var totalPlaintextBytes = 0L
    try {
      fileStreamingAead.newEncryptingStream(destination, aad).use { encryptingOut ->
        while (true) {
          val read = source.read(buffer)
          if (read <= 0) break
          encryptingOut.write(buffer, 0, read)
          totalPlaintextBytes += read
        }
      }
      return totalPlaintextBytes
    } finally {
      Arrays.fill(buffer, 0.toByte())
    }
  }

  fun decryptStream(
    itemId: String,
    encryptedInput: InputStream,
    destination: OutputStream,
  ): Long {
    check(!closed) { "Vault session is locked" }
    val aad = itemId.toByteArray(StandardCharsets.UTF_8)
    val buffer = ByteArray(IO_BUFFER_BYTES)
    var totalBytes = 0L
    try {
      fileStreamingAead.newDecryptingStream(encryptedInput, aad).use { decryptingIn ->
        while (true) {
          val read = decryptingIn.read(buffer)
          if (read <= 0) break
          destination.write(buffer, 0, read)
          totalBytes += read
        }
      }
      return totalBytes
    } finally {
      Arrays.fill(buffer, 0.toByte())
    }
  }

  fun openSeekableDecryptingChannel(
    itemId: String,
    fileChannel: FileChannel,
  ): SeekableByteChannel {
    check(!closed) { "Vault session is locked" }
    val aad = itemId.toByteArray(StandardCharsets.UTF_8)
    return fileStreamingAead.newSeekableDecryptingChannel(fileChannel, aad)
  }

  fun openDecryptingChannel(
    itemId: String,
    source: ReadableByteChannel,
  ): ReadableByteChannel {
    check(!closed) { "Vault session is locked" }
    val aad = itemId.toByteArray(StandardCharsets.UTF_8)
    return fileStreamingAead.newDecryptingChannel(source, aad)
  }

  fun zeroize() {
    closed = true
    Arrays.fill(metadataKey, 0.toByte())
    Arrays.fill(fileKey, 0.toByte())
  }

  companion object {
    const val KEY_SIZE_BYTES = 32
    const val BUNDLE_SIZE_BYTES = KEY_SIZE_BYTES * 2
    const val STREAM_KEY_SIZE_BYTES = 32
    const val STREAM_SEGMENT_SIZE_BYTES = 1024 * 1024 // 1 MiB authenticated GCM segments
    private const val IO_BUFFER_BYTES = 64 * 1024
    private const val METADATA_FORMAT_VERSION = 1
  }
}

/**
 * Vetted cryptographic engine using Google Tink (`AesGcmJce`, `AesGcmHkdfStreaming`) and standard
 * JCA `PBKDF2WithHmacSHA256` combined with a device-bound Keystore wrapper.
 * Zero custom/home-grown ciphers or nonce generation.
 */
class VaultCryptoEngine(
  private val deviceKeyWrapper: DeviceKeyWrapper,
  private val kdfIterations: Int = DEFAULT_PBKDF2_ITERATIONS,
) {
  private val secureRandom = SecureRandom()

  fun createNewVault(password: CharArray): Pair<VaultKeyEnvelope, VaultDekSession> {
    val metadataKey = ByteArray(VaultDekSession.KEY_SIZE_BYTES).also { secureRandom.nextBytes(it) }
    val fileKey = ByteArray(VaultDekSession.KEY_SIZE_BYTES).also { secureRandom.nextBytes(it) }
    val bundle = metadataKey + fileKey
    val envelope =
      try {
        wrapDekBundle(bundle, password, kdfIterations)
      } finally {
        Arrays.fill(bundle, 0.toByte())
      }
    return envelope to VaultDekSession(metadataKey, fileKey)
  }

  @Throws(GeneralSecurityException::class)
  fun unlockVault(password: CharArray, envelope: VaultKeyEnvelope): VaultDekSession {
    val deviceWrapped = Base64.getDecoder().decode(envelope.deviceWrappedDekBase64)
    val deviceIv = Base64.getDecoder().decode(envelope.deviceWrapIvBase64)
    val salt = Base64.getDecoder().decode(envelope.kdfSaltBase64)

    val pwdWrappedDek = deviceKeyWrapper.unwrap(deviceWrapped, deviceIv)
    val pwdKek = derivePasswordKek(password, salt, envelope.kdfIterations)
    val bundle =
      try {
        AesGcmJce(pwdKek).decrypt(pwdWrappedDek, DEK_WRAP_AAD)
      } finally {
        Arrays.fill(pwdKek, 0.toByte())
        Arrays.fill(pwdWrappedDek, 0.toByte())
      }

    if (bundle.size != VaultDekSession.BUNDLE_SIZE_BYTES) {
      Arrays.fill(bundle, 0.toByte())
      throw GeneralSecurityException("Corrupted vault key bundle")
    }
    return try {
      val metadataKey = bundle.copyOfRange(0, VaultDekSession.KEY_SIZE_BYTES)
      val fileKey = bundle.copyOfRange(VaultDekSession.KEY_SIZE_BYTES, VaultDekSession.BUNDLE_SIZE_BYTES)
      VaultDekSession(metadataKey, fileKey)
    } finally {
      Arrays.fill(bundle, 0.toByte())
    }
  }

  fun changePassword(
    currentSession: VaultDekSession,
    newPassword: CharArray,
  ): VaultKeyEnvelope {
    val bundle = currentSession.rawBundleCopy()
    return try {
      wrapDekBundle(bundle, newPassword, kdfIterations)
    } finally {
      Arrays.fill(bundle, 0.toByte())
    }
  }

  private fun wrapDekBundle(
    dekBundle: ByteArray,
    password: CharArray,
    iterations: Int,
  ): VaultKeyEnvelope {
    val salt = ByteArray(SALT_SIZE_BYTES).also { secureRandom.nextBytes(it) }
    val pwdKek = derivePasswordKek(password, salt, iterations)
    val pwdWrappedDek =
      try {
        AesGcmJce(pwdKek).encrypt(dekBundle, DEK_WRAP_AAD)
      } finally {
        Arrays.fill(pwdKek, 0.toByte())
      }
    val deviceWrapped =
      try {
        deviceKeyWrapper.wrap(pwdWrappedDek)
      } finally {
        Arrays.fill(pwdWrappedDek, 0.toByte())
      }
    val encoder = Base64.getEncoder()
    return VaultKeyEnvelope(
      kdfSaltBase64 = encoder.encodeToString(salt),
      kdfIterations = iterations,
      deviceWrappedDekBase64 = encoder.encodeToString(deviceWrapped.ciphertext),
      deviceWrapIvBase64 = encoder.encodeToString(deviceWrapped.iv),
    )
  }

  private fun derivePasswordKek(
    password: CharArray,
    salt: ByteArray,
    iterations: Int,
  ): ByteArray {
    val spec = PBEKeySpec(password, salt, iterations, KEY_BITS)
    return try {
      val factory = SecretKeyFactory.getInstance(KDF_ALGORITHM)
      factory.generateSecret(spec).encoded
    } finally {
      spec.clearPassword()
    }
  }

  companion object {
    const val KDF_ALGORITHM = "PBKDF2WithHmacSHA256"
    const val DEFAULT_PBKDF2_ITERATIONS = 210_000
    const val SALT_SIZE_BYTES = 32
    private const val KEY_BITS = 256
    private val DEK_WRAP_AAD = "bipsave-vault-v1-dek-envelope".toByteArray(StandardCharsets.UTF_8)
  }
}

/**
 * Helper to avoid leaving plaintext copies in memory when checking header signatures.
 */
fun ByteArray.zeroize() {
  Arrays.fill(this, 0.toByte())
}

fun ByteBuffer.clearSensitiveIfArray() {
  if (hasArray()) {
    Arrays.fill(array(), 0.toByte())
  }
}
