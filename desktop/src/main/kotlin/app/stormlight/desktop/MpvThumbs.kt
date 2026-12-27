package app.stormlight.desktop

import androidx.compose.ui.graphics.toComposeImageBitmap
import app.stormlight.files.Thumb
import app.stormlight.files.ThumbMaker
import app.stormlight.ui.PictureThumb
import com.sun.jna.Memory
import com.sun.jna.Pointer
import com.sun.jna.ptr.PointerByReference
import kotlin.math.roundToInt
import org.jetbrains.skia.ColorAlphaType
import org.jetbrains.skia.ColorType
import org.jetbrains.skia.Image
import org.jetbrains.skia.ImageInfo

/**
 * Small pictures of videos and photos, by an mpv of its own that shows nothing and plays no sound: it opens the
 * file a little way in, draws that one picture to memory, and lets go of it.
 */
class MpvThumbs : ThumbMaker {
  private class Mpv(val lib: LibMpv, val handle: Pointer, val renderer: Pointer)

  private var mpv: Mpv? = null

  /** Whether mpv has said that the file it was last given is over. */
  private var ended = true

  @Synchronized
  override fun make(address: String, photo: Boolean): Thumb? {
    val mpv = mpv ?: start().also { mpv = it }
    val lib = mpv.lib
    // The first moments are often black. (A photo has no other moment.)
    lib.mpv_set_property_string(mpv.handle, "start", if (photo) "none" else "10%")
    if (lib.mpv_command(mpv.handle, arrayOf("loadfile", address, null)) < 0) return null
    ended = false
    val thumb = if (wait(mpv, LibMpv.EVENT_PLAYBACK_RESTART, WAIT_MS)) draw(mpv) else null
    lib.mpv_command(mpv.handle, arrayOf("stop", null))
    // Every file ends once, and the next one mustn't be taken for ended by it. One that hangs takes its mpv with it.
    if (!ended && !wait(mpv, LibMpv.EVENT_END_FILE, 3_000)) close()
    return thumb
  }

  /** Waits for [wanted]: false when the file ends first, or the time does. */
  private fun wait(mpv: Mpv, wanted: Int, ms: Long): Boolean {
    val until = System.nanoTime() + ms * 1_000_000
    while (true) {
      val left = (until - System.nanoTime()) / 1e9
      if (left <= 0) return false
      val event = mpv.lib.mpv_wait_event(mpv.handle, left).getInt(0)
      if (event == LibMpv.EVENT_END_FILE) ended = true
      if (event == wanted) return true
      if (ended || event == LibMpv.EVENT_SHUTDOWN) return false
    }
  }

  private fun draw(mpv: Mpv): Thumb? {
    val width = text(mpv, "dwidth")?.toIntOrNull()?.takeIf { it > 0 } ?: return null
    val height = text(mpv, "dheight")?.toIntOrNull()?.takeIf { it > 0 } ?: return null
    val scale = minOf(ThumbMaker.WIDTH.toFloat() / width, ThumbMaker.HEIGHT.toFloat() / height, 1f)
    // (mpv draws fastest to rows of a multiple of 64 bytes)
    val w = ((width * scale / 16).roundToInt() * 16).coerceAtLeast(16)
    val h = (height * scale).roundToInt().coerceAtLeast(1)
    val stride = w * 4L
    val pixels = Memory(stride * h + 64)
    val size = Memory(8).apply { setInt(0, w); setInt(4, h) }
    val format = Memory(8).apply { setString(0, "bgr0") }
    val row = Memory(8).apply { setLong(0, stride) }
    val into = pixels.align(64)
    val params =
        LibMpv.renderParams(
            LibMpv.RENDER_SW_SIZE to size, LibMpv.RENDER_SW_FORMAT to format, LibMpv.RENDER_SW_STRIDE to row, LibMpv.RENDER_SW_POINTER to into)
    mpv.lib.mpv_render_context_update(mpv.renderer)
    if (mpv.lib.mpv_render_context_render(mpv.renderer, params) < 0) return null
    val bytes = into.getByteArray(0, (stride * h).toInt())
    return PictureThumb(Image.makeRaster(ImageInfo(w, h, ColorType.BGRA_8888, ColorAlphaType.OPAQUE), bytes, stride.toInt()).toComposeImageBitmap())
  }

  private fun text(mpv: Mpv, name: String) =
      mpv.lib.mpv_get_property_string(mpv.handle, name)?.let { found -> found.getString(0, "UTF-8").also { mpv.lib.mpv_free(found) } }

  private fun start(): Mpv {
    val lib = PcSystem.current.loadMpv()
    val handle = checkNotNull(lib.mpv_create()) { "libmpv could not start." }
    mapOf(
            "config" to "no", "load-scripts" to "no", "ytdl" to "no", "input-default-bindings" to "no", "vo" to "libmpv", "idle" to "yes",
            "pause" to "yes", "image-display-duration" to "inf", "tls-verify" to "yes", "keepaspect" to "no", "osd-level" to "0",
            // Never any sound, and no more read or worked out than the one picture takes.
            "ao" to "null", "audio" to "no", "sub" to "no", "sub-auto" to "no", "audio-file-auto" to "no", "hwdec" to "no", "hr-seek" to "no",
            "demuxer-max-bytes" to "8MiB", "demuxer-readahead-secs" to "0", "vd-lavc-threads" to "2")
        .forEach { (name, value) -> lib.mpv_set_option_string(handle, name, value) }
    val result = PointerByReference()
    val type = Memory(8).apply { setString(0, "sw") }
    if (lib.mpv_initialize(handle) < 0 || lib.mpv_render_context_create(result, handle, LibMpv.renderParams(LibMpv.RENDER_API_TYPE to type)) < 0) {
      lib.mpv_terminate_destroy(handle)
      error("libmpv could not start.")
    }
    return Mpv(lib, handle, result.value)
  }

  @Synchronized
  override fun close() {
    val old = mpv ?: return
    mpv = null
    old.lib.mpv_render_context_free(old.renderer)
    old.lib.mpv_terminate_destroy(old.handle)
  }

  private companion object {
    const val WAIT_MS = 10_000L
  }
}
