package app.stormlight.cinema

import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.pow
import kotlin.math.sin

private const val TURN = 2 * PI.toFloat()

/**
 * Everything that swims. Each is modelled once round the middle of its body, nose to +Z, and copied as often as
 * it is wanted with its way in [SeaRoutes] and a number of its own, so that a whole school is drawn in one go.
 */
internal object SeaLife {
  /** How many go each way in [SeaRoutes]. */
  val many = listOf(46, 44, 40, 40, 5, 7, 1, 2, 2, 1, 1, 5, 5)

  /** The first ways that are jellyfish. */
  const val JELLIES = 11

  /** Every creature's own number, which no other has. */
  fun seeds(route: Int): IntRange = many.take(route).sum().let { it until it + many[route] }

  fun addTo(swimming: SeaShape, jellies: SeaShape) {
    val silver = fish(0.24f, 0.30f, 0.13f, V3(0.24f, 0.42f, 0.52f), V3(0.78f, 0.86f, 0.84f))
    val gold = fish(0.30f, 0.46f, 0.12f, V3(0.72f, 0.42f, 0.10f), V3(0.95f, 0.80f, 0.42f))
    val slim = fish(0.20f, 0.22f, 0.12f, V3(0.16f, 0.30f, 0.62f), V3(0.70f, 0.84f, 0.95f))
    val rose = fish(0.22f, 0.40f, 0.13f, V3(0.70f, 0.26f, 0.24f), V3(0.92f, 0.66f, 0.56f))
    val grouper = fish(0.85f, 0.38f, 0.19f, V3(0.26f, 0.25f, 0.18f), V3(0.62f, 0.56f, 0.42f), fine = true)
    val moon = fish(0.55f, 0.74f, 0.11f, V3(0.30f, 0.36f, 0.42f), V3(0.92f, 0.86f, 0.58f), fine = true, bars = 3)
    val shapes = listOf(silver, gold, slim, rose, grouper, moon, ray(1.70f), turtle(1.05f), ray(1.90f), whale(13f), shark(4.6f), jelly(), jelly())
    for ((route, shape) in shapes.withIndex()) for (seed in seeds(route)) {
      val scale = 0.80f + 0.36f * SeaRoutes.own(seed, 3)
      val shade = 0.80f + 0.4f * SeaRoutes.own(seed, 1)
      val large = many[route] == 1
      if (route >= JELLIES) {
        val tint = if (route == JELLIES) V3(0.92f, 0.50f, 0.62f) else V3(0.42f, 0.66f, 0.95f)
        jellies.creature(shape, route, seed, 0.65f + 0.7f * SeaRoutes.own(seed, 3), tint)
      } else swimming.creature(shape, route, seed, if (large) 1f else scale, SeaShape.WHITE * if (large) 1f else shade)
    }
  }

  private fun mix(a: V3, b: V3, t: Float) = a + (b - a) * t.coerceIn(0f, 1f)

  /**
   * A body along Z. [shape] gives half the width, half the height and how far up its middle is, from the nose (0) to
   * the root of the tail (1). [paint] takes how far along and how far up (-1 to 1) a spot is.
   */
  private fun SeaShape.body(
      long: Float, rows: Int, sides: Int, nose: Float = 0.5f, tail: Float = -0.36f,
      shape: (Float) -> V3, paint: (Float, Float) -> V3,
  ) {
    fun at(u: Float, v: Float): V3 {
      val t = v.coerceIn(0f, 1f)
      val s = shape(t)
      val a = u * TURN
      return V3(sin(a) * s.x, -cos(a) * s.y + s.z, nose + (tail - nose) * t) * long
    }
    // Each ring has its own paint, so it can't go through sheet().
    val first = count
    for (row in 0..rows) for (side in 0..sides) {
      val u = side / sides.toFloat()
      val v = row / rows.toFloat()
      val e = 0.01f
      val along = at(u, v + e) - at(u, (v - e).coerceAtLeast(0f))
      val round = at(u + e, v.coerceIn(0.03f, 0.99f)) - at(u - e, v.coerceIn(0.03f, 0.99f))
      var normal = round.cross(along).normalized()
      val middle = V3(0f, shape(v).z * long, at(u, v).z)
      val out = at(u, v.coerceIn(0.03f, 0.99f)).let { V3(it.x, it.y, middle.z) } - middle
      if (normal.dot(out) < 0) normal = normal * -1f
      corner(at(u, v), normal, 0f, 0f, paint(v, -cos(u * TURN)), Sea.Part.Creature)
    }
    for (row in 0 until rows) for (side in 0 until sides) {
      val a = first + row * (sides + 1) + side
      val d = a + sides + 1
      triangle(a, a + 1, d + 1)
      triangle(a, d + 1, d)
    }
  }

