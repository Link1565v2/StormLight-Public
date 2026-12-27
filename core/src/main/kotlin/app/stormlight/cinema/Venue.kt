package app.stormlight.cinema

import kotlin.math.PI
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.max
import kotlin.math.sin

/**
 * A place with a fixed screen and seats. Units are metres: +X right, +Y up, +Z from the audience to
 * the screen, which hangs close to z = 0. Viewers can sit in any of the [chairs].
 */
abstract class Venue(
    val screenY: Float,
    val screenZ: Float,
    /** Space for the picture. */
    val maxWidth: Float,
    val maxHeight: Float,
    /** Raises the menu above things right in front of the viewer. */
    val menuLift: Float = 0f,
    /** The least the screen is ever curved, as a radius. Null where it can be flat. */
    val maxRadius: Float? = null,
) {
  /** The floor under every chair a viewer can sit in. */
  abstract val chairs: List<V3>

  /** The chairs that [Seat.Front], [Seat.Middle] and [Seat.Back] stand for, from [chairs]. */
  protected abstract val presets: List<Int>

  /** True where people stand rather than sit: the [chairs] are then spots to stand on. */
  open val standing = false

  /** How high a viewer's eyes are above the floor under them. */
  val eyeHeight
    get() = if (standing) STANDING_EYES else SEATED_EYES

  /** How high above its floor a chair's mark floats, and how far a pointer may miss it. */
  open val chairHeight = 0.55f
  open val chairReach = 0.33f

  /** The part of a chair a pointer can be on to pick it, from its floor. */
  open val pointLow
    get() = chairHeight * 0.55f

  /** How far over its mark a chair's halo floats, and how big that is. */
  open val haloLift
    get() = if (chairReach > 1f) 0.9f else 0.52f

  fun chairOf(seat: Seat): Int = presets[seat.ordinal]

  /** What the menu calls those three seats. */
  open val seatNames: List<String> = Seat.entries.map { it.label }

  /**
   * Where the ring for a jump to a chair sits, above its floor: on the seat, or over a car's roof.
   * The ring is drawn through anything in front of it, so it can always be seen.
   */
  open val landingHeight = 0.56f
  open val landingRadius = 0.19f

  /** How far chair [index] is turned to the right, in radians. */
  open fun chairYaw(index: Int): Float = 0f

  /** The top of the right armrest of a chair, from the floor under it. The left one is mirrored. */
  open val armrest = V3(0.35f, 0.626f, 0.05f)

  /** The armrest of chair [index]: [armrest], unless that chair is different. */
  open fun armrestAt(index: Int): V3 = armrest

  /**
   * Where the menu and the player bar float from chair [index], or null for the usual places. A
   * chair with a roof over it needs them closer and smaller, so they fit in the windscreen.
   */
  open fun panelsAt(index: Int): PanelPlace? = null

  /** True for a chair that has its own model of the place, as the halls do for every chair. */
  open fun modelledFor(index: Int): Boolean = false

  /** The chair whose model of the place chair [index] uses: its own, unless they share one. */
  open fun modelAt(index: Int): Int = index

  /** The floor under the viewer. */
  fun seat(seat: Seat): V3 = chairs[chairOf(seat)]

  /**
   * The way a viewer sitting at [floor] faces, in degrees to the right: mostly straight ahead, as
   * the seats do, turned only partly towards the middle of the screen, so a seat at the side or
   * near the front doesn't swing the view round. The viewer turns their head for the rest.
   */
  open fun facing(floor: V3): Float {
    val screen = atan2(-floor.x, screenZ - floor.z) * 180 / PI.toFloat()
    return (screen * 0.45f).coerceIn(-MAX_FACING, MAX_FACING)
  }

  /**
   * Modelled in full detail around chair [viewer], or around every preset seat. Takes a moment, so
   * call it away from the main thread.
   */
  abstract fun build(viewer: Int? = null): Scene

  /**
   * Finishes a place with the shadows that everything within [within] metres of the middle of the screen throws:
   * from the film, from every lamp and where things meet. [painted] is how much of the shade painted by hand stays.
   */
  protected fun MeshBuilder.lit(
      lamps: List<Lamp>,
      ambient: V3,
      within: Float = 30f,
      near: Float = 0.9f,
      reach: Float = 6f,
      painted: Float = 0.4f,
  ): Scene {
    if (!place.look.fine) swap(Look.PLAIN)
    if (!place.look.shadows) return scene(lamps, ambient)
    val colours =
        Baked.of(place, "all", vertexCount * 4) {
          val shadows = Shadows(shape(within, tiny = 0.00006f))
          shade(shadows, screenParts(), reach, near, within, painted)
          bytesOf(build(lamps, ambient, shadows).colors)
        }
    return Scene(finished(coloursOf(colours)), lamps, ambient)
  }

  /** Which place this is. */
  protected val place: Environment by lazy { Environment.entries.first { of(it) === this } }

  /** Works out all the light that [Baked] stores for this place. */
  internal open fun bake() {
    build()
  }

  private fun bytesOf(colours: IntArray) =
      ByteArray(colours.size * 4) { i -> (colours[i / 4] shr (24 - i % 4 * 8)).toByte() }

  private fun coloursOf(bytes: ByteArray) =
      IntArray(bytes.size / 4) { i -> (0..3).fold(0) { all, k -> (all shl 8) or (bytes[i * 4 + k].toInt() and 255) } }

  /** Shades a part of the place with [work], or with what that gave when the app was made. */
  protected fun MeshBuilder.baked(name: String, work: () -> Unit) {
    if (!place.look.shadows) return
    shadeFrom(
        Baked.of(place, name, vertexCount * 2) {
          work()
          shadeBytes()
        })
  }

  /** Parts of the screen, as seen from something that stands at [at] and was modelled around the origin. */
  protected fun screenFrom(at: V3) = screenParts().map { it - at }

  /** The middles of six parts of the largest picture. */
  protected fun screenParts() =
      List(6) { V3((it % 3 - 1) * maxWidth / 3, screenY + (it / 3 - 0.5f) * maxHeight / 2, screenZ) }

  /** The chairs to model in full detail. */
  protected fun viewers(viewer: Int?): List<V3> =
      (viewer?.let(::listOf) ?: presets).mapNotNull { chairs.getOrNull(it) }

  companion object {
    /** The most a seat turns the view from straight ahead, in degrees. */
    const val MAX_FACING = 18f

    /** Eye level sitting down, and standing up. */
    const val SEATED_EYES = 1.2f
    const val STANDING_EYES = 1.62f

    fun of(environment: Environment): Venue? =
        when (environment) {
          Environment.Theatre -> Classic
          Environment.Palace -> Palace
          Environment.Giant -> Giant
          Environment.Lounge -> Lounge
          Environment.DriveIn -> DriveIn
          Environment.Rooftop -> Rooftop
          Environment.LivingRoom -> LivingRoom
          Environment.Club -> Club
          Environment.Moon -> Moon
          Environment.Station -> Station
          Environment.Premiere -> Premiere
          Environment.Colossus -> Colossus
          Environment.DeepSea -> DeepSea
          else -> null
        }
  }
}

