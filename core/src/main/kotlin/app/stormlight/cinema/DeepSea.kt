package app.stormlight.cinema

import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.max
import kotlin.math.min
import kotlin.math.pow
import kotlin.math.sin
import kotlin.math.sqrt

private const val TURN = 2 * PI.toFloat()
private const val QUARTER = PI.toFloat() / 2
private val WARM = V3(1f, 0.66f, 0.36f)

/** A private screening room on the sea floor: a vault of glass on bronze ribs, with a city glowing in the water outside. */
object DeepSea : Venue(2.65f, -0.3f, 7.4f, 3.35f, menuLift = 0.14f) {
  /** Half the width of the vault, where its glass starts, and how high it is. */
  private const val HALF = 6.4f
  private const val SILL = 0.5f
  private const val HEIGHT = 6.7f
  private const val BACK = -13.2f
  /** From here on the vault turns into half a dome. */
  private const val BEND = -0.6f
  /** Less than 1 makes the vault fuller than an ellipse. */
  private const val FULL = 0.86f

  /** The width of the platforms, from the middle. */
  private const val STEP = 4.75f

  private class Row(val z: Float, val y: Float, val across: List<Float>)

  private val rows =
      listOf(
          Row(-5.6f, 0f, listOf(-1.7f, 0f, 1.7f)),
          Row(-8.0f, 0.32f, listOf(-3.4f, -1.7f, 0f, 1.7f, 3.4f)),
          Row(-10.4f, 0.64f, listOf(-1.7f, 0f, 1.7f)),
      )

  override val chairs = rows.flatMap { row -> row.across.map { V3(it, row.y, row.z + it * it * 0.03f) } }
  override val presets = listOf(1, 5, 9)
  override val chairReach = 0.45f
  override val landingHeight = 0.55f

  /** On the flat timber of the chair's arm. */
  override val armrest = V3(0.45f, 0.632f, 0.08f)

  override fun chairYaw(index: Int) = chairs.getOrNull(index)?.let { facing(it) * PI.toFloat() / 180 } ?: 0f

  /** Bright bronze and lit glass stay lit a little during a film; the water outside goes by the same number. */
  override fun build(viewer: Int?): Scene {
    val lamps = ArrayList<Lamp>()
    // What comes down through the water, faint and from everywhere at once.
    lamps += sun(V3(0.10f, 1f, 0.12f), V3(0.10f, 0.26f, 0.29f) * 0.62f, size = 170f)
    val lit =
        MeshBuilder()
            .apply {
              floor(lamps)
              sill(lamps)
              unshaded { frame() }
              back(lamps)
              seats()
              plinth(lamps)
              telescope(V3(-5.0f, 0f, -1.9f))
              telegraph(V3(5.15f, 0f, -2.1f))
            }
            .lit(lamps, V3(0.018f, 0.032f, 0.036f), within = 20f, near = 1f)
    return Scene(lit.mesh, lamps, lit.ambient, unseen = glass(), water = water)
  }

  /** The same from every chair, and it takes a moment. */
  private val water by lazy { DeepSeaCity.build() }

  // ---- The vault ----

  /** How wide and how high the vault is at [up], 0 at the foot of the glass and 1 along the top. */
  private fun wide(up: Float, out: Float = 0f) = (HALF + out) * cos(up * QUARTER).coerceAtLeast(0f).pow(FULL)

  private fun high(up: Float, out: Float = 0f) = SILL + (HEIGHT - SILL + out) * sin(up * QUARTER).coerceAtLeast(0f).pow(FULL)

  /**
   * A spot on the glass. [along] follows its foot: from the back on the left (-1.x) round the front and to the back on
   * the right. Between -1 and 1 it is the angle in the dome, in quarter turns from straight ahead; beyond, metres.
   */
  private fun vault(along: Float, up: Float, out: Float = 0f): V3 {
    val r = wide(up, out)
    val y = high(up, out)
    return when {
      along < -1f -> V3(-r, y, BEND + (along + 1f))
      along > 1f -> V3(r, y, BEND - (along - 1f))
      else -> V3(sin(along * QUARTER) * r, y, BEND + cos(along * QUARTER) * r)
    }
  }

  private const val LONG = BEND - BACK

  /** As far round the vault as [u], 0 to 1 from one end of its foot to the other, in even steps along the wall. */
  private fun round(u: Float): Float {
    val bend = HALF * QUARTER
    val walked = (u * 2 - 1) * (LONG + bend)
    return if (abs(walked) <= bend) walked / bend else (if (walked < 0) -1 else 1) * (1 + abs(walked) - bend)
  }

  /** Whether a wall outside, at [at] and facing [faces], turns towards anywhere in the room. */
  internal fun canBeSeen(at: V3, faces: V3): Boolean {
    for (x in floatArrayOf(-HALF, HALF)) for (y in floatArrayOf(0f, HEIGHT)) for (z in floatArrayOf(BACK, BEND + HALF)) {
      if ((V3(x, y, z) - at).dot(faces) > 0) return true
    }
    return false
  }

