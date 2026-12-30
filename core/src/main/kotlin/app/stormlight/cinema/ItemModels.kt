package app.stormlight.cinema

import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.pow
import kotlin.math.sin
import kotlin.math.sqrt

/**
 * The models of the things in the Items menu, each round its own middle, facing +Z. All made here, with few corners, from
 * the surfaces the rooms have. Marks face +Z, like [SnackModels.splat].
 */
object ItemModels {
  private const val TURN = 2 * PI.toFloat()
  private val ambient = V3(0.45f, 0.42f, 0.4f)

  private fun model(make: MeshBuilder.() -> Unit) = lazy {
    MeshBuilder().apply { openness = { 1f } }.apply(make).build(emptyList(), ambient)
  }

  val foamBall by model {
    val r = Snack.FoamBall.radius
    // Two colours, like a slice of fruit.
    for (half in 0..1) band(r, half * 0.5f, 0.5f, 8, 9, if (half == 0) Surface.Rust else Surface.WarmLight, glow = 0.12f)
  }

  val beachBall by model {
    val r = Snack.BeachBall.radius
    val colours = listOf(Surface.PaintRed, Surface.PlateWhite, Surface.BlueLight, Surface.PlateWhite, Surface.WarmLight, Surface.PlateWhite)
    colours.forEachIndexed { i, colour -> band(r, i / 6f, 1 / 6f, 4, 12, colour, glow = if (colour == Surface.PaintRed) 0.3f else 0.03f) }
  }

  /** Folded paper: two wings and the keel between them. */
  val paperPlane by model {
    val nose = V3(0f, 0f, 0.13f)
    for (side in floatArrayOf(-1f, 1f)) {
      val tail = V3(side * 0.085f, 0.016f, -0.11f)
      val root = V3(side * 0.006f, 0.008f, -0.11f)
      triangle(nose, tail, root, V3(0f, 9f, 0f))
      triangle(nose, root, V3(0f, -0.03f, -0.11f), V3(side * 9f, 0f, 0f))
    }
  }

  val duck by model {
    val yellow = Surface.Popcorn
    // (Warmer than popcorn: a little of it shines by itself.)
    ball(V3(0f, -0.012f, -0.004f), V3(0.042f, 0.034f, 0.055f), yellow, 9, glow = 0.12f)
    ball(V3(0f, 0.036f, 0.026f), V3(0.028f, 0.027f, 0.028f), yellow, 8, glow = 0.12f)
    ball(V3(0f, 0.006f, -0.052f), V3(0.016f, 0.014f, 0.02f), yellow, 5, glow = 0.12f)
    ball(V3(0f, 0.03f, 0.056f), V3(0.014f, 0.005f, 0.014f), Surface.WarmLight, 5, glow = 0.1f)
    for (side in floatArrayOf(-1f, 1f)) {
      ball(V3(side * 0.04f, -0.006f, -0.01f), V3(0.009f, 0.017f, 0.03f), yellow, 5, glow = 0.06f)
      ball(V3(side * 0.0165f, 0.044f, 0.0455f), V3(0.0045f, 0.0055f, 0.0045f), Surface.GlossBlack, 4)
    }
  }

  val cushion by model {
    val half = 0.17f
    // Thick in the middle, thin at its edges.
    for (side in floatArrayOf(-1f, 1f)) {
      sheet(9, 9, Surface.PaintPurple, facing = V3(0f, side * 9f, 0f), glow = 0.12f) { u, v -> cushionAt(u, v, half, side) }
    }
    for (edge in 0 until 4) {
      tube(5, 0.007f, Surface.Popcorn, 5) { t ->
        val along = t * 2 - 1
        val pull = 1 - 0.07f * (1 - along * along)
        val a = V3(along * half * (1f), 0f, half * pull)
        when (edge) {
          0 -> a
          1 -> V3(a.z, 0f, a.x)
          2 -> V3(a.x, 0f, -a.z)
          else -> V3(-a.z, 0f, a.x)
        }
      }
    }
  }

