package app.stormlight.cinema

import kotlin.math.min
import kotlin.math.sqrt

/**
 * Whether a bare hand that holds something begins to open, from its joints in OpenXR's order (as [FistShape] has them).
 * The headset says a pinch or a fist is over only once the fingers are well apart, by when a swing is over too. This
 * compares the hand with how tightly it held, so it knows sooner. Good only for a hand that throws: one at rest wavers.
 */
class LetGo {
  private var gap = Float.MAX_VALUE
  private var curl = Float.MAX_VALUE

  /** Every frame. [holds]: the headset takes the hand for a closed one. */
  fun update(joints: FloatArray, holds: Boolean): Boolean {
    if (!holds) {
      reset()
      return false
    }
    val apart = apart(joints, THUMB_TIP, INDEX_TIP)
    var straight = 0f
    for (knuckle in INDEX..LITTLE step 5) {
      straight += apart(joints, WRIST, knuckle + 3) / apart(joints, WRIST, knuckle).coerceAtLeast(0.01f) / 4
    }
    gap = min(gap, apart)
    curl = min(curl, straight)
    return apart > gap + GAP || straight > curl + CURL
  }

  fun reset() {
    gap = Float.MAX_VALUE
    curl = Float.MAX_VALUE
  }

  private fun apart(joints: FloatArray, a: Int, b: Int): Float {
    val x = joints[a * FistShape.STRIDE] - joints[b * FistShape.STRIDE]
    val y = joints[a * FistShape.STRIDE + 1] - joints[b * FistShape.STRIDE + 1]
    val z = joints[a * FistShape.STRIDE + 2] - joints[b * FistShape.STRIDE + 2]
    return sqrt(x * x + y * y + z * z)
  }

  private companion object {
    const val WRIST = 1
    const val THUMB_TIP = 5
    const val INDEX = 7
    const val INDEX_TIP = 10
    const val LITTLE = 22
    /** How much further the finger and thumb are apart than at their closest, in metres. */
    const val GAP = 0.015f
    /** How much straighter the fingers are than at their most curled, as [FistShape] measures it. */
    const val CURL = 0.2f
  }
}
