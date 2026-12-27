package app.stormlight.cinema

import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.asin
import kotlin.math.cos
import kotlin.math.exp
import kotlin.math.floor
import kotlin.math.max
import kotlin.math.min
import kotlin.math.pow
import kotlin.math.sin
import kotlin.math.sqrt
import kotlin.random.Random

/**
 * The sky all round in the Starry void: single stars, and behind them a picture of the Milky Way's glow.
 * Everything is worked out from directions, so there is no seam and no pole where it bunches up.
 */
object NightSky {
  const val STARS = 9_000

  /** Numbers for each star in [stars]. */
  const val PARTS = 7

  /** How far off the stars and the glow are drawn, in metres. Only their direction can be seen. */
  const val DISTANCE = 400f

  private const val TURN = 2 * PI.toFloat()

  /** Square to the Milky Way, which rises from the left, passes over the screen and goes on to the right. */
  private val pole = V3(0.42f, -0.66f, 0.62f).normalized()

  /** The way to its brightest part, up and to the right of the screen. */
  private val heart = V3(0.45f, 0.62f, 0.64f).let { (it - pole * it.dot(pole)).normalized() }

  /** The Milky Way's light from [way], which has a length of 1: red, green and blue, as real (linear) light. */
  fun glow(way: V3): V3 {
    val off = asin(way.dot(pole).coerceIn(-1f, 1f))
    val near = 0.5f + 0.5f * way.dot(heart)
    val wide = 0.10f + 0.13f * near * near
    val band = exp(-(off / wide).pow(2))
    if (band < 0.002f) return NIGHT
    val clouds = 0.35f + 1.3f * cloud(way * 5f, 5)
    val strength = band * (0.22f + 0.95f * near * near * near) * clouds
    // Dust: dark lanes along the middle, torn at the edges.
    val lane = exp(-((off - 0.035f + 0.12f * (cloud(way * 3f + V3(9f, 4f, 2f), 3) - 0.5f)) / 0.055f).pow(2))
    val dust = ease(0.36f, 0.66f, cloud(way * 7f + V3(31f, 7f, 5f), 5)) * (0.35f + 0.65f * lane)
    val light = strength * (1 - 0.86f * dust) * 0.030f
    // Warm at the heart and where dust thins it, blue in the arms.
    val warm = (0.25f + 0.75f * near * near * band + 0.25f * dust).coerceIn(0f, 1f)
    return NIGHT + V3(0.72f + 0.33f * warm, 0.80f + 0.03f * warm, 1.12f - 0.36f * warm) * light
  }

  /** The faintest light between the stars, so the dark isn't quite flat. */
  private val NIGHT = V3(0.00045f, 0.00055f, 0.0010f)

  /**
   * [STARS] stars, [PARTS] numbers each: the way to it, its light as red, green and blue (linear), and how
   * large its spot is next to the faintest ones, from 1 to 2.
   */
  val stars: FloatArray by lazy {
    val random = Random(11)
    val out = FloatArray(STARS * PARTS)
    var i = 0
    while (i < STARS) {
      val y = random.nextFloat() * 2 - 1
      val angle = random.nextFloat() * TURN
      val flat = sqrt(1 - y * y)
      val way = V3(cos(angle) * flat, y, sin(angle) * flat)
      // Two in five are spread evenly; the rest gather where the Milky Way is bright.
      if (i % 5 > 1 && random.nextFloat() * 0.022f > glow(way).y) continue
      // Many faint ones and few bright ones, as in the real sky.
      val light = min(0.042f * (1 - random.nextFloat()).pow(-0.66f), 0.85f)
      val heat = random.nextFloat()
      val colour =
          if (heat < 0.5f) V3(0.55f + 0.9f * heat, 0.72f + 0.56f * heat, 1f)
          else V3(1f, 1f - 0.45f * (heat * 2 - 1).pow(2), 1f - 0.75f * (heat * 2 - 1).pow(2))
      val at = i * PARTS
      floatArrayOf(
          way.x, way.y, way.z, colour.x * light, colour.y * light, colour.z * light,
          1f + ease(0.15f, 0.85f, light),
      ).copyInto(out, at)
      i++
    }
    out
  }

