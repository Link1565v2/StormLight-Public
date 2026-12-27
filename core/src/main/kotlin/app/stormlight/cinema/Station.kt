package app.stormlight.cinema

import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.sin
import kotlin.random.Random

private const val TURN = 2 * PI.toFloat()
private val COOL = V3(0.62f, 0.80f, 1f)
private val WARM = V3(1f, 0.86f, 0.70f)

/** The viewing lounge of a station in orbit: a glass dome, with the Earth filling the sky below the screen. */
object Station : Venue(3.55f, -0.2f, 9.2f, 4.4f, menuLift = 0.12f) {
  /** The dome stands on a round floor. */
  private const val RADIUS = 11f
  private const val MIDDLE = -7f
  private const val SILL = 0.62f
  private const val HEIGHT = 10f
  /** Half the angle of the solid wall at the back. The rest is glass. */
  private const val WALL = 1.05f

  private class Row(val z: Float, val y: Float)

  private val rows = listOf(Row(-6.2f, 0f), Row(-9f, 0.35f), Row(-11.8f, 0.7f))
  private val across = floatArrayOf(-3f, -1.5f, 0f, 1.5f, 3f)

  override val chairs = rows.flatMap { row -> across.map { V3(it, row.y, row.z + it * it * 0.03f) } }
  override val presets = listOf(2, 7, 12)
  override val chairReach = 0.45f
  override val armrest = V3(0.44f, 0.632f, 0.15f)

  override fun chairYaw(index: Int) = chairs.getOrNull(index)?.let { facing(it) * PI.toFloat() / 180 } ?: 0f

  override fun build(viewer: Int?): Scene {
    val lamps = ArrayList<Lamp>()
    // Low sun from the left, softened by the glass.
    lamps += sun(V3(-0.80f, 0.42f, -0.26f), V3(1f, 0.93f, 0.82f) * 1.0f, size = 70f)
    // Light off the Earth, from below and ahead.
    lamps += sun(V3(0.1f, -0.35f, 0.9f), V3(0.30f, 0.52f, 1f) * 0.22f)
    return MeshBuilder()
        .apply {
          floor(lamps)
          sill(lamps)
          rail()
          for (side in floatArrayOf(-1f, 1f)) for (k in 0..2) add(desks[k], round(side * (1.22f + 0.33f * k), RADIUS - 1.0f, 0f), side * (1.22f + 0.33f * k))
          unshaded { ribs() }
          backWall(lamps)
          for (i in chairs.indices) add(chair, chairs[i], chairYaw(i))
          outside()
          earth()
        }
        .lit(lamps, V3(0.020f, 0.026f, 0.042f), within = 24f, near = 1f)
  }

  private val chair: MeshBuilder by lazy { podChair(Surface.SeatBlue) }

  /** A spot [r] metres from the middle of the floor. Angle 0 is ahead, to the screen, and grows to the right. */
  private fun round(angle: Float, r: Float, y: Float) = V3(sin(angle) * r, y, MIDDLE + cos(angle) * r)

  private fun MeshBuilder.floor(lamps: MutableList<Lamp>) {
    openness = { 1f }
    plates()
    for ((i, row) in rows.withIndex()) {
      if (i == 0) continue
      // A platform that ends in a gentle curve, like the rows on it.
      val under = rows[i - 1].y
      val half = 4.6f
      fun edge(x: Float) = row.z + 1.15f + x * x * 0.03f
      val back = if (i == rows.lastIndex) -14.2f else rows[i + 1].z + 1.15f
      sheet(44, 16, Surface.Acoustic, facing = V3(0f, 90f, row.z)) { u, v ->
        val x = (u * 2 - 1) * half
        val far = if (i == rows.lastIndex) back else back + x * x * 0.03f
        V3(x, row.y, edge(x) + (far - edge(x)) * v)
      }
      sheet(44, 5, Surface.PlateWhite, facing = V3(0f, row.y, 60f)) { u, v ->
        val x = (u * 2 - 1) * half
        V3(x, under + (row.y - under) * v, edge(x))
      }
      for (side in floatArrayOf(-1f, 1f)) {
        val from = edge(half)
        val to = if (i == rows.lastIndex) back else back + half * half * 0.03f
        wall(V3(side * half, 0f, from), V3(0f, 0f, to - from), V3(0f, row.y, 0f), Surface.PlateWhite, V3(side * 90f, 0f, row.z), 0.35f)
      }
      tube(40, 0.013f, Surface.BlueLight, 6, glow = 0.9f) { val x = (it * 2 - 1) * (half - 0.03f); V3(x, row.y - 0.045f, edge(x) + 0.012f) }
      for (x in floatArrayOf(-3f, 0f, 3f)) lamps += Lamp(V3(x, row.y - 0.08f, edge(x) + 0.3f), COOL * 0.6f, 0.5f)
    }
  }