  /** A thin fin through [points], round the first of them. */
  private fun SeaShape.fin(long: Float, paint: V3, tip: V3, normal: V3, vararg points: V3) {
    val first = count
    for ((i, p) in points.withIndex()) corner(p * long, normal, 0f, 0f, if (i == 0) paint else mix(paint, tip, 0.8f), Sea.Part.Creature)
    for (i in 1 until points.size - 1) triangle(first, first + i, first + i + 1)
  }

  private val SIDE = V3(0.93f, 0.36f, 0f)
  private val OVER = V3(0f, 1f, 0f)

  /** A fish [long] metres, [deep] and [wide] as parts of that. */
  private fun fish(long: Float, deep: Float, wide: Float, back: V3, belly: V3, fine: Boolean = false, bars: Int = 0) =
      SeaShape().apply {
        body(
            long, if (fine) 10 else 4, if (fine) 8 else 4,
            shape = { t ->
              val r = (sin((t.pow(0.62f) * 0.93f) * PI.toFloat())).coerceAtLeast(0f).pow(0.85f)
              V3(wide / 2 * r + 0.004f, deep / 2 * r + 0.014f, 0f)
            },
            paint = { t, up ->
              val plain = mix(belly, back, up * 0.9f + 0.45f)
              val bar = if (bars > 0 && sin(t * bars * TURN + 0.6f) > 0.35f) 0.30f else 1f
              // An eye, where there are enough corners for one.
              if (fine && t in 0.13f..0.17f && abs(up) in 0f..0.3f) V3(0.02f, 0.02f, 0.02f) else plain * bar
            },
        )
        val tip = mix(back, belly, 0.35f)
        val d = deep / 2
        fin(long, back, tip, SIDE, V3(0f, 0f, -0.33f), V3(0f, 0.03f, -0.35f), V3(0f, d * 0.55f + 0.06f, -0.52f), V3(0f, 0.01f, -0.44f), V3(0f, -d * 0.55f - 0.06f, -0.52f), V3(0f, -0.03f, -0.35f))
        fin(long, back, tip, SIDE, V3(0f, d * 0.90f, 0.12f), V3(0f, d + 0.09f, 0.0f), V3(0f, d * 0.75f + 0.05f, -0.20f), V3(0f, d * 0.58f, -0.18f))
        fin(long, belly, tip, SIDE, V3(0f, -d * 0.85f, 0.0f), V3(0f, -d - 0.06f, -0.12f), V3(0f, -d * 0.55f, -0.20f))
        if (fine) for (side in floatArrayOf(-1f, 1f)) fin(long, belly, tip, V3(side * 0.5f, 0.8f, 0f), V3(side * wide * 0.46f, -0.03f, 0.17f), V3(side * (wide * 0.5f + 0.09f), -0.07f, 0.03f), V3(side * wide * 0.5f, -0.07f, 0.06f))
      }