  const val GLOW_WIDTH = 1024
  const val GLOW_HEIGHT = 512

  /** The glow as a picture for [dome], as ARGB in screen colours. Grain hides the steps between the darkest of them. */
  fun picture(width: Int = GLOW_WIDTH, height: Int = GLOW_HEIGHT): IntArray {
    val random = Random(5)
    val out = IntArray(width * height)
    for (row in 0 until height) for (column in 0 until width) {
      val light = glow(way((column + 0.5f) / width, (row + 0.5f) / height))
      fun part(value: Float) = (screenColour(value) * 255 + random.nextFloat()).toInt().coerceIn(0, 255)
      out[row * width + column] =
          (255 shl 24) or (part(light.x) shl 16) or (part(light.y) shl 8) or part(light.z)
    }
    return out
  }

  /** The direction of a spot on [picture]. */
  private fun way(u: Float, v: Float): V3 {
    val side = (u - 0.5f) * TURN
    val up = (0.5f - v) * PI.toFloat()
    return V3(sin(side) * cos(up), sin(up), cos(side) * cos(up))
  }

  /** The inside of a ball [DISTANCE] across the middle, with texture coordinates for [picture]. */
  fun dome(columns: Int = 64, rows: Int = 32): Mesh3 {
    val count = (columns + 1) * (rows + 1)
    val positions = FloatArray(count * 3)
    val uvs = FloatArray(count * 2)
    for (row in 0..rows) for (column in 0..columns) {
      val i = row * (columns + 1) + column
      val u = column / columns.toFloat()
      val v = row / rows.toFloat()
      val at = way(u, v) * DISTANCE
      floatArrayOf(at.x, at.y, at.z).copyInto(positions, i * 3)
      uvs[i * 2] = u
      uvs[i * 2 + 1] = v
    }
    val indices = IntArray(columns * rows * 6)
    for (row in 0 until rows) for (column in 0 until columns) {
      val a = row * (columns + 1) + column
      val b = a + columns + 1
      intArrayOf(a, a + 1, b + 1, a, b + 1, b).copyInto(indices, (row * columns + column) * 6)
    }
    return Mesh3(positions, inward(positions), uvs, IntArray(count) { -1 }, indices)
  }

  // ---- Stars as small squares, for a headset that can't draw points ----

  private const val TINTS = 8
  private const val STEPS = 8
  private const val CELL = 32

  /** How far from white the stars go: the share of red a blue one lacks, and of blue an orange one. */
  private const val COOLEST = 0.45f
  private const val WARMEST = 0.75f
  const val SPOTS_SIZE = TINTS * CELL

  /** How wide the faintest star's spot is, in degrees: about four pixels of a Quest 2, with a soft edge. */
  private const val SPOT = 0.2f

  /** Every star as a square facing the middle, with texture coordinates for [spots]. */
  fun squares(): Mesh3 {
    val positions = FloatArray(STARS * 12)
    val uvs = FloatArray(STARS * 8)
    val indices = IntArray(STARS * 6)
    for (i in 0 until STARS) {
      val s = i * PARTS
      val way = V3(stars[s], stars[s + 1], stars[s + 2])
      val side = way.cross(if (abs(way.y) > 0.9f) V3(1f, 0f, 0f) else V3(0f, 1f, 0f)).normalized()
      val up = side.cross(way)
      val half = DISTANCE * 0.98f * SPOT * PI.toFloat() / 360 * stars[s + 6]
      val (tint, step) = cell(stars[s + 3], stars[s + 4], stars[s + 5])
      for (k in 0..3) {
        val x = if (k == 1 || k == 2) 1f else 0f
        val y = if (k > 1) 1f else 0f
        val at = way * (DISTANCE * 0.98f) + side * ((x * 2 - 1) * half) + up * ((y * 2 - 1) * half)
        floatArrayOf(at.x, at.y, at.z).copyInto(positions, i * 12 + k * 3)
        uvs[i * 8 + k * 2] = (tint + x) / TINTS
        uvs[i * 8 + k * 2 + 1] = (step + y) / STEPS
      }
      val a = i * 4
      intArrayOf(a, a + 1, a + 2, a, a + 2, a + 3).copyInto(indices, i * 6)
    }
    return Mesh3(positions, inward(positions), uvs, IntArray(STARS * 4) { -1 }, indices)
  }

