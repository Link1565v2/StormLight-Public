package app.stormlight.scene

import app.stormlight.cinema.BarHands
import app.stormlight.cinema.CinemaLayout
import app.stormlight.cinema.PanelEye
import app.stormlight.cinema.PanelMove
import app.stormlight.cinema.PanelPose
import app.stormlight.cinema.V3
import kotlin.math.abs
import org.joml.Vector3f

/**
 * The grab bars under the menu (0) and the player bar (1), and the controller or bare hand that
 * holds one. For the graphics thread. The Quest version has its own (CinemaStage), as it has no [Board]s.
 */
class PanelBars(val move: PanelMove, private val clock: () -> Long = { System.nanoTime() / 1_000_000 }) {
  private val bars = arrayOfNulls<CinemaLayout.Handle>(2)
  private val holding = BarHands<HandInput>()
  private var eye = V3(0f, 0f, 0f)

  /** The hand that holds a bar. */
  val hand: HandInput?
    get() = holding.holder

  /** Whether what [hand] presses is for a panel it moves or resizes, and for nothing else. */
  fun owns(hand: HandInput) = holding.owns(hand)

  /** The bar a pointer is on, which lights up. */
  var hovered: Int? = null

  /** The bars to draw, each with whether it is lit. */
  val shown: List<Pair<CinemaLayout.Handle, Boolean>>
    get() = bars.mapIndexedNotNull { i, bar -> bar?.let { it to (i == (move.held ?: hovered)) } }

  /** The bar under panel [index], while it shows. */
  fun of(index: Int): CinemaLayout.Handle? = bars[index]

  private val seat = PanelEye()

  /**
   * Once a frame, before [place]: the eyes the panels float round, which are the viewer's own rather than the seat's
   * [eye] ([PanelEye]). [head]: where they really are, if that's known. [shows]: a panel does.
   */
  fun eyes(head: V3?, eye: Vector3f, shows: Boolean, seconds: Float): Vector3f {
    seat.follow(head, eye.v3(), shows, move.held != null, clock(), seconds)
    return Vector3f(eye).add(seat.offset.x, seat.offset.y, seat.offset.z)
  }

  /** Moves panel [index], usually at [board], to where the viewer has put it, as big as they made it, with its bar under it. */
  fun place(index: Int, board: Board?, eye: Vector3f): Board? {
    this.eye = eye.v3()
    val moved =
        board?.let {
          val at = move.pose(index, this.eye, it.centre.v3() - this.eye, degrees(it.yaw), degrees(it.tilt), it.width, it.height)
          Board(Vector3f(at.centre.x, at.centre.y, at.centre.z), it.width * at.size, it.height * at.size, radians(at.tilt), radians(at.yaw))
        }
    under(index, moved)
    return moved
  }

  /** Puts the bar of panel [index] under it at [board], without moving the panel; none for null. */
  fun under(index: Int, board: Board?, share: Float = 0.2f) {
    bars[index] =
        board?.let { PanelMove.bar(PanelPose(it.centre.v3(), degrees(it.yaw), degrees(it.tilt)), it.width, it.height, share) }
  }

  /** The bar a pointer is on, and how far along it. */
  fun at(ray: Ray): Pair<Int, Float>? =
      bars.indices
          .mapNotNull { i -> bars[i]?.let { PanelMove.hit(it, ray.origin.v3(), ray.direction.v3()) }?.let { i to it } }
          .minByOrNull { it.second }

  /** The line to draw from [hand]'s pointer when it holds a bar or is on one, which ends there; null for any other. */
  fun line(hand: HandInput): Pair<Ray, Float>? {
    val ray = hand.ray ?: return null
    val index = (if (hand === this.hand) move.held else null) ?: at(ray)?.first ?: return null
    return bars[index]?.let { line(ray, it) }
  }

