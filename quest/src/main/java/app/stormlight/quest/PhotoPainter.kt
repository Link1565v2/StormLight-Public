package app.stormlight.quest

import android.graphics.Bitmap
import android.graphics.ColorSpace
import android.graphics.ImageDecoder
import android.opengl.EGL14
import android.opengl.EGLConfig
import android.opengl.EGLContext
import android.opengl.EGLDisplay
import android.opengl.EGLSurface
import android.opengl.GLES20
import android.opengl.GLUtils
import android.os.Handler
import android.os.Looper
import android.util.Log
import android.view.Surface
import app.stormlight.playback.PlaybackPlan
import java.io.File
import java.io.IOException
import java.nio.ByteBuffer
import java.nio.ByteOrder
import java.nio.FloatBuffer
import java.util.concurrent.Executors
import java.util.concurrent.TimeUnit
import java.util.concurrent.TimeoutException
import kotlin.math.roundToInt
import okhttp3.OkHttpClient
import okhttp3.Request

/**
 * Photos on the surface films play on. Android's film player only draws films there, so this fetches a photo, has
 * Android decode it, and draws it. OpenGL is used rather than a Canvas because a Canvas never lets go of a
 * surface, and the next film couldn't have it. Called on the main thread; the work is done on two of its own.
 */
class PhotoPainter {
  private val worker = Executors.newSingleThreadExecutor { Thread(it, "photos").apply { isDaemon = true } }
  private val drawer = Executors.newSingleThreadScheduledExecutor { Thread(it, "photo drawing").apply { isDaemon = true } }
  private val main = Handler(Looper.getMainLooper())

  /** Counts loads, so that a photo already passed by is dropped. */
  @Volatile private var generation = 0
  private var bitmap: Bitmap? = null

  /** Fetches the photo of [plan], then says how big it is, or why there is none. */
  fun load(plan: PlaybackPlan, http: OkHttpClient, done: (size: Pair<Int, Int>?, error: String?) -> Unit) {
    val mine = ++generation
    worker.execute {
      if (mine != generation) return@execute
      var error: String? = null
      val picture =
          try {
            decode(plan, http)
          } catch (e: IOException) {
            error = "The photo couldn't be read."
            Log.w("StormLight", "Photo: ${e.javaClass.simpleName}")
            null
          } catch (e: OutOfMemoryError) {
            error = "The photo is too big for this device."
            null
          }
      main.post {
        if (mine != generation) return@post
        bitmap = picture
        done(picture?.let { it.width to it.height }, error)
      }
    }
  }

  fun clear() {
    generation++
    bitmap = null
    letGo()
  }

  private fun decode(plan: PlaybackPlan, http: OkHttpClient): Bitmap {
    val source =
        if (plan.url.startsWith("/")) ImageDecoder.createSource(File(plan.url))
        else {
          val request = Request.Builder().url(plan.url).apply { plan.headers.forEach { (name, value) -> header(name, value) } }.build()
          http.newCall(request).execute().use { response ->
            if (!response.isSuccessful) throw IOException("The server answered ${response.code}.")
            if (response.body!!.contentLength() > MOST_BYTES) throw IOException("Too big.")
            ImageDecoder.createSource(ByteBuffer.wrap(response.body!!.bytes()))
          }
        }
    // (this also turns the photo the way the camera was held)
    return ImageDecoder.decodeBitmap(source) { decoder, info, _ ->
      val width = info.size.width
      val height = info.size.height
      // More than a headset can show of a flat screen; what goes all round the viewer needs more.
      val most = if (width == height * 2 || width == height) ROUND else FLAT
      val scale = most.toFloat() / maxOf(width, height)
      if (scale < 1) decoder.setTargetSize((width * scale).roundToInt().coerceAtLeast(1), (height * scale).roundToInt().coerceAtLeast(1))
      decoder.allocator = ImageDecoder.ALLOCATOR_SOFTWARE
      decoder.setTargetColorSpace(ColorSpace.get(ColorSpace.Named.SRGB))
    }
  }