  /** Deck plates in rings, with dark joints between them and a line of light round the edge. All in one plane: nothing overlaps. */
  private fun MeshBuilder.plates() {
    val up = V3(0f, 90f, MIDDLE)
    val rings = floatArrayOf(0f, 1.5f, 4f, 6.5f, 9f, RADIUS)
    val joint = 0.018f
    for (ring in 0 until rings.size - 1) {
      val inner = if (ring == 0) 0f else rings[ring] + joint
      val outer = rings[ring + 1] - joint
      val count = intArrayOf(1, 8, 16, 16, 32)[ring]
      for (k in 0 until count) {
        val surface =
            when {
              ring == 0 -> Surface.Flannel
              ring == 4 -> if (k % 4 == 0) Surface.Suede else Surface.Flannel
              (k + ring) % 2 == 0 -> Surface.WornFloor
              else -> Surface.Trim
            }
        val fine = 96 / count
        // A joint is as wide at both ends.
        fun at(u: Float, r: Float): V3 {
          val half = TURN / count / 2 - if (count == 1) 0f else joint / r.coerceAtLeast(0.1f)
          return round((k + 0.5f) * TURN / count + (u * 2 - 1) * half, r, 0f)
        }
        sheet(fine, if (ring == 0) 3 else 6, surface, facing = up) { u, v -> at(u, inner + (outer - inner) * v) }
        if (count > 1) {
          sheet(1, 4, Surface.Mask, facing = up) { u, v ->
            val r = inner + (outer - inner) * v
            round((k + 1f) * TURN / count + (u * 2 - 1) * joint / r, r, 0f)
          }
        }
      }
      sheet(96, 1, if (ring == 3) Surface.BlueLight else Surface.Mask, facing = up, glow = if (ring == 3) 0.5f else 0f) { u, v ->
        round(u * TURN, outer + (if (ring == 4) joint else 2 * joint) * v, 0f)
      }
    }
  }

  /** A handrail in front of the glass, on short posts. */
  private fun MeshBuilder.rail() {
    openness = { 1f }
    fun turn(u: Float) = -PI.toFloat() + WALL + 0.06f + u * 2 * (PI.toFloat() - WALL - 0.06f)
    tube(90, 0.022f, Surface.Metal, 8) { round(turn(it), RADIUS - 0.12f, SILL + 0.24f) }
    for (k in 0..24) {
      val angle = turn(k / 24f)
      tube(1, 0.014f, Surface.Metal, 6) { round(angle, RADIUS - 0.12f, SILL + 0.02f + 0.22f * it) }
      lathe(round(angle, RADIUS - 0.12f, SILL + 0.045f), listOf(0.045f to 0f, 0.04f to 0.02f, 0.015f to 0.025f), Surface.SeatFrame, 10)
    }
  }

  /** Lit cells of a display side by side in one sheet, so that nothing lies on top of anything. [at] takes 0 to 1 both ways. */
  private fun MeshBuilder.display(columns: Int, rows: Int, seed: Int, facing: V3, at: (Float, Float) -> V3) {
    val random = Random(seed)
    for (row in 0 until rows) {
      val bar = random.nextInt(2, columns)
      val colour = listOf(Surface.BlueLight, Surface.BlueLight, Surface.GreenLight, Surface.WarmLight)[random.nextInt(4)]
      for (column in 0 until columns) {
        val lit = row % 2 == 1 && column in 1 until columns - 1 && if (seed % 2 == 0) column < bar else random.nextInt(3) > 0
        sheet(1, 1, if (lit) colour else Surface.GlossBlack, facing = facing, glow = if (lit) 0.35f else 0f) { u, v ->
          at((column + u) / columns, (row + v) / rows)
        }
      }
    }
  }