  /** How far [at] is outside the glass, or less than 0 within. Good enough to keep things out of the room. */
  fun outside(at: V3): Float {
    val x = if (at.z > BEND) sqrt(at.x * at.x + (at.z - BEND) * (at.z - BEND)) else abs(at.x)
    val y = max(at.y - SILL, 0f)
    // As a superellipse: 1 on the glass.
    val shape = ((x / HALF).pow(2 / FULL) + (y / (HEIGHT - SILL)).pow(2 / FULL)).pow(FULL / 2)
    val beside = (shape - 1) * min(HALF, HEIGHT - SILL)
    return max(beside, BACK - 0.5f - at.z)
  }

  /** The glass, which only thrown things notice. It is too clean to see but for its frame and the damp at its foot. */
  private fun glass(): Mesh3 =
      MeshBuilder()
          .apply {
            sheet(60, 12, Surface.Glass, around = V3(0f, 0f, -4f)) { u, v -> vault(round(u), v) }
          }
          .build(emptyList(), V3(0f, 0f, 0f))

  /** Bronze ribs with rivets, bars along them, and a heavier spine along the top. */
  private fun MeshBuilder.frame() {
    openness = { 1f }
    val straight = 6
    /** A rib from [from] up to the spine: a bar with a flat face, thicker towards its foot. */
    fun rib(along: Float, thick: Float, top: Float) {
      val side = (vault(along + if (abs(along) >= 1f) 0.05f else 0.02f, 0.3f) - vault(along, 0.3f)).normalized()
      fun at(up: Float, out: Float) = vault(along, up.coerceIn(0f, 1f), -out)
      sheet(1, 16, Surface.Bronze, facing = V3(0f, 1.4f, -5f)) { u, v -> at(v * top, 0.15f) + side * ((u * 2 - 1) * thick) }
      for (face in floatArrayOf(-1f, 1f)) {
        sheet(1, 16, Surface.Bronze, facing = V3(0f, 1.4f, -5f) + side * (face * 200f)) { u, v -> at(v * top, 0.15f - 0.19f * u) + side * (face * thick) }
      }
      // Rivets, down either edge, where they are close enough to see.
      for (k in 0..11) for (edge in floatArrayOf(-0.62f, 0.62f)) {
        val up = 0.03f + 0.040f * k
        val a = at(up, 0.15f) + side * (edge * thick)
        val inwards = (at(up, 0.3f) - at(up, 0.15f)).normalized()
        stud(a, inwards, 0.014f)
      }
      // A cast foot on the sill, let into it.
      pillow(V3(0f, -0.01f, 0f), V3(thick * 1.7f, 0.11f, 0.15f), 0.03f, Surface.Bronze, 1) {
        val foot = at(0f, 0.10f)
        val inwards = V3(at(0f, 0.3f).x - at(0f, 0f).x, 0f, at(0f, 0.3f).z - at(0f, 0f).z).normalized()
        V3(foot.x, SILL + 0.10f, foot.z) + side * it.x + inwards * it.z + V3(0f, it.y, 0f)
      }
    }
    for (side in floatArrayOf(-1f, 1f)) for (k in 0 until straight) rib(side * (1.0001f + LONG * k / straight), 0.075f, 1f)
    for (k in 1 until 8) rib(-1f + k / 4f, 0.058f, 0.93f)
    // Bars along the glass.
    for (up in floatArrayOf(0.27f, 0.55f)) {
      tube(72, 0.038f, Surface.Bronze, 6) { vault(round(it), up, -0.06f) }
    }
    // The spine, with a line of warm light under it, ending in a boss where the ribs of the dome meet.
    pillow(V3(0f, HEIGHT - 0.12f, (BACK + BEND) / 2), V3(0.20f, 0.11f, LONG / 2), 0.05f, Surface.Bronze, 2, Triple(0, 0, 12))
    pillow(V3(0f, HEIGHT - 0.25f, (BACK + BEND) / 2), V3(0.055f, 0.03f, LONG / 2 - 0.3f), 0.02f, Surface.WarmLight, 1, Triple(0, 0, 8), glow = 0.34f)
    lathe(V3(0f, HEIGHT - 0.46f, BEND), listOf(0f to 0f, 0.16f to 0.02f, 0.30f to 0.10f, 0.62f to 0.20f, 0.78f to 0.34f, 0.80f to 0.44f), Surface.Bronze, 32)
    ball(V3(0f, HEIGHT - 0.49f, BEND), V3(0.10f, 0.08f, 0.10f), Surface.WarmLight, 7, 0.5f)
  }

  /** The head of a rivet. */
  private fun MeshBuilder.stud(at: V3, way: V3, r: Float) {
    val right = way.cross(if (abs(way.y) > 0.9f) V3(1f, 0f, 0f) else V3(0f, 1f, 0f)).normalized()
    val up = right.cross(way)
    sheet(5, 1, Surface.Bronze, facing = at + way * 5f) { u, v ->
      val a = u * TURN
      val s = v.coerceIn(0f, 1f)
      at + (right * cos(a) + up * sin(a)) * (r * s) + way * (r * 0.7f * sqrt((1 - s * s).coerceAtLeast(0f)))
    }
  }

