package app.stormlight.cinema

import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.max
import kotlin.math.min
import kotlin.math.pow
import kotlin.math.sin

/** Draws an avatar for the menus, without a graphics card, so that it looks the same in every version. */
object AvatarPicture {
  /** What is in the picture: [low] to [high] above the eyes, in metres. */
  enum class Frame(val low: Float, val high: Float) {
    /** Eyes, nose and mouth. */
    Face(-0.135f, 0.085f),
    /** Head and shoulders. */
    Portrait(-0.235f, 0.255f),
    /** From the hair to the hips, with the hands. */
    Half(-0.66f, 0.275f),
    /** All of it, standing. */
    Whole(-1.66f, 0.30f),
  }

  /** Where the hands hang in a picture, by the eyes, waving a little with [time] in seconds. */
  fun hands(time: Float = 0f): List<HandPose> {
    val wave = sin(time * 2.1f)
    return listOf(
        HandPose(false, V3(-0.235f, -0.44f + 0.006f * wave, 0.03f), V3(-0.10f, -0.95f, 0.22f).normalized(), V3(-0.94f, 0.12f, 0.30f).normalized(), HandPose.Rest),
        HandPose(true, V3(0.235f, -0.44f - 0.006f * wave, 0.03f), V3(0.10f, -0.95f, 0.22f).normalized(), V3(0.94f, 0.12f, 0.30f).normalized(), HandPose.Rest))
  }

  /** The parts of [model] round the point between its eyes. */
  fun figures(model: AvatarModel, look: AvatarModel.Look = AvatarModel.Look.Calm, hands: List<HandPose> = hands(), seated: Boolean = false): List<Figure> {
    val out = ArrayList<Figure>()
    out += Figure("head", model.head(look), V3(0f, 0f, 0f), 0f, 0f)
    out += Figure("body", model.body, V3(0f, -AvatarModel.SHOULDERS, -AvatarModel.BEHIND), 0f, 0f)
    out += Figure("legs", if (seated) model.seated else model.standing, V3(0f, -AvatarModel.HIPS, -AvatarModel.BEHIND), 0f, 0f)
    for (hand in hands) out += figure(AvatarHand(hand.right).also { it.pose(hand.fingers, model.skin) }, hand, model.hands)
    return out
  }

  fun figure(hand: AvatarHand, pose: HandPose, scale: Float, name: String = "hand"): Figure {
    val (yaw, pitch, roll) = angles(pose.forward, pose.back)
    return Figure(name, hand.mesh, pose.at, yaw, pitch, roll, scale, hand.version)
  }

  /** Yaw, pitch and roll in degrees for something that points along [forward] with [up] on top. */
  fun angles(forward: V3, up: V3): Triple<Float, Float, Float> {
    val f = forward.normalized()
    val yaw = kotlin.math.atan2(f.x, f.z) * DEGREES
    val pitch = kotlin.math.asin(f.y.coerceIn(-1f, 1f)) * DEGREES
    val right = CinemaLayout.turn(V3(1f, 0f, 0f), yaw, pitch)
    val level = CinemaLayout.turn(V3(0f, 1f, 0f), yaw, pitch)
    return Triple(yaw, pitch, kotlin.math.atan2(-up.dot(right), up.dot(level)) * DEGREES)
  }

  private const val DEGREES = 180 / PI.toFloat()

