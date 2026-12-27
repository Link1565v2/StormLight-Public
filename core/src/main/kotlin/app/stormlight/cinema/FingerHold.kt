package app.stormlight.cinema

/**
 * Whether a bare hand pinches with its middle finger, and no other. Distances are from each fingertip to
 * the tip of the thumb, in metres, so it is the finger that decides and not what a headset calls it.
 */
class MiddlePinch {
  var pinched = false
    private set

  /** [seen]: the headset itself says the middle finger pinches. It is slow to see one that is half hidden. */
  fun update(index: Float, middle: Float, ring: Float, little: Float, seen: Boolean = false): Boolean {
    // Closed below one distance and open again only past a longer one, so a pinch doesn't flutter.
    val closed = middle < (if (pinched) OPENS else CLOSES) || (seen && middle < SEEN)
    // A closing hand brings the other fingertips along: the one clearly nearest the thumb is meant, and the
    // finger that pinches already keeps it when they are about the same.
    val margin = if (pinched) -MARGIN else MARGIN
    pinched = closed && middle + margin < minOf(index, ring, little)
    return pinched
  }

  fun reset() {
    pinched = false
  }

  private companion object {
    const val CLOSES = 0.022f
    const val OPENS = 0.036f
    const val SEEN = 0.05f
    const val MARGIN = 0.006f
  }
}

/**
 * Tells a tap of a pinch from one that is held for [holdMs], which is asked every frame. Only time in which the pinch was really seen
 * counts, so a hand the headset loses for a moment neither gets there early nor has to start again.
 */
class FingerHold(private val holdMs: () -> Long) {
  enum class Result { None, Tap, Held }

  private var active = false
  /** Already used for something, so nothing more comes of it until it is let go. */
  private var spent = false
  private var pinchedFor = 0L
  private var last = 0L
  private var openFor = 0L
  private var lostFor = 0L

  /** How much of the hold is done, from 0 to 1, or null while there is none to show: a tap shows nothing. */
  val progress: Float?
    get() = if (active && !spent && pinchedFor >= SHOW_AFTER) (pinchedFor.toFloat() / holdMs()).coerceIn(0f, 1f) else null

  /** Every frame. [pinched] is null while the hand can't be seen. [now] is in milliseconds. */
  fun update(pinched: Boolean?, now: Long): Result {
    // (A frame that took long says little about what the hand did meanwhile.)
    val step = (now - last).coerceIn(0L, LONGEST_STEP)
    last = now
    if (pinched == true) {
      if (!active) {
        reset()
        active = true
        return Result.None
      }
      // (Time since a gap is no pinching.)
      if (openFor == 0L && lostFor == 0L) pinchedFor += step
      openFor = 0L
      lostFor = 0L
      if (spent || pinchedFor < holdMs()) return Result.None
      spent = true
      return Result.Held
    }
    if (!active) return Result.None
    if (pinched == null) {
      lostFor += step
      if (lostFor >= LOST) reset()
      return Result.None
    }
    openFor += step
    if (openFor < OPEN) return Result.None
    val tap = !spent && pinchedFor < TAP
    reset()
    return if (tap) Result.Tap else Result.None
  }

  /** The pinch turned out to be for something else. */
  fun spend() {
    spent = true
  }

  /** The hand is gone, or holds a controller. */
  fun reset() {
    active = false
    spent = false
    pinchedFor = 0L
    openFor = 0L
    lostFor = 0L
  }

  companion object {
    private const val LOCK_MS = 1_000L
    private const val UNLOCK_MS = 2_000L

    /** How long a middle-finger pinch is held to lock bare hands, or to unlock them once [locked]. */
    fun lockMs(locked: Boolean) = if (locked) UNLOCK_MS else LOCK_MS

    private const val TAP = 700L
    private const val SHOW_AFTER = 350L
    /** How long a pinch must look open before it is taken as let go. */
    private const val OPEN = 100L
    /** How long a hand may be out of sight and still carry on. */
    private const val LOST = 500L
    private const val LONGEST_STEP = 100L
  }
}