  /** The low stone wall the glass stands on, with a bronze cap, and a lamp at the foot of every rib. */
  private fun MeshBuilder.sill(lamps: MutableList<Lamp>) {
    openness = { 1f }
    fun foot(along: Float, y: Float, out: Float) = vault(along, 0f, out).let { V3(it.x, y, it.z) }
    fun at(u: Float, y: Float, out: Float) = foot(round(u), y, out)
    val inside = V3(0f, 0.3f, -5f)
    sheet(120, 3, Surface.Slate, facing = inside) { u, v -> at(u, 0.06f + (SILL - 0.12f) * v, -0.30f) }
    sheet(120, 1, Surface.Bronze, facing = inside) { u, v -> at(u, 0.07f * v, -0.33f) }
    sheet(120, 1, Surface.Bronze, facing = V3(0f, 90f, -5f)) { u, v -> at(u, 0.07f, -0.33f + 0.03f * v) }
    sheet(120, 1, Surface.Bronze, facing = inside) { u, v -> at(u, SILL - 0.06f + 0.06f * v, -0.35f) }
    sheet(120, 1, Surface.Bronze, facing = V3(0f, -90f, -5f)) { u, v -> at(u, SILL - 0.06f, -0.35f + 0.05f * v) }
    sheet(120, 2, Surface.Slate, facing = V3(0f, 90f, -5f)) { u, v -> at(u, SILL, -0.35f + 0.43f * v) }
    // The outside of it, down to the rock.
    sheet(60, 2, Surface.Slate, around = V3(0f, 0f, -5f)) { u, v -> at(u, SILL - 2.6f * v, 0.08f) }
    // Shell-shaped lamps between the ribs, which shine up the wall.
    for (side in floatArrayOf(-1f, 1f)) for (k in 0 until 6) {
      val along = side * (1f + LONG * (k + 0.5f) / 6)
      shell(foot(along, 0.21f, -0.33f), V3(-side, 0f, 0f), 0.13f)
      lamps += Lamp(V3(side * (HALF - 0.62f), 0.50f, BEND - (abs(along) - 1f)), WARM * 1.25f, 0.62f)
    }
    for (angle in floatArrayOf(-0.625f, 0.625f, -0.875f, 0.875f)) {
      val way = V3(-sin(angle * QUARTER), 0f, -cos(angle * QUARTER))
      shell(foot(angle, 0.21f, -0.33f), way, 0.13f)
      val lamp = vault(angle, 0f, -0.62f)
      lamps += Lamp(V3(lamp.x, 0.5f, lamp.z), WARM * 0.8f, 0.55f)
    }
  }

  /** A small lamp behind a ribbed fan of bronze: light comes out over its top. */
  private fun MeshBuilder.shell(at: V3, way: V3, size: Float) {
    val right = V3(way.z, 0f, -way.x)
    sheet(20, 2, Surface.Bronze, facing = at + way * 9f) { u, v ->
      val turn = (u * 2 - 1) * 1.45f
      val r = size * v * (1 + 0.06f * abs(cos(turn * 5)))
      at + right * (sin(turn) * r) + V3(0f, cos(turn) * r - size * 0.35f, 0f) + way * (0.045f + 0.035f * v * v + 0.008f * abs(cos(turn * 5)) * v)
    }
    sheet(16, 1, Surface.WarmLight, facing = at + V3(0f, 9f, 0f), glow = 0.8f) { u, v ->
      val turn = (u * 2 - 1) * 1.2f
      at + right * (sin(turn) * size * 0.93f) + V3(0f, cos(turn) * size * 0.93f - size * 0.35f, 0f) + way * (0.008f + 0.055f * v)
    }
  }

  /** Condensation at the foot of the panes, thinning out as it goes up. Drawn with the water. */
  internal fun dew(shape: SeaShape) {
    val columns = 150
    val long = 2 * LONG + PI.toFloat() * HALF
    shape.sheet(columns, 2, SeaShape.WHITE, Sea.Part.Dew, facing = V3(0f, 1f, -5f), uv = { u, v -> kotlin.math.floor(u * columns + 0.5f) / columns * (long / 0.034f) to v * 14f }) { u, v ->
      vault(round(u), 0.003f + 0.036f * v, -0.012f)
    }
  }

  /** The glass itself, where it shows: a faint shine beside the ribs, strongest where the vault curves over. */
  internal fun sheen(shape: SeaShape) {
    // None by the screen.
    for (side in floatArrayOf(-1f, 1f)) for (k in 0 until 6) {
      val along = side * (1.0001f + LONG * k / 6)
      shape.sheet(2, 12, SeaShape.WHITE, Sea.Part.Sheen, facing = V3(0f, 1f, -5f), uv = { u, v -> u * 2 - 1 to 0.25f + 0.75f * sin(v * PI.toFloat()) }) { u, v ->
        vault(along + side * (0.12f + (0.22f + 0.10f * (k % 3)) * u), 0.06f + 0.84f * v, -0.01f)
      }
    }
  }