/**
 * Where the panels go, as offsets from the eyes turned to face the screen: the menu [menu] away at
 * [menuScale] of its size, and the player bar at [tray], [trayScale] of its size.
 */
data class PanelPlace(val menu: V3, val menuScale: Float, val tray: V3, val trayScale: Float)

/** The place around the screen, or null for nothing. */
fun scenery(environment: Environment, viewer: Int? = null): Scene? =
    if (environment == Environment.Starlight) meadow() else Venue.of(environment)?.build(viewer)

/** Rolling grass for the open-air scene. */
private fun meadow(): Scene =
    MeshBuilder().apply { landscape(flat = 14f) }.scene(emptyList(), V3(0.10f, 0.13f, 0.22f))

/** Grass that is level up to [flat] metres away, then rises into hills with trees. */
internal fun MeshBuilder.landscape(flat: Float) {
  fun height(x: Float, z: Float): Float {
    val distance = kotlin.math.sqrt(x * x + z * z)
    val rise = ease(flat, 130f, distance)
    val waves =
        sin(x * 0.045f) * cos(z * 0.038f) + 0.5f * sin(x * 0.11f + 1.3f) * sin(z * 0.09f + 0.4f)
    return rise * (9f + 6f * waves) - 0.05f
  }
  sheet(72, 30, Surface.Grass, facing = V3(0f, 500f, 0f)) { u, v ->
    val angle = u * 2 * PI.toFloat()
    val radius = 150f * v * v + 0.5f * v
    val x = cos(angle) * radius
    val z = sin(angle) * radius
    V3(x, height(x, z), z)
  }
  val tree = tree()
  for (i in 0 until 70) {
    val angle = i * 2.39996f
    val radius = max(flat + 14f, 34f) + (i * 37 % 60)
    val x = cos(angle) * radius
    val z = sin(angle) * radius
    add(tree, V3(x, height(x, z) - 0.2f, z), angle)
  }
}

private fun tree() =
    MeshBuilder().apply {
      openness = { ease(0f, 5f, it.y) * 0.8f + 0.2f }
      tube(3, 0.16f, Surface.Wood, sides = 6) { V3(0.1f * sin(it * 3), it * 2.4f, 0f) }
      for ((centre, size) in
          listOf(
              V3(0f, 3.4f, 0f) to 1.7f,
              V3(0.8f, 2.7f, 0.5f) to 1.1f,
              V3(-0.8f, 2.9f, -0.3f) to 1.2f,
          )) {
        sheet(10, 7, Surface.Leaf, around = centre) { u, v ->
          val a = u * 2 * PI.toFloat()
          val b = v * PI.toFloat()
          val bump = 1 + 0.13f * sin(3 * a) * sin(4 * b)
          centre +
              V3(cos(a) * sin(b), cos(b) * 1.15f, sin(a) * sin(b)) * (size * bump)
        }
      }
    }

/** Curtain folds from [start] to [end] along x, hanging from [top] down to [bottom]. */
internal fun MeshBuilder.curtain(
    start: Float,
    end: Float,
    bottom: Float,
    top: (Float) -> Float,
    z: Float,
    folds: Int,
    fabric: Surface = Surface.Curtain,
) {
  openness = { 1f }
  sheet(folds * 8, 10, fabric, facing = V3(0f, 3f, -60f)) { u, v ->
    val x = start + (end - start) * u
    val wave = u * folds * 2 * PI.toFloat()
    // Pleats are tight at the top and fuller near the floor.
    val depth = 0.055f + 0.075f * (1 - v)
    val fold = sin(wave) + 0.3f * sin(wave * 2 + 0.8f)
    V3(x + 0.03f * cos(wave), bottom + (top(x) - bottom) * v, z + depth * fold)
  }
}
