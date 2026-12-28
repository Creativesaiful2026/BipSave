package com.bipsave.app

import com.bipsave.app.domain.vault.VaultPasswordPolicy
import com.bipsave.app.domain.vault.VaultPasswordStrength
import com.bipsave.app.domain.vault.VaultRateLimiter
import com.bipsave.app.domain.vault.VaultTrashPolicy
import com.bipsave.app.vault.DeviceKeyWrapper
import com.bipsave.app.vault.VaultCryptoEngine
import com.bipsave.app.vault.WrappedBlob
import com.google.crypto.tink.subtle.AesGcmJce
import java.io.ByteArrayInputStream
import java.io.ByteArrayOutputStream
import java.security.GeneralSecurityException
import java.security.SecureRandom
import java.util.Base64
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * Pure JVM unit tests covering Phase 8 Vault cryptography and domain policies using an in-memory
 * AES-GCM `DeviceKeyWrapper` (mirrors Android Keystore Layer 2 without hardware dependency).
 */
class VaultCryptoUnitTest {

  private class InMemoryDeviceKeyWrapper : DeviceKeyWrapper {
    private val key = ByteArray(32).also { SecureRandom().nextBytes(it) }
    private val aead = AesGcmJce(key)
    private val random = SecureRandom()

    override fun wrap(plaintext: ByteArray): WrappedBlob {
      val iv = ByteArray(12).also { random.nextBytes(it) }
      val ct = aead.encrypt(plaintext, iv)
      return WrappedBlob(ciphertext = ct, iv = iv)
    }

    override fun unwrap(ciphertext: ByteArray, iv: ByteArray): ByteArray =
      aead.decrypt(ciphertext, iv)
  }

  private fun newEngine(): VaultCryptoEngine =
    VaultCryptoEngine(deviceKeyWrapper = InMemoryDeviceKeyWrapper(), kdfIterations = 1_000)

  @Test
  fun `metadata and streaming file encrypt and decrypt round-trip including Unicode Bengali`() {
    val engine = newEngine()
    val (_, session) = engine.createNewVault("Strong#Pass123".toCharArray())

    val metaBlob = session.encryptMetadata("item-1", "গোপন নথি Secret", "private_photo.jpg", "image/jpeg")
    assertFalse("Encrypted metadata must not contain plaintext title", metaBlob.contains("Secret"))
    assertFalse("Encrypted metadata must not contain plaintext filename", metaBlob.contains("private_photo"))

    val (title, name, mime) = session.decryptMetadata("item-1", metaBlob)
    assertEquals("গোপন নথি Secret", title)
    assertEquals("private_photo.jpg", name)
    assertEquals("image/jpeg", mime)

    val original = ByteArray(128 * 1024) { (it * 31 % 251).toByte() }
    val encryptedOut = ByteArrayOutputStream()
    val written = session.encryptStream("item-1", ByteArrayInputStream(original), encryptedOut)
    assertEquals(original.size.toLong(), written)

    val decryptedOut = ByteArrayOutputStream()
    val read = session.decryptStream("item-1", ByteArrayInputStream(encryptedOut.toByteArray()), decryptedOut)
    assertEquals(original.size.toLong(), read)
    assertArrayEquals(original, decryptedOut.toByteArray())
  }

  @Test
  fun `encrypted bytes never expose plaintext JPEG, PNG, or MP4 magic headers`() {
    val engine = newEngine()
    val (_, session) = engine.createNewVault("Vault!Key2026".toCharArray())

    val jpegHeader = byteArrayOf(0xFF.toByte(), 0xD8.toByte(), 0xFF.toByte(), 0xE0.toByte()) + ByteArray(512) { 0x42 }
    val pngHeader = byteArrayOf(0x89.toByte(), 0x50, 0x4E, 0x47, 0x0D, 0x0A, 0x1A, 0x0A) + ByteArray(512) { 0x55 }
    val mp4Header = byteArrayOf(0x00, 0x00, 0x00, 0x18) + "ftypmp42".toByteArray() + ByteArray(512) { 0x11 }

    val encJpeg = ByteArrayOutputStream().also { session.encryptStream("j", ByteArrayInputStream(jpegHeader), it) }.toByteArray()
    val encPng = ByteArrayOutputStream().also { session.encryptStream("p", ByteArrayInputStream(pngHeader), it) }.toByteArray()
    val encMp4 = ByteArrayOutputStream().also { session.encryptStream("m", ByteArrayInputStream(mp4Header), it) }.toByteArray()

    assertFalse(containsSubsequence(encJpeg, byteArrayOf(0xFF.toByte(), 0xD8.toByte(), 0xFF.toByte())))
    assertFalse(containsSubsequence(encPng, byteArrayOf(0x89.toByte(), 0x50, 0x4E, 0x47)))
    assertFalse(containsSubsequence(encMp4, "ftyp".toByteArray()))
  }

