package app.stormlight.cinema

import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.pow
import kotlin.math.sin

internal const val BUCKET_X = 0.37f
private const val CIRCLE = 2 * PI.toFloat()

internal fun MeshBuilder.cockpit(paint: Surface, detail: Float) {
  val near = detail > 0.35f
  val hide = if (paint == Surface.PaintRed) Surface.Seat else Surface.Leather
  val inset = if (paint == Surface.PaintRed) Surface.PaintCream else Surface.Leather
  val bright = Surface.Metal
  val sides = floatArrayOf(-1f, 1f)

  fun pad(x: Float, y: Float, z: Float, w: Float, h: Float, d: Float, r: Float, material: Surface) =
      pillow(V3(x, y, z), V3(w, h, d), r, material, if (near) 1 else 0)

  fun rod(a: V3, b: V3, r: Float, material: Surface) =
      tube(1, r, material, if (near) 8 else 5) { a + (b - a) * it }

  // Both carpet edges run into the door feet. The toe board closes the rising hood end.
  val cabinLight = openness
  openness = { cabinLight(it).coerceAtLeast(0.9f) }
  pillow(V3(0f, 0.414f, -0.34f), V3(0.811f, 0.043f, 1.18f), 0.012f, hide,
      0, if (near) Triple(8, 0, 12) else Triple(2, 0, 4))
  pillow(V3(0f, 0.568f, 0.795f), V3(0.811f, 0.14f, 0.048f), 0.02f, hide, 1,
      if (near) Triple(8, 2, 0) else Triple(0, 0, 0)) {
    it + V3(0f, 0f, (it.y - 0.568f) * 0.36f)
  }

  openness = cabinLight

  // Only the exposed half of each stuffed roll needs triangles. The roots and
  // the rounded ends turn into the backing, leaving a continuous sewn groove.
  fun rolls(count: Int, point: (Float, Float, Float) -> V3, facing: V3) {
    for (i in 0 until count) {
      sheet(6, 3, inset, facing = facing) { u, v ->
        val a = PI.toFloat() * u
        val across = (i + 0.5f - 0.5f * cos(a)) / count
        val along = when {
          v <= 1f / 3f -> v * 0.135f
          v >= 2f / 3f -> 1f - (1f - v) * 0.135f
          else -> 0.045f + (3f * v - 1f) * 0.91f
        }
        val end = ease(0f, 1f / 3f, v) * (1f - ease(2f / 3f, 1f, v))
        point(across, along, 0.025f * sin(a) * end - 0.003f)
      }
    }
  }

  fun seat(x: Float, z: Float, half: Float, rear: Boolean) {
    val depth = if (rear) 0.215f else 0.274f
    val back = z - depth + 0.035f
    val width = half - 0.052f
    val ribs = if (rear) 16 else 7
    fun lean(p: V3) = p - V3(0f, 0f, (p.y - 0.54f) * 0.17f)
    pillow(V3(x, 0.498f, z), V3(half, 0.061f, depth), 0.046f, hide, 1)
    pillow(V3(x, 0.731f, back), V3(half, 0.21f, 0.063f), 0.052f, hide, 1, warp = ::lean)
    if (rear) for (s in sides) {
      // The tyres rise above the cushion at both ends. Upholster their wheel housings.
      pillow(V3(s * 0.75f, 0.565f, -1.352f), V3(0.072f, 0.124f, 0.28f),
          0.035f, hide, if (near) 2 else 1, Triple(0, 0, 2)) {
        it - V3(0f, 0.07f * ease(-1.28f, -1.07f, it.z), 0f)
      }
    }
    if (near) {
      rolls(ribs, { u, v, relief ->
        V3(x + width * (2f * u - 1f), 0.559f + relief, z + (depth - 0.048f) * (2f * v - 1f))
      }, V3(x, 4f, z))
      rolls(ribs, { u, v, relief ->
        lean(V3(x + width * (2f * u - 1f), 0.55f + 0.355f * v, back + 0.063f + relief))
      }, V3(x, 0.7f, back + 4f))
      for (s in sides) {
        pad(x + s * (half - 0.029f), 0.551f, z, 0.034f, 0.052f, depth - 0.012f, 0.03f, hide)
        pillow(V3(x + s * (half - 0.029f), 0.737f, back + 0.05f),
            V3(0.035f, 0.177f, 0.057f), 0.032f, hide, 1, warp = ::lean)
      }
      rod(lean(V3(x - half + 0.024f, 0.594f, back + 0.084f)),
          lean(V3(x + half - 0.024f, 0.594f, back + 0.084f)), 0.011f, bright)
      pillow(V3(x, 0.905f, back + 0.042f), V3(half - 0.009f, 0.044f, 0.059f),
          0.04f, hide, 2, warp = ::lean)
    } else {
      pad(x, 0.551f, z, width, 0.024f, depth - 0.044f, 0.016f, inset)
      pillow(V3(x, 0.735f, back + 0.059f), V3(width, 0.15f, 0.023f),
          0.015f, inset, 0, warp = ::lean)
    }
  }

  for (s in sides) seat(s * BUCKET_X, 0.014f, 0.232f, false)
  seat(0f, -1.255f, 0.789f, true)
  // The parcel shelf closes the space from the leaning squab to the rear deck.
  pad(0f, 0.896f, -1.606f, 0.796f, 0.034f, 0.12f, 0.02f, hide)

  for (s in sides) {
    // Split the shell at the crown so the paint and hide meet on one seam.
    val section = listOf(
        0.779f to 0.365f, 0.779f to 0.839f, 0.787f to 0.859f,
        0.801f to 0.869f, 0.823f to 0.871f, 0.845f to 0.869f,
        0.859f to 0.859f, 0.867f to 0.839f, 0.867f to 0.365f)
    fun door(x: Float, y: Float, z: Float) =
        V3(s * x, y - 0.047f * cos((z + 0.12f) * 1.6f) * ease(0.69f, 0.85f, y), z)
    for (j in 0 until section.lastIndex) {
      val (x, y) = section[j]
      val (xx, yy) = section[j + 1]
      sheet(1, 10, if (j < 4) hide else paint, around = V3(s * 0.823f, 0.60f, -0.306f)) { u, v ->
        door(x + (xx - x) * u, y + (yy - y) * u, -1.611f + 2.61f * v)
      }
      for (z in floatArrayOf(-1.611f, 0.999f)) {
        sheet(1, 1, paint, facing = V3(0f, 0.6f, z * 5f)) { u, v ->
          door(x + (xx - x) * u, y + (yy - y) * u, z) * v +
              door(0.823f, 0.365f, z) * (1f - v)
        }
      }
    }
    if (near) {
      rolls(16, { u, v, relief ->
        V3(s * (0.779f - relief), 0.49f + 0.22f * v, -1.48f + 2.34f * u)
      }, V3(0f, 0.6f, 0f))
      pad(s * 0.774f, 0.488f, -0.31f, 0.016f, 0.012f, 1.174f, 0.008f, hide)
      rod(V3(s * 0.772f, 0.708f, -1.48f), V3(s * 0.772f, 0.708f, 0.86f), 0.011f, bright)
      pad(s * 0.763f, 0.465f, -0.31f, 0.035f, 0.012f, 1.16f, 0.009f, bright)
      for ((z, y) in listOf(0.32f to 0.74f, 0.53f to 0.631f)) {
        val mount = if (y > 0.7f) 0.786f else 0.783f
        rod(V3(s * mount, y, z), V3(s * 0.738f, y, z), 0.017f, bright)
        val tip = V3(s * 0.723f, y + 0.023f, z - 0.076f)
        rod(V3(s * 0.739f, y, z), tip, 0.009f, bright)
        if (y < 0.7f) ball(tip, V3(0.023f, 0.016f, 0.016f), Surface.Trim, 4)
      }
    }
    // A narrow pull rises to the latch. Widen just the landing under the tub.
    pillow(V3(0f, 0.664f, 0.064f), V3(0.10f, 0.026f, 0.242f), 0.024f, hide,
        if (near) 2 else 1, Triple(0, 0, if (near) 16 else 6)) {
      val landing = 1f - ease(0.09f, 0.15f, abs(it.z - 0.02f))
      val width = 0.076f + 0.094f * landing
      // Mirrored before and after, as a shape mirrored once is lit from inside.
      V3(s * (0.791f - width * (0.5f - s * it.x / 0.2f) - 0.040f * landing),
          it.y + 0.054f * ease(0.11f, 0.29f, it.z), it.z)
    }
  }

  // Chrome wraps around the walnut fascia and the inset glovebox door.
  pad(0f, 0.742f, 0.86f, 0.8f, 0.093f, 0.124f, 0.032f, bright)
  val fascia = 0.713f
  val towardsSeats = V3(0f, 0.74f, -2f)
  fun wood(left: Float, right: Float) {
    sheet(2, 2, Surface.Plank, facing = towardsSeats) { u, v ->
      V3(left + (right - left) * u, 0.674f + 0.154f * v, fascia)
    }
  }
  wood(-0.783f, -0.626f)
  wood(-0.114f, 0.783f)
  // Return the veneer to the bright surround along its exposed edges.
  for (s in sides) {
    sheet(1, 1, Surface.Plank, facing = V3(s * 3f, 0.74f, 0f)) { u, v ->
      V3(s * 0.783f, 0.674f + 0.154f * u, fascia + 0.04f * v)
    }
  }
  sheet(8, 1, Surface.Plank, facing = V3(0f, 0f, 0f)) { u, v ->
    V3((u * 2f - 1f) * 0.783f, 0.674f, fascia + 0.04f * v)
  }
  pillow(V3(0f, 0.828f, 0.865f), V3(0.803f, 0.034f, 0.155f), 0.032f, hide, 1)
  pad(0.413f, 0.745f, 0.716f, 0.251f, 0.053f, 0.021f, 0.015f, bright)
  pad(0.413f, 0.745f, 0.698f, 0.244f, 0.047f, 0.02f, 0.013f, Surface.Plank)
  pad(0f, 0.747f, 0.714f, 0.091f, 0.037f, 0.023f, 0.012f, Surface.Trim)
  if (near) {
    pad(0f, 0.754f, 0.69f, 0.052f, 0.012f, 0.01f, 0.006f, Surface.Linen)
    for (s in sides) ball(V3(s * 0.071f, 0.744f, 0.69f), V3(0.012f, 0.012f, 0.014f), bright, 4)
    pad(0.413f, 0.765f, 0.68f, 0.03f, 0.008f, 0.013f, 0.006f, bright)
  }
  for (i in -2..2) {
    val x = -BUCKET_X + i * 0.1f
    val r = if (i == 0) 0.048f else 0.037f
    val left = if (i == -2) -0.626f else x - 0.05f
    val right = if (i == 2) -0.114f else x + 0.05f
    fun dial(a: Float, radius: Float, z: Float) =
        V3(x + radius * cos(a), 0.751f + radius * sin(a), z)
    val n = if (near) 32 else 16
    // Cut the aperture into the veneer. The four rectangle corners fall at eighth turns.
    sheet(n, 1, Surface.Plank, facing = towardsSeats) { u, v ->
      val a = u * CIRCLE
      val cx = cos(a)
      val cy = sin(a)
      val extent = maxOf(abs(cx), abs(cy))
      val edge = V3(x + cx / extent * (if (cx < 0f) x - left else right - x),
          0.751f + 0.077f * cy / extent, fascia)
      dial(a, r, fascia) * (1f - v) + edge * v
    }
    // A rolled lip rises 7 mm above the veneer and turns down to the dial glass.
    fun ring(outer: Float, front: Float, inner: Float, back: Float) {
      sheet(n, 1, bright, facing = towardsSeats) { u, v ->
        dial(u * CIRCLE, outer + (inner - outer) * v, front + (back - front) * v)
      }
    }
    ring(r, fascia, r - 0.002f, 0.706f)
    ring(r - 0.002f, 0.706f, r - 0.0045f, 0.718f)
    sheet(n, 1, Surface.GlossBlack, facing = towardsSeats) { u, v ->
      dial(u * CIRCLE, (r - 0.0045f) * v, 0.718f)
    }
    if (near) {
      fun mark(a: Float, start: Float, end: Float, width: Float, rise: Float, material: Surface, glow: Float) {
        sheet(2, 1, material, facing = towardsSeats, glow = glow) { u, v ->
          val ridge = 1f - abs(2f * u - 1f)
          val tip = dial(a, start + (end - start) * v, 0.719f - rise * ridge)
          tip + V3(-sin(a), cos(a), 0f) * ((2f * u - 1f) * width)
        }
      }
      for (j in 0..6) {
        mark((-0.1f + j * 0.12f) * CIRCLE, r * 0.71f, r * 0.84f, 0.0018f, 0.006f, Surface.PaintCream, 0f)
      }
      mark((0.16f + i * 0.11f) * CIRCLE, -0.004f, r * 0.65f, 0.0025f, 0.01f, Surface.RedLight, 0.3f)
    }
  }

  val hub = V3(-BUCKET_X, 0.742f, 0.49f)
  val up = V3(0f, 0.88f, 0.475f)
  rod(hub, hub + V3(0f, -0.067f, 0.28f), 0.027f, Surface.Trim)
  tube(if (near) 48 else 24, 0.012f, Surface.Wood, 8) {
    hub + V3(0.181f * cos(it * CIRCLE), 0f, 0f) + up * (0.181f * sin(it * CIRCLE))
  }
  for (angle in floatArrayOf(0.06f, 0.44f, 0.75f)) {
    val a = angle * CIRCLE
    val radial = V3(cos(a), 0f, 0f) + up * sin(a)
    val across = up * cos(a) - V3(sin(a), 0f, 0f)
    for (s in sides) {
      tube(if (near) 6 else 3, 0.005f, bright, 5) {
        hub + radial * (0.181f * it) + across * (s * 0.011f * sin(it * PI.toFloat()))
      }
    }
  }
  ball(hub, V3(0.034f, 0.034f, 0.025f), bright, if (near) 7 else 4)
  if (near) for (x in floatArrayOf(-0.41f, -0.305f)) {
    rod(V3(x, 0.619f, 0.783f), V3(x, 0.509f, 0.689f), 0.009f, bright)
    pad(x, 0.518f, 0.687f, if (x < -0.35f) 0.043f else 0.023f, 0.023f, 0.014f, 0.01f, Surface.Rubber)
  }

  pad(0f, 0.494f, 0.327f, 0.129f, 0.079f, 0.523f, 0.026f, Surface.Trim)
  pad(0f, 0.573f, 0.466f, 0.122f, 0.021f, 0.368f, 0.015f, Surface.Plank)
  for (s in sides) rod(V3(s * 0.117f, 0.586f, 0.11f), V3(s * 0.117f, 0.586f, 0.816f), 0.008f, bright)
  for (s in sides) sunkCupHolder(V3(s * 0.057f, 0.594f, 0.204f), if (near) 20 else 8)
  lathe(V3(0f, 0.59f, 0.475f), listOf(0.044f to 0f, 0.033f to 0.018f, 0.014f to 0.036f), Surface.Rubber, 12)
  rod(V3(0f, 0.618f, 0.475f), V3(0f, 0.696f, 0.449f), 0.009f, bright)
  pad(0f, 0.698f, 0.449f, 0.046f, 0.014f, 0.016f, 0.011f, bright)
  // The padded lid carries the console on between the seats: the same middle, a finger wider, and level for a bowl.
  pillow(V3(0f, 0.63f, -0.03f), V3(0.135f, 0.06f, 0.165f), 0.02f, hide, if (near) 3 else 1, Triple(2, 0, 2))

  fun glass(x: Float, v: Float) =
      V3(x, 0.84f + 0.2f * v, 1.16f - 0.12f * v - 0.16f * (x / 0.74f).pow(2))
  tube(30, 0.014f, bright, 7) { glass((it * 2 - 1) * 0.74f, 1f) }
  for (s in sides) tube(3, 0.014f, bright, 7) { glass(s * 0.74f, -0.7f + 1.7f * it) }
}