  // ---- Floor and steps ----

  private fun MeshBuilder.floor(lamps: MutableList<Lamp>) {
    openness = { 1f }
    val up = V3(0f, 90f, -5f)
    val edge = rows[1].z + 1.15f
    // Carpet in the middle, stone round it.
    wall(V3(-STEP, 0f, edge), V3(2 * STEP, 0f, 0f), V3(0f, 0f, -1.25f - edge), Surface.Scallop, up, 0.3f)
    // The bronze line between them is in their patterns (theatreLighting.glsl): a real one is so thin from a seat that it
    // flickers. It is where these numbers put the edge.
    for (side in floatArrayOf(-1f, 1f)) wall(V3(side * STEP, 0f, BACK), V3(side * (HALF - 0.3f - STEP), 0f, 0f), V3(0f, 0f, BEND - BACK), Surface.Slate, up, 0.4f)
    wall(V3(-STEP, 0f, -1.25f), V3(2 * STEP, 0f, 0f), V3(0f, 0f, BEND + 1.25f), Surface.Slate, up, 0.4f)
    sheet(40, 10, Surface.Slate, facing = up) { u, v ->
      val a = (u - 0.5f) * PI.toFloat()
      V3(sin(a) * (HALF - 0.3f) * v, 0f, BEND + cos(a) * (HALF - 0.3f) * v)
    }
    for (i in 1..2) {
      val row = rows[i]
      val front = row.z + 1.15f
      val end = if (i == 2) BACK else rows[2].z + 1.15f
      val under = rows[i - 1].y
      wall(V3(-STEP, row.y, front), V3(2 * STEP, 0f, 0f), V3(0f, 0f, end - front), Surface.Scallop, up, 0.3f)
      wall(V3(-STEP, under, front), V3(2 * STEP, 0f, 0f), V3(0f, row.y - under - 0.05f, 0f), Surface.Wood, V3(0f, 0.2f, 60f), 0.3f)
      for (side in floatArrayOf(-1f, 1f)) wall(V3(side * STEP, 0f, front), V3(0f, 0f, end - front), V3(0f, row.y - 0.05f, 0f), Surface.Wood, V3(side * 90f, 0f, row.z), 0.35f)
      // A bronze nosing, and a line of light under it.
      pillow(V3(0f, row.y - 0.017f, front), V3(STEP + 0.02f, 0.031f, 0.028f), 0.012f, Surface.Bronze, 1, Triple(20, 0, 0))
      for (side in floatArrayOf(-1f, 1f)) pillow(V3(side * STEP, row.y - 0.017f, (front + end) / 2), V3(0.028f, 0.031f, abs(front - end) / 2), 0.012f, Surface.Bronze, 1, Triple(0, 0, 8))
      tube(24, 0.010f, Surface.WarmLight, 6, glow = 0.55f) { V3((it * 2 - 1) * (STEP - 0.05f), row.y - 0.062f, front + 0.012f) }
      for (x in floatArrayOf(-3.6f, -1.2f, 1.2f, 3.6f)) lamps += Lamp(V3(x, row.y - 0.09f, front + 0.26f), WARM * 0.62f, 0.42f)
      // Shallow steps up either side of the platform.
      for (side in floatArrayOf(-1f, 1f)) {
        val x = side * (STEP + 0.24f)
        for (k in 0 until i * 2) {
          val high = 0.16f * (i * 2 - k) - 0.16f
          if (high <= 0f) continue
          pillow(V3(x + side * 0.0f, high / 2, front - 0.75f + 0.30f * k), V3(0.22f, high / 2, 0.15f), 0.012f, Surface.Slate, 1)
        }
      }
    }
  }

  /** What the screen stands on. */
  private fun MeshBuilder.plinth(lamps: MutableList<Lamp>) {
    openness = { 1f }
    val z = -0.02f
    for ((k, half) in floatArrayOf(4.75f, 4.55f).withIndex()) {
      pillow(V3(0f, 0.09f + 0.18f * k, z), V3(half, 0.09f, 0.52f - 0.10f * k), 0.02f, Surface.Slate, 2, Triple(24, 0, 2))
      // Thick enough to stay steady in a headset from the back row, but too thin for the stone to hold its shadow.
      // It stands well clear of the stone: surfaces a few millimetres apart flicker.
      unshaded {
        pillow(V3(0f, 0.161f + 0.18f * k, z - 0.52f + 0.10f * k), V3(half + 0.016f, 0.032f, 0.016f), 0.008f, Surface.Bronze, 1, Triple(20, 0, 0))
        for (side in floatArrayOf(-1f, 1f)) pillow(V3(side * half, 0.161f + 0.18f * k, z), V3(0.016f, 0.032f, 0.52f - 0.10f * k), 0.008f, Surface.Bronze, 1)
      }
    }
    for (side in floatArrayOf(-1f, 1f)) for (k in 0..2) lamps += Lamp(V3(side * (1f + 1.6f * k), 0.12f, -0.85f), WARM * 0.22f, 0.5f)
  }

