package app.stormlight.cinema

import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.pow
import kotlin.math.sign
import kotlin.math.sin

private val BULB = V3(1f, 0.7f, 0.4f)
private const val TURN = 2 * PI.toFloat()

/** An old drive-in under the stars. Viewers sit in an open car, in the driver's seat or beside it. */
object DriveIn : Venue(8f, -0.9f, 19f, 9f, menuLift = 0.5f) {
  /** Half the size of the billboard. */
  const val BOARD_WIDTH = 10.2f
  const val BOARD_HEIGHT = 5f
  const val BOARD_FRONT = -0.7f
  private val rows = listOf(-13f, -20.5f, -28f)

  private val paints = listOf(Surface.PaintBlue, Surface.PaintCream, Surface.PaintRed)

  /**
   * A parking space with a car in it. The ones in the middle are open, ready for a viewer. In the
   * [ute], the viewer sits on a camp chair in the tray, where [at] is: high enough to see over the cab.
   */
  private class Space(
      val at: V3,
      val yaw: Float,
      val paint: Surface,
      val middle: Boolean,
      val ute: Boolean = false,
      /** The ute's driver's seat, which looks out through the windscreen. */
      val cab: Boolean = false,
  )

  /** Beside the back middle space: from the rows ahead, the picture is too high to see under the cab's roof. */
  private val uteAt = V3(3.3f, 0.05f, -27.9f)
  private const val UTE_YAW = -0.1f

  /** How finely a car is modelled: beside the viewer, and further and further away. */
  private val DETAILS = floatArrayOf(1f, 0.42f, 0.3f, 0.2f)
  private val UTE_DETAILS = floatArrayOf(1f, 0.5f, 0.25f)

  /** The camp chair in the ute's tray, from the middle of the ute. */
  private val trayChair = V3(0f, 0.58f, -1.62f)

  /** Under the driver's eyes, from the middle of the ute: below the seat, so the eyes come out right. */
  private val driverChair = V3(0.37f, -0.13f, -0.22f)

  private val spaces: List<Space> by lazy {
    buildList {
      val tray = uteAt + turned(trayChair, UTE_YAW)
      val cab = uteAt + turned(driverChair, UTE_YAW)
      for ((r, z) in rows.withIndex()) {
        add(Space(V3(0f, 0.05f, z), 0f, Surface.PaintRed, middle = true))
        if (r == 0) {
          add(Space(tray, UTE_YAW, Surface.PaintPurple, middle = false, ute = true))
          add(Space(cab, UTE_YAW, Surface.PaintPurple, middle = false, ute = true, cab = true))
        }
        for (column in intArrayOf(-4, -3, -2, -1, 1, 2, 3, 4)) {
          val pick = (column + 4) * 5 + r * 7
          if (pick % 11 == 0) continue // An empty space.
          // The ute has the back row's space, so the car that would be there is in the front row.
          if (r == 0 && column == 1) continue
          val row = if (r == rows.lastIndex && column == 1) rows[0] else z
          val at = V3(column * 3.3f, 0.05f, row + 0.35f * sin(pick * 1.7f))
          add(Space(at, -column * 0.035f + 0.03f * sin(pick * 2.3f), paints[pick % 3], false))
        }
      }
    }
  }

  private fun turned(p: V3, yaw: Float) =
      V3(p.x * cos(yaw) + p.z * sin(yaw), p.y, p.z * cos(yaw) - p.x * sin(yaw))

  /** The spaces with a second front seat, to the left of the one at [Space.at]. */
  private val shared by lazy { spaces.indices.filter { spaces[it].cab || !spaces[it].ute } }

  /** First the right front seat of every space, or the camp chair, then the left ones: cars drive from there, the ute doesn't. */
  override val chairs by lazy {
    spaces.map { it.at } +
        shared.map { i -> spaces[i].let { it.at + turned(V3(-2 * BUCKET_X, 0f, 0f), it.yaw) } }
  }

  /** The space that chair [index] is in. */
  private fun spaceOf(index: Int) = if (index in spaces.indices) index else shared.getOrNull(index - spaces.size)