  private fun cushionAt(u: Float, v: Float, half: Float, side: Float): V3 {
    val x = u * 2 - 1
    val z = v * 2 - 1
    val round = sqrt(((1 - x * x) * (1 - z * z)).coerceAtLeast(0f))
    return V3(x * half * (1 - 0.07f * (1 - z * z)), side * 0.055f * round, z * half * (1 - 0.07f * (1 - x * x)))
  }

  /** In a tin, with cream on top and a cherry. */
  val pie by model {
    lathe(V3(0f, -0.035f, 0f), listOf(0.075f to 0f, 0.1f to 0.032f), Surface.Metal, 18)
    sheet(18, 1, Surface.Metal, facing = V3(0f, -9f, 0f)) { u, v -> V3(cos(u * TURN) * 0.075f * v, -0.035f, sin(u * TURN) * 0.075f * v) }
    tube(20, 0.009f, Surface.Rust, 5, glow = 0.1f) { t -> V3(cos(t * TURN) * 0.099f, 0f, sin(t * TURN) * 0.099f) }
    lathe(V3(0f, 0f, 0f), listOf(0.093f to 0f, 0.085f to 0.012f, 0.06f to 0.02f, 0.05f to 0.034f, 0.026f to 0.04f, 0f to 0.056f),
        Surface.PlateWhite, 16, glow = 0.05f, ripple = { 1 + 0.06f * sin(it * 8) })
    ball(V3(0f, 0.06f, 0f), V3(0.012f, 0.012f, 0.012f), Surface.PaintRed, 6, glow = 0.15f)
  }

  val waterBalloon by model {
    val r = Snack.WaterBalloon.radius
    sheet(12, 9, Surface.BlueLight, around = V3(0f, 0f, 0f), glow = 0.06f) { u, v ->
      val a = u * TURN
      val b = v * PI.toFloat()
      // Drawn up to the knot at the top.
      val neck = 1 + 0.35f * (0.5f + 0.5f * cos(b)).pow(5)
      V3(cos(a) * sin(b) * r, cos(b) * r * neck, sin(a) * sin(b) * r)
    }
    ball(V3(0f, r * 1.38f, 0f), V3(0.009f, 0.006f, 0.009f), Surface.BlueLight, 5)
  }

  /** Four scraps of paper: a handful is many of these. */
  val confetti by model {
    val colours = listOf(Surface.RedLight, Surface.BlueLight, Surface.GreenLight, Surface.WarmLight)
    colours.forEachIndexed { i, colour ->
      val a = i * 1.7f
      val at = V3(cos(a), 0.12f * (i % 2), sin(a)) * 0.024f
      val along = V3(cos(a * 2.3f), 0.2f, sin(a * 2.3f)) * 0.009f
      val across = V3(-along.z, 0f, along.x) * 0.7f
      wall(at - along - across, across * 2f, along * 2f, colour, at + V3(0f, 9f, 0f), step = 1f)
    }
  }

  val glowStick by model {
    tube(3, 0.008f, Surface.GreenLight, 8, glow = 1.6f) { t -> V3(0f, 0f, t * 0.15f - 0.075f) }
    for (end in floatArrayOf(-1f, 1f)) {
      ball(V3(0f, 0f, end * 0.077f), V3(0.0105f, 0.0105f, 0.012f), Surface.PlateWhite, 5, glow = 0.05f)
    }
  }