  // ---- Seats ----

  private fun MeshBuilder.seats() {
    for (i in chairs.indices) add(chair, chairs[i], chairYaw(i))
    // A small table between every two, for a glass or a cup.
    for (row in rows) for ((a, b) in row.across.zipWithNext()) {
      val x = (a + b) / 2
      add(table, V3(x, row.y, row.z + x * x * 0.03f + 0.14f))
    }
  }

  /** A deep club chair: a round, channelled back that runs into wide arms with flat timber tops, on a bronze foot. */
  private val chair by lazy {
    MeshBuilder().apply {
      val cloth = Surface.Velvet
      openness = { 0.35f + 0.65f * ease(0.02f, 0.6f, it.y) }
      lathe(V3(0f, 0f, -0.02f), listOf(0.40f to 0f, 0.41f to 0.05f, 0.38f to 0.07f), Surface.Bronze, 28)
      /** Round the shell from the front of the left arm, behind, and to the front of the right one. */
      fun round(u: Float, out: Float): V3 {
        val turn = (u * 2 - 1) * 1f
        val straight = 0.62f
        return if (abs(turn) > straight) {
          val t = (abs(turn) - straight) / (1 - straight)
          V3((if (turn < 0) -1 else 1) * out, 0f, -0.06f + 0.46f * t)
        } else {
          val a = turn / straight * QUARTER
          V3(sin(a) * out, 0f, -0.06f - cos(a) * out * 0.92f)
        }
      }
      fun top(u: Float) = 0.605f + 0.43f * ease(0.36f, 0.86f, 1 - abs(u * 2 - 1).let { it / 0.80f }.coerceIn(0f, 1f) * 0.86f)
      // The outside is smooth, the inside has upright channels.
      sheet(36, 4, cloth, around = V3(0f, 0.4f, 0.1f)) { u, v -> round(u, 0.54f - 0.015f * v).let { V3(it.x, 0.07f + (top(u) - 0.07f) * v, it.z - 0.10f * v * v * ease(0.60f, 1.05f, top(u))) } }
      val folds = 17
      sheet(folds * 4, 4, cloth, facing = V3(0f, 0.8f, 0.25f)) { u, v ->
        val channel = abs(sin(u * folds * PI.toFloat())).pow(0.6f)
        round(u, 0.395f - 0.032f * channel).let { V3(it.x, 0.34f + (top(u) - 0.34f) * v, it.z - 0.10f * v * v * ease(0.60f, 1.05f, top(u))) }
      }
      // The roll along the top of the back, between the arms.
      sheet(32, 5, cloth, facing = V3(0f, 9f, 0f)) { u, v ->
        // It sinks into the arms, whose timber starts there.
        val along = 0.5f + (u - 0.5f) * 0.68f
        val thick = 0.045f * ease(0f, 0.16f, 0.5f - abs(u - 0.5f))
        val a = v * PI.toFloat()
        round(along, 0.460f - 0.078f * cos(a)).let { V3(it.x, top(along) + thick * sin(a), it.z - 0.10f * ease(0.60f, 1.05f, top(along))) }
      }
      for (side in floatArrayOf(-1f, 1f)) {
        // The front of the arm, and its walnut top.
        pillow(V3(side * 0.462f, 0.335f, 0.40f), V3(0.080f, 0.265f, 0.022f), 0.02f, cloth, 1, Triple(0, 2, 0))
        openness = { 1f }
        pillow(V3(side * 0.462f, 0.612f, 0.115f), V3(0.104f, 0.020f, 0.330f), 0.016f, Surface.Rail, 2, Triple(0, 0, 3))
        tube(8, 0.007f, Surface.Bronze, 5) { V3(side * (0.462f + 0.105f * (it * 2 - 1)), 0.612f, 0.4465f) }
        openness = { 0.35f + 0.65f * ease(0.02f, 0.6f, it.y) }
      }
      // A thick cushion, domed, with a rounded front.
      pillow(V3(0f, 0.27f, 0.06f), V3(0.355f, 0.10f, 0.385f), 0.05f, cloth, 1)
      pillow(V3(0f, 0.415f, 0.075f), V3(0.350f, 0.072f, 0.375f), 0.068f, cloth, 2, Triple(4, 0, 4)) {
        val bulge = (1 - (it.x / 0.36f).pow(2)).coerceAtLeast(0f) * (1 - ((it.z - 0.075f) / 0.38f).pow(2)).coerceAtLeast(0f)
        if (it.y > 0.415f) it + V3(0f, 0.032f * bulge, 0f) else it
      }
    }
  }