  private fun spaceAt(index: Int) = spaceOf(index)?.let(spaces::get)

  private fun isLeft(index: Int) = index >= spaces.size

  override val presets by lazy { rows.map { z -> spaces.indexOfFirst { it.middle && it.at.z == z } } }
  override val chairHeight = 0.8f
  override val chairReach = 1.3f
  override val landingHeight = 0.5f
  override val landingRadius = 0.3f
  /** On the console lid and passenger door pad. */
  override val armrest = V3(0.318f, 0.69f, 0.02f)

  override fun chairYaw(index: Int) = spaceAt(index)?.yaw ?: 0f

  private fun isCab(index: Int) = spaceAt(index)?.cab == true

  /** In the cab: on the door's armrest and the console, either side of the seat. */
  override fun armrestAt(index: Int) =
      when {
        isCab(index) -> V3(0.33f, 0.75f, -0.06f)
        spaceAt(index)?.ute == true -> V3(0.3f, 0.606f, -0.02f) // On the camp chair's arms.
        else -> armrest
      }

  /**
   * In the cab the roof leaves a strip of windscreen to look through, so the menu sits before
   * the visor and the dash, clear of the mirror and the pillar, and the player bar comes close, over the wheel.
   * In the open cars the player bar is a little smaller and nearer the middle, clear of the door.
   * The seats on the left have it mirrored.
   */
  override fun panelsAt(index: Int): PanelPlace? {
      val side = if (isLeft(index)) -1f else 1f
      return when {
        isCab(index) -> PanelPlace(V3(side * 0.0348f, 0.105f, 0.57f), 0.19f, V3(0f, -0.2f, 0.42f), 0.55f)
        spaceAt(index)?.ute != false -> null
        else -> {
          val menu = CinemaLayout.menuHeight(CinemaSettings(Environment.DriveIn, chair = index))
          // As large to the eye from both seats, but nearer from the driver's, in front of the wheel.
          val near = if (isLeft(index)) 0.66f else CinemaLayout.NEAR
          val bar = if (isLeft(index)) 0.78f else 1f
          PanelPlace(V3(0f, menu, 1.75f) * near, near, V3(side * -0.06f, -0.23f, 0.68f) * bar, 0.8f * bar)
        }
      }
  }

  /** The cab is modelled from inside, with the windows down. */
  override fun modelledFor(index: Int) = isCab(index)

  /** Both front seats share one model, so moving across is instant. */
  override fun modelAt(index: Int) = spaceOf(index) ?: index

  override fun build(viewer: Int?): Scene {
    val lamps = ArrayList<Lamp>()
    return MeshBuilder()
        .apply {
          add(surroundings, V3(0f, 0f, 0f))
          cars(viewer)
          lamps += lights
          if (!place.look.fine) swap(Look.PLAIN)
        }
        .scene(lamps, V3(0.045f, 0.06f, 0.12f))
  }

  override fun bake() {
    surroundings
    for (detail in DETAILS) car(Surface.PaintRed, open = false, detail)
    for (detail in floatArrayOf(1f, 0.35f)) car(Surface.PaintRed, open = true, detail)
    parkedUte(1f, inside = true)
    for (detail in UTE_DETAILS) parkedUte(detail, inside = false)
  }

  private val lights = ArrayList<Lamp>()

  /** Everything but the cars, with their shadows on it: the same from every car. */
  private val surroundings: MeshBuilder by lazy {
    MeshBuilder().apply {
      ground()
      screen()
      speakers()
      lights(lights)
      kiosk(V3(9f, 0f, -38f), lights)
      baked("surroundings") {
        val all = MeshBuilder()
        all.add(this, V3(0f, 0f, 0f))
        all.cars(null)
        shade(Shadows(all.shape(within = 46f, tiny = 0.0002f)), screenParts(), 6f, 1.3f, within = 46f, painted = 0.4f)
      }
    }
  }