  private fun ray(long: Float) =
      SeaShape().apply {
        val back = V3(0.24f, 0.27f, 0.28f)
        val belly = V3(0.80f, 0.80f, 0.74f)
        // A wide diamond, thick in the middle, once for its back and once for its belly.
        for (face in floatArrayOf(1f, -1f)) {
          val first = count
          val columns = 16
          val rows = 10
          for (row in 0..rows) for (column in 0..columns) {
            val x = column / columns.toFloat() * 2 - 1
            val v = row / rows.toFloat()
            val span = 0.68f
            val front = 0.36f - 0.40f * abs(x).pow(1.25f)
            val rear = -0.30f + 0.20f * abs(x).pow(0.8f)
            val z = front + (rear.coerceAtMost(front) - front) * v
            val thick = 0.075f * (1 - abs(x)).pow(1.4f) * sin((0.06f + 0.9f * v) * PI.toFloat()).coerceAtLeast(0f)
            val spots = if (face > 0 && sin(x * 23f) * sin(v * 19f + x * 4) > 0.72f) 1.9f else 1f
            corner(V3(x * span, face * thick, z) * long, V3(x * 0.25f, face, 0.1f).normalized(), 0f, 0f, if (face > 0) back * spots else belly, Sea.Part.Creature)
          }
          for (row in 0 until rows) for (column in 0 until columns) {
            val a = first + row * (columns + 1) + column
            val d = a + columns + 1
            triangle(a, a + 1, d + 1)
            triangle(a, d + 1, d)
          }
        }
        // The whip of a tail: nearly straight, as the shader bends only its wings.
        val first = count
        for (k in 0..6) for (side in 0..3) {
          val t = k / 6f
          val a = side * TURN / 3
          val r = 0.016f * (1 - 0.9f * t)
          corner(V3(cos(a) * r, sin(a) * r, -0.26f - 0.72f * t) * long, V3(cos(a), sin(a), 0f), 0f, 0f, back, Sea.Part.Creature)
        }
        for (k in 0 until 6) for (side in 0 until 3) {
          val a = first + k * 4 + side
          triangle(a, a + 1, a + 5)
          triangle(a, a + 5, a + 4)
        }
      }

  private fun turtle(long: Float) =
      SeaShape().apply {
        val shell = V3(0.30f, 0.27f, 0.12f)
        val skin = V3(0.36f, 0.42f, 0.24f)
        val pale = V3(0.80f, 0.74f, 0.50f)
        body(
            long, 12, 12, nose = 0.30f, tail = -0.40f,
            shape = { t -> sin((0.03f + 0.95f * t.pow(0.8f)) * PI.toFloat()).coerceAtLeast(0f).pow(0.6f).let { V3(0.30f * it, 0.115f * it, 0.02f) } },
            // Plates, with paler seams between them.
            paint = { t, up -> if (up < -0.15f) pale else if (abs(sin(t * 15f)) < 0.24f || abs(sin(up * 9f)) < 0.16f) shell * 1.9f else shell },
        )
        body(long, 7, 8, nose = 0.52f, tail = 0.24f, shape = { t -> sin((0.10f + 0.62f * t) * PI.toFloat()).pow(0.6f).let { V3(0.065f * it, 0.06f * it, 0.02f) } }, paint = { _, up -> if (up < -0.3f) pale else skin })
        for (side in floatArrayOf(-1f, 1f)) {
          fun at(x: Float, y: Float, z: Float) = V3(side * x, y, z)
          fin(long, skin, skin * 0.7f, OVER, at(0.23f, 0f, 0.20f), at(0.36f, 0f, 0.26f), at(0.56f, 0f, 0.10f), at(0.62f, 0f, -0.08f), at(0.46f, 0f, 0.03f), at(0.25f, 0f, 0.10f))
          fin(long, skin, skin * 0.7f, OVER, at(0.17f, 0f, -0.30f), at(0.29f, 0f, -0.36f), at(0.31f, 0f, -0.50f), at(0.19f, 0f, -0.44f))
        }
      }

  private fun whale(long: Float) =
      SeaShape().apply {
        val back = V3(0.15f, 0.19f, 0.22f)
        val belly = V3(0.62f, 0.66f, 0.66f)
        body(
            long, 22, 14, nose = 0.5f, tail = -0.42f,
            shape = { t ->
              val r = if (t < 0.36f) sin(((0.02f + t / 0.36f) / 1.02f).coerceIn(0f, 1f) * PI.toFloat() / 2).pow(0.62f) else 1 - ease(0.36f, 1.02f, t) * 0.93f
              V3(0.098f * r, 0.103f * r, 0.030f * ease(0.4f, 1f, t))
            },
            paint = { t, up -> if (up < -0.35f && t < 0.62f) belly * (if (sin(up * 60f) > 0.4f) 0.75f else 1f) else mix(belly, back, up * 1.4f + 0.95f) },
        )
        for (side in floatArrayOf(-1f, 1f)) {
          fun at(x: Float, y: Float, z: Float) = V3(side * x, y, z)
          // Flukes lie flat, and so do the long flippers.
          fin(long, back, back, OVER, at(0f, 0.03f, -0.40f), at(0.03f, 0.03f, -0.40f), at(0.13f, 0.03f, -0.475f), at(0.165f, 0.03f, -0.52f), at(0.07f, 0.03f, -0.488f), at(0f, 0.03f, -0.468f))
          fin(long, back, belly, V3(side * 0.4f, 0.9f, 0f), at(0.075f, -0.05f, 0.22f), at(0.16f, -0.085f, 0.18f), at(0.24f, -0.115f, 0.08f), at(0.225f, -0.115f, 0.045f), at(0.13f, -0.085f, 0.10f), at(0.08f, -0.055f, 0.14f))
        }
        fin(long, back, back, SIDE, V3(0f, 0.09f, -0.10f), V3(0f, 0.122f, -0.155f), V3(0f, 0.075f, -0.18f))
      }