  /**
   * [figures] as [width] by [height] pixels of ARGB, clear where there is nobody, seen from in front with the whole
   * turned by [yaw] degrees. [fine]: every pixel is that many squared, for smooth edges.
   */
  fun draw(figures: List<Figure>, width: Int, height: Int, frame: Frame, yaw: Float = 0f, fine: Int = 2, tilt: Float = 4f): IntArray {
    val w = width * fine
    val h = height * fine
    val depth = FloatArray(w * h) { Float.MAX_VALUE }
    val pixels = IntArray(w * h)
    val middle = (frame.low + frame.high) / 2
    val away = 3.2f
    val scale = h / (frame.high - frame.low)
    val turn = yaw / DEGREES
    val cy = cos(turn)
    val sy = sin(turn)
    val cx = cos(tilt / DEGREES)
    val sx = sin(tilt / DEGREES)
    var px = FloatArray(0)
    var py = px
    var pz = px
    var lit = px
    for (figure in figures) {
      val mesh = figure.mesh
      val n = mesh.vertexCount
      if (px.size < n) {
        px = FloatArray(n)
        py = FloatArray(n)
        pz = FloatArray(n)
        lit = FloatArray(n)
      }
      for (i in 0 until n) {
        val p = figure.place(V3(mesh.positions[i * 3], mesh.positions[i * 3 + 1], mesh.positions[i * 3 + 2]))
        val z0 = p.z + AvatarModel.BEHIND
        val x = p.x * cy + z0 * sy
        val z1 = z0 * cy - p.x * sy
        val y0 = p.y - middle
        val y = y0 * cx - z1 * sx
        val z = z1 * cx + y0 * sx
        // Faces the viewer: +z is nearer, and their left is on the right of the picture.
        val near = away / (away - z)
        px[i] = w / 2f + x * near * scale
        py[i] = h / 2f - y * near * scale
        pz[i] = away - z
        val m = figure.turn(V3(mesh.normals[i * 3], mesh.normals[i * 3 + 1], mesh.normals[i * 3 + 2]))
        var nx = m.x * cy + m.z * sy
        val nz1 = m.z * cy - m.x * sy
        var ny = m.y * cx - nz1 * sx
        var nz = nz1 * cx + m.y * sx
        // Thin sheets are lit on the side that is seen.
        if (nz < -0.15f && mesh.uvs[i * 2] % 1f != 0f) {
          nx = -nx
          ny = -ny
          nz = -nz
        }
        val key = max(0f, -0.42f * nx + 0.62f * ny + 0.66f * nz)
        val fill = max(0f, 0.75f * nx + 0.1f * ny + 0.6f * nz)
        lit[i] = 0.46f + 0.56f * key + 0.14f * fill + 0.06f * ny
      }
      val order = mesh.indices
      var t = 0
      while (t < order.size) {
        val a = order[t]
        val b = order[t + 1]
        val c = order[t + 2]
        t += 3
        val area = (px[b] - px[a]) * (py[c] - py[a]) - (px[c] - px[a]) * (py[b] - py[a])
        if (area == 0f || area.isNaN()) continue
        val x0 = max(0, min(px[a], min(px[b], px[c])).toInt())
        val x1 = min(w - 1, max(px[a], max(px[b], px[c])).toInt() + 1)
        val y0 = max(0, min(py[a], min(py[b], py[c])).toInt())
        val y1 = min(h - 1, max(py[a], max(py[b], py[c])).toInt() + 1)
        val colour = colour(mesh.uvs[a * 2].toInt())
        for (y in y0..y1) for (x in x0..x1) {
          val sx1 = x + 0.5f
          val sy1 = y + 0.5f
          val wb = ((sx1 - px[a]) * (py[c] - py[a]) - (px[c] - px[a]) * (sy1 - py[a])) / area
          val wc = ((px[b] - px[a]) * (sy1 - py[a]) - (sx1 - px[a]) * (py[b] - py[a])) / area
          val wa = 1 - wb - wc
          if (wa < 0 || wb < 0 || wc < 0) continue
          val z = wa * pz[a] + wb * pz[b] + wc * pz[c]
          val at = y * w + x
          if (z >= depth[at]) continue
          depth[at] = z
          pixels[at] = shaded(colour, wa * lit[a] + wb * lit[b] + wc * lit[c])
        }
      }
    }
    if (fine == 1) return pixels
    val out = IntArray(width * height)
    for (y in 0 until height) for (x in 0 until width) {
      var a = 0
      var r = 0
      var g = 0
      var b = 0
      for (j in 0 until fine) for (i in 0 until fine) {
        val p = pixels[(y * fine + j) * w + x * fine + i]
        if (p == 0) continue
        a++
        r += p ushr 16 and 255
        g += p ushr 8 and 255
        b += p and 255
      }
      if (a > 0) out[y * width + x] = (a * 255 / (fine * fine) shl 24) or (r / a shl 16) or (g / a shl 8) or (b / a)
    }
    return out
  }

  private val shown = IntArray(Surface.entries.size) { i ->
    val surface = Surface.entries[i]
    when (surface) {
      Surface.PlateWhite -> 0xF4F4F2
      Surface.Gold -> 0xE8B84A
      else -> AvatarColours.shown[surface] ?: 0x808080
    }
  }

  private fun colour(surface: Int) = shown[surface]

  /** Light falls on colours as they are, not as a screen's numbers have them. */
  private fun shaded(colour: Int, light: Float): Int {
    val l = BRIGHT[(light * 200).toInt().coerceIn(0, BRIGHT.size - 1)]
    fun part(value: Int) = min(255, (value * l).toInt())
    return (255 shl 24) or (part(colour ushr 16 and 255) shl 16) or (part(colour ushr 8 and 255) shl 8) or part(colour and 255)
  }

  private val BRIGHT = FloatArray(300) { (it / 200f).pow(1 / 1.6f) }
}