  /**
   * Draws the photo over the whole of [surface], if there is one. [sized] is told its size first. The surface is
   * kept hold of until [letGo], and the photo drawn on it again a few times: the headset's screen shows nothing
   * once it is let go of, and drops what was drawn while it was still being set up.
   */
  fun draw(surface: Surface, sized: ((Int, Int) -> Unit)?) {
    val picture = bitmap ?: return
    val mine = generation
    drawer.execute {
      release()
      if (mine != generation || !surface.isValid) return@execute
      sized?.invoke(picture.width, picture.height)
      val made = open(surface, picture) ?: return@execute
      held = made
      if (show(made, picture)) Log.i("StormLight", "Photo drawn: ${picture.width} x ${picture.height}")
      repeat(made, picture)
    }
  }

  /** The screen has been given another shape, which may have cost it the photo. */
  fun again() {
    val picture = bitmap ?: return
    drawer.execute { held?.let { repeat(it, picture) } }
  }

  /** Gives up the surface, so that a film can have it or it can go. It is free once this returns. */
  fun letGo() {
    try {
      drawer.submit { release() }.get(1, TimeUnit.SECONDS)
    } catch (_: TimeoutException) {
      Log.w("StormLight", "Photo: its surface is still in use")
    }
  }

  // ---- On the drawing thread ----

  private class Held(val display: EGLDisplay, val context: EGLContext, val window: EGLSurface)

  private var held: Held? = null
  private var quad: FloatBuffer? = null

  private fun repeat(on: Held, picture: Bitmap) {
    for (wait in AGAIN_MS) drawer.schedule({ if (held === on) show(on, picture) }, wait, TimeUnit.MILLISECONDS)
  }

  private fun release() {
    val old = held ?: return
    held = null
    EGL14.eglMakeCurrent(old.display, EGL14.EGL_NO_SURFACE, EGL14.EGL_NO_SURFACE, EGL14.EGL_NO_CONTEXT)
    EGL14.eglDestroySurface(old.display, old.window)
    EGL14.eglDestroyContext(old.display, old.context)
    EGL14.eglReleaseThread()
  }

  /** Gets [surface] ready to draw on, with [picture] loaded. */
  private fun open(surface: Surface, picture: Bitmap): Held? {
    val display = EGL14.eglGetDisplay(EGL14.EGL_DEFAULT_DISPLAY)
    val version = IntArray(2)
    if (!EGL14.eglInitialize(display, version, 0, version, 1)) return failed("start")
    val configs = arrayOfNulls<EGLConfig>(1)
    val wanted =
        intArrayOf(
            EGL14.EGL_RED_SIZE, 8, EGL14.EGL_GREEN_SIZE, 8, EGL14.EGL_BLUE_SIZE, 8, EGL14.EGL_RENDERABLE_TYPE,
            EGL14.EGL_OPENGL_ES2_BIT, EGL14.EGL_SURFACE_TYPE, EGL14.EGL_WINDOW_BIT, EGL14.EGL_NONE)
    if (!EGL14.eglChooseConfig(display, wanted, 0, configs, 0, 1, IntArray(1), 0) || configs[0] == null) return failed("format")
    val context =
        EGL14.eglCreateContext(
            display, configs[0], EGL14.EGL_NO_CONTEXT, intArrayOf(EGL14.EGL_CONTEXT_CLIENT_VERSION, 2, EGL14.EGL_NONE), 0)
    if (context == EGL14.EGL_NO_CONTEXT) return failed("context")
    val window =
        try {
          EGL14.eglCreateWindowSurface(display, configs[0], surface, intArrayOf(EGL14.EGL_NONE), 0)
        } catch (_: IllegalArgumentException) {
          EGL14.EGL_NO_SURFACE // It went away meanwhile.
        }
    if (window == null || window == EGL14.EGL_NO_SURFACE || !EGL14.eglMakeCurrent(display, window, window, context)) {
      failed("surface")
      if (window != null && window != EGL14.EGL_NO_SURFACE) EGL14.eglDestroySurface(display, window)
      EGL14.eglDestroyContext(display, context)
      return null
    }
    EGL14.eglSwapInterval(display, 0) // (never waits for the screen, which may be asleep)
    prepare(picture)
    return Held(display, context, window)
  }

