package com.bipsave.app.vault

import android.net.Uri
import androidx.annotation.OptIn
import androidx.media3.common.C
import androidx.media3.common.util.UnstableApi
import androidx.media3.datasource.BaseDataSource
import androidx.media3.datasource.DataSource
import androidx.media3.datasource.DataSpec
import java.io.File
import java.io.FileInputStream
import java.io.IOException
import java.nio.ByteBuffer
import java.nio.channels.FileChannel
import java.nio.channels.SeekableByteChannel

/**
 * In-memory streaming Media3 [DataSource] decrypting Tink `AesGcmHkdfStreaming` vault files
 * chunk-by-chunk on demand. NEVER writes decrypted plaintext bytes to temp, cache, or disk.
 */
@OptIn(UnstableApi::class)
class VaultStreamingDataSource(
  private val encryptedFile: File,
  private val itemId: String,
  private val session: VaultDekSession,
) : BaseDataSource(/* isNetwork = */ false) {

  private var uri: Uri? = null
  private var rawInputStream: FileInputStream? = null
  private var rawChannel: FileChannel? = null
  private var decryptChannel: SeekableByteChannel? = null
  private var bytesRemaining: Long = C.LENGTH_UNSET.toLong()
  private var opened = false

  override fun open(dataSpec: DataSpec): Long {
    transferInitializing(dataSpec)
    uri = dataSpec.uri
    try {
      val fis = FileInputStream(encryptedFile)
      val fc = fis.channel
      val dec = session.openSeekableDecryptingChannel(itemId, fc)
      val totalPlainSize = dec.size()
      if (dataSpec.position > totalPlainSize) {
        dec.close()
        fc.close()
        fis.close()
        throw IOException("Requested position exceeds decrypted vault file length")
      }
      dec.position(dataSpec.position)
      rawInputStream = fis
      rawChannel = fc
      decryptChannel = dec
      bytesRemaining =
        if (dataSpec.length != C.LENGTH_UNSET.toLong()) {
          dataSpec.length
        } else {
          totalPlainSize - dataSpec.position
        }
      opened = true
      transferStarted(dataSpec)
      return bytesRemaining
    } catch (e: IOException) {
      close()
      throw e
    } catch (e: Throwable) {
      close()
      throw IOException("Failed to open encrypted vault stream", e)
    }
  }

  override fun read(buffer: ByteArray, offset: Int, length: Int): Int {
    if (length == 0) return 0
    if (bytesRemaining == 0L) return C.RESULT_END_OF_INPUT
    val ch = decryptChannel ?: throw IOException("Vault stream is closed")
    val toRead =
      if (bytesRemaining != C.LENGTH_UNSET.toLong()) {
        minOf(length.toLong(), bytesRemaining).toInt()
      } else {
        length
      }
    val wrapped = ByteBuffer.wrap(buffer, offset, toRead)
    val bytesRead = ch.read(wrapped)
    if (bytesRead <= 0) {
      return C.RESULT_END_OF_INPUT
    }
    if (bytesRemaining != C.LENGTH_UNSET.toLong()) {
      bytesRemaining -= bytesRead
    }
    bytesTransferred(bytesRead)
    return bytesRead
  }

  override fun getUri(): Uri? = uri

  override fun close() {
    uri = null
    runCatching { decryptChannel?.close() }
    runCatching { rawChannel?.close() }
    runCatching { rawInputStream?.close() }
    decryptChannel = null
    rawChannel = null
    rawInputStream = null
    if (opened) {
      opened = false
      transferEnded()
    }
  }

  class Factory(
    private val encryptedFile: File,
    private val itemId: String,
    private val session: VaultDekSession,
  ) : DataSource.Factory {
    override fun createDataSource(): DataSource =
      VaultStreamingDataSource(
        encryptedFile = encryptedFile,
        itemId = itemId,
        session = session,
      )
  }
}