  /** Control desks that stand along the glass, seen from the side of whoever works at them. */
  private val desks by lazy {
    List(3) { kind ->
      MeshBuilder().apply {
        val out = V3(0f, 6f, -8f)
        pillow(V3(0f, 0.40f, 0.12f), V3(0.42f, 0.40f, 0.17f), 0.06f, Surface.PlateWhite, 2, Triple(2, 3, 1))
        pillow(V3(0f, 0.045f, 0.05f), V3(0.50f, 0.045f, 0.28f), 0.03f, Surface.SeatFrame, 2)
        // The slanted top: a tray with raised edges round the display.
        fun top(x: Float, along: Float, up: Float) = V3(x, 0.80f + 0.26f * along + up * 0.86f, -0.30f + 0.46f * along - up * 0.5f)
        pillow(V3(0f, 0f, 0f), V3(0.58f, 0.03f, 0.5f), 0.02f, Surface.Trim, 2) { top(it.x, it.z + 0.5f, it.y - 0.05f) }
        for (side in floatArrayOf(-1f, 1f)) {
          pillow(V3(side * 0.56f, 0f, 0f), V3(0.03f, 0.05f, 0.52f), 0.025f, Surface.PlateWhite, 2) { top(it.x, it.z + 0.5f, it.y) }
          pillow(V3(0f, 0f, side * 0.5f), V3(0.56f, 0.05f, 0.05f), 0.025f, Surface.PlateWhite, 2) { top(it.x, it.z + 0.5f, it.y) }
        }
        display(12, 7, 11 + kind, out) { u, v -> top(-0.52f + 0.66f * u, 0.07f + 0.86f * v, 0.02f) }
        // Keys, a dial and a lever beside it.
        for (row in 0..3) for (column in 0..2) {
          pillow(V3(0.24f + 0.09f * column, 0f, -0.36f + 0.12f * row), V3(0.032f, 0.022f, 0.036f), 0.01f, if ((row + column + kind) % 4 == 0) Surface.Rust else Surface.Flannel, 1) {
            top(it.x, it.z + 0.5f, it.y)
          }
        }
        tube(16, 0.012f, Surface.Metal, 6) { top(0.33f + 0.07f * cos(it * TURN), 0.76f + 0.15f * sin(it * TURN), 0.035f) }
        tube(1, 0.012f, Surface.Metal, 6) { top(0.33f, 0.76f, 0.09f * it - 0.02f) }
        ball(top(0.33f, 0.76f, 0.085f), V3(0.024f, 0.024f, 0.024f), Surface.Rust, 6)
        if (kind == 1) {
          // A thin upright screen on an arm.
          tube(6, 0.018f, Surface.Metal, 7) { V3(0f, 1.02f + 0.28f * it, 0.20f + 0.03f * sin(it * PI.toFloat())) }
          pillow(V3(0f, 1.42f, 0.17f), V3(0.36f, 0.21f, 0.018f), 0.016f, Surface.SeatFrame, 2)
          display(14, 9, 20, V3(0f, 1.4f, -9f)) { u, v -> V3(-0.33f + 0.66f * u, 1.24f + 0.36f * v, 0.125f) }
        }
      }
    }
  }

  /** The low padded wall that the glass stands on, with a line of light under its rim. */
  private fun MeshBuilder.sill(lamps: MutableList<Lamp>) {
    fun turn(u: Float) = -PI.toFloat() + WALL + u * 2 * (PI.toFloat() - WALL)
    sheet(100, 5, Surface.PlateWhite, facing = V3(0f, 0.5f, MIDDLE)) { u, v -> round(turn(u), RADIUS - 0.25f * v, SILL * v) }
    sheet(100, 5, Surface.PlateWhite, facing = V3(0f, 90f, MIDDLE)) { u, v ->
      round(turn(u), RADIUS - 0.25f + 0.5f * v, SILL + 0.05f * sin(v * PI.toFloat()))
    }
    sheet(100, 5, Surface.SeatFrame, around = V3(0f, 0f, MIDDLE)) { u, v -> round(turn(u), RADIUS + 0.25f, SILL - 1.6f * v) }
    tube(100, 0.014f, Surface.BlueLight, 6, glow = 0.9f) { round(turn(it), RADIUS - 0.27f, SILL - 0.05f) }
    for (k in 0..11) lamps += Lamp(round(turn((k + 0.5f) / 12), RADIUS - 0.75f, SILL - 0.12f), COOL * 0.85f, 0.7f)
  }