  /** Shades something parked [at] a space and modelled around it, by its own [shape] and the ground alone. */
  private fun MeshBuilder.parked(name: String, at: V3, shape: () -> MeshBuilder = { this }) = apply {
    baked(name) {
      val around = MeshBuilder()
      around.add(shape(), V3(0f, 0f, 0f))
      around.sheet(1, 1, Surface.Lane, facing = V3(0f, 90f, 0f)) { u, v -> V3(u * 12f - 6f, -at.y, v * 12f - 6f) }
      shade(Shadows(around.shape()), screenFrom(at), reach = 4f, near = 0.9f, painted = 0.4f)
    }
  }

  private fun parkedUte(detail: Float, inside: Boolean) =
      ute(detail, inside).parked("ute-$detail-$inside", uteAt)

  private fun MeshBuilder.ground() {
    openness = { 1f }
    landscape(flat = 46f)
    openness = { 0.95f }
    // Gravel with low ridges that tip the cars up, as drive-ins have.
    sheet(90, 140, Surface.Lane, facing = V3(0f, 900f, -20f)) { u, v ->
      val x = (u * 2 - 1) * 24f
      val z = 1f - 45f * v
      val ridge = 0.05f * cos((z + 13f) * TURN / 7.5f)
      V3(x * (1 + 0.04f * sin(z * 0.7f)), 0.005f + ridge.coerceAtLeast(0f), z)
    }
  }

  private fun MeshBuilder.screen() {
    openness = { 1f }
    // Black behind the film. The pale front is part of the surround, which leaves the film free.
    pillow(V3(0f, screenY, -0.3f), V3(BOARD_WIDTH, BOARD_HEIGHT, 0.1f), 0.05f, Surface.Mask, 1)
    for (edge in floatArrayOf(-1f, 1f)) {
      pillow(
          V3(edge * BOARD_WIDTH, screenY, -0.45f), V3(0.05f, BOARD_HEIGHT, 0.25f), 0.03f, Surface.Plaster, 1,
          Triple(0, 12, 0))
      pillow(
          V3(0f, screenY + edge * BOARD_HEIGHT, -0.45f), V3(BOARD_WIDTH, 0.05f, 0.25f), 0.03f, Surface.Plaster, 1,
          Triple(24, 0, 0))
    }
    for (edge in floatArrayOf(-1f, 1f)) {
      tube(2, 0.16f, Surface.PaintCream, 10) {
        V3(edge * 10.15f, screenY - 5f + 10f * it, -0.62f)
      }
      tube(2, 0.16f, Surface.PaintCream, 10) {
        V3((it * 2 - 1) * 10.15f, screenY + edge * 5f, -0.62f)
      }
    }
    for (i in -3..3) {
      val x = i * 3f
      tube(2, 0.13f, Surface.Metal, 8) { V3(x, 3.4f * it, -0.4f) }
      tube(2, 0.1f, Surface.Metal, 8) { V3(x, 11f * it, 5f - 5.2f * it) }
      if (i < 3) {
        tube(2, 0.05f, Surface.Metal, 6) { V3(x + 3 * it, 0.2f + 2.8f * it, -0.4f) }
        tube(2, 0.05f, Surface.Metal, 6) { V3(x + 3 * it, 3f - 2.8f * it, -0.4f) }
      }
    }
  }

  /** Cars further from the [viewer] are simpler. Without one they are all in full detail. */
  private fun MeshBuilder.cars(viewer: Int?) {
    val models = HashMap<Pair<Surface?, Float>, MeshBuilder>()
    val seated = viewer?.let(::spaceAt)?.at
    val own = viewer?.let(::spaceOf)
    fun distance(at: V3) = seated?.let { (at - it).length() } ?: 0f
    fun detail(at: V3): Float {
      val distance = distance(at)
      return DETAILS[if (distance < 4.5f) 0 else if (distance < 9f) 1 else if (distance < 14f) 2 else 3]
    }
    fun closed(paint: Surface, at: V3) =
        detail(at).let { models.getOrPut(paint to it) { car(paint, open = false, it) } }
    val parked = car(Surface.PaintRed, open = true, if (viewer == null) 1f else 0.35f)
    for ((i, space) in spaces.withIndex()) {
      if (space.cab) {
        val away = distance(uteAt)
        val inside = i == own
        val finest = if (away < 5f) 0 else if (away < 12f) 1 else 2
        add(parkedUte(UTE_DETAILS[finest], inside), uteAt, yaw = UTE_YAW)
        continue
      }
      if (space.ute) {
        add(campChair(), space.at, yaw = UTE_YAW)
        continue
      }
      val model =
          when {
            i == own -> car(space.paint, open = true)
            space.middle -> parked
            else -> closed(space.paint, space.at)
          }
      val offset = V3(-BUCKET_X * cos(space.yaw), 0f, BUCKET_X * sin(space.yaw))
      add(model, space.at + offset, yaw = space.yaw)
    }
  }

