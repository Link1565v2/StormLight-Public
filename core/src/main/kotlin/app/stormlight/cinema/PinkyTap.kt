package app.stormlight.cinema

/**
 * A bare hand's thumb that taps its little finger, which brings back what was thrown last. It is guarded as the hold that
 * locks the hands is: the hand is raised to about where the viewer looks and already still when the tap begins, and the
 * other fingers are clear of the thumb ([LockPose]), so that neither a fist nor a hand in the lap does it. Then the
 * fingers meet for a moment and part again ([FingerHold]).
 */
class PinkyTap {
  private val pinch = MiddlePinch()
  private val pose = LockPose(little = true)
  private val tap = FingerHold { Long.MAX_VALUE }
  /** The pinch that is on, or just was, looked meant from its start. */
  private var meant = false
  private var meantAt = 0L
  private var touchedAt = NEVER

  /**
   * Every frame. [joints], [head] and [forward] are as for [LockPose]; [joints] is null while the hand can't be seen.
   * [busy]: the hand does something else, or may do nothing. Returns true once for each tap, when the fingers part.
   */
  fun update(joints: FloatArray?, head: FloatArray, forward: FloatArray, busy: Boolean, now: Long): Boolean {
    if (joints == null) {
      reset()
      return false
    }
    fun apart(finger: Int): Float {
      val at = finger * FistShape.STRIDE
      return V3(joints[at] - joints[THUMB], joints[at + 1] - joints[THUMB + 1], joints[at + 2] - joints[THUMB + 2]).length()
    }
    val looks = pose.update(joints, head, forward, now)
    // (The same rule as for the middle finger, with the two changed over.)
    val touches = pinch.update(apart(10), apart(25), apart(20), apart(15))
    if (touches) {
      if (now - touchedAt >= APART) {
        meant = looks
        meantAt = now
      }
      if (looks) meantAt = now else if (now - meantAt >= UNMEANT) meant = false
      touchedAt = now
    }
    if (busy) meant = false
    return tap.update(touches, now, looks) == FingerHold.Result.Tap && meant
  }

  /** Whether the hand is at it, or was a moment ago, so that nothing else is made of its fingers. */
  fun owns(now: Long) = meant && now - touchedAt < AFTER

  private fun reset() {
    pinch.reset()
    pose.reset()
    tap.reset()
    meant = false
    touchedAt = NEVER
  }

  private companion object {
    const val THUMB = 5 * FistShape.STRIDE
    const val NEVER = -100_000L
    /** Fingers apart for this long, in milliseconds, begin anew when they meet. */
    const val APART = 100L
    const val UNMEANT = 200L
    const val AFTER = 300L
  }
}
