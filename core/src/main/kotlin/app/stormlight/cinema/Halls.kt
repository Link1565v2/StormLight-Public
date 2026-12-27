package app.stormlight.cinema

import java.util.concurrent.ConcurrentHashMap
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.max
import kotlin.math.pow
import kotlin.math.sin
import kotlin.math.sqrt

private val WARM = V3(1f, 0.74f, 0.48f)
private const val TURN = 2 * PI.toFloat()

/** Stepped, gently curved rows of seats, shared by the two large halls. */
abstract class Hall(
    screenY: Float,
    maxWidth: Float,
    maxHeight: Float,
    protected val halfWidth: Float,
    private val carpet: Surface,
    private val arms: Surface,
    private val fabric: Surface = Surface.Seat,
    /** How far the seats reach to each side. */
    private val seatsTo: Float = halfWidth - 1.1f,
    private val rowCount: Int = 14,
    private val firstRow: Float = -6f,
    /** Height of one step. */
    private val rise: Float = 0.26f,
    /** Rows of the front, middle and back seat. */
    private val viewerRows: List<Int> = listOf(2, 6, 11),
    /** The least the screen is ever curved, as a radius. */
    maxRadius: Float? = null,
) : Venue(screenY, -0.1f, maxWidth, maxHeight, maxRadius = maxRadius) {
  protected val back = firstRow - rowCount * DEPTH - 1.2f

  /** Where the chairs stand across each row. */
  private val places: List<Float> by lazy {
    val centre = List(11) { (it - 5) * SPACING }
    val side = List(((seatsTo - 5.4f) / SPACING).toInt() + 1) { 5.4f + it * SPACING }
    centre + side + side.map { -it }
  }

  override val chairs: List<V3> by lazy {
    List(rowCount * places.size) {
      val row = it / places.size
      val x = places[it % places.size]
      V3(x, row * rise, rowZ(row) + bend(x))
    }
  }

  override fun chairYaw(index: Int) = chairs.getOrNull(index)?.let { -it.x / 28f } ?: 0f

  override val presets: List<Int> by lazy { viewerRows.map { it * places.size + places.indexOf(0f) } }

  private fun rowZ(row: Int) = firstRow - row * DEPTH

  /** Rows curve towards the screen at the sides. */
  private fun bend(x: Float) = x * x / 56f

  /** Height of the floor where a wall meets it. */
  protected fun floorAt(z: Float) = max(0f, (firstRow + DEPTH / 2 - z) / DEPTH * rise)

  protected fun MeshBuilder.rows(viewer: Int?) {
    add(floor, V3(0f, 0f, 0f))
    val viewers = viewers(viewer)
    chairs.forEachIndexed { i, at ->
      // Full detail only where a viewer can look closely. Seats behind them count as further away.
      val distance =
          viewers.minOf { (at - it).let { gap -> gap.length() + if (gap.z < -0.6f) 2.6f else 0f } }
      add(model(MODELS_TO.indexOfFirst { distance < it * place.look.detail }.let { if (it < 0) MODELS_TO.size - 1 else it }, nearOf(i)), at, yaw = -at.x / 28f) // Matches chairYaw.
    }
  }

  override fun bake() {
    for (detail in MODELS_TO.indices) for (i in chairs.indices) model(detail, nearOf(i))
    build()
  }

  /** Stores the shadows that the parts of a hall round the seats throw on each other. */
  protected fun MeshBuilder.shaded() {
    baked("interior") { shade(Shadows(shape()), screenParts(), reach = 7f, near = 1.3f, painted = 0.5f) }
  }

  protected fun MeshBuilder.hall(lamps: List<Lamp>, ambient: V3): Scene {
    if (!place.look.fine) swap(Look.PLAIN)
    return scene(lamps, ambient)
  }

  /** The light that the lamps in the steps throw on the aisles. */
  protected fun stepLamps(colour: V3) =
      List((rowCount - 1) * 2) {
        val row = it / 2 + 1
        val x = if (it % 2 == 0) -4.55f else 4.55f
        Lamp(V3(x, row * rise - 0.1f, rowZ(row) + DEPTH / 2 + bend(x) + 0.12f), colour, 0.32f)
      }

  /** What stands round a chair and shades it: whether it is in the front row, and has a chair on either side. */
  private data class Near(val front: Boolean, val left: Boolean, val right: Boolean)

  private fun nearOf(chair: Int): Near {
    val x = places[chair % places.size]
    return Near(chair < places.size, isPlace(x - SPACING), isPlace(x + SPACING))
  }

  private fun isPlace(x: Float) = places.any { abs(it - x) < 0.01f }

  private val models = ConcurrentHashMap<Pair<Int, Near>, MeshBuilder>()

  /** One chair in an amount of [detail], with the shadows it and its neighbours throw. The same from every seat, so made once. */
  private fun model(detail: Int, near: Near) =
      models.getOrPut(detail to near) {
        val plain = chair(0, 0)
        val shape =
            when (detail) {
              0 -> chair(3, 3)
              1 -> chair(2, 1)
              2 -> chair(1, 0)
              3 -> chair(1, 0, frame = 0)
              else -> chair(0, 0)
            }
        val middle = chairs[presets[1]]
        val around = MeshBuilder()
        around.add(shape, V3(0f, 0f, 0f))
        for (row in -1..1) for (column in -1..1) {
          val stands = (row != 1 || !near.front) && (column != -1 || near.left) && (column != 1 || near.right)
          if (stands && (row != 0 || column != 0)) around.add(plain, V3(column * SPACING, -row * rise, row * DEPTH))
        }
        for (row in -1..1) {
          val height = if (row == 1 && near.front) 0f else -row * rise
          around.sheet(1, 1, carpet, facing = V3(0f, 50f, 0f)) { u, v ->
            V3((u * 2 - 1) * 1.5f, height, (row + 0.5f - v) * DEPTH)
          }
        }
        shape.baked("chair-$detail-${near.front}-${near.left}-${near.right}") {
          shape.shade(Shadows(around.shape(), 0.12f), screenFrom(middle), reach = 3f, near = 0.7f)
        }
        shape
      }

  /** The steps the seats stand on, up to the stage, with the shadows of the seats. */
  private val floor: MeshBuilder by lazy {
    val furniture = MeshBuilder()
    val plain = chair(0, 0)
    for (at in chairs) furniture.add(plain, at, yaw = -at.x / 28f)
    MeshBuilder().apply {
      steps()
      baked("floor") {
        furniture.add(this, V3(0f, 0f, 0f))
        shade(Shadows(furniture.shape(), 0.3f), screenParts(), reach = 4f, near = 0.9f)
      }
    }
  }

  private fun MeshBuilder.steps() {
    // Corners where the seats' shadows begin and end, so that these stay crisp.
    val across =
        (listOf(-halfWidth, halfWidth) + places.flatMap { x -> listOf(x - 0.35f, x - 0.22f, x + 0.22f, x + 0.35f) })
            .sorted()
            .fold(ArrayList<Float>()) { all, x -> all.apply { if (isEmpty() || x - last() > 0.05f) add(x) } }
    openness = { 1f }
    for (row in 0 until rowCount) {
      val y = row * rise
      val front = rowZ(row) + DEPTH / 2
      val rear = if (row == rowCount - 1) back - 1f else front - DEPTH
      val along = listOf(0f, 0.2f, 0.36f, 0.6f, 0.86f, 1f)
      sheet(across.size - 1, along.size - 1, carpet, facing = V3(0f, 50f, front)) { u, v ->
        val x = stop(across, u)
        val deep = stop(along, v)
        V3(x, y, front + bend(x) * (if (row == rowCount - 1) 1 - deep else 1f) + (rear - front) * deep)
      }
      if (row == 0) continue
      // A rounded nose on each step.
      sheet(across.size - 1, 4, carpet, facing = V3(0f, y + 1, 60f)) { u, v ->
        val x = stop(across, u) // The same corners as the step, so that no gap opens between them.
        val angle = (v * 1.25f - 0.25f).coerceAtLeast(0f) * PI.toFloat() / 2
        val low = if (v < 0.2f) y - rise else y - 0.04f + 0.04f * sin(angle)
        V3(x, low, front + bend(x) + 0.04f * cos(angle))
      }
      for (x in floatArrayOf(-4.55f, 4.55f)) {
        // Set into the face of the step, following its curve.
        val at = V3(x, y - 0.075f, front + 0.037f)
        pillow(
            at, V3(0.4f, 0.009f, 0.007f), 0.006f, Surface.WarmLight, 1, Triple(5, 0, 0), glow = 0.55f,
        ) {
          V3(it.x, it.y, it.z + bend(it.x))
        }
        // Steep seating needs a step halfway up.
        if (rise > 0.4f) {
          pillow(
              V3(x, y - rise * 0.75f, front + 0.26f), V3(0.5f, rise * 0.25f, 0.3f), 0.03f, carpet, 2,
              Triple(5, 0, 1),
          ) {
            V3(it.x, it.y, it.z + bend(it.x))
          }
        }
      }
    }
    sheet(across.size - 1, 8, carpet, facing = V3(0f, 50f, -3f)) { u, v ->
      val x = stop(across, u)
      V3(x, 0f, (rowZ(0) + DEPTH / 2 + bend(x)) * (1 - v))
    }
  }

  /** The place [t] of the way, from 0 to 1, through [stops], which are each as far apart in t. A little past either end too. */
  private fun stop(stops: List<Float>, t: Float): Float {
    val i = (t * (stops.size - 1)).toInt().coerceIn(0, stops.size - 2)
    return stops[i] + (stops[i + 1] - stops[i]) * (t * (stops.size - 1) - i)
  }

  /** One folding seat, facing the screen. A [frame] of 0 has square edges. */
  private fun chair(smooth: Int, inner: Int, frame: Int = minOf(smooth, 2)) =
      MeshBuilder().apply {
        openness = { 0.55f + 0.45f * ease(0.05f, 0.5f, it.y) }
        val across = maxOf(inner + 1, 3) // Enough to keep the top of the back a smooth curve.
        // Plump, with a front edge that rolls over.
        pillow(
            V3(0f, 0.42f, 0.02f), V3(0.265f, 0.08f, 0.27f), 0.07f, fabric,
            if (frame == 0) 0 else smooth, Triple(inner, 0, inner),
        ) {
          val x = 1 - (it.x / 0.27f).pow(2)
          val z = 1 - ((it.z - 0.02f) / 0.28f).pow(2)
          it + V3(0f, if (it.y > 0.42f) 0.035f * x * z else 0f, 0f)
        }
        // Leaning back, with sides that wrap around and a rounded top.
        val lean: (V3) -> V3 = {
          val top = ease(0.75f, 1.02f, it.y)
          V3(
              it.x * (1 - 0.16f * top),
              it.y - 0.9f * it.x * it.x * top,
              it.z - (it.y - 0.45f) * 0.17f + 0.75f * it.x * it.x,
          )
        }
        if (smooth > 1) {
          // Up close, two cushions with a deep seam between them.
          pillow(
              V3(0f, 0.63f, -0.262f), V3(0.26f, 0.166f, 0.072f), 0.06f, fabric,
              smooth, Triple(across, inner, 0), warp = lean,
          )
          pillow(
              V3(0f, 0.906f, -0.258f), V3(0.26f, 0.109f, 0.076f), 0.066f, fabric,
              smooth, Triple(across, inner, 0), warp = lean,
          )
        } else {
          pillow(
              V3(0f, 0.74f, -0.27f), V3(0.26f, 0.275f, 0.065f), 0.06f, fabric,
              smooth, Triple(across, inner, 0), warp = lean,
          )
        }
        pillow(
            V3(0f, 0.7f, -0.345f), V3(0.245f, 0.27f, 0.022f), 0.02f, Surface.SeatFrame,
            frame, Triple(across, 1, 0), warp = lean,
        )
        pillow(V3(0.35f, 0.6f, -0.04f), V3(0.036f, 0.026f, 0.22f), 0.024f, arms, frame)
        // On the end of the arm, clear of whatever stands on it. Too small to see from further off.
        val end = V3(0.35f, 0.617f, 0.226f)
        if (smooth > 1) hungCupHolder(end, if (smooth > 2) 20 else 14) else if (smooth > 0) farCupHolder(end, if (frame > 0) 12 else 6)
        pillow(
            V3(0.35f, 0.29f, -0.06f), V3(0.022f, 0.29f, 0.15f), 0.02f, Surface.SeatFrame, minOf(frame, 1)) {
              V3(it.x, it.y, -0.06f + (it.z + 0.06f) * (0.65f + 0.6f * it.y))
            }
      }

  companion object {
    private const val SPACING = 0.7f
    private const val DEPTH = 1.25f

    /** How far from the viewer each amount of detail reaches, in metres. */
    private val MODELS_TO = floatArrayOf(1.5f, 2.4f, 4.5f, 8f, Float.MAX_VALUE)
  }
}

