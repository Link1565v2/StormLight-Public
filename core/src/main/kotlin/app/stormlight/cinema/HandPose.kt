package app.stormlight.cinema

import kotlin.math.PI
import kotlin.math.acos
import kotlin.math.asin
import kotlin.math.atan2

/**
 * How a hand is held: [at] the middle of its palm, [forward] from the wrist to the knuckles, [back] out of the back of
 * the hand, and what each finger does. [fingers]: for the thumb and then each finger how far it leans to the thumb's
 * side, how far it bends down at the knuckle, and how far it curls beyond that, in degrees.
 */
class HandPose(val right: Boolean, val at: V3, val forward: V3, val back: V3, val fingers: FloatArray = Rest) {
  fun moved(at: V3, forward: V3, back: V3) = HandPose(right, at, forward, back, fingers)

  /** The same hand by a head at [there] as it is by one at [here]: for a hand tracked in the room, by someone who sits in a cinema. */
  fun carried(here: Eyes, there: Eyes): HandPose {
    fun turned(v: V3) = there.right * v.dot(here.right) + there.up * v.dot(here.up) + there.forward * v.dot(here.forward)
    return moved(there.at + turned(at - here.at), turned(forward), turned(back))
  }

  /** Where a head is, and the way it looks. */
  class Eyes(val at: V3, val forward: V3, val up: V3) {
    val right = up.cross(forward)
  }

  companion object {
    const val FINGERS = 15
    val Rest = floatArrayOf(42f, 22f, 18f, 4f, 14f, 26f, 1f, 16f, 30f, -2f, 18f, 32f, -6f, 20f, 32f)
    val Fist = floatArrayOf(22f, 26f, 74f, 0f, 78f, 98f, 0f, 80f, 100f, 0f, 80f, 100f, -2f, 80f, 98f)
    /** Round something the size of a tomato. */
    val Holding = floatArrayOf(48f, 58f, 24f, 8f, 34f, 46f, 2f, 38f, 50f, -4f, 40f, 50f, -10f, 42f, 48f)

    private const val DEGREES = 180 / PI.toFloat()
    // OpenXR's order of joints.
    private const val PALM = 0
    private const val WRIST = 1
    private const val THUMB = 3
    private const val INDEX = 7
    private const val MIDDLE = 12
    private const val LITTLE = 22

    /** From a bare hand's [joints] in OpenXR's order ([FistShape.STRIDE] numbers each), in a world where z is [ahead] (1) or behind (-1). Null for nonsense. */
    fun of(right: Boolean, joints: FloatArray, ahead: Float = 1f): HandPose? {
      fun at(j: Int) = V3(joints[j * FistShape.STRIDE], joints[j * FistShape.STRIDE + 1], joints[j * FistShape.STRIDE + 2] * ahead)
      val forward = at(MIDDLE) - at(WRIST)
      val across = at(INDEX) - at(LITTLE)
      if (!(forward.length() > 0.02f && across.length() > 0.01f)) return null
      val f = forward.normalized()
      // To the thumb's side, square to the way the hand points.
      val side = (across - f * across.dot(f)).normalized()
      val back = if (right) side.cross(f) else f.cross(side)
      val out = FloatArray(FINGERS)
      for (finger in 0 until 5) {
        val first = if (finger == 0) THUMB else INDEX + (finger - 1) * 5
        val bone = (at(first + 1) - at(first)).normalized()
        val next = (at(first + 2) - at(first + 1)).normalized()
        out[finger * 3] = asin(bone.dot(side).coerceIn(-1f, 1f)) * DEGREES
        out[finger * 3 + 1] = atan2(-bone.dot(back), bone.dot(f)) * DEGREES
        out[finger * 3 + 2] = acos(bone.dot(next).coerceIn(-1f, 1f)) * DEGREES
      }
      return HandPose(right, at(PALM), f, back, limited(out))
    }

    /** What the hand round a controller looks like, whose pointer starts [at] and goes [forward], with [up] on top. */
    fun controller(right: Boolean, at: V3, forward: V3, up: V3, trigger: Boolean, grip: Boolean, holding: Boolean = false): HandPose {
      val f = forward.normalized()
      val side = up.cross(f).normalized() * if (right) 1f else -1f
      val fingers = (if (holding) Holding else Rest).copyOf()
      if (!holding) {
        // Lightly round the handle, and tight while a button is pressed.
        for (finger in 2 until 5) {
          fingers[finger * 3 + 1] = if (grip) 72f else 44f
          fingers[finger * 3 + 2] = if (grip) 92f else 58f
        }
        fingers[4] = if (trigger) 58f else 20f
        fingers[5] = if (trigger) 72f else 30f
        fingers[1] = 34f
      }
      return HandPose(right, at - f * 0.055f - up.normalized() * 0.012f, f, (side * 0.92f + up.normalized() * 0.38f).normalized(), fingers)
    }

    /** Only what a hand can do, whatever a hand tracker or another app says. */
    fun limited(fingers: FloatArray) = FloatArray(FINGERS) { i ->
      val value = fingers[i].takeIf { it.isFinite() } ?: Rest[i]
      when (i % 3) {
        0 -> if (i == 0) value.coerceIn(-30f, 75f) else value.coerceIn(-25f, 25f)
        1 -> value.coerceIn(-30f, 95f)
        else -> value.coerceIn(0f, 110f)
      }
    }

    fun mix(a: HandPose, b: HandPose, t: Float) =
        HandPose(
            b.right, a.at + (b.at - a.at) * t, (a.forward + (b.forward - a.forward) * t).normalized(), (a.back + (b.back - a.back) * t).normalized(),
            FloatArray(FINGERS) { a.fingers[it] + (b.fingers[it] - a.fingers[it]) * t })
  }
}