  /** On its side, as it comes to lie: a plain cup with a stripe, a lid and a straw. */
  val cup by model {
    fun lying(radius: Float, z: Float, a: Float) = V3(cos(a) * radius, sin(a) * radius, z)
    val rings = listOf(0.028f to -0.06f, 0.033f to -0.015f, 0.037f to 0.02f, 0.041f to 0.055f)
    rings.zipWithNext().forEachIndexed { i, (low, high) ->
      sheet(14, 1, if (i == 1) Surface.PlateWhite else Surface.BlueLight, around = V3(0f, 0f, (low.second + high.second) / 2), glow = 0.06f) { u, v ->
        lying(low.first + (high.first - low.first) * v, low.second + (high.second - low.second) * v, u * TURN)
      }
    }
    sheet(14, 1, Surface.BlueLight, facing = V3(0f, 0f, -9f)) { u, v -> lying(0.028f * v, -0.06f, u * TURN) }
    sheet(14, 1, Surface.PlateWhite, around = V3(0f, 0f, 0.06f)) { u, v -> lying(0.0435f - 0.003f * v, 0.054f + 0.01f * v, u * TURN) }
    sheet(14, 1, Surface.PlateWhite, facing = V3(0f, 0f, 9f)) { u, v -> lying(0.0405f * v, 0.064f, u * TURN) }
    tube(3, 0.0035f, Surface.RedLight, 6, glow = 0.1f) { t -> V3(0.006f + 0.012f * t, 0f, 0.06f + 0.06f * t) }
  }

  /** Two threads that cross at every other column, with open diamonds between them, and a white scallop along the edge. */
  private fun MeshBuilder.lace(columns: Int, front: Boolean, point: (Float, Float) -> V3) {
    val facing = V3(0f, if (front) 9f else -9f, 0f)
    fun arch(u: Float) = abs(sin(TURN * (columns / 8f) * u))
    for (side in listOf(-1f, 1f)) {
      sheet(columns, 1, Surface.ClothPink, facing = facing, glow = 0.28f) { u, v ->
        point(u, (0.26f + 0.08f * arch(u)) * (1 + side * cos(TURN * (columns / 4f) * u)) + 0.17f * v)
      }
    }
    sheet(columns, 1, Surface.PlateWhite, facing = facing, glow = 0.08f) { u, v ->
      // A little above the threads, so the two colours never flicker where they meet.
      point(u, 0.60f + 0.23f * arch(u) + 0.17f * v) + V3(0f, if (front) 0.001f else -0.001f, 0f)
    }
  }

  val puff by model {
    ball(V3(0f, 0f, 0f), V3(0.021f, 0.021f, 0.029f), Surface.PlateWhite, 4, glow = 0.22f)
  }

  val creamCan by model {
    fun section(z: Float, end: Float, r: Float, top: Float, colour: Surface) {
      sheet(14, 1, colour, around = V3(0f, 0f, (z + end) * 0.0005f), glow = 0.13f) { u, v ->
        val radius = r + (top - r) * v
        V3(radius * cos(u * TURN), radius * sin(u * TURN), z + (end - z) * v) * 0.001f
      }
    }
    section(-100f, -99f, 0f, 35f, Surface.Metal)
    section(-99f, -94f, 35f, 35f, Surface.Metal)
    section(-94f, -68f, 35f, 34f, Surface.PaintRed)
    section(-68f, 36f, 34f, 34f, Surface.PlateWhite)
    section(36f, 55f, 34f, 34f, Surface.PaintRed)
    section(55f, 66f, 34f, 18f, Surface.Metal)
    section(66f, 69f, 18f, 10f, Surface.PlateWhite)
    section(69f, 103f, 10f, 5f, Surface.PlateWhite)
    for (side in listOf(-1f, 1f)) tube(20, 0.004f, Surface.PaintRed, 4) { t ->
      V3(side * 0.034f * cos(TURN * t), side * 0.034f * sin(TURN * t), 0.1f * t - 0.066f)
    }
  }

  // Shared poses keep moving toys within the same per-frame mesh budget as rigid items.
  private val toys = List(9) { frame -> model { inflatable((frame - 4) / 4f) } }
  val doll get() = toys[4].value
  fun moving(kind: Snack, frame: Int) = when (kind) {
    Snack.InflatableDoll -> toys[frame].value
    else -> error("No moving model for $kind")
  }

