package com.bipsave.app.vault

import android.os.Build
import android.security.keystore.KeyGenParameterSpec
import android.security.keystore.KeyProperties
import java.security.KeyStore
import javax.crypto.Cipher
import javax.crypto.KeyGenerator
import javax.crypto.SecretKey
import javax.crypto.spec.GCMParameterSpec

/**
 * Device-bound hardware-backed (StrongBox/TEE where supported) Android Keystore wrapper
 * for Layer 2 encryption of the Vault's password-wrapped DEK.
 * Never exports raw key bytes from the Keystore.
 */
class AndroidKeystoreDeviceKeyWrapper(
  private val keyAlias: String = DEFAULT_KEY_ALIAS,
) : DeviceKeyWrapper {

  private fun getOrCreateKey(): SecretKey {
    val keyStore = KeyStore.getInstance(ANDROID_KEYSTORE).apply { load(null) }
    val existing = keyStore.getKey(keyAlias, null) as? SecretKey
    if (existing != null) return existing

    val builder =
      KeyGenParameterSpec.Builder(
        keyAlias,
        KeyProperties.PURPOSE_ENCRYPT or KeyProperties.PURPOSE_DECRYPT,
      )
        .setBlockModes(KeyProperties.BLOCK_MODE_GCM)
        .setEncryptionPaddings(KeyProperties.ENCRYPTION_PADDING_NONE)
        .setKeySize(256)
        .setRandomizedEncryptionRequired(true)

    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
      val createdStrongBox =
        runCatching {
          val strongBoxSpec = builder.setIsStrongBoxBacked(true).build()
          KeyGenerator.getInstance(KeyProperties.KEY_ALGORITHM_AES, ANDROID_KEYSTORE).run {
            init(strongBoxSpec)
            generateKey()
          }
        }.getOrNull()
      if (createdStrongBox != null) return createdStrongBox
      builder.setIsStrongBoxBacked(false)
    }

    return KeyGenerator.getInstance(KeyProperties.KEY_ALGORITHM_AES, ANDROID_KEYSTORE).run {
      init(builder.build())
      generateKey()
    }
  }

  override fun wrap(plaintext: ByteArray): WrappedBlob {
    val cipher = Cipher.getInstance(TRANSFORMATION)
    cipher.init(Cipher.ENCRYPT_MODE, getOrCreateKey())
    val iv = cipher.iv.copyOf()
    val ciphertext = cipher.doFinal(plaintext)
    return WrappedBlob(ciphertext = ciphertext, iv = iv)
  }

  override fun unwrap(ciphertext: ByteArray, iv: ByteArray): ByteArray {
    val cipher = Cipher.getInstance(TRANSFORMATION)
    val spec = GCMParameterSpec(GCM_TAG_BITS, iv)
    cipher.init(Cipher.DECRYPT_MODE, getOrCreateKey(), spec)
    return cipher.doFinal(ciphertext)
  }

  companion object {
    private const val ANDROID_KEYSTORE = "AndroidKeyStore"
    private const val DEFAULT_KEY_ALIAS = "bipsave_vault_device_kek_v1"
    private const val TRANSFORMATION = "AES/GCM/NoPadding"
    private const val GCM_TAG_BITS = 128
  }
}