  private fun MeshBuilder.speakers() {
    for ((r, z) in rows.withIndex()) {
      for (column in -4..3) speaker(V3(column * 3.3f + 1.65f, 0f, z + 0.5f))
    }
  }

  /** A folding camp chair, facing the screen with its feet at the origin. */
  private fun campChair() =
      MeshBuilder().apply {
        openness = { 0.5f + 0.5f * ease(0f, 0.9f, it.y) }
        pillow(V3(0f, 0.40f, 0f), V3(0.25f, 0.025f, 0.22f), 0.02f, Surface.PaintBlue, 2) // Seat.
        pillow(V3(0f, 0.68f, -0.24f), V3(0.25f, 0.24f, 0.025f), 0.02f, Surface.PaintBlue, 2) // Back.
        for (side in floatArrayOf(-1f, 1f)) {
          // Crossed legs, and a flat arm each side.
          tube(2, 0.012f, Surface.Metal, 6) { V3(side * 0.26f, 0.40f * it, -0.2f + 0.42f * it) }
          tube(2, 0.012f, Surface.Metal, 6) { V3(side * 0.26f, 0.40f * it, 0.22f - 0.42f * it) }
          tube(2, 0.012f, Surface.Metal, 6) { V3(side * 0.27f, 0.40f + 0.52f * it, -0.24f) }
          tube(2, 0.012f, Surface.Metal, 6) { V3(side * 0.28f, 0.578f, -0.24f + 0.42f * it) }
          pillow(V3(side * 0.3f, 0.595f, -0.02f), V3(0.055f, 0.011f, 0.23f), 0.009f, Surface.Trim, 1)
        }
      }

  private fun MeshBuilder.speaker(at: V3) {
    tube(2, 0.03f, Surface.Metal, 6) { at + V3(0f, 1.15f * it, 0f) }
    for (side in floatArrayOf(-1f, 1f)) {
      pillow(at + V3(side * 0.12f, 1.08f, 0f), V3(0.08f, 0.11f, 0.05f), 0.04f, Surface.Metal, 2)
    }
  }

  /**
   * A fifties car facing the screen, with the front seat at the origin. The open one has room for
   * the viewer: nothing solid stands between their eyes and the screen.
   */
  private fun car(paint: Surface, open: Boolean, detail: Float = 1f) =
      // The wheels stand half inside the body, and would leave smudges on it.
      carShape(paint, open, detail).parked("car-$detail-$open", V3(0f, 0.05f, rows[1])) {
        carShape(paint, open, detail, wheels = false)
      }

