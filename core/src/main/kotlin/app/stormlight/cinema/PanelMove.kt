package app.stormlight.cinema

import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.asin
import kotlin.math.atan2
import kotlin.math.exp
import kotlin.math.ln
import kotlin.math.sqrt

/**
 * Where a panel floats: its middle, and in degrees its turn to the right and how far its top leans away.
 * [size] is how big it is, against its usual size.
 */
class PanelPose(val centre: V3, val yaw: Float, val tilt: Float, val size: Float = 1f)

/**
 * Moving the menu (0) and the player bar (1) by the grab bar under each, as with the Quest's own
 * windows: a panel goes round the viewer with the pointer that holds its bar, always facing them. The
 * stick makes it bigger or smaller meanwhile, and so do two hands moved apart or together. Its bar stays
 * where it is held, so it grows upwards, never through the floor. Where each was left, and how big, is
 * kept with [save], and is measured from its usual place, so it holds in every cinema and seat.
 */
class PanelMove(read: (String) -> String?, private val save: (String, String?) -> Unit) {
  private class Shift(val key: String) {
    @Volatile var yaw = 0f
    @Volatile var pitch = 0f
    /** How far away it was once pushed, in an earlier version, where the stick did that. */
    @Volatile var away = 1f
    val size = PanelSize()
    /** Where the pointer wants it, which it follows gently enough to hide a tremble. */
    var goalYaw = 0f
    var goalPitch = 0f
    /** How high the panel's usual place is, seen from the viewer's eyes, in degrees. */
    var usual = 0f
  }

  private val shifts = listOf(Shift("menu_place"), Shift("bar_place"))

  init {
    for (shift in shifts) {
      val saved = read(shift.key)?.split(',')?.mapNotNull { it.toFloatOrNull()?.takeIf(Float::isFinite) }
      if (saved?.size != 3 && saved?.size != 4) continue
      shift.yaw = saved[0]
      shift.pitch = saved[1].coerceIn(-180f, 180f)
      shift.away = saved[2].coerceIn(NEAREST, 1f) // (Nothing could bring back one pushed further.)
      saved.getOrNull(3)?.let(shift.size::restore)
    }
  }

  /** The panel whose bar is held, or null. */
  var held: Int? = null
    private set

  private var radius = 1f
  private var lastYaw = 0f
  private var lastPitch = 0f
  /** How far apart the two hands that resize the held panel were. */
  private var lastApart: Float? = null
  private var resized = false

  /**
   * Panel [index], usually at [offset] from the viewer's [eye] with that [yaw] and [tilt] and [width] by [height] metres,
   * where it has been moved to and as big as it has been made.
   */
  fun pose(index: Int, eye: V3, offset: V3, yaw: Float, tilt: Float, width: Float, height: Float): PanelPose {
    val shift = shifts[index]
    val at = CinemaLayout.turn(offset, -yaw, 0f)
    shift.usual = atan2(at.y, at.z) / DEGREES
    shift.size.limits = PanelSize.worn(width, at.length() * shift.away)
    val size = shift.size.shown
    if (shift.yaw == 0f && shift.pitch == 0f && shift.away == 1f && size == 1f) return PanelPose(eye + offset, yaw, tilt)
    val steepest = steepest(shift)
    val up = (shift.usual + shift.pitch).coerceIn(-steepest, steepest) - shift.usual
    val centre = eye + CinemaLayout.turn(at * shift.away, yaw + shift.yaw, up)
    val rise = CinemaLayout.turn(V3(0f, (size - 1) * below(width, height), 0f), yaw + shift.yaw, up - tilt)
    return PanelPose(centre + rise, yaw + shift.yaw, tilt - up, size)
  }

  /** A pointer from [origin] along [direction] takes hold of panel [index] at [point], its bar. */
  fun take(index: Int, eye: V3, point: V3, origin: V3, direction: V3) {
    held = index
    lastApart = null
    resized = false
    radius = (point - eye).length().coerceAtLeast(0.1f)
    val (yaw, pitch) = aim(eye, origin, direction)
    lastYaw = yaw
    lastPitch = pitch
    shifts[index].let {
      it.goalYaw = it.yaw
      it.goalPitch = it.pitch
    }
  }

  /**
   * The held panel follows the pointer, and gets bigger for a positive [grow]. With a second hand on it, [apart] metres
   * from the first, it stays where it is and goes by how far apart they are instead.
   */
  fun drag(eye: V3, origin: V3, direction: V3, grow: Float, apart: Float?, seconds: Float) {
    val shift = shifts[held ?: return]
    val stretch = apart?.coerceAtLeast(CLOSEST)
    val amount = if (stretch == null) grow else lastApart?.let { ln(stretch / it) } ?: 0f
    lastApart = stretch
    if (amount != 0f) {
      shift.size.grow(amount)
      resized = true
    }
    val (yaw, pitch) = aim(eye, origin, direction)
    // Straight up or down there is no left or right.
    if (stretch == null && pitch in -85f..85f) shift.goalYaw += wrapped(yaw - lastYaw)
    if (stretch == null) {
      val steepest = steepest(shift)
      shift.goalPitch = (shift.goalPitch + pitch - lastPitch).coerceIn(-steepest - shift.usual, steepest - shift.usual)
    }
    lastYaw = yaw
    lastPitch = pitch
    val ease = 1 - exp(-seconds * 25)
    shift.yaw += (shift.goalYaw - shift.yaw) * ease
    shift.pitch += (shift.goalPitch - shift.pitch) * ease
  }

  /** Over someone who lies down, its usual place can be higher than anyone would drag it. */
  private fun steepest(shift: Shift) = maxOf(STEEPEST, abs(shift.usual))