  private val table by lazy {
    MeshBuilder().apply {
      openness = { 0.45f + 0.55f * ease(0f, 0.5f, it.y) }
      lathe(V3(0f, 0f, 0f), listOf(0.15f to 0f, 0.145f to 0.018f, 0.03f to 0.04f, 0.022f to 0.10f, 0.022f to 0.44f, 0.05f to 0.475f, 0.165f to 0.485f), Surface.Bronze, 14)
      openness = { 1f }
      lathe(V3(0f, 0f, 0f), listOf(0.165f to 0.485f, 0.172f to 0.490f, 0.172f to 0.503f, 0.160f to 0.507f), Surface.Bronze, 22)
      /** Flat and facing up. A lathe can't tell which way a flat disc faces, and one facing down is lit as a black one. */
      fun disc(at: V3, r: Float, surface: Surface, columns: Int) =
          sheet(columns, 1, surface, facing = at + V3(0f, 9f, 0f)) { u, v -> at + V3(cos(u * TURN) * r * v, 0f, sin(u * TURN) * r * v) }
      disc(V3(0f, 0.5065f, 0f), 0.160f, Surface.Slate, 22)
      // A leather coaster.
      lathe(V3(0.055f, 0.5065f, 0.02f), listOf(0.049f to 0f, 0.048f to 0.008f), Surface.Leather, 18)
      disc(V3(0.055f, 0.5145f, 0.02f), 0.048f, Surface.Leather, 18)
    }
  }

  // ---- The wall at the back ----

  private fun MeshBuilder.back(lamps: MutableList<Lamp>) {
    openness = { 1f }
    val room = V3(0f, 2f, 0f)
    /** On the wall, [across] from -1 to 1 of its width at that height, and [out] of it. */
    fun edge(y: Float): Float {
      if (y <= SILL) return HALF
      val s = ((y - SILL) / (HEIGHT - SILL)).coerceIn(0f, 1f).pow(1 / FULL)
      return HALF * sqrt((1 - s * s).coerceAtLeast(0f)).pow(FULL)
    }
    val foot = rows[2].y
    // Walnut with its grain upright, in bays between bronze lines that fan out from the door.
    sheet(48, 26, Surface.Wood, facing = room) { u, v ->
      val y = HEIGHT * v.coerceIn(0f, 1f)
      V3((u * 2 - 1) * edge(y), y, BACK)
    }
    // The strips are too thin for the wall to hold their shadows.
    unshaded { strips(::edge) }
    // A round-topped door with a porthole.
    val door = V3(0f, foot, BACK + 0.03f)
    val wide = 0.62f
    val spring = 1.62f
    fun arch(u: Float, r: Float, out: Float): V3 {
      // Up the left side, over the top and down the right.
      val t = u.coerceIn(0f, 1f) * 3
      return when {
        t < 1f -> door + V3(-r, spring * t, out)
        t < 2f -> ((t - 1) * PI.toFloat()).let { door + V3(-cos(it) * r, spring + sin(it) * r, out) }
        else -> door + V3(r, spring * (3 - t), out)
      }
    }
    sheet(48, 5, Surface.Slate, facing = room) { u, v ->
      val p = arch(u, wide, 0.02f)
      V3(p.x * v, p.y, p.z)
    }
    for ((r, thick) in listOf(wide + 0.05f to 0.052f, wide + 0.18f to 0.026f)) tube(42, thick, Surface.Bronze, 6) { arch(it, r, 0.02f) }
    val port = door + V3(0f, spring - 0.02f, 0.045f)
    sheet(28, 3, Surface.GlossBlack, facing = room) { u, v -> port + V3(cos(u * TURN), sin(u * TURN), 0f) * (0.20f * v) }
    tube(32, 0.036f, Surface.Bronze, 8) { port + V3(cos(it * TURN) * 0.225f, sin(it * TURN) * 0.225f, 0.01f) }
    for (k in 0 until 8) stud(port + V3(cos((k + 0.5f) * TURN / 8) * 0.225f, sin((k + 0.5f) * TURN / 8) * 0.225f, 0.044f), V3(0f, 0f, 1f), 0.011f)
    // Handle and hinges.
    tube(8, 0.014f, Surface.Bronze, 7) { door + V3(0.44f, 0.86f + 0.34f * it, 0.05f + 0.05f * sin(it * PI.toFloat()).coerceAtLeast(0f).pow(0.4f)) }
    for (y in floatArrayOf(0.35f, 1.35f)) pillow(door + V3(-0.50f, y, 0.045f), V3(0.10f, 0.035f, 0.012f), 0.008f, Surface.Bronze, 1)
    // A fan of bronze rays over it, like light coming down through water.
    unshaded {
      for (k in -4..4) {
        val a = k * 0.27f
        tube(1, 0.013f, Surface.Bronze, 6) { door + V3(sin(a), cos(a), 0f) * (1.02f + (0.95f - 0.055f * abs(k)) * it) + V3(0f, spring - 0.12f, 0.004f) }
      }
    }
    gauge(V3(1.62f, foot + 1.42f, BACK + 0.03f))
    // Upright lamps of ribbed glass on either side.
    for (side in floatArrayOf(-1f, 1f)) for (x in floatArrayOf(2.30f, 4.35f)) {
      val at = V3(side * x, foot + 1.95f, BACK + 0.10f)
      vase(at - V3(0f, 0.30f, 0f), listOf(0.015f to 0f, 0.05f to 0.06f, 0.075f to 0.25f, 0.085f to 0.50f, 0.07f to 0.60f), Surface.WarmLight, 16, glow = 0.42f)
      for (k in 0 until 6) tube(4, 0.007f, Surface.Bronze, 4) { t -> (k * TURN / 6).let { a -> at + V3(cos(a), 0f, sin(a)) * (0.055f + 0.036f * t) + V3(0f, -0.26f + 0.54f * t, 0f) } }
      lathe(at - V3(0f, 0.40f, 0f), listOf(0.012f to 0f, 0.045f to 0.05f, 0.055f to 0.11f), Surface.Bronze, 16)
      pillow(at + V3(0f, -0.05f, -0.088f), V3(0.075f, 0.40f, 0.014f), 0.01f, Surface.Bronze, 1)
      lamps += Lamp(at + V3(0f, 0.10f, 0.30f), WARM * 2.1f, 0.72f)
    }
    // A pair of shaded lamps over the seats, on the spine, shining down.
    for (row in rows) lamps += Lamp(V3(0f, HEIGHT - 0.45f, row.z + 0.4f), WARM * 0.85f, 3.4f, V3(0f, -1f, 0f), 0.90f, 0.55f)
  }

