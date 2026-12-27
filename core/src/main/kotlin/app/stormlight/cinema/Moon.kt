package app.stormlight.cinema

import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.exp
import kotlin.math.max
import kotlin.math.pow
import kotlin.math.sin
import kotlin.math.sqrt
import kotlin.random.Random

private const val TURN = 2 * PI.toFloat()

/** A star so far off that its light falls the same way everywhere. */
internal fun sun(way: V3, colour: V3, size: Float = 2.5f) = Lamp(way.normalized() * 600f, colour, 1200f, size = size)

/** A terrace on the grey plains of the Moon, in low sunlight, with the Earth over the hills. */
object Moon : Venue(4.5f, -0.25f, 11f, 5.2f, menuLift = 0.12f) {
  private const val HALF = 5.6f
  private const val FRONT = -4.6f
  private const val BACK = -15.4f
  /** The top of the deck's lowest step, above the dust. */
  private const val DECK = 0.16f

  private class Row(val z: Float, val y: Float)

  private val rows = listOf(Row(-7.4f, DECK), Row(-10.2f, DECK + 0.35f), Row(-13f, DECK + 0.7f))
  private val across = floatArrayOf(-3.6f, -1.8f, 0f, 1.8f, 3.6f)

  override val chairs = rows.flatMap { row -> across.map { V3(it, row.y, row.z + it * it * 0.018f) } }
  override val presets = listOf(2, 7, 12)
  override val chairReach = 0.45f
  override val armrest = V3(0.44f, 0.632f, 0.15f)

  override fun chairYaw(index: Int) = chairs.getOrNull(index)?.let { facing(it) * PI.toFloat() / 180 } ?: 0f

  override fun build(viewer: Int?): Scene {
    val lamps = ArrayList<Lamp>()
    lamps += sun(V3(0.78f, 0.27f, -0.36f), V3(1f, 0.96f, 0.88f) * 2.7f, size = 16f)
    // Earthlight, blue and faint, fills in the other side.
    lamps += sun(V3(-0.6f, 0.5f, 0.6f), V3(0.35f, 0.55f, 1f) * 0.13f)
    return MeshBuilder()
        .apply {
          ground()
          deck(lamps)
          for (i in chairs.indices) add(chair, chairs[i], chairYaw(i))
          lander(V3(-13.5f, height(-13.5f, 5f), 5f))
          rover(V3(9.6f, height(9.6f, -3.5f), -3.5f))
          habitat(V3(19f, height(19f, 11f), 11f), lamps)
          boulders()
          earth()
        }
        .lit(lamps, V3(0.012f, 0.014f, 0.020f), within = 34f, near = 1f)
  }

  // ---- The ground ----

  private class Crater(val x: Float, val z: Float, val radius: Float, val deep: Float)

  private val craters: List<Crater> by lazy {
    val random = Random(41)
    buildList {
      add(Crater(12f, 3f, 3f, 0.9f))
      add(Crater(-9.8f, -4f, 2.1f, 0.6f))
      add(Crater(-5f, 8.5f, 2.3f, 0.7f))
      add(Crater(3.5f, 13f, 5f, 1.1f))
      while (size < 150) {
        val angle = random.nextFloat() * TURN
        val away = 11f + 105f * random.nextFloat().pow(1.4f)
        val radius = (0.5f + away * 0.055f) * (0.5f + 1.3f * random.nextFloat().pow(2))
        val x = cos(angle) * away
        val z = sin(angle) * away - 7f
        // Clear of the deck and of the things that stand on level ground.
        if (abs(x) < HALF + 2f + radius && z > BACK - 2f - radius && z < 3f + radius) continue
        if (sqrt((x + 13.5f).pow(2) + (z - 5f).pow(2)) < radius + 3.5f) continue
        if (sqrt((x - 19f).pow(2) + (z - 11f).pow(2)) < radius + 5f) continue
        add(Crater(x, z, radius, radius * 0.24f))
      }
    }
  }