/** A comfortable modern cinema: walnut slats washed by wall lights, deep red velvet and a stage that mirrors the film. */
object Classic : Hall(4.7f, 14.5f, 7.4f, 10f, Surface.Carpet, Surface.SeatFrame, Surface.Velvet) {
  private const val HEIGHT = 9.4f
  private const val COVE = 1.3f
  private val UP = V3(0f, 1f, 0f)

  override fun build(viewer: Int?): Scene {
    val lamps = ArrayList<Lamp>()
    return MeshBuilder()
        .apply {
          rows(viewer)
          add(shell, V3(0f, 0f, 0f))
          lamps += lights
          lamps += stepLamps(WARM * 0.55f)
        }
        .hall(lamps, WARM * 0.055f)
  }

  private val lights = ArrayList<Lamp>()

  /** Everything but the seats and their floor: the same from every seat. */
  private val shell: MeshBuilder by lazy {
    MeshBuilder().apply {
      shell(lights)
      walls(lights)
      ceiling(lights)
      stage(lights)
    }
  }

  private fun MeshBuilder.shell(lamps: MutableList<Lamp>) {
    val middle = V3(0f, 3f, back / 2)
    for (side in floatArrayOf(-1f, 1f)) {
      // Fine enough for the pools of light on it.
      openness = { 0.3f + 0.7f * ease(0f, 1.1f, it.y - floorAt(it.z)) * ease(0f, 0.8f, -it.z) }
      wall(
          V3(side * halfWidth, 0f, 0f), V3(0f, 0f, back), V3(0f, HEIGHT - COVE, 0f),
          Surface.Slats, middle, 0.2f,
      )
      // The wall curves into the ceiling.
      openness = { 1f }
      sheet(60, 8, Surface.Ceiling, facing = middle) { u, v ->
        val angle = v * PI.toFloat() / 2
        V3(
            side * (halfWidth - COVE + COVE * cos(angle)),
            HEIGHT - COVE + COVE * sin(angle),
            back * u,
        )
      }
      // A shelf along the top of the slats hides a line of light, which washes the curve above.
      pillow(
          V3(side * (halfWidth - 0.09f), HEIGHT - COVE - 0.05f, back / 2), V3(0.09f, 0.05f, -back / 2), 0.02f,
          Surface.SeatFrame, 1, Triple(0, 0, 40),
      )
      for (i in 0..11) {
        val at = V3(side * (halfWidth - 0.2f), HEIGHT - COVE + 0.06f, back * (i + 0.5f) / 12)
        lamps += Lamp(at, WARM * 0.62f, 1.1f, UP, 0.7f, -0.1f)
      }
    }
    openness = { 1f }
    val width = halfWidth - COVE
    wall(
        V3(-width, HEIGHT, 0f), V3(2 * width, 0f, 0f), V3(0f, 0f, back),
        Surface.Ceiling, middle, 0.8f,
    )
    wall(
        V3(-halfWidth, 0f, back), V3(2 * halfWidth, 0f, 0f), V3(0f, HEIGHT, 0f),
        Surface.Wall, middle, 0.6f,
    )
  }

