package app.stormlight.cinema

import kotlin.math.sqrt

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
 * Whether a hand that pinches with its middle finger is meant to lock or unlock, rather than resting or busy: it is
 * raised to about where the viewer looks, keeps still, and only the middle finger is at the thumb. A hand at ease in
 * the lap has its fingertips together too, and one that gestures or reaches passes through the same shape.
 * [little]: the same for one that pinches with its little finger (see [PinkyTap]).
 */
class LockPose(private val little: Boolean = false) {
  private val rest = FloatArray(3)
  private var movedAt: Long? = null

  /**
   * Every frame the hand is seen. [joints] are OpenXR's, four numbers each; [head] is where the viewer's head is and
   * [forward] the way it looks (of length 1), both in the same space as the joints. [now] is in milliseconds.
   */
  fun update(joints: FloatArray, head: FloatArray, forward: FloatArray, now: Long): Boolean {
    if (movedAt == null || apart(joints, PALM, rest) > STILL) {
      joints.copyInto(rest, 0, PALM, PALM + 3)
      movedAt = now
    }
    val x = joints[PALM] - head[0]
    val y = joints[PALM + 1] - head[1]
    val z = joints[PALM + 2] - head[2]
    val raised = x * forward[0] + y * forward[1] + z * forward[2] > IN_VIEW * sqrt(x * x + y * y + z * z)
    val thumb = joints.copyOfRange(THUMB, THUMB + 3)
    val middle = apart(joints, MIDDLE, thumb)
    val touching = if (little) apart(joints, LITTLE, thumb) else middle
    val clear = touching < TOUCHES && apart(joints, INDEX, thumb) > touching + CLEAR && (!little || middle > touching + CLEAR)
    return raised && clear && now - movedAt!! >= SETTLES
  }

  /** The hand is gone. */
  fun reset() {
    movedAt = null
  }

  private fun apart(joints: FloatArray, i: Int, from: FloatArray): Float {
    val x = joints[i] - from[0]
    val y = joints[i + 1] - from[1]
    val z = joints[i + 2] - from[2]
    return sqrt(x * x + y * y + z * z)
  }

  private companion object {
    // Where each joint starts among the numbers.
    const val PALM = 0
    const val THUMB = 5 * 4
    const val INDEX = 10 * 4
    const val MIDDLE = 15 * 4
    const val LITTLE = 25 * 4
    /** The cosine of how far from the middle of the view the hand may be: 45 degrees. A lap is some 60 or more down. */
    const val IN_VIEW = 0.707f
    /** How far the hand may stray, in metres, and how long it must have been still after going further. */
    const val STILL = 0.05f
    const val SETTLES = 300L
    /** The fingertips' joints are inside them, so they are never closer than about 0.015. */
    const val TOUCHES = 0.03f
    /** How much further from the thumb the index finger is than the middle one. */
    const val CLEAR = 0.02f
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
  /** How much of that counts towards the hold, and for how long it hasn't looked meant. */
  private var heldFor = 0L
  private var unmeantFor = 0L
  private var last = 0L
  private var openFor = 0L
  private var lostFor = 0L
  /** The hand was out of sight at some time in this pinch. */
  private var lost = false

  /** How much of the hold is done, from 0 to 1, or null while there is none to show: a tap shows nothing. */
  val progress: Float?
    get() = if (active && !spent && heldFor >= SHOW_AFTER) (heldFor.toFloat() / holdMs()).coerceIn(0f, 1f) else null

  /**
   * Every frame. [pinched] is null while the hand can't be seen. [now] is in milliseconds. [meant]: the hand looks as if it
   * means it (see [LockPose]). Without that the hold starts again, and a pinch that mostly lacked it is no tap either: hands at
   * rest close by themselves. Nor is one in which the hand went out of sight.
   */
  fun update(pinched: Boolean?, now: Long, meant: Boolean = true): Result {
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
      if (openFor == 0L && lostFor == 0L) {
        pinchedFor += step
        if (meant) heldFor += step
      }
      unmeantFor = if (meant) 0L else unmeantFor + step
      if (unmeantFor >= UNMEANT) heldFor = 0L
      openFor = 0L
      lostFor = 0L
      if (spent || heldFor < holdMs()) return Result.None
      spent = true
      return Result.Held
    }
    if (!active) return Result.None
    if (pinched == null) {
      lost = true
      lostFor += step
      if (lostFor >= LOST) reset()
      return Result.None
    }
    openFor += step
    if (openFor < OPEN) return Result.None
    val tap = !spent && !lost && pinchedFor < TAP && heldFor >= SURE && heldFor * 2 >= pinchedFor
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
    heldFor = 0L
    unmeantFor = 0L
    openFor = 0L
    lostFor = 0L
    lost = false
  }

  companion object {
    private const val LOCK_MS = 1_000L
    private const val UNLOCK_MS = 2_000L

    /** How long a middle-finger pinch is held to lock bare hands, or to unlock them once [locked]. */
    fun lockMs(locked: Boolean) = if (locked) UNLOCK_MS else LOCK_MS

    private const val TAP = 700L
    /** The shortest tap: a finger that only seems to touch for a frame or two is none. */
    private const val SURE = 40L
    private const val SHOW_AFTER = 350L
    /** How long a pinch must look open before it is taken as let go. */
    private const val OPEN = 100L
    /** How long a hand may be out of sight and still carry on. */
    private const val LOST = 500L
    /** How long a hold may look unmeant, as when a finger is hidden, before it starts again. */
    private const val UNMEANT = 200L
    private const val LONGEST_STEP = 100L
  }
}