  /** The frame of the dome. The glass itself is too clean to see. */
  private fun MeshBuilder.ribs() {
    openness = { 1f }
    fun dome(angle: Float, up: Float): V3 {
      val a = up * PI.toFloat() / 2
      return round(angle, (RADIUS + 0.05f) * cos(a), SILL + (HEIGHT - SILL) * sin(a))
    }
    val count = 16
    for (k in 0 until count) {
      val angle = (k + 0.5f) * TURN / count
      val behind = abs(abs(angle - PI.toFloat())) < WALL
      val from = if (behind) 0.36f else 0f
      tube(20, 0.062f, Surface.PlateWhite, 8) { dome(angle, from + (0.88f - from) * it) }
    }
    for ((up, wide) in listOf(0.36f to 0.05f, 0.64f to 0.045f, 0.88f to 0.09f)) {
      tube(64, wide, Surface.PlateWhite, 7) { dome(it * TURN, up) }
    }
    tube(48, 0.018f, Surface.BlueLight, 6, glow = 0.8f) { dome(it * TURN, 0.88f) - V3(0f, 0.1f, 0f) }
    // A cast joint wherever the frame crosses, and a foot under every rib.
    for (k in 0 until count) {
      val angle = (k + 0.5f) * TURN / count
      for (up in floatArrayOf(0.36f, 0.64f)) ball(dome(angle, up), V3(0.105f, 0.105f, 0.105f), Surface.Flannel, 6)
      if (abs(abs(angle - PI.toFloat())) < WALL) continue
      tube(2, 0.092f, Surface.Flannel, 10) { dome(angle, 0.012f + 0.03f * it) }
      tube(1, 0.075f, Surface.Rust, 10) { dome(angle, 0.052f + 0.008f * it) }
    }
    // The hub at the top: a closed round hatch with lamps in its rim.
    val hub = dome(0f, 0.88f).y
    val wide = (RADIUS + 0.05f) * cos(0.88f * PI.toFloat() / 2)
    fun hub(angle: Float, r: Float, y: Float) = round(angle, wide * r, hub + y)
    sheet(40, 6, Surface.PlateWhite, facing = V3(0f, 0f, MIDDLE)) { u, v -> hub(u * TURN, 1f - 0.5f * v, 0.30f * sin(v * PI.toFloat() / 2)) }
    sheet(32, 3, Surface.Flannel, facing = V3(0f, 0f, MIDDLE)) { u, v -> hub(u * TURN, 0.5f - 0.5f * v, 0.30f) }
    tube(32, 0.035f, Surface.Metal, 8) { hub(it * TURN, 0.5f, 0.27f) }
    for (k in 0..11) ball(hub((k + 0.5f) / 12 * TURN, 0.8f, 0.17f), V3(0.055f, 0.03f, 0.055f), Surface.WarmLight, 5, 0.9f)
  }