  /** Wall lights that shine up and down the slats. */
  private fun MeshBuilder.walls(lamps: MutableList<Lamp>) {
    for (i in 0..6) for (side in floatArrayOf(-1f, 1f)) {
      val z = -4.3f - i * 2.85f
      val at = V3(side * (halfWidth - 0.13f), floorAt(z) + 2.75f, z)
      openness = { 1f }
      pillow(at, V3(0.1f, 0.15f, 0.13f), 0.018f, Surface.SeatFrame, 2)
      for (end in floatArrayOf(-1f, 1f)) {
        pillow(
            at + V3(0f, end * 0.146f, 0f), V3(0.075f, 0.012f, 0.105f), 0.006f, Surface.WarmLight, 1, glow = 1f)
        lamps += Lamp(at + V3(side * 0.02f, end * 0.13f, 0f), WARM * 3.4f, 0.85f, UP * end, 0.93f, 0.25f)
      }
      // What the wall throws back into the room.
      lamps += Lamp(at - V3(side * 0.5f, 0f, 0f), WARM * 0.32f, 1.3f)
    }
  }

  private fun MeshBuilder.ceiling(lamps: MutableList<Lamp>) {
    for (i in 0..4) {
      val z = -4f - i * 4.1f
      openness = { 1f }
      // Floating panels, curved like a shallow wave.
      pillow(
          V3(0f, HEIGHT - 0.75f, z), V3(7.2f, 0.06f, 1.55f), 0.055f, Surface.Acoustic,
          2, Triple(16, 0, 7),
      ) {
        it + V3(0f, 0.28f * ((it.z - z) / 1.55f).pow(2) - 0.12f * (it.x / 7.2f).pow(2), 0f)
      }
      for (x in floatArrayOf(-5.4f, -2.7f, 0f, 2.7f, 5.4f)) {
        val y = HEIGHT - 0.82f - 0.12f * (x / 7.2f).pow(2)
        lathe(V3(x, y - 0.02f, z), listOf(0f to 0f, 0.085f to 0f), Surface.WarmLight, 12, 0.9f)
        lathe(
            V3(x, y - 0.03f, z),
            listOf(0.085f to 0.01f, 0.1f to 0f, 0.115f to 0.02f),
            Surface.Metal, 12,
        )
        lamps += Lamp(V3(x, y - 0.1f, z), WARM * 0.30f, 5f, UP * -1f, 0.985f, 0.80f)
      }
      // Light hidden above each panel glows round its edges.
      lamps += Lamp(V3(0f, HEIGHT - 0.25f, z + 2.05f), WARM * 0.4f, 1.5f)
    }
  }