  private fun MeshBuilder.inflatable(bend: Float) {
    val vinyl = Surface.WarmLight
    fun oval(x: Float, y: Float, z: Float, w: Float, h: Float, d: Float, surface: Surface, detail: Int = 3) =
        ball(V3(x, y, z), V3(w, h, d), surface, detail, glow = 0.08f)
    oval(0f, 0f, 0.04f, 0.16f, 0.1f, 0.265f, Surface.ClothNavy, 5)
    oval(0f, 0f, -0.14f, 0.165f, 0.107f, 0.108f, Surface.ClothPink, 4)
    oval(0f, -0.02f, 0.385f, 0.132f, 0.103f, 0.142f, Surface.ClothNavy, 4)
    oval(0f, 0.02f, 0.355f, 0.115f, 0.093f, 0.125f, vinyl, 5)
    oval(0f, 0.11f, 0.316f, 0.03f, 0.009f, 0.016f, Surface.PaintRed)
    for (s in listOf(-1f, 1f)) {
      oval(s * 0.042f, 0.106f, 0.376f, 0.011f, 0.009f, 0.018f, Surface.GlossBlack)
      for (arm in listOf(true, false)) {
        val joint = if (arm) V3(s * 0.1f, 0f, 0.18f) else V3(s * 0.075f, 0f, -0.165f)
        val reach = if (arm) V3(s * 0.32f, 0.09f * s * bend, 0.11f + 0.14f * bend)
            else V3(s * (0.075f - 0.05f * bend), 0.1f * s * bend, -0.38f)
        val r = if (arm) 0.047f else 0.061f
        tube(5, r, vinyl, 7) { t -> joint + reach * t + V3(0f, 0.04f * bend * sin(t * PI.toFloat()), 0f) }
        val tip = joint + reach
        oval(tip.x, tip.y, tip.z, r, r, r, if (arm) vinyl else Surface.ClothPink)
      }
    }
  }

  /** How big round a cuff is, how far each is from the middle, and the chain's links: how many, and how far apart. */
  const val CUFF = 0.05f
  const val CUFF_AWAY = 0.105f
  const val CUFF_LINKS = 5
  const val CUFF_LINK = 0.022f

  /** Two furry rings with a chain between them, laid out flat. [Cloth] has them hang and swing. */
  val cuffs by model {
    rings()
    for (i in 0 until CUFF_LINKS) {
      val at = (i - (CUFF_LINKS - 1) / 2f) * CUFF_LINK
      tube(8, 0.003f, Surface.Metal, 3) { t ->
        val cross = 0.009f * sin(TURN * t)
        V3(at + 0.0165f * cos(TURN * t), if (i % 2 == 0) cross else 0f, if (i % 2 == 0) 0f else cross)
      }
    }
  }
  /** Only the rings, which come first in [cuffs]. */
  val cuffRings by model { rings() }

  private fun MeshBuilder.rings() {
    for (s in listOf(-1f, 1f)) {
      fun ring(t: Float) = V3(s * CUFF_AWAY + CUFF * cos(TURN * t), 0f, CUFF * sin(TURN * t))
      tube(16, 0.015f, Surface.ClothPink, 5, glow = 0.25f, path = ::ring)
      tube(10, 0.006f, Surface.Metal, 3) { t -> ring(t) + V3(0f, 0.012f, 0f) }
      tube(28, 0.006f, Surface.ClothPink, 3, glow = 0.32f) { t ->
        ring(t) + V3(cos(TURN * t), 0f, sin(TURN * t)) * (0.014f + 0.004f * cos(14 * TURN * t))
      }
    }
  }

  /** Navy grip, twin silver bands and a soft inset at the +Z end. Dimensions in millimetres. */
  val pocketPussy by model {
    class Ring(val z: Int, val x: Int, val y: Int = x)
    val rings = listOf(
        Ring(-83, 0), Ring(-83, 31), Ring(-79, 37), Ring(-73, 38), Ring(-69, 38),
        Ring(-63, 36), Ring(-36, 33), Ring(14, 34), Ring(45, 39), Ring(50, 40),
        Ring(54, 40), Ring(61, 41), Ring(65, 39), Ring(65, 36), Ring(72, 34),
        Ring(78, 23, 29), Ring(80, 12, 24), Ring(76, 5, 19), Ring(64, 4, 15), Ring(62, 0))
    for (i in 0 until rings.lastIndex) {
      val a = rings[i]
      val b = rings[i + 1]
      val surface = when (i) {
        3, 9 -> Surface.Metal
        in 13..17 -> Surface.ClothPink
        18 -> Surface.GlossBlack
        else -> Surface.ClothNavy
      }
      sheet(16, 1, surface, glow = 0.08f) { u, v ->
        val angle = TURN * u
        V3((a.x + (b.x - a.x) * v) * cos(angle), (a.y + (b.y - a.y) * v) * sin(angle),
            a.z + (b.z - a.z) * v) * 0.001f
      }
    }
  }