  private fun height(x: Float, z: Float): Float {
    val away = sqrt(x * x + (z + 7f) * (z + 7f))
    var y = 0.10f * sin(x * 0.31f + 1f) * cos(z * 0.27f) + 0.05f * sin(x * 0.83f + z * 0.61f)
    // Level under the deck and the screen's feet.
    val level = ease(0f, 5f, max(max(abs(x) - HALF - 0.8f, 0f), max(z - 2.6f, BACK - 1f - z)))
    y = y * level - 0.02f
    // Old, rounded mountains all round.
    val hills = ease(42f, 130f, away)
    val angle = kotlin.math.atan2(z + 7f, x)
    y += hills * (7f + 5f * sin(angle * 3f + 0.8f) + 3.5f * sin(angle * 7f + 2f) + 1.6f * sin(angle * 17f))
    for (c in craters) {
      val far = sqrt((x - c.x).pow(2) + (z - c.z).pow(2)) / c.radius
      if (far > 2.4f) continue
      // A bowl with a raised rim that falls away outside.
      y += c.deep * (if (far < 1f) 1.25f * far * far - 1f + 0.05f else 0.42f * exp(-((far - 1f) / 0.38f).pow(2) * 1.4f)) *
          (1f - ease(1.7f, 2.4f, far))
    }
    return y
  }

  private fun MeshBuilder.ground() {
    openness = { 1f }
    sheet(200, 92, Surface.Regolith, facing = V3(0f, 900f, -7f)) { u, v ->
      val angle = u * TURN
      val away = 34f * v + 116f * v.coerceAtLeast(0f).pow(3.4f)
      val x = cos(angle) * away
      val z = sin(angle) * away - 7f
      V3(x, height(x, z), z)
    }
  }

  private fun MeshBuilder.boulders() {
    val random = Random(9)
    var left = 46
    while (left > 0) {
      val angle = random.nextFloat() * TURN
      val away = 9f + 30f * random.nextFloat()
      val x = cos(angle) * away
      val z = sin(angle) * away - 7f
      val size = 0.12f + 0.75f * random.nextFloat().pow(4)
      val inTheWay = abs(x) < HALF + 1f + size && z > BACK - 1.5f && z < 4f
      if (inTheWay || abs(x + 13.5f) + abs(z - 5f) < 5f || abs(x - 9.6f) + abs(z + 3.5f) < 3.5f) continue
      left--
      val a = random.nextFloat() * 9f
      val centre = V3(x, height(x, z) + size * 0.25f, z)
      val columns = if (size > 0.35f) 18 else 16
      sheet(columns, columns / 2, Surface.Regolith, around = centre) { u, v ->
        val turn = u * TURN
        val down = v * PI.toFloat()
        val way = V3(cos(turn) * sin(down), cos(down), sin(turn) * sin(down))
        val lumps = 1f + 0.16f * sin(way.x * 4f + a) + 0.13f * sin(way.y * 5f + a * 2) + 0.12f * sin(way.z * 6f + a * 3)
        centre + V3(way.x * 1.15f, way.y * 0.8f, way.z) * (size * lumps)
      }
    }
  }

  private fun MeshBuilder.earth() {
    openness = { 1f }
    ball(V3(-128f, 97f, 184f), V3(29f, 29f, 29f), Surface.EarthFar, 32)
  }

  // ---- The terrace ----

  private fun MeshBuilder.deck(lamps: MutableList<Lamp>) {
    openness = { 1f }
    val up = V3(0f, 90f, 0f)
    for ((i, row) in rows.withIndex()) {
      val front = if (i == 0) FRONT else row.z + 1.15f
      val back = if (i == rows.lastIndex) BACK else rows[i + 1].z + 1.15f
      wall(V3(-HALF, row.y, front), V3(2 * HALF, 0f, 0f), V3(0f, 0f, back - front), Surface.Concrete, up, 0.14f)
      val under = if (i == 0) -0.1f else rows[i - 1].y
      wall(V3(-HALF, under, front), V3(2 * HALF, 0f, 0f), V3(0f, row.y - under, 0f), Surface.PlateWhite, V3(0f, 1f, 90f), 0.3f)
      for (side in floatArrayOf(-1f, 1f)) {
        wall(
            V3(side * HALF, -0.1f, front), V3(0f, 0f, back - front), V3(0f, row.y + 0.1f, 0f), Surface.PlateWhite,
            V3(side * 90f, 0f, front), 0.3f)
      }
      // A line of light along each step.
      tube(20, 0.014f, Surface.WarmLight, 6, glow = 0.8f) { V3((it * 2 - 1) * (HALF - 0.05f), row.y - 0.05f, front + 0.012f) }
      for (x in floatArrayOf(-3.6f, 0f, 3.6f)) lamps += Lamp(V3(x, row.y + 0.05f, front + 0.4f), V3(1f, 0.7f, 0.42f) * 0.5f, 0.45f)
    }
    val last = rows.last()
    wall(V3(-HALF, -0.1f, BACK), V3(2 * HALF, 0f, 0f), V3(0f, last.y + 0.1f, 0f), Surface.PlateWhite, V3(0f, 1f, -90f), 0.4f)
    unshaded { rails(last.y) }
  }

