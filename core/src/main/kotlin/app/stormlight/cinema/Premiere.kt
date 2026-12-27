package app.stormlight.cinema

import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.max
import kotlin.math.sin

private val COPPER = V3(1f, 0.62f, 0.34f)
private val PALE = V3(1f, 0.86f, 0.70f)
private const val TURN = 2 * PI.toFloat()

/** A new, dark cinema: walls of folded felt with a copper line of light through them, teal seats and round clouds overhead. */
object Premiere :
    Hall(
        screenY = 5.15f,
        maxWidth = 16.4f,
        maxHeight = 8.2f,
        halfWidth = 11.2f,
        carpet = Surface.Acoustic,
        arms = Surface.Trim,
        fabric = Surface.Teal,
        seatsTo = 9.6f,
        rowCount = 12,
        firstRow = -6.8f,
        rise = 0.36f,
        viewerRows = listOf(2, 6, 10),
    ) {
  private const val HEIGHT = 10.8f
  private const val BAYS = 9
  private const val TIERS = 4

  override fun build(viewer: Int?): Scene {
    val lamps = ArrayList<Lamp>()
    return MeshBuilder()
        .apply {
          rows(viewer)
          add(interior, V3(0f, 0f, 0f))
          lamps += lights
          lamps += stepLamps(COPPER * 0.55f)
        }
        .hall(lamps, PALE * 0.045f)
  }

  private val lights = ArrayList<Lamp>()

  /** Everything but the seats and their floor: the same from every seat. */
  private val interior: MeshBuilder by lazy {
    MeshBuilder().apply {
      shell()
      for (side in floatArrayOf(-1f, 1f)) folds(side, lights)
      clouds(lights)
      front(lights)
      shaded()
    }
  }

  private fun MeshBuilder.shell() {
    val middle = V3(0f, 4f, back / 2)
    openness = { 1f }
    wall(V3(-halfWidth, 0f, 0f), V3(2 * halfWidth, 0f, 0f), V3(0f, HEIGHT, 0f), Surface.Mask, middle, 1f)
    wall(V3(-halfWidth, HEIGHT, 0f), V3(2 * halfWidth, 0f, 0f), V3(0f, 0f, back), Surface.Mask, middle, 0.9f)
    // Upright felt panels across the back, with the window of the projection room.
    val panels = 11
    val wide = 2 * halfWidth / panels
    val foot = floorAt(back)
    for (i in 0 until panels) {
      val x = -halfWidth + wide * (i + 0.5f)
      val low = if (i == panels / 2) foot + 3.3f else foot
      pillow(V3(x, (low + HEIGHT) / 2, back + 0.04f), V3(wide / 2 - 0.02f, (HEIGHT - low) / 2, 0.08f), 0.05f, Surface.Acoustic, 2, Triple(3, 8, 0))
      if (i == panels / 2) {
        pillow(V3(x, foot + 1.2f, back + 0.04f), V3(wide / 2 - 0.02f, 1.2f, 0.08f), 0.05f, Surface.Acoustic, 2, Triple(3, 4, 0))
        pillow(V3(x, foot + 2.85f, back - 0.02f), V3(wide / 2, 0.45f, 0.06f), 0.02f, Surface.GlossBlack, 1)
      }
    }
  }

  /** A corner of the folded wall. The rows of folds climb with the seats, and level out under the ceiling. */
  private fun corner(side: Float, along: Float, tier: Float, out: Float): V3 {
    val z = -1.6f + (back + 1.6f) * along
    val low = floorAt(z) + 0.9f
    return V3(side * (halfWidth - out), low + (HEIGHT - low) * tier, z)
  }

  /** Low pyramids of felt, each with its tip somewhere else, so that every face catches the light differently. */
  private fun MeshBuilder.folds(side: Float, lamps: MutableList<Lamp>) {
    val room = V3(0f, 5f, back / 2)
    openness = { 0.4f + 0.6f * ease(0f, 1.4f, it.y - floorAt(it.z)) }
    for (bay in 0 until BAYS) for (tier in 0 until TIERS) {
      // Every other corner is pushed out, which folds the whole wall like paper.
      fun spot(b: Int, t: Int) =
          corner(side, b / BAYS.toFloat(), t / TIERS.toFloat(), if (t == 1) 0.05f else if ((b + t) % 2 == 0) 0.10f else 0.34f)
      val corners = listOf(spot(bay, tier), spot(bay + 1, tier), spot(bay + 1, tier + 1), spot(bay, tier + 1))
      val shift = sin(bay * 2.3f + tier * 4.1f + side)
      val tip =
          corner(side, (bay + 0.5f + 0.24f * shift) / BAYS, (tier + 0.5f + 0.2f * cos(bay * 3.7f + tier * 1.9f)) / TIERS, 0.52f + 0.16f * shift)
      for (k in 0..3) {
        val a = corners[k]
        val b = corners[(k + 1) % 4]
        sheet(5, 5, if ((bay * 3 + tier * 5 + k) % 7 == 0) Surface.Teal else Surface.Flannel.takeIf { (bay + tier * 2 + k) % 5 == 0 } ?: Surface.Suede, facing = room) { u, v ->
          val edge = a + (b - a) * u
          edge + (tip - edge) * v
        }
      }
    }
    // The plain foot of the wall, under the line of light.
    openness = { 1f }
    sheet(48, 3, Surface.Oak, facing = room) { u, v ->
      val at = corner(side, u, 0f, 0.16f)
      V3(at.x, at.y - 0.95f * (1 - v), at.z)
    }
    pillow(V3(0f, 0f, 0f), V3(0.1f, 0.03f, 1f), 0.02f, Surface.SeatFrame, 1, Triple(0, 0, 40)) {
      corner(side, (it.z + 1) / 2, 0f, 0.2f) + V3(it.x, it.y, 0f)
    }
    // One line of copper light in the deepest fold.
    tube(BAYS * 6, 0.024f, Surface.WarmLight, 6, glow = 0.9f) { corner(side, it, 1f / TIERS, 0.12f) }
    for (i in 0 until BAYS * 2) {
      lamps += Lamp(corner(side, (i + 0.5f) / (BAYS * 2), 1f / TIERS, 0.62f), COPPER * 0.62f, 0.95f)
    }
    // Hidden light at the top grazes the upper folds.
    for (i in 0 until BAYS) {
      lamps += Lamp(corner(side, (i + 0.5f) / BAYS, 0.97f, 1.05f), PALE * 1.0f, 1.7f, V3(side * 0.35f, -0.937f, 0f), 0.9f, 0.2f)
    }
  }

  /** Round felt clouds at different heights, each with a halo. */
  private fun MeshBuilder.clouds(lamps: MutableList<Lamp>) {
    openness = { 1f }
    for (row in 0..4) for (column in -2..2) {
      if ((row + column) % 2 != 0) continue
      val big = 1.35f + 0.3f * sin(row * 2.1f + column * 1.7f)
      val at = V3(column * 3.1f, HEIGHT - 1.15f + 0.3f * cos(row * 1.3f + column * 2.9f), -4.6f - row * 3.9f)
      // The underside is a shallow dish.
      lathe(at, listOf(0.09f to 0.05f, big * 0.55f to 0.03f, big - 0.05f to 0f, big to 0.04f, big to 0.12f, big - 0.06f to 0.16f, 0.2f to 0.16f), Surface.Acoustic, 40)
      tube(40, 0.018f, Surface.WarmLight, 5, glow = 0.8f) { at + V3((big + 0.012f) * cos(it * TURN), 0.08f, (big + 0.012f) * sin(it * TURN)) }
      lathe(at, listOf(0f to 0.045f, 0.09f to 0.05f), Surface.WarmLight, 12, 0.9f)
      for (k in 0..2) tube(1, 0.008f, Surface.Metal, 4) { at + V3(big * 0.6f * cos(k * TURN / 3), 0.16f + (HEIGHT - at.y - 0.16f) * it, big * 0.6f * sin(k * TURN / 3)) }
      lamps += Lamp(at + V3(0f, 0.45f, 0f), COPPER * 0.55f, 1.3f)
      lamps += Lamp(at - V3(0f, 0.05f, 0f), PALE * 0.85f, 5.5f, V3(0f, -1f, 0f), 0.98f, 0.78f)
    }
  }

  /** A low stage that mirrors the film, and tall folded wings beside the picture. */
  private fun MeshBuilder.front(lamps: MutableList<Lamp>) {
    openness = { 1f }
    val edge: (Float) -> Float = { -2.3f + 0.7f * (it / halfWidth) * (it / halfWidth) }
    sheet(48, 4, Surface.Lacquer, facing = V3(0f, 9f, 0f)) { u, v ->
      val x = (u * 2 - 1) * (halfWidth - 0.02f)
      V3(x, 0.32f, edge(x) * v)
    }
    sheet(48, 3, Surface.SeatFrame, facing = V3(0f, 0.2f, -30f)) { u, v ->
      val x = (u * 2 - 1) * (halfWidth - 0.02f)
      V3(x, 0.32f * v, edge(x) + 0.08f * (1 - v))
    }
    tube(48, 0.014f, Surface.WarmLight, 6, glow = 0.7f) { val x = (it * 2 - 1) * (halfWidth - 0.1f); V3(x, 0.27f, edge(x) - 0.005f) }
    for (i in -4..4) lamps += Lamp(V3(i * 2.4f, 0.2f, edge(i * 2.4f) - 0.3f), COPPER * 0.35f, 0.6f)
    for (side in floatArrayOf(-1f, 1f)) {
      for (k in 0..2) {
        val near = halfWidth - 0.35f - k * 0.62f
        sheet(3, 24, Surface.Suede, facing = V3(0f, 5f, -12f)) { u, v ->
          val fold = max(0f, 1 - kotlin.math.abs(u * 2 - 1))
          V3(side * (near - 0.62f * u), 0.32f + (HEIGHT - 0.32f) * v, -0.35f - 0.34f * fold - 0.22f * (2 - k))
        }
      }
      pillow(V3(side * (halfWidth - 0.6f), 3.2f, -1.45f), V3(0.24f, 0.09f, 0.03f), 0.025f, Surface.GreenLight, 2, glow = 0.4f)
      lamps += Lamp(V3(side * (halfWidth - 1.3f), 0.6f, -1.6f), COPPER * 1.2f, 1.8f, V3(0f, 0.95f, 0.31f), 0.9f, 0.3f)
    }
  }
}
