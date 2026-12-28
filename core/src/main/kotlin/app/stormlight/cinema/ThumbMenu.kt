package app.stormlight.cinema

import kotlin.math.abs
import kotlin.math.exp

/**
 * A bare hand's thumb on the main menu: a swipe forward or back along the index finger glides the page up or down, and
 * a tap presses what the hand points at. Times are in milliseconds.
 */
class ThumbMenu {
  /** What to press, across and down the menu from its top left corner, from 0 to 1. */
  class Press(val u: Float, val v: Float)

  private val pinching = BooleanArray(2)
  private val pinchedAt = LongArray(2) { NEVER }
  private val waiting = arrayOfNulls<Press>(2)
  private val tappedAt = LongArray(2) { NEVER }
  private var left = 0f
  private var quietUntil = NEVER

  /**
   * Every frame, for the left (0) and right (1) hand: whether it pinches or makes a fist. The headset may see a pinch as a
   * tap too, and the pinch presses by itself, so a tap close to one is dropped.
   */
  fun pinch(hand: Int, now: Long, closed: Boolean) {
    pinching[hand] = closed
    if (!closed) return
    pinchedAt[hand] = now
    waiting[hand] = null
  }

  /** The thumb tapped while the hand pointed at [at], or at nothing. Pressed a moment later: see [due]. */
  fun tap(hand: Int, now: Long, at: Press?) {
    if (at == null || now < quietUntil || pinching[hand] || now - pinchedAt[hand] < AFTER_PINCH || now - tappedAt[hand] < AGAIN) return
    tappedAt[hand] = now
    waiting[hand] = at
  }

  /** What is to be pressed now, once it is sure that the tap wasn't the start of a pinch. */
  fun due(now: Long): Press? {
    for (hand in 0..1) {
      val press = waiting[hand] ?: continue
      if (now - tappedAt[hand] < SURE) continue
      waiting[hand] = null
      return press
    }
    return null
  }

  /** The thumb swiped: [way] is 1 for up the page, -1 for down it. */
  fun swipe(way: Int, now: Long) {
    if (now < quietUntil) return
    // The other way stops what is still to come first.
    if (left * way < 0) left = 0f
    left = (left + way * SWIPE).coerceIn(-MOST, MOST)
  }

  /** How far to scroll in this frame, in notches of a mouse wheel, up the page above 0. */
  fun scroll(seconds: Float): Float {
    if (left == 0f) return 0f
    val part = if (abs(left) < 0.02f) left else left * (1 - exp(-seconds * SPEED))
    left -= part
    return part
  }

  /**
   * A hand holds a panel or the screen by its bar, and the other's thumb resizes that: nothing scrolls, nor for a moment
   * after, as the last swipe can end later than the hold.
   */
  fun resizing(now: Long) {
    quietUntil = now + AFTER_RESIZE
    stop()
  }

  /** The menu closed, or the hands do something else. */
  fun stop() {
    left = 0f
    waiting.fill(null)
  }

  private companion object {
    const val NEVER = Long.MIN_VALUE / 2
    const val SURE = 150L
    const val AFTER_PINCH = 400L
    const val AGAIN = 250L
    const val AFTER_RESIZE = 800L
    /** One swipe: about half of what a page shows. */
    const val SWIPE = 5f
    const val MOST = 15f
    const val SPEED = 10f
  }
}