  /** A rail round the sides and the back. */
  private fun MeshBuilder.rails(top: Float) {
    fun rail(from: V3, to: V3, posts: Int) {
      for (y in floatArrayOf(0.55f, 1f)) tube(4, 0.022f, Surface.Metal, 7) { from + (to - from) * it + V3(0f, y, 0f) }
      for (k in 0..posts) {
        val at = from + (to - from) * (k / posts.toFloat())
        tube(1, 0.024f, Surface.Metal, 7) { at + V3(0f, it, 0f) }
      }
    }
    val x = HALF - 0.12f
    for (side in floatArrayOf(-1f, 1f)) {
      for ((i, row) in rows.withIndex()) {
        val front = if (i == 0) row.z + 1f else row.z + 1.05f
        val back = if (i == rows.lastIndex) BACK + 0.12f else rows[i + 1].z + 1.25f
        rail(V3(side * x, row.y, front), V3(side * x, row.y, back), 2)
      }
    }
    rail(V3(-x, top, BACK + 0.12f), V3(x, top, BACK + 0.12f), 6)
  }

  /** A moulded white shell on one foot, with orange cushions. */
  private val chair: MeshBuilder by lazy { podChair(Surface.Rust) }

  // ---- What people brought ----

  /** A lander on four legs: gold foil below, a pale cabin above. */
  private fun MeshBuilder.lander(at: V3) {
    openness = { 1f }
    lathe(at, listOf(1.55f to 1.25f, 1.9f to 1.45f, 1.9f to 2.25f, 1.6f to 2.45f, 0f to 2.45f), Surface.Gold, 8)
    lathe(at, listOf(0.45f to 0.55f, 0.32f to 0.95f, 0.22f to 1.3f), Surface.SeatFrame, 18)
    lathe(at, listOf(0f to 1.25f, 1.55f to 1.25f), Surface.SeatFrame, 8)
    pillow(at + V3(0f, 3.25f, 0f), V3(1.15f, 0.8f, 1.0f), 0.38f, Surface.PlateWhite, 3, Triple(3, 2, 3))
    pillow(at + V3(0.15f, 3.35f, -1.02f), V3(0.62f, 0.55f, 0.2f), 0.14f, Surface.PlateWhite, 2)
    for (side in floatArrayOf(-1f, 1f)) {
      pillow(at + V3(0.15f + side * 0.3f, 3.55f, -1.225f), V3(0.2f, 0.16f, 0.02f), 0.018f, Surface.WarmLight, 1, glow = 0.5f)
      ball(at + V3(side * 1.25f, 3.0f, 0.1f), V3(0.42f, 0.5f, 0.5f), Surface.Gold, 8)
    }
    pillow(at + V3(0.15f, 2.98f, -1.24f), V3(0.3f, 0.02f, 0.02f), 0.01f, Surface.SeatFrame, 1)
    for (k in 0..3) {
      val way = V3(cos(k * TURN / 4 + 0.785f), 0f, sin(k * TURN / 4 + 0.785f))
      val foot = at + way * 3.1f + V3(0f, 0.08f, 0f)
      tube(1, 0.075f, Surface.Gold, 8) { at + way * 1.75f + V3(0f, 2.15f, 0f) + (foot - at - way * 1.75f - V3(0f, 2.15f, 0f)) * it }
      for (s in floatArrayOf(-1f, 1f)) {
        val beside = V3(-way.z, 0f, way.x) * (s * 0.7f)
        tube(1, 0.04f, Surface.Metal, 6) { at + way * 1.5f + beside + V3(0f, 1.4f, 0f) + (foot + V3(0f, 0.45f, 0f) - way * 0.35f - at - way * 1.5f - beside - V3(0f, 1.4f, 0f)) * it }
      }
      lathe(foot - V3(0f, 0.1f, 0f), listOf(0.42f to 0.05f, 0.4f to 0f, 0f to 0.02f), Surface.Metal, 14)
    }
    // The ladder faces the terrace.
    for (s in floatArrayOf(-0.22f, 0.22f)) tube(1, 0.025f, Surface.Metal, 6) { at + V3(1.35f + 0.75f * it, 2.3f - 2.05f * it, -1.45f - 0.75f * it) + V3(s * 0.7f, 0f, s * 0.7f) }
    for (k in 1..7) {
      val middle = at + V3(1.35f + 0.75f * k / 8, 2.3f - 2.05f * k / 8, -1.45f - 0.75f * k / 8)
      tube(1, 0.018f, Surface.Metal, 5) { middle + V3(0.155f, 0f, 0.155f) * (it * 2 - 1) }
    }
    dish(at + V3(-0.5f, 4.0f, 0.2f), 0.5f)
    tube(2, 0.012f, Surface.Metal, 5) { at + V3(0.7f, 4f + 1.1f * it, 0.3f) }
  }

