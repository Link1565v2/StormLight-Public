package app.stormlight.cinema

import kotlin.math.abs

/** Notices when a viewer has really got up or sat down, from how far their head is above where it was measured. */
class Posture {
  private var since: Long? = null
  private var way = 0

  /**
   * [up]: how far the head is from where it was, in metres. True once it has stayed well away for a moment, so
   * a stretch, a jump or picking something up doesn't count. Where people sit ([standing] false), getting up takes
   * longer to count, so that a look over the seats in front is possible. [now] is in milliseconds.
   */
  fun changed(up: Float, now: Long, standing: Boolean = true): Boolean {
    val heading = if (abs(up) < MOVED) 0 else if (up > 0) 1 else -1
    if (heading == 0 || heading != way) since = now.takeIf { heading != 0 }
    way = heading
    val start = since ?: return false
    if (now - start < if (heading < 0) DOWN_AFTER else if (standing) UP_AFTER else UP_SEATED_AFTER) return false
    reset()
    return true
  }

  fun reset() {
    since = null
    way = 0
  }

  private companion object {
    const val MOVED = 0.28f
    const val UP_AFTER = 900L
    const val UP_SEATED_AFTER = 5_000L
    /** Longer, since people crouch for a while. */
    const val DOWN_AFTER = 2_500L
  }
}