  /** White padded panels with a round hatch between them, and the lights that shine on the seats. */
  private fun MeshBuilder.backWall(lamps: MutableList<Lamp>) {
    openness = { 1f }
    val top = SILL + (HEIGHT - SILL) * sin(0.36f * PI.toFloat() / 2)
    val foot = RADIUS - 0.05f
    val head = (RADIUS + 0.05f) * cos(0.36f * PI.toFloat() / 2)
    fun at(turn: Float, y: Float, out: Float = 0f): V3 {
      val t = ((y - SILL) / (top - SILL)).coerceIn(0f, 1f)
      return round(PI.toFloat() + turn, foot + (head - foot) * t * t - out, y)
    }
    sheet(40, 12, Surface.Mask, facing = V3(0f, 2f, MIDDLE)) { u, v -> at((u * 2 - 1) * WALL, top * v) }
    val columns = 7
    for (c in 0 until columns) for (r in 0..2) {
      if (c == columns / 2 && r < 2) continue // The hatch.
      if (r == 1 && (c == 2 || c == 4)) {
        rack(c) { x, y, out -> at(((c + 0.5f) / columns * 2 - 1) * WALL - x * (WALL / columns - 0.012f), (0.08f + top / 3 + top / 3 * 2 - 0.04f) / 2 + y * (top / 3 - 0.12f) / 2, out) }
        continue
      }
      val turn = ((c + 0.5f) / columns * 2 - 1) * WALL
      val halfTurn = WALL / columns - 0.012f
      val low = 0.08f + top / 3 * r
      val high = top / 3 * (r + 1) - 0.04f
      pillow(V3(0f, 0f, 0f), V3(1f, 1f, 0.09f), 0.07f, if ((c + r) % 3 == 0) Surface.Flannel else Surface.PlateWhite, 2, Triple(7, 5, 0)) {
        at(turn - it.x * halfTurn, (low + high) / 2 + it.y * (high - low) / 2, 0.11f + it.z)
      }
    }
    // Grab rails and straps across the padding, and pipes along its foot.
    for (c in intArrayOf(0, 1, 5, 6)) {
      val turn = ((c + 0.5f) / columns * 2 - 1) * WALL
      tube(10, 0.017f, Surface.Metal, 7) { at(turn + (it * 2 - 1) * 0.085f, top / 3 + 0.55f, 0.21f + 0.09f * sin(it * PI.toFloat()).coerceAtLeast(0f).let { s -> kotlin.math.sqrt(s) }) }
      for (y in floatArrayOf(0.62f, 0.88f)) {
        tube(8, 0.012f, Surface.Rust, 5) { at(turn + (it * 2 - 1) * (WALL / columns - 0.02f), top / 3 * (1 + y), 0.225f) }
      }
    }
    for ((k, pipe) in listOf(Surface.Metal to 0.035f, Surface.Rust to 0.022f, Surface.Metal to 0.022f).withIndex()) {
      for (side in floatArrayOf(-1f, 1f)) {
        tube(20, pipe.second, pipe.first, 7) { at(side * (0.17f + it * (WALL - 0.2f)), 0.82f + 0.09f * k, 0.27f) }
      }
    }
    for (side in floatArrayOf(-1f, 1f)) planter(side * 0.80f) { turn, y, out -> at(turn, y, out) }
    val hatch = V3(0f, 0.7f + 1.2f, MIDDLE - foot + 0.22f)
    // It leans with the wall, which would cover its top otherwise.
    fun ring(u: Float, r: Float, out: Float): V3 {
      val high = r * sin(u * TURN)
      val t = ((hatch.y + high - SILL) / (top - SILL)).coerceIn(0f, 1f)
      return hatch + V3(r * cos(u * TURN), high, out + (foot - head) * t * t)
    }
    sheet(36, 3, Surface.SeatFrame, facing = V3(0f, 2f, 9f)) { u, v -> ring(u, 1.05f * v, 0.05f - 0.04f * v) }
    tube(36, 0.09f, Surface.PlateWhite, 10) { ring(it, 1.1f, 0f) }
    tube(36, 0.016f, Surface.WarmLight, 6, glow = 1f) { ring(it, 0.97f, 0.06f) }
    tube(24, 0.028f, Surface.Metal, 7) { ring(it, 0.3f, 0.16f) }
    for (k in 0..2) tube(1, 0.02f, Surface.Metal, 6) { ring(k / 3f, 0.3f * it, 0.16f) }
    lamps += Lamp(hatch + V3(0f, 0.2f, 0.9f), WARM * 1.1f, 0.9f)
    // Small warm lamps round the ring over the seats.
    for (x in floatArrayOf(-3f, 0f, 3f)) for (row in rows) {
      lamps += Lamp(V3(x, 5.2f, row.z + 0.3f), WARM * 0.6f, 3.2f, V3(0f, -1f, 0f), 0.97f, 0.80f)
    }
  }

