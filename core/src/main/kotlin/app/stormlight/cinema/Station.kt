package app.stormlight.cinema

import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.sin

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
  override val armrest = V3(0.44f, 0.63f, 0.04f)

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
    sheet(88, 36, Surface.WornFloor, facing = V3(0f, 90f, MIDDLE)) { u, v -> round(u * TURN, RADIUS * v, 0f) }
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
      val turn = ((c + 0.5f) / columns * 2 - 1) * WALL
      val halfTurn = WALL / columns - 0.012f
      val low = 0.08f + top / 3 * r
      val high = top / 3 * (r + 1) - 0.04f
      pillow(V3(0f, 0f, 0f), V3(1f, 1f, 0.09f), 0.07f, if ((c + r) % 3 == 0) Surface.Flannel else Surface.PlateWhite, 2, Triple(7, 5, 0)) {
        at(turn - it.x * halfTurn, (low + high) / 2 + it.y * (high - low) / 2, 0.11f + it.z)
      }
    }
    val hatch = V3(0f, 0.7f + 1.2f, MIDDLE - foot + 0.22f)
    fun ring(u: Float, r: Float, out: Float) = hatch + V3(r * cos(u * TURN), r * sin(u * TURN), out)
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

  /** The rest of the station: solar wings on a girder to either side. */
  private fun MeshBuilder.outside() {
    openness = { 0.2f }
    for (side in floatArrayOf(-1f, 1f)) {
      fun along(t: Float) = V3(side * (13f + 40f * t), 1.2f + 2.5f * t, 7f + 9f * t)
      for (y in floatArrayOf(-0.5f, 0.5f)) for (z in floatArrayOf(-0.5f, 0.5f)) tube(4, 0.07f, Surface.Metal, 6) { along(it) + V3(0f, y, z) }
      for (k in 0 until 16) {
        val a = along(k / 16f)
        val b = along((k + 1) / 16f)
        val flip = if (k % 2 == 0) 0.5f else -0.5f
        for (z in floatArrayOf(-0.5f, 0.5f)) tube(1, 0.045f, Surface.Metal, 5) { a + V3(0f, -flip, z) + (b - a + V3(0f, 2 * flip, 0f)) * it }
      }
      for (k in 0..2) for (up in floatArrayOf(-1f, 1f)) {
        val root = along(0.28f + 0.32f * k)
        val wide = 2.4f
        // Cells between pale edges, all in one sheet.
        for (cell in 0 until 8) {
          val low = up * (1.1f + cell * 1.35f)
          sheet(4, 2, Surface.Solar, facing = root + V3(-side * 60f, 20f, -90f)) { u, v ->
            root + V3((u * 2 - 1) * wide * 0.97f, low + up * 1.27f * v, (u * 2 - 1) * wide * 0.25f)
          }
        }
        tube(1, 0.06f, Surface.PlateWhite, 6) { root + V3(0f, up * (0.5f + 11.5f * it), 0.12f) }
      }
      // A pod at the near end, with a lit porthole.
      val pod = along(0f)
      ball(pod, V3(1.7f, 1.3f, 1.3f), Surface.PlateWhite, 12)
      tube(24, 0.07f, Surface.Rust, 7) { pod + V3(-side * 0.6f, 1.24f * cos(it * TURN), 1.24f * sin(it * TURN)) }
      ball(pod + V3(-side * 0.35f, 0.25f, -1.16f), V3(0.24f, 0.24f, 0.12f), Surface.WarmLight, 8, 0.9f)
    }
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