  private fun MeshBuilder.stage(lamps: MutableList<Lamp>) {
    openness = { 1f }
    wall(
        V3(-halfWidth, 0f, 0f), V3(2 * halfWidth, 0f, 0f), V3(0f, HEIGHT, 0f),
        Surface.Mask, V3(0f, 3f, -9f), 2f,
    )
    // A stage with a curved front.
    val front: (Float) -> Float = { -1.5f + 0.9f * (it / 8.8f).pow(2) }
    sheet(40, 4, Surface.Lacquer, facing = V3(0f, 9f, 0f)) { u, v ->
      val x = (u * 2 - 1) * 8.8f
      V3(x, 0.45f, front(x) * v)
    }
    sheet(40, 6, Surface.Wood, facing = V3(0f, 0.2f, -30f)) { u, v ->
      val x = (u * 2 - 1) * 8.8f
      val round = ease(0.5f, 1f, v)
      V3(x, 0.45f * (1 - (1 - v) * (1 - v)), front(x) - 0.05f * (1 - round))
    }
    for (side in floatArrayOf(-1f, 1f)) {
      val sign = V3(side * 9.2f, 7.6f, -0.62f)
      pillow(sign, V3(0.24f, 0.09f, 0.03f), 0.025f, Surface.GreenLight, 2, glow = 0.5f)
      // Light from above and from the floor picks out the curtains' folds.
      lamps += Lamp(V3(side * 8.4f, 8.6f, -1.7f), WARM * 1.5f, 2.4f, V3(0f, -0.94f, 0.34f), 0.95f, 0.4f)
      lamps += Lamp(V3(side * 8.4f, 0.5f, -1.4f), WARM * 0.9f, 1.4f, V3(0f, 0.92f, 0.39f), 0.95f, 0.3f)
    }
  }
}

