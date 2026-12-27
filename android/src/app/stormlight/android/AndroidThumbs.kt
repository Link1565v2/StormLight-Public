package app.stormlight.android

import android.graphics.Bitmap
import android.graphics.ImageDecoder
import android.media.MediaMetadataRetriever
import android.util.Log
import androidx.compose.ui.graphics.asImageBitmap
import app.stormlight.files.Thumb
import app.stormlight.files.ThumbMaker
import app.stormlight.ui.PictureThumb
import java.io.File
import java.io.IOException
import java.net.HttpURLConnection
import java.net.URL
import java.nio.ByteBuffer
import kotlin.concurrent.thread
import kotlin.math.roundToInt

/** Small pictures of videos and photos, by Android's own decoders. Kinds it can't read (WMV, say) keep their icon. */
class AndroidThumbs : ThumbMaker {
  override fun make(address: String, photo: Boolean): Thumb? {
    var made: Bitmap? = null
    // On a thread of its own: some files make Android's decoders wait for ever, and the rest still get theirs.
    val work =
        thread(isDaemon = true, name = "thumbnail", priority = Thread.MIN_PRIORITY) {
          try {
            made = if (photo) photo(address) else video(address)
          } catch (e: Exception) { // Decoders fail in every way there is.
            Log.i("StormLight", "Thumbnail: ${e.javaClass.simpleName}")
          } catch (_: OutOfMemoryError) {}
        }
    work.join(WAIT_MS)
    return made?.let { PictureThumb(it.asImageBitmap()) }
  }

  private fun video(address: String): Bitmap? {
    val reader = MediaMetadataRetriever()
    try {
      if (address.startsWith("/")) reader.setDataSource(address) else reader.setDataSource(address, emptyMap())
      val ms = reader.extractMetadata(MediaMetadataRetriever.METADATA_KEY_DURATION)?.toLongOrNull() ?: 0
      // The first moments are often black.
      return reader.getScaledFrameAtTime(ms * 100, MediaMetadataRetriever.OPTION_CLOSEST_SYNC, ThumbMaker.WIDTH, ThumbMaker.HEIGHT)
    } finally {
      reader.release()
    }
  }

  private fun photo(address: String): Bitmap {
    val source = if (address.startsWith("/")) ImageDecoder.createSource(File(address)) else ImageDecoder.createSource(ByteBuffer.wrap(fetch(address)))
    // (this also turns the photo the way the camera was held)
    return ImageDecoder.decodeBitmap(source) { decoder, info, _ ->
      val scale = minOf(ThumbMaker.WIDTH.toFloat() / info.size.width, ThumbMaker.HEIGHT.toFloat() / info.size.height)
      if (scale < 1) decoder.setTargetSize((info.size.width * scale).roundToInt().coerceAtLeast(1), (info.size.height * scale).roundToInt().coerceAtLeast(1))
      decoder.allocator = ImageDecoder.ALLOCATOR_SOFTWARE
    }
  }

  private fun fetch(address: String): ByteArray {
    val line = URL(address).openConnection() as HttpURLConnection
    line.connectTimeout = 6_000
    line.readTimeout = 10_000
    try {
      if (line.contentLengthLong > MOST_BYTES) throw IOException("Too big.")
      return line.inputStream.use { it.readBytes() }
    } finally {
      line.disconnect()
    }
  }

  private companion object {
    const val WAIT_MS = 15_000L
    const val MOST_BYTES = 60L * 1024 * 1024
  }
}