  /** Bronze strips that part the wall into bays. [edge] is half its width at a height. */
  private fun MeshBuilder.strips(edge: (Float) -> Float) {
    for (k in -4..4) {
      if (k == 0) continue
      val x = k * 1.32f + (if (k > 0) 0.10f else -0.10f)
      if (abs(x) > HALF - 0.4f) continue
      var top = HEIGHT
      while (edge(top) < abs(x) + 0.12f) top -= 0.05f
      pillow(V3(x, (top + 0.02f) / 2, BACK + 0.02f), V3(0.022f, top / 2 - 0.02f, 0.02f), 0.008f, Surface.Bronze, 1, Triple(0, 8, 0))
    }
    for (y in floatArrayOf(1.55f, 4.15f)) for (side in floatArrayOf(-1f, 1f)) {
      val end = edge(y + 0.1f) - 0.08f
      val start = if (y < 2f) 1.10f else 0f
      pillow(V3(side * (start + end) / 2, y, BACK + 0.018f), V3((end - start) / 2, 0.018f, 0.018f), 0.008f, Surface.Bronze, 1, Triple(12, 0, 0))
    }
  }

  /** A brass gauge that says how deep it is. */
  private fun MeshBuilder.gauge(at: V3) {
    val room = at + V3(0f, 0f, 9f)
    sheet(32, 2, Surface.PaintCream, facing = room) { u, v -> at + V3(cos(u * TURN) * 0.155f * v, sin(u * TURN) * 0.155f * v, 0.03f) }
    tube(32, 0.024f, Surface.Bronze, 8) { at + V3(cos(it * TURN) * 0.17f, sin(it * TURN) * 0.17f, 0.03f) }
    for (k in 0..10) {
      val a = (-0.125f + 0.75f * k / 10) * -TURN + 3.93f - 0.785f
      val way = V3(cos(a), sin(a), 0f)
      tube(1, if (k % 5 == 0) 0.0045f else 0.0028f, Surface.Mask, 4) { at + way * (0.112f + 0.028f * it) + V3(0f, 0f, 0.036f) }
    }
    val hand = V3(cos(0.55f), sin(0.55f), 0f)
    tube(1, 0.0045f, Surface.PaintRed, 5) { at + hand * (-0.03f + 0.135f * it) + V3(0f, 0f, 0.042f) }
    ball(at + V3(0f, 0f, 0.042f), V3(0.012f, 0.012f, 0.008f), Surface.Bronze, 5)
    tube(6, 0.016f, Surface.Bronze, 7) { at + V3(0f, -0.19f - 0.62f * it, 0.02f) }
    lathe(at + V3(0f, -0.52f, 0.02f), listOf(0.018f to -0.03f, 0.034f to -0.02f, 0.034f to 0.02f, 0.018f to 0.03f), Surface.Bronze, 10)
  }

  // ---- By the glass at the front ----

  /** A telescope on a tripod, turned to the city. */
  private fun MeshBuilder.telescope(at: V3) {
    openness = { 1f }
    val head = at + V3(0f, 1.16f, 0f)
    val way = V3(-0.80f, 0.10f, 0.42f).normalized()
    for (k in 0..2) {
      val a = k * TURN / 3 + 0.5f
      val foot = at + V3(cos(a) * 0.34f, 0.01f, sin(a) * 0.34f)
      tube(3, 0.017f, Surface.Wood, 7) { foot + (head - V3(0f, 0.12f, 0f) - foot) * it }
      ball(foot, V3(0.022f, 0.014f, 0.022f), Surface.Rubber, 5)
    }
    lathe(head - V3(0f, 0.16f, 0f), listOf(0.012f to 0f, 0.045f to 0.01f, 0.045f to 0.06f, 0.02f to 0.08f, 0.02f to 0.13f), Surface.Bronze, 14)
    for ((from, to, r) in listOf(Triple(-0.36f, -0.10f, 0.026f), Triple(-0.12f, 0.16f, 0.034f), Triple(0.14f, 0.46f, 0.043f))) {
      tube(4, r, Surface.Bronze, 14) { head + way * (from + (to - from) * it) }
      tube(1, r + 0.006f, Surface.Bronze, 14) { head + way * (to - 0.02f + 0.02f * it) }
    }
    ball(head + way * 0.455f, V3(0.034f, 0.036f, 0.034f), Surface.Glass, 6)
    tube(1, 0.018f, Surface.Rubber, 10) { head + way * (-0.40f + 0.05f * it) }
  }