  private fun MeshBuilder.dish(at: V3, size: Float) {
    tube(1, 0.03f, Surface.Metal, 6) { at + V3(0f, 0.45f * it, 0f) }
    val middle = at + V3(0f, 0.5f, 0f)
    val way = V3(-0.45f, 0.55f, 0.65f).normalized()
    val side = way.cross(V3(0f, 1f, 0f)).normalized()
    val up = side.cross(way)
    sheet(20, 5, Surface.PlateWhite, facing = middle + way * 9f) { u, v ->
      middle + (side * cos(u * TURN) + up * sin(u * TURN)) * (size * v) + way * (size * 0.4f * v * v)
    }
    tube(1, 0.012f, Surface.Metal, 5) { middle + way * (size * 0.65f * it) }
  }

  /** An open car with wire wheels, parked beside the terrace. */
  private fun MeshBuilder.rover(at: V3) {
    val car =
        MeshBuilder().apply {
          openness = { 1f }
          pillow(V3(0f, 0.62f, 0f), V3(0.72f, 0.06f, 1.45f), 0.04f, Surface.PlateWhite, 2, Triple(2, 0, 4))
          for (side in floatArrayOf(-1f, 1f)) {
            for (z in floatArrayOf(-1.15f, 1.15f)) {
              val hub = V3(side * 0.98f, 0.41f, z)
              sheet(22, 6, Surface.Metal, around = hub) { u, v ->
                val across = v * PI.toFloat()
                val r = 0.33f + 0.08f * sin(across)
                hub + V3(-0.13f * cos(across), r * cos(u * TURN), r * sin(u * TURN))
              }
              ball(hub, V3(0.08f, 0.3f, 0.3f), Surface.SeatFrame, 7)
              tube(1, 0.03f, Surface.Metal, 6) { V3(side * (0.6f + 0.35f * it), 0.58f - 0.15f * it, z) }
              // Mudguards.
              sheet(16, 5, Surface.Rust, around = hub) { u, v ->
                val a = (0.1f + 0.8f * v) * PI.toFloat()
                hub + V3((u - 0.5f) * 0.34f, 0.5f * sin(a), 0.5f * cos(a))
              }
            }
            pillow(V3(side * 0.34f, 0.86f, -0.1f), V3(0.26f, 0.04f, 0.25f), 0.03f, Surface.Rust, 2)
            pillow(V3(side * 0.34f, 1.12f, -0.38f), V3(0.26f, 0.26f, 0.035f), 0.03f, Surface.Rust, 2)
            for (z in floatArrayOf(-0.32f, 0.12f)) tube(1, 0.018f, Surface.Metal, 6) { V3(side * 0.34f, 0.66f + 0.18f * it, z) }
          }
          pillow(V3(0f, 0.98f, 0.55f), V3(0.2f, 0.14f, 0.08f), 0.03f, Surface.SeatFrame, 2)
          tube(1, 0.025f, Surface.Metal, 6) { V3(0f, 0.66f + 0.24f * it, 0.55f) }
          pillow(V3(0f, 0.86f, -1.05f), V3(0.55f, 0.2f, 0.28f), 0.05f, Surface.Gold, 2)
          dish(V3(0.45f, 0.68f, 1.2f), 0.42f)
        }
    add(car, at, yaw = 0.7f)
  }