  /** Which spot of [spots] is closest to a star's colour and brightness. */
  private fun cell(r: Float, g: Float, b: Float): Pair<Int, Int> {
    // Blue at 0, white in the middle, orange at the end.
    val warm = (r - b) / max(r, b)
    val tint = ((warm + COOLEST) / (COOLEST + WARMEST) * (TINTS - 1) + 0.5f).toInt().coerceIn(0, TINTS - 1)
    val step = (sqrt((max(r, max(g, b)) * 1.6f).coerceAtMost(1f)) * STEPS).toInt().coerceIn(0, STEPS - 1)
    return tint to step
  }

  /** Soft round spots in every colour (across) and brightness (down), as ARGB: how bright one is, is how solid. */
  fun spots(): IntArray {
    val out = IntArray(SPOTS_SIZE * SPOTS_SIZE)
    for (y in 0 until SPOTS_SIZE) for (x in 0 until SPOTS_SIZE) {
      val warm = (x / CELL) / (TINTS - 1f) * (COOLEST + WARMEST) - COOLEST
      val light = ((y / CELL + 0.6f) / STEPS).pow(2)
      val alpha = (spot(((x % CELL) + 0.5f) / CELL * 2 - 1, ((y % CELL) + 0.5f) / CELL * 2 - 1) * light * 255 + 0.5f).toInt()
      val r = if (warm < 0) 1 + warm else 1f
      val b = if (warm > 0) 1 - warm else 1f
      val g = if (warm > 0) 1 - 0.55f * warm else 1 + 0.6f * warm
      fun part(value: Float) = (screenColour(value) * 255 + 0.5f).toInt().coerceIn(0, 255)
      out[y * SPOTS_SIZE + x] = (alpha shl 24) or (part(r) shl 16) or (part(g) shl 8) or part(b)
    }
    return out
  }

  /** How bright a star's spot is at [x], [y] of its middle, where its edge is at 1. As in the shader STAR_FRAGMENT. */
  private fun spot(x: Float, y: Float): Float {
    val r = min(x * x + y * y, 1f)
    return (1 - r) * (1 - r) * exp(-2.5f * r)
  }

  private fun inward(positions: FloatArray) = FloatArray(positions.size) { -positions[it] / DISTANCE }

  /** Real light as the number a screen stores for it, both 0 to 1. */
  private fun screenColour(light: Float): Float =
      if (light <= 0.0031308f) light * 12.92f else 1.055f * light.pow(1 / 2.4f) - 0.055f

  private fun cloud(p: V3, layers: Int): Float {
    var sum = 0f
    var size = 0.5f
    var at = p
    repeat(layers) {
      sum += size * noise(at)
      size *= 0.5f
      at = V3(at.x * 2.03f + 17f, at.z * 2.01f + 5f, at.y * 2.05f + 11f)
    }
    return sum / (1 - 2 * size)
  }

  private fun noise(p: V3): Float {
    val x = floor(p.x)
    val y = floor(p.y)
    val z = floor(p.z)
    fun soft(t: Float) = t * t * (3 - 2 * t)
    val u = soft(p.x - x)
    val v = soft(p.y - y)
    val w = soft(p.z - z)
    fun at(i: Int, j: Int, k: Int): Float {
      var h = (x.toInt() + i) * 374761393 + (y.toInt() + j) * 668265263 + (z.toInt() + k) * 2147483647.toInt()
      h = (h xor (h ushr 13)) * 1274126177
      return ((h xor (h ushr 16)) and 0xFFFF) / 65535f
    }
    fun mix(a: Float, b: Float, t: Float) = a + (b - a) * t
    return mix(
        mix(mix(at(0, 0, 0), at(1, 0, 0), u), mix(at(0, 1, 0), at(1, 1, 0), u), v),
        mix(mix(at(0, 0, 1), at(1, 0, 1), u), mix(at(0, 1, 1), at(1, 1, 1), u), v),
        w,
    )
  }
}
