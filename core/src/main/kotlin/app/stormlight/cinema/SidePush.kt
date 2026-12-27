package app.stormlight.cinema

/**
 * A stick (or an arrow key) pushed left or right. It turns the view, or, while the player bar is open, skips
 * back or ahead in what plays. Held, it repeats. What it began as it stays until it is let go, so a bar that comes up
 * while the viewer turns doesn't make the film jump.
 */
class SidePush {
  enum class Does { Nothing, Turn, Skip }

  private var held = 0
  private var next = 0L

  /** Whether the push that is held now skips. */
  var skips = false
    private set

  /** Every frame: [way] is 1 to the right, -1 to the left, 0 let go. [now] is in milliseconds. */
  fun push(way: Int, barOpen: Boolean, now: Long): Does {
    if (way == 0) {
      held = 0
      skips = false
      return Does.Nothing
    }
    if (held == 0) skips = barOpen
    else if (skips != barOpen) return Does.Nothing
    val fresh = way != held
    if (!fresh && now < next) return Does.Nothing
    next = now + if (fresh) FIRST else if (skips) SKIP_REPEAT else TURN_REPEAT
    held = way
    return if (skips) Does.Skip else Does.Turn
  }

  private companion object {
    const val FIRST = 450L
    const val TURN_REPEAT = 250L
    /** Slower, so the player can keep up and the viewer can see where they are. */
    const val SKIP_REPEAT = 400L
  }
}