  /** A rack of instruments in the back wall. [at] takes -1 to 1 across and up, and metres out of the wall. */
  private fun MeshBuilder.rack(seed: Int, at: (Float, Float, Float) -> V3) {
    val room = V3(0f, 2f, MIDDLE + 6f)
    pillow(V3(0f, 0f, 0f), V3(1f, 1f, 0.05f), 0.04f, Surface.SeatFrame, 2, Triple(5, 3, 0)) { at(it.x, it.y, 0.08f + it.z) }
    display(16, 7, seed, room) { u, v -> at(-0.88f + 1.16f * u, 0.10f + 0.76f * v, 0.18f) }
    display(7, 7, seed + 1, room) { u, v -> at(0.38f + 0.50f * u, 0.10f + 0.76f * v, 0.18f) }
    for (drawer in 0..2) {
      val y = -0.76f + 0.30f * drawer
      pillow(V3(0f, y, 0f), V3(0.90f, 0.13f, 0.05f), 0.03f, Surface.Flannel, 2, Triple(4, 0, 0)) { at(it.x, it.y, 0.15f + it.z) }
      tube(6, 0.012f, Surface.Metal, 6) { at((it * 2 - 1) * 0.3f, y, 0.20f + 0.045f * sin(it * PI.toFloat())) }
      for (x in floatArrayOf(-0.7f, 0.7f)) ball(at(x, y, 0.21f), V3(0.018f, 0.018f, 0.018f), if (drawer == 1) Surface.GreenLight else Surface.BlueLight, 4, 0.5f)
    }
  }

  /** A trough of greenery at the foot of the back wall. */
  private fun MeshBuilder.planter(middle: Float, at: (Float, Float, Float) -> V3) {
    pillow(V3(0f, 0f, 0f), V3(0.135f, 0.27f, 0.2f), 0.05f, Surface.PlateWhite, 2, Triple(8, 1, 0)) { at(middle + it.x, 0.29f + it.y, 0.55f + it.z) }
    val random = Random(if (middle < 0) 3 else 4)
    repeat(64) {
      val turn = middle + (random.nextFloat() * 2 - 1) * 0.115f
      val foot = at(turn, 0.54f, 0.55f + (random.nextFloat() * 2 - 1) * 0.13f)
      val way = random.nextFloat() * TURN
      val out = V3(cos(way), 0f, sin(way))
      val side = V3(-out.z, 0f, out.x)
      val long = 0.30f + 0.38f * random.nextFloat()
      val lean = 0.25f + 0.5f * random.nextFloat()
      // Out of the wall's way.
      sheet(2, 6, Surface.Leaf, facing = foot + V3(0f, 9f, 6f)) { u, v ->
        val width = 0.032f * sin((0.12f + 0.88f * v.coerceIn(0f, 1f)) * PI.toFloat())
        foot + out * (lean * long * v * v) + V3(0f, long * (v - 0.35f * v * v), 0f) + side * ((u * 2 - 1) * width)
      }
    }
  }

  /** A round body along a line from [from] to [to]. [profile] holds how far along it is, 0 to 1, and its radius there. */
  private fun MeshBuilder.barrel(from: V3, to: V3, surface: Surface, profile: List<Pair<Float, Float>>, sides: Int = 24) {
    val along = to - from
    val ahead = along.normalized()
    val right = ahead.cross(if (abs(ahead.y) > 0.9f) V3(1f, 0f, 0f) else V3(0f, 1f, 0f)).normalized()
    val up = right.cross(ahead)
    for ((a, b) in profile.zipWithNext()) {
      sheet(sides, 1, surface, around = from + along * ((a.first + b.first) / 2)) { u, v ->
        val r = a.second + (b.second - a.second) * v
        from + along * (a.first + (b.first - a.first) * v) + (right * cos(u * TURN) + up * sin(u * TURN)) * r
      }
    }
  }

