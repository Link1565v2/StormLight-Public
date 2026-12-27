package app.stormlight.cinema

import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.sin
import kotlin.math.sqrt

/**
 * How the rep counter looks in every headset version: numbers and words drawn as lines, so they need no font or picture.
 * Shapes are triangles, each corner an x and a y, in which a digit is 1 tall.
 */
object RepArt {
  /** The most it counts to: three digits. */
  const val MOST = 999
  const val DIGITS = 3

  /** What stands under the number: the usual word, one for each milestone, and then one for each of the [Finales]. */
  val LABELS = listOf("REPS", "WARMED UP!", "EXTRA BUTTER!", "STUNT DOUBLE!", "BOX OFFICE BICEPS!") + Finales.all.map { it.words }

  /** Where the labels for the end begin, under the final count. */
  const val FINALE = 5

  /** Which of [LABELS] [count] has just earned, or 0. */
  fun milestone(count: Int): Int = when {
    count == 10 -> 1
    count == 25 -> 2
    count == 50 -> 3
    count > 0 && count % 100 == 0 -> 4
    else -> 0
  }

  // Low in view: this far ahead of the eyes and below where they look, in metres, and how tall a digit is there.
  const val AHEAD = 0.8f
  const val DOWN = 0.34f
  const val SIZE = 0.05f

  /** How far apart digits are, and how tall and how far down the label is, in digits. */
  private const val PITCH = 0.95f
  private const val LABEL = 0.36f
  private const val LABEL_DOWN = 0.64f

  /** Where the middle of digit [i] of [count] digits is. */
  fun digitAt(i: Int, count: Int): Float = (i - (count - 1) / 2f) * PITCH

  /** How far up a digit of this [size] goes, so that one that swells keeps clear of the label. */
  fun digitUp(size: Float): Float = (size - 1) / 2

  /** The digits, each about its own middle. */
  val digits: List<FloatArray> by lazy { ('0'..'9').map { digit -> Pen(0.085f).apply { write(digit, -WIDTH / 2, -0.5f, 1f) }.triangles() } }

  /** The [LABELS], in place under the number's middle. */
  val labels: List<FloatArray> by lazy {
    LABELS.map { text ->
      Pen(0.085f * LABEL * 1.15f).apply {
        val pitch = LABEL * 0.92f
        text.forEachIndexed { i, letter -> write(letter, (i - text.length / 2f) * pitch + (pitch - WIDTH * LABEL) / 2, -0.5f - LABEL_DOWN, LABEL) }
      }.triangles()
    }
  }

  private const val WIDTH = 0.6f

  /** Draws lines [half] thick to either side. */
  private class Pen(private val half: Float) {
    private val out = ArrayList<Float>()
    private var left = 0f
    private var bottom = 0f
    private var scale = 1f

    fun triangles() = out.toFloatArray()

    /** A line through points, each an x and a y. [closed]: back to the first. */
    private fun line(vararg at: Float, closed: Boolean = false) {
      val n = at.size / 2
      fun x(i: Int) = left + at[(i + n) % n * 2] * scale
      fun y(i: Int) = bottom + at[(i + n) % n * 2 + 1] * scale
      // Each corner's two edges, so that the pieces of a line meet without a gap or an overlap.
      val edges = FloatArray(n * 4)
      for (i in 0 until n) {
        val before = if (i > 0 || closed) i - 1 else i
        val after = if (i < n - 1 || closed) i + 1 else i
        var ax = x(i) - x(before)
        var ay = y(i) - y(before)
        var bx = x(after) - x(i)
        var by = y(after) - y(i)
        if (before == i) { ax = bx; ay = by }
        if (after == i) { bx = ax; by = ay }
        val a = sqrt(ax * ax + ay * ay)
        val b = sqrt(bx * bx + by * by)
        var nx = -(ay / a + by / b)
        var ny = ax / a + bx / b
        val length = sqrt(nx * nx + ny * ny).coerceAtLeast(1e-4f)
        nx /= length
        ny /= length
        // (A sharp corner would reach far out.)
        val reach = half / (nx * -ay / a + ny * ax / a).coerceAtLeast(0.68f)
        edges[i * 4] = x(i) + nx * reach
        edges[i * 4 + 1] = y(i) + ny * reach
        edges[i * 4 + 2] = x(i) - nx * reach
        edges[i * 4 + 3] = y(i) - ny * reach
      }
      for (i in 0 until if (closed) n else n - 1) {
        val a = i * 4
        val b = (i + 1) % n * 4
        for (corner in intArrayOf(a, a + 2, b, b, a + 2, b + 2)) {
          out += edges[corner]
          out += edges[corner + 1]
        }
      }
    }

    /** Points along part of an oval, in degrees anticlockwise from the right. */
    private fun arc(x: Float, y: Float, wide: Float, tall: Float, from: Int, to: Int, steps: Int = 16): FloatArray =
        FloatArray((steps + 1) * 2) {
          val angle = (from + (to - from) * (it / 2) / steps.toFloat()) * PI.toFloat() / 180
          if (it % 2 == 0) x + cos(angle) * wide else y + sin(angle) * tall
        }

    private fun oval(x: Float, y: Float, wide: Float, tall: Float) =
        line(*arc(x, y, wide, tall, 0, 360, 28).let { it.copyOf(it.size - 2) }, closed = true)