  /** Rounded silicone toy lying along +Z, with a flared base and contrasting collar. */
  val dildo by model { silicone(false) }
  val suctionDildo by model { silicone(true) }

  private fun MeshBuilder.silicone(suction: Boolean) {
    val base = if (suction) listOf(0f to -0.083f, 0.042f to -0.105f, 0.045f to -0.102f, 0.044f to -0.098f)
        else listOf(0f to -0.094f, 0.031f to -0.094f, 0.034f to -0.091f, 0.034f to -0.086f)
    val profile = base + listOf(
        0.024f to -0.080f, 0.020f to -0.073f, 0.019f to -0.066f, 0.018f to -0.060f,
        0.017f to -0.025f, 0.018f to 0.015f, 0.019f to 0.047f, 0.017f to 0.055f,
        0.021f to 0.059f, 0.022f to 0.066f, 0.020f to 0.077f, 0.015f to 0.086f,
        0.009f to 0.091f, 0f to 0.094f)
    for (i in 0 until profile.lastIndex) {
      val (r, z) = profile[i]
      val (nextR, nextZ) = profile[i + 1]
      val colour = if (i in 5..6) Surface.PlateWhite else if (suction) Surface.PaintPurple else Surface.ClothPink
      sheet(14, 1, colour, around = V3(0f, 0f, (z + nextZ) / 2), glow = 0.12f) { u, v ->
        val radius = r + (nextR - r) * v
        val along = z + (nextZ - z) * v
        V3(radius * cos(TURN * u), radius * sin(TURN * u) + 1.2f * along * along, along)
      }
    }
  }

  /** Laid out flat, cups up: dark blue cloth edged with lace, a band to each side and two loose straps. */
  val bra by model {
    val low = -Snack.Bra.radius
    for (side in floatArrayOf(-1f, 1f)) {
      // Round below, and drawn up to a point where the strap starts.
      fun edge(a: Float): V3 {
        val up = sin(a).coerceAtLeast(0f)
        val x = 0.076f + cos(a) * 0.075f * (1 - 0.72f * up * up) + 0.016f * up
        return V3(side * x, low + 0.002f, if (up > 0) 0.088f * up else 0.054f * sin(a))
      }
      val middle = V3(side * 0.078f, low, 0.004f)
      fun cup(u: Float, v: Float) =
          middle + (edge(u * TURN) - middle) * v + V3(0f, 0.046f * (1 - v * v), 0f)
      sheet(24, 3, Surface.ClothNavy, facing = V3(0f, 9f, 0f), glow = 0.18f) { u, v -> cup(u, v * 0.72f) }
      lace(24, true) { u, v -> cup(u, 0.72f + 0.28f * v) }
      ribbon(6, 0.042f, Surface.ClothPink, glow = 0.3f) { t -> V3(side * (0.13f + 0.1f * t), low + 0.003f + 0.008f * sin(t * 3f), -0.018f + 0.012f * t * t) }
      // Over where a shoulder would be, and back down to the band.
      ribbon(12, 0.01f, Surface.ClothPink, glow = 0.3f) { t ->
        val a = t * PI.toFloat()
        V3(side * (0.142f - 0.05f * cos(a)), low + 0.004f + 0.014f * sin(a), 0.086f * (1 - t) + 0.125f * sin(a).coerceAtLeast(0f).pow(0.7f))
      }
    }
    // Joins the cups, whose scallops stop short of the middle.
    ribbon(2, 0.02f, Surface.ClothPink, glow = 0.3f) { t -> V3(0.024f * (t - 0.5f), low + 0.004f, 0f) }
    bow(V3(0f, low + 0.008f, 0f), Surface.PlateWhite)
  }