  private fun show(on: Held, picture: Bitmap): Boolean {
    val size = IntArray(2)
    EGL14.eglQuerySurface(on.display, on.window, EGL14.EGL_WIDTH, size, 0)
    EGL14.eglQuerySurface(on.display, on.window, EGL14.EGL_HEIGHT, size, 1)
    GLES20.glViewport(0, 0, size[0], size[1])
    // (what shows through a picture with see-through parts)
    GLES20.glClearColor(0f, 0f, 0f, 1f)
    GLES20.glClear(GLES20.GL_COLOR_BUFFER_BIT)
    GLES20.glDrawArrays(GLES20.GL_TRIANGLE_STRIP, 0, 4)
    val problem = GLES20.glGetError()
    if (problem != GLES20.GL_NO_ERROR) Log.w("StormLight", "Photo not drawn: graphics error $problem, ${picture.width} x ${picture.height}")
    if (EGL14.eglSwapBuffers(on.display, on.window)) return problem == GLES20.GL_NO_ERROR
    failed("show")
    return false
  }

  private fun prepare(picture: Bitmap) {
    val program = GLES20.glCreateProgram()
    for ((type, text) in listOf(GLES20.GL_VERTEX_SHADER to VERTEX, GLES20.GL_FRAGMENT_SHADER to FRAGMENT)) {
      val shader = GLES20.glCreateShader(type)
      GLES20.glShaderSource(shader, text)
      GLES20.glCompileShader(shader)
      GLES20.glAttachShader(program, shader)
    }
    GLES20.glLinkProgram(program)
    GLES20.glUseProgram(program)
    val texture = IntArray(1)
    GLES20.glGenTextures(1, texture, 0)
    GLES20.glBindTexture(GLES20.GL_TEXTURE_2D, texture[0])
    GLES20.glTexParameteri(GLES20.GL_TEXTURE_2D, GLES20.GL_TEXTURE_MIN_FILTER, GLES20.GL_LINEAR)
    GLES20.glTexParameteri(GLES20.GL_TEXTURE_2D, GLES20.GL_TEXTURE_MAG_FILTER, GLES20.GL_LINEAR)
    GLES20.glTexParameteri(GLES20.GL_TEXTURE_2D, GLES20.GL_TEXTURE_WRAP_S, GLES20.GL_CLAMP_TO_EDGE)
    GLES20.glTexParameteri(GLES20.GL_TEXTURE_2D, GLES20.GL_TEXTURE_WRAP_T, GLES20.GL_CLAMP_TO_EDGE)
    GLUtils.texImage2D(GLES20.GL_TEXTURE_2D, 0, picture, 0)
    val corners = floatArrayOf(-1f, -1f, 1f, -1f, -1f, 1f, 1f, 1f)
    val buffer = ByteBuffer.allocateDirect(corners.size * 4).order(ByteOrder.nativeOrder()).asFloatBuffer().put(corners)
    buffer.position(0)
    val at = GLES20.glGetAttribLocation(program, "corner")
    GLES20.glEnableVertexAttribArray(at)
    GLES20.glVertexAttribPointer(at, 2, GLES20.GL_FLOAT, false, 0, buffer)
    quad = buffer // (read again every time it is drawn)
  }

  private fun failed(what: String): Held? {
    Log.w("StormLight", "Photo not drawn: $what, ${EGL14.eglGetError()}")
    return null
  }

  private companion object {
    /** When a photo just drawn is drawn again. */
    val AGAIN_MS = longArrayOf(100, 400, 1_000, 2_000)
    const val FLAT = 2560
    const val ROUND = 4096
    const val MOST_BYTES = 200L * 1024 * 1024
    const val VERTEX =
        "attribute vec2 corner; varying vec2 at; void main() { at = vec2(corner.x, -corner.y) * 0.5 + 0.5; gl_Position = vec4(corner, 0.0, 1.0); }"

    /** (Android's bitmaps have their colour already multiplied by how solid it is, as over black.) */
    const val FRAGMENT =
        "precision highp float; varying vec2 at; uniform sampler2D picture; void main() { gl_FragColor = vec4(texture2D(picture, at).rgb, 1.0); }"
  }
}