  private fun shark(long: Float) =
      SeaShape().apply {
        val back = V3(0.24f, 0.28f, 0.31f)
        val belly = V3(0.74f, 0.76f, 0.74f)
        body(
            long, 20, 12, nose = 0.5f, tail = -0.38f,
            shape = { t -> sin((0.02f + t.pow(0.60f) * 0.94f) * PI.toFloat()).coerceAtLeast(0f).pow(0.9f).let { V3(0.068f * it + 0.004f, 0.075f * it + 0.006f, 0f) } },
            paint = { _, up -> mix(belly, back, up * 3f + 1.0f) },
        )
        fin(long, back, back, SIDE, V3(0f, 0.065f, 0.10f), V3(0f, 0.17f, -0.01f), V3(0f, 0.155f, -0.03f), V3(0f, 0.065f, -0.02f))
        fin(long, back, back, SIDE, V3(0f, 0.015f, -0.34f), V3(0f, 0.06f, -0.42f), V3(0f, 0.16f, -0.52f), V3(0f, 0.03f, -0.435f), V3(0f, -0.07f, -0.48f), V3(0f, -0.015f, -0.37f))
        fin(long, back, back, SIDE, V3(0f, 0.035f, -0.22f), V3(0f, 0.062f, -0.27f), V3(0f, 0.028f, -0.27f))
        for (side in floatArrayOf(-1f, 1f)) fin(long, back, belly, V3(side * 0.3f, 0.95f, 0f), V3(side * 0.055f, -0.03f, 0.16f), V3(side * 0.19f, -0.075f, 0.03f), V3(side * 0.17f, -0.07f, 0.01f), V3(side * 0.055f, -0.035f, 0.06f))
      }

  /** A bell with frilled arms and long threads under it. */
  private fun jelly() =
      SeaShape().apply {
        sheet(16, 5, V3(0.55f, 0.55f, 0.55f), Sea.Part.Jelly, around = V3(0f, 0f, 0f)) { u, v ->
          val a = u * TURN
          val b = v.coerceIn(0f, 1f) * 1.75f
          val r = 0.36f * sin(b) * (1 + 0.035f * cos(a * 8) * v)
          V3(cos(a) * r, 0.30f * cos(b) + 0.06f, sin(a) * r)
        }
        for (k in 0 until 4) {
          val a = (k + 0.5f) * TURN / 4
          val out = V3(cos(a), 0f, sin(a))
          sheet(1, 6, V3(0.40f, 0.36f, 0.36f), Sea.Part.Jelly, facing = out * 9f) { u, v ->
            val wide = 0.055f * (1 - 0.75f * v) * (1 + 0.5f * sin(v * 13f + k))
            out * 0.07f + V3(-out.z, 0f, out.x) * ((u * 2 - 1) * wide) + V3(0f, 0.12f - 0.95f * v, 0f)
          }
        }
        for (k in 0 until 8) {
          val a = k * TURN / 8
          val out = V3(cos(a), 0f, sin(a))
          sheet(1, 4, V3(0.34f, 0.34f, 0.34f), Sea.Part.Jelly, facing = out * 9f) { u, v ->
            out * (0.33f - 0.06f * v) + V3(-out.z, 0f, out.x) * ((u - 0.5f) * 0.014f) + V3(0f, 0.0f - 1.15f * v, 0f)
          }
        }
      }
}