/** A gilded picture palace from the 1920s. */
object Palace : Hall(4.75f, 12.4f, 6.2f, 11f, Surface.PalaceCarpet, Surface.Rail, Surface.Velvet) {
  private const val SPRING = 8.4f
  private const val VAULT = 4.2f

  override fun build(viewer: Int?): Scene {
    val lamps = ArrayList<Lamp>()
    return MeshBuilder()
        .apply {
          rows(viewer)
          add(interior, V3(0f, 0f, 0f))
          lamps += lights
          lamps += stepLamps(WARM * 0.5f)
        }
        .hall(lamps, WARM * 0.06f)
  }

  private val lights = ArrayList<Lamp>()

  /** Everything but the seats and their floor: the same from every seat. */
  private val interior: MeshBuilder by lazy {
    MeshBuilder().apply {
      vault(lights)
      proscenium(lights)
      for (side in floatArrayOf(-1f, 1f)) sideWall(side, lights)
      chandelier(V3(0f, 0f, -12.5f), lights)
      shaded()
    }
  }

  private fun roof(x: Float) = SPRING + VAULT * sqrt(max(0f, 1 - (x / halfWidth).pow(2)))

  private fun MeshBuilder.vault(lamps: MutableList<Lamp>) {
    val middle = V3(0f, 4f, back / 2)
    openness = { 1f }
    fun arch(u: Float, shrink: Float = 0f): V3 {
      val angle = PI.toFloat() * (1 - u)
      return V3((halfWidth - shrink) * cos(angle), SPRING + (VAULT - shrink) * sin(angle), 0f)
    }
    sheet(40, 46, Surface.Plaster, facing = middle) { u, v -> arch(u) + V3(0f, 0f, back * v) }
    for (i in 0..5) {
      val z = -0.9f - i * 4.35f
      for ((offset, size) in listOf(0f to 0.17f, -0.27f to 0.08f, 0.27f to 0.08f)) {
        tube(40, size, Surface.Gold) { arch(it, 0.05f) + V3(0f, 0f, z + offset) }
      }
    }
    // Hidden light along the edge of the vault.
    for (side in floatArrayOf(-1f, 1f)) {
      for ((x, y, size) in
          listOf(
              Triple(0.12f, 0f, 0.2f),
              Triple(0.3f, 0.12f, 0.1f),
              Triple(0.08f, -0.28f, 0.11f),
          )) {
        tube(2, size, Surface.Gold, 10) { V3(side * (halfWidth - x), SPRING + y, back * it) }
      }
      for (i in 0..8) {
        val z = back * (i + 0.5f) / 9
        lamps += Lamp(V3(side * (halfWidth - 0.9f), SPRING + 0.5f, z), WARM * 1.0f, 1.8f)
      }
    }
    sheet(40, 14, Surface.Wall, facing = middle) { u, v ->
      val x = (u * 2 - 1) * halfWidth
      V3(x, roof(x) * v, back)
    }
  }