  /** The held panel gets a step bigger (1) or smaller (-1): the thumb of the other hand swiped. */
  fun swipe(way: Int) {
    shifts[held ?: return].size.grow(way * SWIPE)
    resized = true
  }

  /** Lets the sizes follow what was asked for, every frame. True while either still changes. */
  fun step(seconds: Float): Boolean = shifts.count { it.size.step(seconds) } > 0

  /** Heeds what was picked in Settings, and shows there how things are. True when something was picked. */
  fun heed(sizes: PanelSizes): Boolean {
    var picked = false
    sizes.take(
        set = { index, size ->
          shifts[index].size.set(size)
          keep(shifts[index])
          picked = true
        },
        reset = {
          reset()
          picked = true
        })
    sizes.show(shifts[0].size.asked, shifts[1].size.asked)
    return picked
  }

  /** The bar is let go: its panel stays there. */
  fun release() {
    val shift = shifts[held ?: return]
    held = null
    shift.yaw = wrapped(shift.yaw)
    // (It stops where the hand left it, rather than catching up.)
    if (resized) shift.size.set(shift.size.shown)
    keep(shift)
  }

  private fun keep(shift: Shift) = save(shift.key, "${shift.yaw},${shift.pitch},${shift.away},${shift.size.asked}")

  /** Puts both back in their usual places, at their usual sizes. */
  fun reset() {
    held = null
    for (shift in shifts) {
      shift.yaw = 0f
      shift.pitch = 0f
      shift.away = 1f
      shift.size.set(1f)
      save(shift.key, null)
    }
  }

  /** Which way from [eye] the pointer meets the ball round the viewer that the bar slides on, in degrees. */
  private fun aim(eye: V3, origin: V3, direction: V3): Pair<Float, Float> {
    val from = origin - eye
    val along = from.dot(direction)
    val far = sqrt((along * along - from.dot(from) + radius * radius).coerceAtLeast(0f)) - along
    val at = from + direction * far
    val length = at.length().coerceAtLeast(0.001f)
    return atan2(at.x, at.z) / DEGREES to asin((at.y / length).coerceIn(-1f, 1f)) / DEGREES
  }

  companion object {
    /** How much one swipe of a thumb grows or shrinks what the other hand holds: about an eighth. */
    const val SWIPE = 0.12f

    private const val DEGREES = PI.toFloat() / 180
    private const val STEEPEST = 75f
    private const val NEAREST = 0.4f
    /** Hands any closer together than this count as this close, in metres. */
    private const val CLOSEST = 0.03f
    /** How far in front of a bar a pointer's line ends, in metres, so that nothing of it shows behind. */
    private const val IN_FRONT = 0.006f

    private fun wrapped(degrees: Float): Float = (degrees % 360f + 540f) % 360f - 180f

    /** How far the middle of the bar is below the middle of a panel [width] by [height] metres. */
    fun below(width: Float, height: Float, share: Float = 0.2f): Float =
        height / 2 + width * share / CinemaLayout.HANDLE_ASPECT * 1.6f

    /** The bar under a panel at [pose], [width] by [height] metres: as long as [share] of its width. */
    fun bar(pose: PanelPose, width: Float, height: Float, share: Float = 0.2f): CinemaLayout.Handle {
      val long = width * share
      val tall = long / CinemaLayout.HANDLE_ASPECT
      val below = CinemaLayout.turn(V3(0f, -below(width, height, share), 0f), pose.yaw, -pose.tilt)
      return CinemaLayout.Handle(pose.centre + below, long, tall, pose.yaw, -pose.tilt)
    }

    /**
     * Where the line of a pointer on [bar], or holding it, ends: on the bar itself, just in front of it, and never
     * beside or beyond it. The bar can be caught a little off its edge, and follows the hand that holds it gently.
     */
    fun touch(bar: CinemaLayout.Handle, origin: V3, direction: V3): V3 {
      val normal = CinemaLayout.turn(V3(0f, 0f, 1f), bar.yaw, bar.pitch)
      val right = CinemaLayout.turn(V3(1f, 0f, 0f), bar.yaw, bar.pitch)
      val up = CinemaLayout.turn(V3(0f, 1f, 0f), bar.yaw, bar.pitch)
      val facing = direction.dot(normal)
      val far = if (facing < 0.05f) 0f else (bar.centre - origin).dot(normal) / facing
      val at = if (far <= 0f) V3(0f, 0f, 0f) else origin + direction * far - bar.centre
      val reach = (bar.width - bar.height) / 2
      val across = at.dot(right).coerceIn(-reach, reach)
      val high = at.dot(up).coerceIn(-bar.height / 4, bar.height / 4)
      return bar.centre + right * across + up * high - normal * IN_FRONT
    }

    /** How far along a pointer from [origin] it meets [bar], or null. Generous, but never on the panel above. */
    fun hit(bar: CinemaLayout.Handle, origin: V3, direction: V3): Float? {
      val facing = direction.dot(CinemaLayout.turn(V3(0f, 0f, 1f), bar.yaw, bar.pitch))
      if (facing < 0.05f) return null
      val far = (bar.centre - origin).dot(CinemaLayout.turn(V3(0f, 0f, 1f), bar.yaw, bar.pitch)) / facing
      if (far <= 0f) return null
      val at = origin + direction * far - bar.centre
      val across = at.dot(CinemaLayout.turn(V3(1f, 0f, 0f), bar.yaw, bar.pitch))
      val high = at.dot(CinemaLayout.turn(V3(0f, 1f, 0f), bar.yaw, bar.pitch))
      return far.takeIf { across in -bar.width * 0.75f..bar.width * 0.75f && high in -bar.height * 3..bar.height * 1.55f }
    }
  }
}