  private fun carShape(paint: Surface, open: Boolean, detail: Float, wheels: Boolean = true) =
      MeshBuilder(detail).apply {
        openness = { 0.25f + 0.75f * ease(0.1f, 0.7f, it.y) }
        val length = 2.35f
        val middle = V3(0f, 0.6f, 0.15f)
        // The body is a soft rectangle swept along the car.
        fun body(u: Float, v: Float): V3 {
          val along = (v * 2 - 1).coerceIn(-1f, 1f)
          val z = middle.z + along * length
          val end = (1 - abs(along).pow(7f)).coerceAtLeast(0f).pow(0.4f)
          val hip = if (along < 0) 0.05f * sin((-along * PI.toFloat()).coerceIn(0f, PI.toFloat())) else 0f
          var top = 0.88f + hip
          if (open) top -= 0.5f * ease(-1.72f, -1.49f, z) * (1 - ease(0.8f, 1.0f, z))
          val low = 0.27f
          val half = (top - low) / 2
          val angle = u * TURN
          val x = sign(cos(angle)) * abs(cos(angle)).pow(0.42f)
          val y = sign(sin(angle)) * abs(sin(angle)).pow(0.5f)
          return V3(
              x * (0.88f - 0.05f * y) * (0.55f + 0.45f * end),
              low + half + half * y * (0.45f + 0.55f * end),
              z,
          )
        }
        if (open) {
          // Keep the deck transitions in the same places even on distant cars.
          val ends = floatArrayOf(-2.2f, -1.72f, -1.49f, 0.8f, 1f, 2.5f)
          for (i in 0 until ends.lastIndex) {
            sheet(36, if (i == 2) 16 else 6, paint, around = middle) { u, v ->
              body(u, ((ends[i] + (ends[i + 1] - ends[i]) * v - middle.z) / length + 1f) / 2f)
            }
          }
        } else sheet(36, 40, paint, around = middle, point = ::body)
        // Closes both ends, with a dark grille at the front.
        for (v in 0..1) {
          val hub = (body(0f, v.toFloat()) + body(0.5f, v.toFloat())) * 0.5f
          val out = V3(0f, hub.y, (v * 2 - 1) * 99f)
          sheet(36, 2, if (v == 1) Surface.SeatFrame else paint, facing = out) { u, reach ->
            hub + (body(u, v.toFloat()) - hub) * reach
          }
        }
        if (open) cockpit(paint, detail) else cabin(paint)
        for (side in floatArrayOf(-1f, 1f)) {
          if (wheels) for (z in floatArrayOf(-1.35f, 1.6f)) wheel(V3(side * 0.8f, 0.33f, z))
          // Rear lights sit in small fins.
          pillow(
              V3(side * 0.72f, 0.86f, -1.85f), V3(0.07f, 0.08f, 0.36f), 0.065f, paint, 3,
              Triple(0, 0, 2),
          )
          ball(V3(side * 0.72f, 0.85f, -2.21f), V3(0.05f, 0.06f, 0.03f), Surface.RedLight, 6, 0.9f)
          ball(V3(side * 0.62f, 0.68f, 2.38f), V3(0.11f, 0.11f, 0.07f), Surface.Glass, 8)
          tube(2, 0.012f, Surface.Metal, 6) { V3(side * 0.885f, 0.62f, -1.6f + 3.4f * it) }
        }
        for (z in floatArrayOf(-2.2f, 2.5f)) {
          pillow(
              V3(0f, 0.42f, z), V3(0.84f, 0.07f, 0.06f), 0.055f, Surface.Metal, 3, Triple(6, 0, 0)) {
                it - V3(0f, 0f, sign(z) * 0.28f * it.x * it.x)
              }
        }
      }

  private fun MeshBuilder.cabin(paint: Surface) {
    val centre = V3(0f, 1.1f, -0.35f)
    fun shell(u: Float, v: Float, grow: Float): V3 {
      val angle = u * TURN
      val x = sign(cos(angle)) * abs(cos(angle)).pow(0.5f)
      val z = sign(sin(angle)) * abs(sin(angle)).pow(0.62f)
      val shrink = 1 - 0.34f * v
      return V3(
          x * (0.76f * (1 - 0.16f * v) + grow),
          0.84f + 0.5f * v,
          -0.35f + z * (1.22f * shrink + grow),
      )
    }
    sheet(32, 5, Surface.Glass, around = centre) { u, v -> shell(u, v, 0f) }
    // The roof is a shallow dome over the windows.
    sheet(32, 8, paint, facing = V3(0f, 60f, 0f)) { u, v ->
      val edge = shell(u, 0.97f, 0.03f)
      V3(
          edge.x * v,
          1.43f - 0.1f * v.coerceAtLeast(0f).pow(3.5f),
          -0.35f + (edge.z + 0.35f) * v,
      )
    }
    for (u in floatArrayOf(0.09f, 0.41f, 0.59f, 0.91f, 0f, 0.5f)) {
      tube(4, 0.035f, paint, 6) { shell(u, it, 0.012f) }
    }
  }