  /** The opening around the screen: straight sides and a low arch. [grow] widens it. */
  private fun opening(t: Float, grow: Float): V3 {
    val width = 7.5f + grow
    val straight = 7.2f
    return when {
      t < 0.3f -> V3(-width, straight * t / 0.3f, 0f)
      t > 0.7f -> V3(width, straight * (1 - t) / 0.3f, 0f)
      else -> {
        val angle = PI.toFloat() * (1 - (t - 0.3f) / 0.4f)
        V3(width * cos(angle), straight + (2.3f + grow) * sin(angle), 0f)
      }
    }
  }

  private fun MeshBuilder.proscenium(lamps: MutableList<Lamp>) {
    val audience = V3(0f, 4f, -30f)
    openness = { 1f }
    wall(
        V3(-8f, 0f, 0f), V3(16f, 0f, 0f), V3(0f, 10f, 0f), Surface.Mask, audience, 2f)
    sheet(90, 10, Surface.Plaster, facing = audience) { u, v ->
      val inner = opening(u, 0.2f)
      val x = inner.x * (1 + (halfWidth / (7.7f) - 1) * v)
      val top = if (u in 0.3f..0.7f) roof(x) else inner.y * SPRING / 7.2f
      V3(x, inner.y + (top - inner.y) * v, -0.75f)
    }
    for ((grow, z, size) in
        listOf(
            Triple(0.05f, -0.68f, 0.14f),
            Triple(0.34f, -0.84f, 0.2f),
            Triple(0.64f, -0.8f, 0.1f),
            Triple(0.86f, -0.78f, 0.13f),
        )) {
      tube(80, size, Surface.Gold, 10) { opening(it, grow) + V3(0f, 0f, z) }
    }
    // Beads along the arch.
    for (i in 0..120) {
      val at = opening(0.02f + 0.96f * i / 120, 0.5f) + V3(0f, 0f, -0.97f)
      ball(at, V3(0.055f, 0.055f, 0.055f), Surface.Gold, 3)
    }
    // A shell at the crown.
    for (i in 0..8) {
      val angle = PI.toFloat() * (0.1f + 0.8f * i / 8)
      val out = V3(cos(angle), sin(angle), 0f)
      tube(5, 0.085f, Surface.Gold, 8) {
        V3(0f, 9.75f, -0.95f) + out * (0.95f * it) - V3(0f, 0f, 0.16f * sin(it * PI.toFloat()))
      }
    }
    for (side in floatArrayOf(-1f, 1f)) {
      lamps += Lamp(V3(side * 6.2f, 3.5f, -3.4f), WARM * 0.9f, 2f)
      lamps += Lamp(V3(side * 8.9f, 8.6f, -2.6f), WARM * 0.9f, 2f)
    }
    swags()
    lamps += Lamp(V3(0f, 8.8f, -3.2f), WARM * 1.1f, 2.4f)

    openness = { 1f }
    val front: (Float) -> Float = { -2.2f + 1.3f * (it / 8.6f).pow(2) }
    sheet(40, 4, Surface.Wood, facing = V3(0f, 9f, 0f)) { u, v ->
      val x = (u * 2 - 1) * 8.6f
      V3(x, 0.42f, front(x) * v)
    }
    sheet(40, 8, Surface.Plaster, facing = V3(0f, 0.2f, -30f)) { u, v ->
      val x = (u * 2 - 1) * 8.6f
      V3(x, 0.42f * v, front(x) - 0.06f * sin(v * PI.toFloat()))
    }
    tube(40, 0.05f, Surface.Gold) {
      val x = (it * 2 - 1) * 8.6f
      V3(x, 0.42f, front(x) - 0.01f)
    }
  }

  /** A gathered valance across the top of the opening. */
  private fun MeshBuilder.swags() {
    val audience = V3(0f, 4f, -30f)
    for (i in -2..2) {
      val middle = i * 2.75f
      sheet(22, 12, Surface.Velvet, facing = audience) { u, v ->
        val side = u * 2 - 1
        val x = middle + side * 1.45f
        val sag = (1 - side * side)
        val fold = sin(v * 5 * PI.toFloat())
        V3(
            x,
            9.5f - 0.35f * v - 0.95f * v * (0.35f + 0.65f * sag),
            -0.56f - 0.07f * fold * (0.3f + 0.7f * sag) - 0.12f * sag * v,
        )
      }
      tube(22, 0.035f, Surface.Gold, 6) {
        val side = it * 2 - 1
        val sag = 1 - side * side
        V3(middle + side * 1.45f, 9.15f - 0.95f * (0.35f + 0.65f * sag), -0.58f - 0.12f * sag)
      }
    }
  }