  /** The line from [ray]'s start to [bar], which it is on or holds. */
  fun line(ray: Ray, bar: CinemaLayout.Handle): Pair<Ray, Float> {
    val end = PanelMove.touch(bar, ray.origin.v3(), ray.direction.v3())
    val way = Vector3f(end.x, end.y, end.z).sub(ray.origin)
    val length = way.length().coerceAtLeast(0.001f)
    // (The same start, so that it still follows the hand until the picture is drawn.)
    return Ray(ray.origin, way.div(length), ray.up) to length
  }

  /**
   * A trigger, pinch or grip that starts on a bar holds it until let go: the stick then resizes the panel, and so does the
   * other hand, by pressing as well and moving apart or together ([BarHands]), or, bare, by swiping its thumb forward or back. The hands that do so have nothing else
   * pressed, as far as the rest of the app can tell. [locked]: bare hands may not.
   * [gripped]: the panel itself that a grip takes hold of, where that is allowed too.
   */
  fun hands(input: List<HandInput>, seconds: Float, locked: Boolean = false, gripped: (Ray) -> Int? = { null }) {
    holding.nextFrame()
    val now = clock()
    // (Twice, so that it doesn't matter which of two hands that press at once is asked first.)
    repeat(2) {
      for (hand in input) {
        val ray = hand.ray
        holding.follow(
            hand, ray != null && (hand.select || hand.grip), allowed = !(hand.bare && locked),
            take = { ray != null && take(hand, ray, gripped) }, release = move::release,
            bare = hand.bare, now = now)
      }
    }
    val hand = holding.holder
    val ray = hand?.ray
    var resizing = false
    // (A panel that went away while held stays where it was.)
    val stretcher = holding.stretcher(now)
    val shows = move.held?.let { bars[it] } != null
    if (hand != null && ray != null && shows) {
      // (Up or forward pushes it away, so it gets smaller; down or back brings it in.)
      val grow = if (abs(hand.y) > 0.25f) -hand.y * seconds * 0.9f else 0f
      val apart = stretcher?.let(::at)?.let { other -> at(hand)?.distance(other) }
      resizing = grow != 0f || apart != null
      // (A pinch out of sight for a moment, or one that ends, leaves the panel where it is.)
      if (!holding.slipping) move.drag(eye, ray.origin.v3(), ray.direction.v3(), grow, apart, seconds)
    }
    if (hand != null && shows) {
      for (other in input) {
        // (With two hands stretching it, a thumb that slides over a pinching finger isn't a swipe.)
        if (other === hand || other === stretcher || other.bare && locked) continue
        if (other.swiped and HandInput.FORWARD != 0) move.swipe(-1) else if (other.swiped and HandInput.BACK != 0) move.swipe(1)
      }
    }
    move.step(seconds)
    for (one in input) {
      val owned = holding.owns(one)
      if (owned) {
        one.select = false
        one.selectPressed = false
        one.grip = false
      }
      // No other stick turns or scrolls anything while a panel is being resized.
      if (owned || resizing) {
        one.x = 0f
        one.y = 0f
      }
      // While a bar is held, a thumb does nothing else.
      if (hand != null) one.swiped = 0
    }
  }

  private fun take(hand: HandInput, ray: Ray, gripped: (Ray) -> Int?): Boolean {
    val index = at(ray)?.first ?: (if (hand.grip) gripped(ray) else null) ?: return false
    val bar = bars[index] ?: return false
    move.take(index, eye, bar.centre, ray.origin.v3(), ray.direction.v3())
    return true
  }

  /** Where a hand is: a bare one's pinch, or its controller. */
  private fun at(hand: HandInput): Vector3f? = hand.fingers ?: hand.ray?.origin

  private fun Vector3f.v3() = V3(x, y, z)
  private fun degrees(radians: Float) = Math.toDegrees(radians.toDouble()).toFloat()
  private fun radians(degrees: Float) = Math.toRadians(degrees.toDouble()).toFloat()
}
