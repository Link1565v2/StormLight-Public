package app.stormlight.cinema

import kotlin.math.abs
import kotlin.math.sqrt

/**
 * Whether two bare hands seem to hold something like a ball between them, from their joints (see [FistShape]): the palms face
 * each other with the fingers curved round it, and the hands stay as far apart as they were, so that they move as one.
 */
class BallShape {
  private var held = false
  /** From the left hand to the right, as it has been lately. */
  private var usual = V3(0f, 0f, 0f)
  private var steadySince = 0L
  private var last = 0L

  fun update(left: FloatArray, right: FloatArray, now: Long): Boolean {
    val apart = at(right, PALM) - at(left, PALM)
    val gap = apart.length()
    if (now - last > LOST || (apart - usual).length() > LOOSE) {
      usual = apart
      steadySince = now
      held = false
    } else usual = usual + (apart - usual) * 0.03f
    last = now
    val fits = if (held) gap in SMALLEST - 0.02f..LARGEST + 0.05f else gap in SMALLEST..LARGEST
    held = fits && now - steadySince >= STEADY && round(left, apart * (1 / gap)) && round(right, apart * (-1 / gap))
    return held
  }

  /** Whether this hand's palm looks along [toward], to the other hand, and its fingers curve that way. */
  private fun round(hand: FloatArray, toward: V3): Boolean {
    val wrist = at(hand, WRIST)
    val flat = (at(hand, KNUCKLES.first()) - wrist).cross(at(hand, KNUCKLES.last()) - wrist)
    val size = flat.length()
    if (size < 1e-6f) return false
    // (Which side of it is the palm's, the fingers say: they only curl one way.)
    if (abs(flat.dot(toward)) / size < (if (held) 0.3f else 0.5f)) return false
    var curve = 0f
    for (knuckle in KNUCKLES) curve += (at(hand, knuckle + 3) - at(hand, knuckle)).dot(toward) / KNUCKLES.size
    return curve > (if (held) 0f else 0.012f)
  }

  private fun at(joints: FloatArray, joint: Int) =
      V3(joints[joint * FistShape.STRIDE], joints[joint * FistShape.STRIDE + 1], joints[joint * FistShape.STRIDE + 2])

  companion object {
    private const val PALM = 0
    private const val WRIST = 1
    private val KNUCKLES = listOf(7, 12, 17, 22)
    /** From palm to palm, in metres: from a tennis ball to a big exercise ball. */
    const val SMALLEST = 0.07f
    const val LARGEST = 0.5f
    /** How much one hand may move beside the other. */
    private const val LOOSE = 0.07f
    /** How long they are held so before it means anything, in milliseconds. */
    private const val STEADY = 100L
    private const val LOST = 400L
  }
}