  private fun MeshBuilder.sideWall(side: Float, lamps: MutableList<Lamp>) {
    val middle = V3(0f, 4f, back / 2)
    openness = { 0.4f + 0.6f * ease(0f, 1.2f, it.y - floorAt(it.z)) }
    wall(
        V3(side * halfWidth, 0f, 0f), V3(0f, 0f, back), V3(0f, SPRING, 0f),
        Surface.Damask, middle, 0.35f,
    )
    for (i in 0..5) {
      val z = -0.9f - i * 4.35f
      column(V3(side * (halfWidth - 0.3f), floorAt(z), z), SPRING - 0.3f - floorAt(z))
      if (i == 5) continue
      val bay = z - 2.175f
      val floor = floorAt(bay)
      if (i in 1..2) balcony(side, bay, 4.6f, lamps) else niche(side, bay, floor, lamps)
      for (offset in floatArrayOf(-0.92f, 0.92f)) {
        wallLamp(V3(side * (halfWidth - 0.16f), floor + 2.35f, bay + offset * 1.35f), side, lamps)
      }
    }
  }

  private fun MeshBuilder.column(base: V3, height: Float) {
    openness = { 0.5f + 0.5f * ease(0f, 1.2f, it.y - base.y) }
    lathe(
        base,
        listOf(0.5f to 0f, 0.5f to 0.22f, 0.43f to 0.3f, 0.45f to 0.38f, 0.36f to 0.46f),
        Surface.Gold, 20,
    )
    sheet(40, 12, Surface.Plaster, around = base + V3(0f, height / 2, 0f)) { u, v ->
      val angle = u * TURN
      val flute = 0.335f * (1 - 0.055f * abs(sin(angle * 8)))
      V3(base.x + flute * cos(angle), base.y + 0.46f + (height - 1.16f) * v, base.z + flute * sin(angle))
    }
    lathe(
        base + V3(0f, height - 0.7f, 0f),
        listOf(
            0.35f to 0f, 0.39f to 0.05f, 0.34f to 0.1f, 0.36f to 0.3f, 0.5f to 0.52f,
            0.46f to 0.56f, 0.56f to 0.62f, 0.56f to 0.7f,
        ),
        Surface.Gold, 20,
    ) { 1 + 0.035f * sin(it * 10) }
  }

  /** A tall arched recess with a gold frame, lit from below. */
  private fun MeshBuilder.niche(side: Float, z: Float, floor: Float, lamps: MutableList<Lamp>) {
    val low = floor + 1.3f
    val straight = 6.2f
    fun edge(t: Float): V3 {
      val x = side * (halfWidth - 0.05f)
      return when {
        t < 0.35f -> V3(x, low + (straight - low) * t / 0.35f, z - 0.75f)
        t > 0.65f -> V3(x, low + (straight - low) * (1 - t) / 0.35f, z + 0.75f)
        else -> {
          val angle = PI.toFloat() * (1 - (t - 0.35f) / 0.3f)
          V3(x, straight + 0.75f * sin(angle), z + 0.75f * cos(angle))
        }
      }
    }
    openness = { 1f }
    tube(50, 0.07f, Surface.Gold) { edge(it) }
    tube(4, 0.09f, Surface.Gold) { V3(side * (halfWidth - 0.08f), low, z + (it * 2 - 1) * 0.9f) }
    sheet(16, 16, Surface.WallPanel, facing = V3(0f, 4f, z)) { u, v ->
      val half = 0.72f * if (v < 0.86f) 1f else sqrt(max(0f, 1 - ((v - 0.86f) / 0.14f).pow(2)))
      val across = (u * 2 - 1)
      V3(
          side * (halfWidth - 0.02f - 0.05f * cos(across * PI.toFloat() / 2)),
          low + (straight + 0.72f - low) * v,
          z + across * half,
      )
    }
    // A vase in front.
    vase(
        V3(side * (halfWidth - 0.32f), low + 0.02f, z),
        listOf(
            0.12f to 0f, 0.14f to 0.04f, 0.07f to 0.1f, 0.2f to 0.36f, 0.22f to 0.52f,
            0.13f to 0.72f, 0.1f to 0.8f, 0.15f to 0.9f,
        ),
        Surface.Gold, 18,
    )
    lamps += Lamp(V3(side * (halfWidth - 0.55f), low + 0.7f, z), WARM * 1.2f, 0.9f)
  }