  /** Laid out flat, front up: dark blue cloth with a lace waist, scalloped legs and a bow. */
  val panties by model {
    val low = -Snack.Panties.radius
    fun half(v: Float): Float = if (v < 0.28f) 0.135f + 0.03f * v else 0.026f + 0.1174f * ((1 - v) / 0.72f).coerceAtLeast(0f).pow(2.1f)
    // The front hangs a little lower at the waist than the back does.
    fun at(x: Float, v: Float, front: Boolean) =
        V3(x * half(v), low + if (front) 0.004f + 0.013f * (1 - x * x) else 0.001f, 0.09f - 0.19f * v - if (front) 0.012f * (1 - x * x) * (1 - v) else 0f)
    for (front in listOf(false, true)) {
      sheet(8, 9, Surface.ClothNavy, facing = V3(0f, if (front) 9f else -9f, 0f), glow = 0.18f) { u, v ->
        // One row down to where the legs start, so that corner stays sharp, and the rest below it.
        val row = v * 9
        at(u * 2 - 1, if (row < 1) 0.16f + 0.12f * row else 0.28f + 0.09f * (row - 1), front)
      }
      lace(24, front) { u, v -> at(u * 2 - 1, 0.16f * (1 - v), front) }
    }
    for (side in floatArrayOf(-1f, 1f)) {
      sheet(24, 1, Surface.ClothPink, facing = V3(0f, 9f, 0f), glow = 0.25f) { u, v ->
        // Straight out from the edge, whichever way it runs, and from just inside it.
        val down = 0.28f + 0.72f * u
        val out = V3(side * 0.19f, 0f, (half(down + 0.001f) - half(down)) / 0.001f).normalized()
        val width = 0.003f + 0.003f * abs(sin(6 * PI.toFloat() * u))
        at(side * (1 - 0.0015f * (1 - v) / half(down)), down, true) + out * (width * v) + V3(0f, 0.0006f, 0f)
      }
    }
    bow(at(0f, 0.03f, true) + V3(0f, 0.005f, 0f), Surface.PlateWhite)
  }

  /** Cream: a thick, uneven splash with bits round it. */
  val cream by model {
    blot(Surface.PlateWhite, 0.03f, bits = 7, glow = 0.06f)
  }

  /** Water, dark and shiny and nearly flat. */
  val wet by model {
    blot(Surface.PaintBlue, 0.0035f, bits = 9, glow = 0.12f)
  }

  val drop by model {
    ball(V3(0f, 0f, 0f), V3(0.008f, 0.008f, 0.008f), Surface.BlueLight, 4, glow = 0.12f)
  }

  /** Part of a ball's skin, from [from] and [share] of the way round. */
  private fun MeshBuilder.band(r: Float, from: Float, share: Float, columns: Int, rows: Int, surface: Surface, glow: Float) =
      sheet(columns, rows, surface, around = V3(0f, 0f, 0f), glow = glow) { u, v ->
        val a = (from + u * share) * TURN
        val b = v * PI.toFloat()
        V3(cos(a) * sin(b) * r, cos(b) * r, sin(a) * sin(b) * r)
      }

  /** A flat strip of cloth, [wide] across, along [path]. */
  private fun MeshBuilder.ribbon(steps: Int, wide: Float, surface: Surface, glow: Float, path: (Float) -> V3) =
      sheet(steps, 1, surface, facing = V3(0f, 9f, 0f), glow = glow) { u, v ->
        val way = path(u + 0.02f) - path(u - 0.02f)
        path(u) + V3(-way.z, 0f, way.x).normalized() * ((v - 0.5f) * wide)
      }

  private fun MeshBuilder.bow(at: V3, surface: Surface) {
    for (side in floatArrayOf(-1f, 1f)) ball(at + V3(side * 0.009f, 0f, 0f), V3(0.008f, 0.003f, 0.005f), surface, 3, glow = 0.05f)
    ball(at, V3(0.0035f, 0.004f, 0.0035f), surface, 3, glow = 0.05f)
  }