  /** A post with a dial and a lever, for calling the kitchen upstairs. */
  private fun MeshBuilder.telegraph(at: V3) {
    openness = { 1f }
    lathe(at, listOf(0.17f to 0f, 0.165f to 0.03f, 0.07f to 0.07f, 0.045f to 0.14f, 0.042f to 0.80f, 0.075f to 0.88f), Surface.Bronze, 20)
    val way = V3(-0.72f, 0.25f, -0.62f).normalized()
    val right = V3(way.z, 0f, -way.x).normalized()
    val up = way.cross(right)
    val head = at + V3(0f, 1.01f, 0f)
    for (face in floatArrayOf(1f, -1f)) sheet(28, 2, if (face > 0) Surface.PaintCream else Surface.Bronze, facing = head + way * (face * 9f)) { u, v ->
      head + (right * cos(u * TURN) + up * sin(u * TURN)) * (0.1475f * v) + way * (face * 0.05f)
    }
    sheet(28, 3, Surface.Bronze, around = head) { u, v -> head + (right * cos(u * TURN) + up * sin(u * TURN)) * (0.145f + 0.012f * sin(v * PI.toFloat())) + way * (0.056f - 0.112f * v) }
    for (k in 0 until 6) {
      val a = 0.5f + k * 0.43f
      tube(1, 0.004f, Surface.Mask, 4) { head + (right * cos(a) + up * sin(a)) * (0.05f + 0.07f * it) + way * 0.055f }
    }
    tube(1, 0.009f, Surface.Bronze, 6) { head + (right * 0.30f + up) * (0.19f * it) + way * 0.066f }
    ball(head + (right * 0.30f + up) * 0.20f + way * 0.066f, V3(0.022f, 0.022f, 0.022f), Surface.GlossBlack, 6)
  }
}

/**
 * Round the black border: dark steps, fluted posts down to the plinth, and a shell at the top. Only the posts are bronze:
 * anything polished this close would mirror the film beside itself.
 */
internal fun MeshBuilder.decoFrame(place: ScreenPlacement, border: Float) {
  val warp: (V3) -> V3 = { place.wrap(it.x, it.y, it.z) }
  val pieces = if (place.radius == null) 12 else 36
  val inX = place.width / 2 + border - 0.012f
  val inY = place.height / 2 + border - 0.012f
  for ((k, step) in listOf(0.075f to 0.050f, 0.085f to 0.030f).withIndex()) {
    val near = if (k == 0) 0f else 0.075f
    for (side in floatArrayOf(-1f, 1f)) {
      pillow(V3(0f, place.y + side * (inY + near + step.first / 2), -0.01f), V3(inX + near + step.first, step.first / 2, step.second), 0.014f, if (k == 0) Surface.Mask else Surface.Trim, 2, Triple(pieces, 0, 0), warp = warp)
      pillow(V3(side * (inX + near + step.first / 2), place.y, -0.01f), V3(step.first / 2, inY + near, step.second), 0.014f, if (k == 0) Surface.Mask else Surface.Trim, 2, Triple(0, 8, 0), warp = warp)
    }
  }
  val outX = inX + 0.16f
  val low = place.y - inY - 0.16f
  // Fluted posts carry it, down to the plinth.
  for (side in floatArrayOf(-1f, 1f)) for (k in 0..2) {
    val x = side * (outX - 0.10f - 0.13f * k)
    val at = place.wrap(x, 0f, -0.01f)
    if (low > 0.40f) tube(2, 0.045f, Surface.Bronze, 9) { V3(at.x, 0.35f + (low + 0.02f - 0.35f) * it, at.z) }
  }
  // A shell spreads over the middle of the top.
  val top = place.y + inY + 0.15f
  val size = min(0.42f, place.width * 0.06f)
  sheet(44, 3, Surface.Trim, facing = V3(place.x, top, place.z - 90f)) { u, v ->
    val turn = (u * 2 - 1) * QUARTER
    val rib = abs(cos(turn * 7)).pow(0.7f)
    val r = size * v * (0.95f + 0.05f * rib)
    place.wrap(sin(turn) * r * 1.5f, top + cos(turn) * r, 0.012f + 0.022f * rib * v)
  }
  sheet(44, 1, Surface.Trim, facing = V3(place.x, top, place.z + 90f)) { u, v ->
    val turn = (u * 2 - 1) * QUARTER
    place.wrap(sin(turn) * size * 0.97f * v * 1.5f, top + cos(turn) * size * 0.97f * v, -0.02f)
  }
}