  /** A curved box seat high on the wall. */
  private fun MeshBuilder.balcony(side: Float, z: Float, y: Float, lamps: MutableList<Lamp>) {
    val wall = side * halfWidth
    fun rim(u: Float, out: Float): V3 {
      val angle = PI.toFloat() * u
      return V3(wall - side * out * sin(angle), 0f, z + (out + 0.25f) * cos(angle))
    }
    openness = { 1f }
    val middle = V3(wall, y, z)
    // The belly swells out and curls under.
    sheet(28, 12, Surface.Plaster, around = middle) { u, v ->
      val out = 0.15f + 1.2f * sin((0.08f + 0.62f * v) * PI.toFloat()).pow(0.8f)
      rim(u, out) + V3(0f, y - 0.75f + 1.15f * v, 0f)
    }
    tube(28, 0.06f, Surface.Gold) { rim(it, 1.3f) + V3(0f, y + 0.42f, 0f) }
    tube(28, 0.04f, Surface.Gold) { rim(it, 1.39f) + V3(0f, y + 0.02f, 0f) }
    sheet(20, 4, Surface.Carpet, facing = V3(0f, 50f, z)) { u, v ->
      rim(u, 1.25f * v) + V3(0f, y - 0.2f, 0f)
    }
    for (i in 1..9) {
      val at = rim(i / 10f, 1.36f) + V3(0f, y + 0.2f, 0f)
      ball(at, V3(0.05f, 0.08f, 0.05f), Surface.Gold, 5)
    }
    // Drapes frame the opening behind it.
    sheet(40, 12, Surface.Velvet, facing = V3(0f, y, z)) { u, v ->
      val across = u * 2 - 1
      val gather = 1 - 0.35f * sin(v * PI.toFloat()) * (1 - abs(across))
      V3(
          wall - side * (0.12f + 0.06f * sin(u * 15 * TURN)),
          y - 0.2f + 2.9f * v,
          z + across * 1.35f * gather,
      )
    }
    tube(20, 0.08f, Surface.Gold) {
      V3(wall - side * 0.2f, y + 2.7f + 0.25f * sin(it * PI.toFloat()), z + (it * 2 - 1) * 1.45f)
    }
    lamps += Lamp(V3(wall - side * 0.8f, y + 1.1f, z), WARM * 1.5f, 1f)
    lamps += Lamp(V3(wall - side * 2f, y - 1.2f, z), WARM * 0.5f, 1.3f)
  }

  private fun MeshBuilder.wallLamp(at: V3, side: Float, lamps: MutableList<Lamp>) {
    openness = { 1f }
    tube(8, 0.018f, Surface.Gold, 6) {
      at + V3(side * 0.12f - side * 0.2f * sin(it * PI.toFloat() / 2), -0.28f + 0.2f * it * it, 0f)
    }
    vase(
        at - V3(side * 0.08f, 0.08f, 0f),
        listOf(0.03f to 0f, 0.085f to 0.03f, 0.115f to 0.13f, 0.095f to 0.25f),
        Surface.WarmLight, 12, 0.85f,
    )
    lamps += Lamp(at - V3(side * 0.22f, -0.25f, 0f), WARM * 1.5f, 0.7f)
  }

  private fun MeshBuilder.chandelier(below: V3, lamps: MutableList<Lamp>) {
    openness = { 1f }
    val top = below + V3(0f, SPRING + VAULT, 0f)
    tube(2, 0.03f, Surface.Gold, 6) { top - V3(0f, 1.2f * it, 0f) }
    lathe(
        top - V3(0f, 0.2f, 0f),
        listOf(1.5f to 0.14f, 1.35f to 0.06f, 0.9f to 0.1f, 0.5f to 0f, 0.1f to 0.05f),
        Surface.Gold, 32,
    )
    for ((radius, drop, count) in listOf(Triple(1.25f, 1.7f, 16), Triple(0.75f, 1.15f, 10))) {
      val ring = top - V3(0f, drop, 0f)
      tube(40, 0.035f, Surface.Gold) {
        ring + V3(radius * cos(it * TURN), 0f, radius * sin(it * TURN))
      }
      for (i in 0 until count) {
        val angle = i * TURN / count
        val out = V3(cos(angle), 0f, sin(angle))
        if (i % 2 == 0) {
          tube(8, 0.014f, Surface.Gold, 5) {
            top - V3(0f, 0.9f, 0f) + out * (radius * it) +
                V3(0f, (0.9f - drop) * it.coerceAtLeast(0f).pow(2.2f), 0f)
          }
        }
        ball(ring + out * radius + V3(0f, 0.1f, 0f), V3(0.045f, 0.08f, 0.045f), Surface.WarmLight, 5, 1f)
        ball(ring + out * radius - V3(0f, 0.12f, 0f), V3(0.025f, 0.06f, 0.025f), Surface.Glass, 4)
      }
    }
    lamps += Lamp(top - V3(0f, 1.5f, 0f), WARM * 2.2f, 3.6f)
  }
}