  @Test
  fun `wrong password, tampered ciphertext, and wrong AAD fail authentication`() {
    val engine = newEngine()
    val (envelope, session) = engine.createNewVault("RightPass!99".toCharArray())

    assertThrows(GeneralSecurityException::class.java) {
      engine.unlockVault("WrongPass!99".toCharArray(), envelope)
    }

    val metaBlob = session.encryptMetadata("item-a", "Title", "a.bin", "application/octet-stream")
    // Wrong item ID (AAD mismatch) must fail.
    assertThrows(GeneralSecurityException::class.java) {
      session.decryptMetadata("item-b", metaBlob)
    }

    // Tampered metadata ciphertext byte must fail.
    val rawMeta = Base64.getDecoder().decode(metaBlob)
    rawMeta[rawMeta.lastIndex] = (rawMeta[rawMeta.lastIndex].toInt() xor 0x01).toByte()
    val tamperedMeta = Base64.getEncoder().encodeToString(rawMeta)
    assertThrows(GeneralSecurityException::class.java) {
      session.decryptMetadata("item-a", tamperedMeta)
    }

    // Tampered streaming file byte must fail.
    val encOut = ByteArrayOutputStream()
    session.encryptStream("file-1", ByteArrayInputStream("top secret payload".toByteArray()), encOut)
    val encBytes = encOut.toByteArray()
    encBytes[encBytes.lastIndex] = (encBytes[encBytes.lastIndex].toInt() xor 0xFF).toByte()
    assertThrows(Exception::class.java) {
      session.decryptStream("file-1", ByteArrayInputStream(encBytes), ByteArrayOutputStream())
    }
  }

  @Test
  fun `unique salt and nonce produced per encryption and password change re-wraps DEK`() {
    val engine = newEngine()
    val (env1, session1) = engine.createNewVault("SamePass!123".toCharArray())
    val (env2, _) = engine.createNewVault("SamePass!123".toCharArray())
    assertNotEquals(env1.kdfSaltBase64, env2.kdfSaltBase64)

    val m1 = session1.encryptMetadata("x", "Same", "same.jpg", "image/jpeg")
    val m2 = session1.encryptMetadata("x", "Same", "same.jpg", "image/jpeg")
    assertNotEquals(m1, m2)

    val encFile = ByteArrayOutputStream()
    session1.encryptStream("f1", ByteArrayInputStream("keep-me".toByteArray()), encFile)

    val newEnv = engine.changePassword(session1, "BrandNew#456".toCharArray())
    assertNotEquals(env1.kdfSaltBase64, newEnv.kdfSaltBase64)

    assertThrows(GeneralSecurityException::class.java) {
      engine.unlockVault("SamePass!123".toCharArray(), newEnv)
    }
    val unlockedNew = engine.unlockVault("BrandNew#456".toCharArray(), newEnv)
    val (title, _, _) = unlockedNew.decryptMetadata("x", m1)
    assertEquals("Same", title)

    val decFile = ByteArrayOutputStream()
    unlockedNew.decryptStream("f1", ByteArrayInputStream(encFile.toByteArray()), decFile)
    assertEquals("keep-me", decFile.toString("UTF-8"))
  }

  @Test
  fun `zeroize locks active session immediately`() {
    val engine = newEngine()
    val (_, session) = engine.createNewVault("LockMeNow!12".toCharArray())
    session.zeroize()
    assertThrows(IllegalStateException::class.java) {
      session.encryptMetadata("id", "t", "f", "text/plain")
    }
  }

  @Test
  fun `password policy, rate limiter, and 30-day trash cutoff behave per spec`() {
    assertEquals(VaultPasswordStrength.TOO_SHORT, VaultPasswordPolicy.evaluate("Ab1!"))
    assertEquals(VaultPasswordStrength.WEAK, VaultPasswordPolicy.evaluate("abcdefgh"))
    assertEquals(VaultPasswordStrength.FAIR, VaultPasswordPolicy.evaluate("abcd1234"))
    assertEquals(VaultPasswordStrength.STRONG, VaultPasswordPolicy.evaluate("Strong#Pass2026"))
    assertFalse(VaultPasswordPolicy.isAcceptableForSetup("Strong#1", "Mismatch#1"))
    assertTrue(VaultPasswordPolicy.isAcceptableForSetup("Strong#1", "Strong#1"))

    assertEquals(0L, VaultRateLimiter.lockoutDurationMillisForAttempts(1))
    assertEquals(0L, VaultRateLimiter.lockoutDurationMillisForAttempts(3))
    assertEquals(5_000L, VaultRateLimiter.lockoutDurationMillisForAttempts(4))
    assertEquals(15_000L, VaultRateLimiter.lockoutDurationMillisForAttempts(5))
    assertEquals(30_000L, VaultRateLimiter.lockoutDurationMillisForAttempts(6))
    assertEquals(60_000L, VaultRateLimiter.lockoutDurationMillisForAttempts(7))
    assertEquals(300_000L, VaultRateLimiter.lockoutDurationMillisForAttempts(10))

    val now = 1_800_000_000_000L
    val twentyNineDaysAgo = now - (29L * 24L * 60L * 60L * 1_000L)
    val thirtyDaysAgo = now - VaultTrashPolicy.RETENTION_MILLIS
    assertFalse(VaultTrashPolicy.isExpired(null, now))
    assertFalse(VaultTrashPolicy.isExpired(twentyNineDaysAgo, now))
    assertTrue(VaultTrashPolicy.isExpired(thirtyDaysAgo, now))
  }

  private fun containsSubsequence(haystack: ByteArray, needle: ByteArray): Boolean {
    if (needle.isEmpty() || haystack.size < needle.size) return false
    for (i in 0..haystack.size - needle.size) {
      var match = true
      for (j in needle.indices) {
        if (haystack[i + j] != needle[j]) {
          match = false
          break
        }
      }
      if (match) return true
    }
    return false
  }
}