  private fun MeshBuilder.triangle(tip: V3, a: V3, b: V3, facing: V3) =
      sheet(1, 4, Surface.PlateWhite, facing = facing, glow = 0.06f) { u, v -> tip + (a + (b - a) * u - tip) * v }

  private fun MeshBuilder.blot(surface: Surface, thick: Float, bits: Int, glow: Float) {
    sheet(24, 4, surface, facing = V3(0f, 0f, 9f), glow = glow) { u, v ->
      val a = u * TURN
      val edge = 0.075f * (1 + 0.2f * sin(4 * a + 0.6f) + 0.14f * sin(7 * a + 2f) + 0.08f * sin(11 * a))
      val swell = thick * (1 - v * v) * (1 + 0.35f * sin(3 * a + 5 * v) * v)
      V3(cos(a) * edge * v, sin(a) * edge * v, swell)
    }
    for (i in 0 until bits) {
      val a = i * TURN / bits + 0.3f * (i % 3)
      val size = 0.009f + 0.005f * (i * 7 % 4)
      val at = V3(cos(a), sin(a), 0f) * (0.1f + 0.014f * (i * 5 % 4))
      sheet(8, 1, surface, facing = V3(0f, 0f, 9f), glow = glow) { u, v ->
        at + V3(cos(u * TURN) * size * v, sin(u * TURN) * size * v, thick * 0.4f * (1 - v))
      }
    }
  }
}

/** One triangle of an item's picture: its corners from 0 to 1 across and down, and its colour as ARGB. */
class Facet(val ax: Float, val ay: Float, val bx: Float, val by: Float, val cx: Float, val cy: Float, val colour: Int)

/** The pictures in the Items menu, made from the models themselves, so they always look like what is thrown. */
object ItemArt {
  private class View(val yaw: Float, val pitch: Float)

  private fun view(kind: Snack) =
      when (kind) {
        Snack.PaperPlane -> View(215f, 32f)
        Snack.Cushion, Snack.Pie -> View(25f, 38f)
        Snack.SuctionDildo, Snack.CreamCan -> View(35f, 58f)
        Snack.InflatableDoll, Snack.PinkCuffs -> View(6f, 76f)
        Snack.PocketPussy -> View(144f, 24f)
        Snack.Dildo, Snack.Bra, Snack.Panties -> View(12f, 62f)
        Snack.GlowStick -> View(50f, 32f)
        Snack.Cup -> View(60f, 20f)
        Snack.Duck -> View(140f, 14f)
        else -> View(28f, 24f)
      }

  private val made = HashMap<Snack, List<Facet>>()

  /** The triangles to draw for [kind], in order: the furthest first. */
  fun of(kind: Snack): List<Facet> = synchronized(made) { made.getOrPut(kind) { draw(kind) } }