  /** The rest of the station: a crewed module at either side, then solar wings on a girder. */
  private fun MeshBuilder.outside() {
    openness = { 0.2f }
    for (side in floatArrayOf(-1f, 1f)) {
      fun along(t: Float) = V3(side * (13f + 40f * t), 1.2f + 2.5f * t, 7f + 9f * t)
      for (y in floatArrayOf(-0.5f, 0.5f)) for (z in floatArrayOf(-0.5f, 0.5f)) tube(4, 0.07f, Surface.Metal, 6) { along(0.1f + 0.9f * it) + V3(0f, y, z) }
      for (k in 2 until 16) {
        val a = along(k / 16f)
        val b = along((k + 1) / 16f)
        val flip = if (k % 2 == 0) 0.5f else -0.5f
        for (z in floatArrayOf(-0.5f, 0.5f)) tube(1, 0.045f, Surface.Metal, 5) { a + V3(0f, -flip, z) + (b - a + V3(0f, 2 * flip, 0f)) * it }
      }
      for (k in 0..2) for (up in floatArrayOf(-1f, 1f)) {
        val root = along(0.28f + 0.32f * k)
        val wide = 2.4f
        // Panels of cells with gaps between them, on either side of a pale mast.
        for (cell in 0 until 8) for (half in floatArrayOf(-1f, 1f)) {
          val low = up * (1.1f + cell * 1.35f)
          sheet(2, 2, Surface.Solar, facing = root + V3(-side * 60f, 20f, -90f)) { u, v ->
            val x = half * (0.06f + 0.91f * u)
            root + V3(x * wide, low + up * 1.27f * v, x * wide * 0.25f)
          }
        }
        for (edge in floatArrayOf(-1f, 1f)) tube(1, 0.035f, Surface.Gold, 5) { root + V3(edge * wide, up * (1.05f + 10.85f * it), edge * wide * 0.25f) }
        tube(1, 0.06f, Surface.PlateWhite, 6) { root + V3(0f, up * (0.5f + 11.5f * it), 0.12f) }
        ball(root + V3(0f, up * 0.55f, 0f), V3(0.35f, 0.3f, 0.35f), Surface.Flannel, 8)
      }
      module(side, along(-0.045f), along(0.1f))
    }
    dish(V3(-14.6f, 3.9f, 7.4f))
    arm(V3(14.4f, 2.5f, 7.2f))
    ship(V3(-24f, -3.4f, 15f))
  }

  /** A crewed module with ribs, portholes and handrails. */
  private fun MeshBuilder.module(side: Float, from: V3, to: V3) {
    barrel(from, to, Surface.PlateWhite, listOf(0f to 0.62f, 0.02f to 0.72f, 0.16f to 1.25f, 0.18f to 1.32f, 0.86f to 1.32f, 0.88f to 1.25f, 1f to 0.75f), 32)
    barrel(from, to, Surface.Flannel, listOf(-0.05f to 0f, -0.05f to 0.5f, -0.01f to 0.55f, 0.01f to 0.6f), 24)
    for (t in floatArrayOf(0.2f, 0.42f, 0.64f, 0.84f)) barrel(from, to, if (t == 0.42f) Surface.Rust else Surface.Flannel, listOf(t - 0.012f to 1.33f, t - 0.008f to 1.38f, t + 0.008f to 1.38f, t + 0.012f to 1.33f), 32)
    val ahead = (to - from).normalized()
    // Portholes on the side that faces the lounge.
    val out = V3(-side * 0.25f, 0.12f, -1f).let { it - ahead * it.dot(ahead) }.normalized()
    val up = out.cross(ahead).let { if (it.y < 0) it * -1f else it }
    for (t in floatArrayOf(0.31f, 0.53f, 0.74f)) {
      val at = from + (to - from) * t + out * 1.30f
      ball(at, V3(0.23f, 0.23f, 0.10f), Surface.WarmLight, 8, 0.8f)
      tube(20, 0.05f, Surface.Metal, 7) { at + (ahead * cos(it * TURN) + up * sin(it * TURN)) * 0.27f + out * 0.04f }
    }
    for (high in floatArrayOf(-0.62f, 0.62f)) {
      val way = (out + up * high).normalized()
      tube(1, 0.025f, Surface.Gold, 6) { from + (to - from) * (0.22f + 0.6f * it) + way * 1.45f }
      for (t in floatArrayOf(0.24f, 0.52f, 0.8f)) tube(1, 0.02f, Surface.Gold, 5) { from + (to - from) * t + way * (1.3f + 0.15f * it) }
    }
    ball(from + (to - from) * 0.5f + up * 1.42f, V3(0.07f, 0.07f, 0.07f), Surface.RedLight, 6, 0.9f)
  }