  /** Where the crew sleeps: a dome with a lock and lit windows. */
  private fun MeshBuilder.habitat(at: V3, lamps: MutableList<Lamp>) {
    openness = { 1f }
    sheet(40, 14, Surface.PlateWhite, around = at) { u, v ->
      val up = v * PI.toFloat() / 2
      // Padded in sections.
      val r = 4.2f * (1f - 0.025f * (1f - abs(sin(u * TURN * 5))).pow(6))
      at + V3(cos(u * TURN) * cos(up) * r, sin(up) * r * 0.82f - 0.2f, sin(u * TURN) * cos(up) * r)
    }
    val towards = V3(-19f, 0f, -20f).normalized()
    val side = V3(towards.z, 0f, -towards.x)
    fun lock(u: Float, r: Float, out: Float) =
        at + towards * out + side * (r * cos(u * TURN)) + V3(0f, 1.15f + r * sin(u * TURN), 0f)
    sheet(24, 2, Surface.PlateWhite, around = at + towards * 4.4f + V3(0f, 1.15f, 0f)) { u, v -> lock(u, 1.2f, 3.4f + 2f * v) }
    sheet(24, 2, Surface.SeatFrame, facing = at + towards * 99f) { u, v -> lock(u, 1.2f * v, 5.4f) }
    tube(24, 0.07f, Surface.Rust, 7) { lock(it, 1.2f, 5.4f) }
    tube(16, 0.03f, Surface.WarmLight, 6, glow = 1f) { lock(it, 0.42f, 5.44f) }
    lamps += Lamp(at + towards * 6.4f + V3(0f, 1.6f, 0f), V3(1f, 0.7f, 0.42f) * 1.6f, 1.6f)
    for (k in intArrayOf(-2, -1, 1, 2)) {
      val turn = k * 0.42f
      val way = towards * cos(turn) + side * sin(turn)
      val middle = at + way * 3.86f + V3(0f, 1.5f, 0f)
      ball(middle, V3(0.27f, 0.27f, 0.27f), Surface.WarmLight, 8, 0.8f)
    }
  }
}

/** A moulded white shell on one round foot, with soft cushions in [fabric]. For places off the Earth. */
internal fun podChair(fabric: Surface) =
    MeshBuilder().apply {
      openness = { 1f }
      lathe(V3(0f, 0f, 0f), listOf(0.3f to 0f, 0.29f to 0.03f, 0.07f to 0.06f, 0.06f to 0.3f), Surface.Metal, 20)
      // The shell: a bowl, open in front, that rises behind the back.
      sheet(36, 14, Surface.PlateWhite, around = V3(0f, 0.55f, 0.1f)) { u, along ->
        val v = along.coerceAtLeast(0f)
        val turn = u * TURN
        val behind = 0.5f - 0.5f * cos(turn)
        val high = 0.62f + 0.42f * ease(0.35f, 0.95f, behind)
        val out = sqrt((1f - (1f - v) * (1f - v)).coerceAtLeast(0f))
        val r = 0.47f * out
        V3(sin(turn) * r, 0.27f + (high - 0.27f) * v.pow(1.8f), cos(turn) * r * 1.02f - 0.10f * v.pow(3) * behind)
      }
      pillow(V3(0f, 0.45f, 0.03f), V3(0.28f, 0.075f, 0.27f), 0.07f, fabric, 2, Triple(3, 0, 3)) {
        if (it.y > 0.45f) it + V3(0f, 0.03f * (1f - (it.x / 0.28f).pow(2)).coerceAtLeast(0f), 0f) else it
      }
      val lean: (V3) -> V3 = { V3(it.x, it.y, it.z - (it.y - 0.5f) * 0.22f + 0.28f * it.x * it.x) }
      pillow(V3(0f, 0.68f, -0.25f), V3(0.29f, 0.19f, 0.075f), 0.07f, fabric, 2, Triple(4, 2, 0), warp = lean)
      pillow(V3(0f, 0.93f, -0.23f), V3(0.22f, 0.09f, 0.07f), 0.065f, fabric, 3, Triple(6, 3, 0), warp = lean)
      for (side in floatArrayOf(-1f, 1f)) {
        pillow(V3(side * 0.44f, 0.61f, 0.05f), V3(0.065f, 0.025f, 0.25f), 0.022f, fabric, 2, Triple(0, 0, 2))
      }
    }