  private fun draw(kind: Snack): List<Facet> {
    // A single kernel, or one pinch of scraps, says little: a small heap of them.
    val heap =
        if (kind == Snack.Popcorn || kind == Snack.Confetti) {
          val apart = if (kind == Snack.Popcorn) 0.014f else 0.03f
          List(9) { i ->
            val a = i * 2.4f
            Shown(kind, V3(cos(a), 0f, sin(a)) * (apart * sqrt(i.toFloat()) * 0.75f) + V3(0f, apart * (9 - i) * 0.12f, 0f), i * 77f, i * 40f, i * 25f)
          }
        } else listOf(Shown(kind, V3(0f, 0f, 0f), 0f, 0f, 0f))
    val mesh = Figure.combine(heap.map(Figure::of))
    val from = view(kind)
    val points = List(mesh.vertexCount) { i -> seen(V3(mesh.positions[i * 3], mesh.positions[i * 3 + 1], mesh.positions[i * 3 + 2]), from) }
    val left = points.minOf { it.x }
    val right = points.maxOf { it.x }
    val top = points.maxOf { it.y }
    val low = points.minOf { it.y }
    val size = maxOf(right - left, top - low) / 0.94f
    fun x(p: V3) = 0.5f + (p.x - (left + right) / 2) / size
    fun y(p: V3) = 0.5f - (p.y - (top + low) / 2) / size
    class Part(val facet: Facet, val away: Float)
    val parts = ArrayList<Part>()
    for (t in mesh.indices.indices step 3) {
      val i = mesh.indices[t]
      val j = mesh.indices[t + 1]
      val k = mesh.indices[t + 2]
      var n = V3(0f, 0f, 0f)
      for (c in intArrayOf(i, j, k)) n += V3(mesh.normals[c * 3], mesh.normals[c * 3 + 1], mesh.normals[c * 3 + 2])
      n = seen(n, from).normalized()
      if (kind != Snack.PaperPlane && kind != Snack.Confetti && n.z > 0.25f) continue // The far side.
      // Lit from over the left shoulder.
      val light = 0.42f + 0.62f * abs(n.dot(LIGHT)).coerceAtMost(1f) * if (n.dot(LIGHT) > 0) 1f else 0.4f
      val surface = Surface.entries[mesh.uvs[i * 2].toInt()]
      val glow = mesh.uvs[i * 2 + 1]
      val (a, b, c) = Triple(points[i], points[j], points[k])
      parts += Part(Facet(x(a), y(a), x(b), y(b), x(c), y(c), colour(surface, light + glow)), a.z + b.z + c.z)
    }
    return parts.sortedByDescending { it.away }.map { it.facet }
  }

  private val LIGHT = V3(-0.45f, 0.7f, -0.55f).normalized()

  /** Turned to how the picture shows it: x to the right, y up and z away from the viewer. */
  private fun seen(p: V3, view: View): V3 = CinemaLayout.turn(CinemaLayout.turn(p, view.yaw, 0f), 0f, view.pitch)

  private fun colour(surface: Surface, light: Float): Int {
    val (r, g, b) = colours[surface] ?: V3(0.5f, 0.5f, 0.5f).let { floatArrayOf(it.x, it.y, it.z) }
    // (A menu is brighter than a cinema.)
    fun part(value: Float) = ((value * light * 1.25f).coerceIn(0f, 1f).pow(1 / 2.2f) * 255).toInt()
    return (255 shl 24) or (part(r) shl 16) or (part(g) shl 8) or part(b)
  }

  /** The surfaces the models use, as PALETTE in theatreLighting.glsl has them (a test compares them). */
  val colours: Map<Surface, FloatArray> =
      mapOf(
          Surface.ClothNavy to floatArrayOf(0.016f, 0.033f, 0.112f),
          Surface.ClothPink to floatArrayOf(0.871f, 0.212f, 0.434f),
          Surface.WarmLight to floatArrayOf(1.000f, 0.560f, 0.230f),
          Surface.Metal to floatArrayOf(0.520f, 0.520f, 0.540f),
          Surface.PaintRed to floatArrayOf(0.330f, 0.014f, 0.014f),
          Surface.PaintBlue to floatArrayOf(0.030f, 0.110f, 0.180f),
          Surface.Leaf to floatArrayOf(0.022f, 0.060f, 0.020f),
          Surface.RedLight to floatArrayOf(1.000f, 0.050f, 0.030f),
          Surface.GreenLight to floatArrayOf(0.050f, 0.900f, 0.250f),
          Surface.Popcorn to floatArrayOf(0.750f, 0.620f, 0.340f),
          Surface.PaintPurple to floatArrayOf(0.042f, 0.016f, 0.230f),
          Surface.PlateWhite to floatArrayOf(0.800f, 0.800f, 0.780f),
          Surface.BlueLight to floatArrayOf(0.120f, 0.420f, 1.000f),
          Surface.Tomato to floatArrayOf(0.360f, 0.028f, 0.018f),
          Surface.GlossBlack to floatArrayOf(0.006f, 0.006f, 0.007f),
          Surface.Rust to floatArrayOf(0.300f, 0.085f, 0.030f),
      )
}