  /** An aerial that points home. */
  private fun MeshBuilder.dish(at: V3) {
    tube(1, 0.06f, Surface.Metal, 7) { at + V3(0f, -1.5f + 1.5f * it, 0f) }
    val way = V3(0.45f, -0.10f, 0.85f).normalized()
    val right = way.cross(V3(0f, 1f, 0f)).normalized()
    val up = right.cross(way)
    sheet(32, 7, Surface.PlateWhite, facing = at + way * 9f) { u, v ->
      at + (right * cos(u * TURN) + up * sin(u * TURN)) * (1.15f * v) + way * (0.38f * v * v)
    }
    for (k in 0..2) tube(1, 0.018f, Surface.Metal, 5) {
      val foot = at + (right * cos(k * TURN / 3) + up * sin(k * TURN / 3)) * 1.0f + way * 0.3f
      foot + (at + way * 1.1f - foot) * it
    }
    ball(at + way * 1.12f, V3(0.09f, 0.09f, 0.09f), Surface.Rust, 6)
  }

  /** A jointed arm, folded over the module. */
  private fun MeshBuilder.arm(at: V3) {
    val joints = listOf(at, at + V3(0f, 0.7f, 0f), at + V3(1.5f, 3.6f, 0.4f), at + V3(4.6f, 2.8f, 0.2f), at + V3(5.0f, 1.9f, 0f))
    for ((i, pair) in joints.zipWithNext().withIndex()) {
      val (a, b) = pair
      // Enough steps that the dark inside each joint stays in the joint.
      tube(10, if (i == 0) 0.2f else 0.13f, Surface.PlateWhite, 10) { a + (b - a) * it }
      ball(b, V3(0.22f, 0.22f, 0.22f), if (i == 3) Surface.Metal else Surface.Flannel, 8)
      if (i in 1..2) for (t in floatArrayOf(0.2f, 0.8f)) barrel(a + (b - a) * (t - 0.02f), a + (b - a) * (t + 0.02f), Surface.Rust, listOf(0f to 0.13f, 0.1f to 0.16f, 0.9f to 0.16f, 1f to 0.13f), 12)
    }
  }

  /** A visiting ship on its way in. */
  private fun MeshBuilder.ship(at: V3) {
    val nose = at + V3(4.2f, 1.2f, -2.2f)
    barrel(at, nose, Surface.PlateWhite, listOf(0f to 0f, 0f to 0.62f, 0.05f to 1.0f, 0.5f to 1.0f, 0.55f to 1.02f, 0.86f to 0.62f, 0.94f to 0.42f, 1f to 0.38f, 1f to 0f), 28)
    barrel(at, nose, Surface.SeatFrame, listOf(-0.12f to 0.62f, 0f to 0.36f), 20)
    barrel(at, nose, Surface.Rust, listOf(0.49f to 1.005f, 0.50f to 1.05f, 0.54f to 1.05f, 0.55f to 1.03f), 28)
    val ahead = (nose - at).normalized()
    val right = ahead.cross(V3(0f, 1f, 0f)).normalized()
    for (side in floatArrayOf(-1f, 1f)) {
      sheet(6, 2, Surface.Solar, facing = at + V3(0f, 40f, -60f)) { u, v ->
        at + (nose - at) * (0.12f + 0.26f * v) + right * (side * (1.25f + 3.2f * u))
      }
      tube(1, 0.05f, Surface.Metal, 6) { at + (nose - at) * 0.25f + right * (side * (0.95f + 0.4f * it)) }
    }
    ball(at + (nose - at) * 0.70f - right * 0.72f + V3(0f, 0.32f, 0f), V3(0.16f, 0.14f, 0.16f), Surface.WarmLight, 6, 0.8f)
  }

  private fun MeshBuilder.earth() {
    openness = { 1f }
    val centre = V3(25f, -211f, 245f)
    val radius = 277f
    // Only the side that shows, finest at its edge.
    val way = (V3(0f, 1.5f, MIDDLE) - centre).normalized()
    val side = way.cross(V3(1f, 0f, 0f)).normalized()
    val up = side.cross(way)
    sheet(150, 34, Surface.Earth, around = centre) { u, v ->
      val a = v * 0.72f
      centre + (way * cos(a) + (side * cos(u * TURN) + up * sin(u * TURN)) * sin(a)) * radius
    }
  }
}
