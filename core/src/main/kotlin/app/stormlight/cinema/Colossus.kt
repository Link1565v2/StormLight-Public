package app.stormlight.cinema

import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.sin

private val AMBER = V3(1f, 0.70f, 0.42f)
private val DAY = V3(1f, 0.90f, 0.78f)

/** The largest screen of all, at the end of a canyon: walls of timber in long layers, worn into waves, with light between them. */
object Colossus :
    Hall(
        screenY = 11.4f,
        maxWidth = 34f,
        maxHeight = 19f,
        halfWidth = 19.5f,
        carpet = Surface.Acoustic,
        arms = Surface.SeatFrame,
        fabric = Surface.Rust,
        seatsTo = 14.6f,
        rowCount = 12,
        firstRow = -13f,
        rise = 0.66f,
        viewerRows = listOf(2, 6, 10),
        maxRadius = 42f,
    ) {
  private const val HEIGHT = 23f
  private const val LAYERS = 14

  override fun build(viewer: Int?): Scene {
    val lamps = ArrayList<Lamp>()
    return MeshBuilder()
        .apply {
          rows(viewer)
          add(interior, V3(0f, 0f, 0f))
          lamps += lights
          lamps += stepLamps(AMBER * 0.6f)
        }
        .hall(lamps, DAY * 0.035f)
  }

  private val lights = ArrayList<Lamp>()

  /** Everything but the seats and their floor: the same from every seat. */
  private val interior: MeshBuilder by lazy {
    MeshBuilder().apply {
      shell()
      for (side in floatArrayOf(-1f, 1f)) canyon(side, lights)
      ceiling(lights)
      front(lights)
      shaded()
    }
  }

  private fun MeshBuilder.shell() {
    val middle = V3(0f, 7f, back / 2)
    openness = { 1f }
    wall(V3(-halfWidth, 0f, 0f), V3(2 * halfWidth, 0f, 0f), V3(0f, HEIGHT, 0f), Surface.Mask, middle, 1.6f)
    wall(V3(-halfWidth, HEIGHT, 0f), V3(2 * halfWidth, 0f, 0f), V3(0f, 0f, back), Surface.Mask, middle, 1.4f)
    for (side in floatArrayOf(-1f, 1f)) {
      wall(V3(side * halfWidth, 0f, 0f), V3(0f, 0f, back), V3(0f, HEIGHT, 0f), Surface.Mask, middle, 1.2f)
    }
    wall(V3(-halfWidth, 0f, back), V3(2 * halfWidth, 0f, 0f), V3(0f, HEIGHT, 0f), Surface.Acoustic, middle, 1f)
  }

  /** How far layer [k] stands out from the wall at [z]. Neighbours follow each other, like rock worn by water. */
  private fun worn(k: Float, z: Float) = 0.95f + 0.42f * sin(z * 0.27f + k * 0.55f) + 0.24f * sin(z * 0.61f - k * 0.9f + 1.4f)

  private fun MeshBuilder.canyon(side: Float, lamps: MutableList<Lamp>) {
    val start = -3.2f
    val end = back + 0.02f
    val tall = (HEIGHT - 0.6f) / LAYERS
    for (k in 0 until LAYERS) {
      val low = 0.1f + tall * k
      // Only where it shows above the steps.
      val until = generateSequence(start) { it - 0.5f }.takeWhile { it > end && floorAt(it) < low + tall }.last().let { if (it - 0.6f < end) end else it }
      val lit = k % 3 == 1
      val gap = if (lit) 0.2f else 0.05f
      openness = { 0.45f + 0.55f * ease(0f, 1.6f, it.y - floorAt(it.z)) }
      val around = V3(side * (halfWidth + 4f), low + tall / 2, (start + until) / 2)
      // A layer with a rounded nose. The wave runs on into the next one.
      sheet(52, 6, if (k % 4 == 2) Surface.Oak else Surface.Rail, facing = V3(-side * 30f, low + tall / 2, around.z)) { u, v ->
        val z = start + (until - start) * u
        val turn = (v * 2 - 1) * PI.toFloat() / 2
        val nose = cos(turn).coerceAtLeast(0f)
        V3(side * (halfWidth - worn(k + v * 0.6f, z) * (0.35f + 0.65f * kotlin.math.sqrt(nose))), low + (tall - gap) * (0.5f + 0.5f * sin(turn)), z)
      }
      // The end that shows from the seats.
      sheet(4, 6, Surface.Rail, facing = V3(0f, low, -40f)) { u, v ->
        V3(side * (halfWidth - worn(k + v * 0.6f, start) * u * 0.98f), low + (tall - gap) * v, start + 0.02f)
      }
      if (!lit) continue
      openness = { 1f }
      val y = low + tall - gap / 2
      tube(40, 0.03f, Surface.WarmLight, 6, glow = 0.8f) {
        val z = start + (until - start) * it
        V3(side * (halfWidth - worn(k + 0.6f, z) * 0.55f), y, z)
      }
      val count = (abs(until - start) / 2.6f).toInt().coerceAtLeast(1)
      for (i in 0 until count) {
        val z = start + (until - start) * (i + 0.5f) / count
        lamps += Lamp(V3(side * (halfWidth - worn(k.toFloat(), z) - 0.45f), y, z), AMBER * 0.60f, 1.3f)
      }
    }
  }

  /** Long timber fins that fan out from above the screen and arch from wall to wall. */
  private fun MeshBuilder.ceiling(lamps: MutableList<Lamp>) {
    openness = { 1f }
    for (i in -7..7) {
      val spread = i / 7f
      pillow(V3(0f, 0f, 0f), V3(0.07f, 0.42f, 1f), 0.03f, if (i % 2 == 0) Surface.Rail else Surface.Oak, 1, Triple(0, 1, 18)) {
        val t = (it.z + 1) / 2 // From the back to the front.
        val x = spread * (17.2f - 4.6f * t)
        V3(x + it.x, HEIGHT - 0.7f - 1.5f * spread * spread - 0.9f * sin(t * PI.toFloat()) * (1 - spread * spread) + it.y, back + 0.4f + (-4f - back - 0.4f) * t)
      }
    }
    for (row in 0..5) for (j in -3..3) {
      val z = -6.5f - row * 4.3f
      val t = (z - back) / (-4f - back)
      val x = (j * 2 + 1) / 14f * (17.2f - 4.6f * t)
      val at = V3(x, HEIGHT - 0.32f, z)
      lathe(at, listOf(0f to 0f, 0.13f to 0f), Surface.WarmLight, 12, 0.8f)
      lathe(at, listOf(0.13f to 0.01f, 0.15f to -0.05f, 0.18f to 0.3f), Surface.Metal, 12)
      if (j % 2 == 0) lamps += Lamp(at - V3(0f, 0.3f, 0f), DAY * 0.75f, 11f, V3(0f, -1f, 0f), 0.985f, 0.88f)
      if (j == 0) lamps += Lamp(V3(0f, HEIGHT - 4f, z), DAY * 0.13f, 6f)
    }
  }

  /** Terraces of dark timber under the screen, with a line of light in each. */
  private fun MeshBuilder.front(lamps: MutableList<Lamp>) {
    openness = { 1f }
    for (step in 0..2) {
      val line: (Float) -> Float = { -4.6f - 0.75f * (2 - step) - 1.4f * cos(it * PI.toFloat() / 2) + 0.75f }
      val low = step * 0.3f
      sheet(56, 3, Surface.SeatFrame, facing = V3(0f, 1f, -40f)) { u, v ->
        val x = u * 2 - 1
        V3(x * (halfWidth - 1.6f), low + 0.3f * v, line(x))
      }
      sheet(56, 3, Surface.Plank, facing = V3(0f, 40f, -5f)) { u, v ->
        val x = u * 2 - 1
        V3(x * (halfWidth - 1.6f), low + 0.3f, line(x) + (if (step == 2) 3.2f else 0.75f) * v)
      }
      tube(56, 0.018f, Surface.WarmLight, 6, glow = 0.6f) { val x = it * 2 - 1; V3(x * (halfWidth - 1.7f), low + 0.22f, line(x) - 0.02f) }
    }
    for (i in -4..4) lamps += Lamp(V3(i * 4f, 0.5f, -7.8f), AMBER * 0.4f, 1.1f)
    for (side in floatArrayOf(-1f, 1f)) {
      pillow(V3(side * (halfWidth - 0.75f), 3f, -3.0f), V3(0.3f, 0.11f, 0.03f), 0.025f, Surface.GreenLight, 2, glow = 0.4f)
    }
  }
}