  private fun MeshBuilder.wheel(at: V3) {
    val out = sign(at.x)
    fun ring(u: Float, radius: Float, x: Float) =
        at + V3(out * x, radius * cos(u * TURN), radius * sin(u * TURN))
    sheet(20, 8, Surface.Rubber, around = at) { u, v ->
      val angle = v * PI.toFloat()
      ring(u, 0.2f + 0.13f * sin(angle), -0.1f * cos(angle))
    }
    sheet(20, 2, Surface.PaintCream, facing = at + V3(out * 9, 0f, 0f)) { u, v ->
      ring(u, 0.27f - 0.07f * v, 0.085f + 0.012f * v)
    }
    ball(at + V3(out * 0.085f, 0f, 0f), V3(0.035f, 0.19f, 0.19f), Surface.Metal, 7)
  }

  /** Strings of bulbs on poles along both sides. */
  private fun MeshBuilder.lights(lamps: MutableList<Lamp>) {
    openness = { 1f }
    for (side in floatArrayOf(-1f, 1f)) for (i in 0..4) {
      val x = side * 17f
      val z = -4f - i * 8f
      tube(2, 0.07f, Surface.Wood, 8) { V3(x, 5.2f * it, z) }
      if (i == 4) continue
      fun wire(t: Float) = V3(x, 5.1f - 4 * t * (1 - t) * 0.9f, z - 8 * t)
      tube(12, 0.012f, Surface.Rubber, 5) { wire(it) }
      for (bulb in 1..11) {
        ball(wire(bulb / 12f) - V3(0f, 0.1f, 0f), V3(0.06f, 0.08f, 0.06f), Surface.WarmLight, 5, 1f)
      }
      for (t in floatArrayOf(0.25f, 0.75f)) {
        lamps += Lamp(wire(t) - V3(side * 0.5f, 0.2f, 0f), BULB * 3f, 2.8f)
      }
    }
  }

  /** The snack bar, behind the cars. */
  private fun MeshBuilder.kiosk(at: V3, lamps: MutableList<Lamp>) {
    openness = { 1f }
    pillow(
        at + V3(0f, 1.5f, 0f), V3(2.7f, 1.5f, 1.4f), 0.45f, Surface.PaintCream, 5, Triple(5, 4, 2))
    pillow(at + V3(0f, 1.75f, 1.42f), V3(1.7f, 0.55f, 0.06f), 0.05f, Surface.WarmLight, 3, glow = 0.7f)
    pillow(at + V3(0f, 1.1f, 1.6f), V3(1.95f, 0.05f, 0.24f), 0.045f, Surface.Metal, 3)
    // A striped, scalloped awning.
    for (i in 0 until 12) {
      val paint = if (i % 2 == 0) Surface.PaintRed else Surface.PaintCream
      sheet(6, 8, paint, facing = at + V3(0f, 40f, 30f)) { u, v ->
        val x = -2.1f + (i + u) * 0.35f
        val scallop = 0.1f * sin(u * PI.toFloat()) * ease(0.8f, 1f, v)
        at + V3(x, 2.85f - 0.45f * v * v - scallop, 1.4f + 0.95f * v)
      }
    }
    pillow(at + V3(0f, 3.5f, 0.6f), V3(1.8f, 0.36f, 0.1f), 0.09f, Surface.RedLight, 4, glow = 0.6f)
    tube(40, 0.035f, Surface.WarmLight, 6, glow = 1f) {
      val a = it * TURN
      at +
          V3(
              1.9f * sign(cos(a)) * abs(cos(a)).pow(0.4f),
              3.5f + 0.45f * sign(sin(a)) * abs(sin(a)).pow(0.4f),
              0.72f,
          )
    }
    lamps += Lamp(at + V3(0f, 1.8f, 3f), BULB * 2f, 3f)
    lamps += Lamp(at + V3(0f, 3.4f, 2f), V3(1f, 0.25f, 0.15f), 2f)
  }
}