    fun write(letter: Char, x: Float, y: Float, size: Float) {
      left = x
      bottom = y
      scale = size
      when (letter) {
        '0', 'O' -> oval(0.3f, 0.5f, 0.3f, 0.5f)
        '1' -> line(0.1f, 0.76f, 0.34f, 1f, 0.34f, 0f)
        '2' -> line(*arc(0.3f, 0.71f, 0.29f, 0.29f, 165, -35), 0f, 0f, 0.62f, 0f)
        '3' -> {
          line(*arc(0.27f, 0.76f, 0.26f, 0.24f, 155, -90))
          line(*arc(0.27f, 0.26f, 0.32f, 0.26f, 90, -155))
        }
        '4' -> line(0.45f, 0f, 0.45f, 1f, 0f, 0.28f, 0.66f, 0.28f)
        '5' -> line(0.54f, 1f, 0.1f, 1f, 0.06f, 0.55f, *arc(0.27f, 0.32f, 0.33f, 0.32f, 120, -150))
        '6' -> six(false)
        '7' -> line(0f, 1f, 0.6f, 1f, 0.2f, 0f)
        '8' -> {
          oval(0.3f, 0.76f, 0.24f, 0.24f)
          oval(0.3f, 0.26f, 0.3f, 0.26f)
        }
        '9' -> six(true)
        'A' -> {
          line(0f, 0f, 0.3f, 1f, 0.6f, 0f)
          line(0.12f, 0.33f, 0.48f, 0.33f)
        }
        'B' -> {
          line(0.3f, 0.53f, 0f, 0.53f, 0f, 1f, *arc(0.3f, 0.765f, 0.24f, 0.235f, 90, -90))
          line(0f, 0.53f, 0f, 0f, *arc(0.3f, 0.265f, 0.3f, 0.265f, -90, 90))
        }
        'C' -> line(*arc(0.32f, 0.5f, 0.32f, 0.5f, 50, 310))
        'D' -> line(*arc(0.2f, 0.5f, 0.4f, 0.5f, -90, 90), 0f, 1f, 0f, 0f, closed = true)
        'E' -> {
          line(0.55f, 1f, 0f, 1f, 0f, 0f, 0.55f, 0f)
          line(0f, 0.52f, 0.46f, 0.52f)
        }
        'F' -> {
          line(0.55f, 1f, 0f, 1f, 0f, -0.05f)
          line(0f, 0.5f, 0.46f, 0.5f)
        }
        'H' -> {
          line(0f, 0f, 0f, 1f)
          line(0.6f, 0f, 0.6f, 1f)
          line(0f, 0.5f, 0.6f, 0.5f)
        }
        'I' -> line(0.3f, -0.05f, 0.3f, 1.05f)
        'L' -> line(0.05f, 1.05f, 0.05f, 0f, 0.57f, 0f)
        'M' -> line(-0.02f, -0.05f, -0.02f, 1f, 0.3f, 0.4f, 0.62f, 1f, 0.62f, -0.05f)
        'N' -> line(0f, -0.05f, 0f, 1f, 0.6f, 0f, 0.6f, 1.05f)
        'P' -> line(0f, -0.05f, 0f, 1f, *arc(0.3f, 0.73f, 0.29f, 0.27f, 90, -90), 0.02f, 0.46f)
        'R' -> {
          line(0f, -0.05f, 0f, 1f, *arc(0.3f, 0.75f, 0.27f, 0.25f, 90, -90), 0.02f, 0.5f)
          line(0.28f, 0.5f, 0.6f, -0.05f)
        }
        'S' -> line(*arc(0.3f, 0.75f, 0.27f, 0.25f, 35, 270), *arc(0.3f, 0.25f, 0.29f, 0.25f, 75, -150))
        'T' -> {
          line(-0.02f, 1f, 0.62f, 1f)
          line(0.3f, 1f, 0.3f, -0.05f)
        }
        'U' -> line(0f, 1.05f, *arc(0.3f, 0.3f, 0.3f, 0.3f, 180, 360), 0.6f, 1.05f)
        'W' -> line(-0.08f, 1.05f, 0.12f, 0f, 0.3f, 0.7f, 0.48f, 0f, 0.68f, 1.05f)
        'Y' -> {
          line(0f, 1f, 0.3f, 0.5f, 0.6f, 1f)
          line(0.3f, 0.5f, 0.3f, 0f)
        }
        'X' -> {
          line(0f, 0f, 0.6f, 1f)
          line(0f, 1f, 0.6f, 0f)
        }
        '!' -> {
          line(0.2f, 1.05f, 0.2f, 0.34f)
          line(0.2f, 0.12f, 0.2f, -0.05f)
        }
      }
    }

    /** A 6, or [turned] round a 9. */
    private fun six(turned: Boolean) {
      fun way(points: FloatArray) = if (!turned) points else FloatArray(points.size) { (if (it % 2 == 0) 0.6f else 1f) - points[it] }
      oval(0.3f, if (turned) 0.69f else 0.31f, 0.3f, 0.31f)
      line(*way(arc(0.62f, 0.31f, 0.62f, 0.7f, 100, 180)))
    }
  }
}
