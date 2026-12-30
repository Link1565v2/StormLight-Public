package app.stormlight.quest

import android.util.Log
import app.stormlight.cinema.FistShape
import app.stormlight.cinema.HandPose
import app.stormlight.cinema.LockPose
import app.stormlight.cinema.MiddlePinch
import app.stormlight.cinema.V3
import com.meta.spatial.core.SpatialSDKExperimentalAPI
import com.meta.spatial.runtime.Scene

/**
 * Bare hands' middle-finger pinches, straight from the headset's hand tracking: Meta's SDK passes on only the
 * index finger's (as A or X), the ring finger's (B or Y) and the little finger's (the grip). See hands.cpp.
 */
internal object HandReader {
  private val loaded =
      runCatching { System.loadLibrary("stormlighthands") }.onFailure { Log.w("StormLightHands", "No hand reader", it) }.isSuccess
  private val values = FloatArray(5)
  private val pinches = List(2) { MiddlePinch() }

  /** Each hand's joints as [middle] last saw them, for [FistShape], in the room rather than the cinema. */
  val joints = List(2) { FloatArray(FistShape.JOINTS * FistShape.STRIDE) }
  /** Where the head was then, 1 when that is known, the way it looked, and which way its top was. */
  val head = FloatArray(10)
  /** Whether [middle] saw each hand when it was last asked: [joints] are old otherwise. */
  val seen = BooleanArray(2)
  /** Whether each hand is out of the cameras' sight and only guessed, so that nothing its fingers seem to tap counts. */
  val guessed = BooleanArray(2)
  /** Whether each hand's palm is turned to the face, for the headset's own menu. */
  val calls = BooleanArray(2)
  private val poses = List(2) { LockPose() }
  private val forward = FloatArray(3)

  /** Whether the hand, as [middle] last saw it, looks as if its pinch is meant to lock or unlock. */
  fun meansLock(hand: Int, now: Long): Boolean {
    if (head[3] == 0f) return false
    head.copyInto(forward, 0, 4, 7)
    return poses[hand].update(joints[hand], head, forward, now)
  }

  /** Whether the middle finger of the left (0) or right (1) hand pinches, or null while the hand can't be seen. */
  @OptIn(SpatialSDKExperimentalAPI::class)
  fun middle(scene: Scene, hand: Int): Boolean? {
    if (!loaded) return null
    val seen =
        read(scene.getOpenXrInstanceHandle(), scene.getOpenXrSessionHandle(), scene.getOpenXrGetInstanceProcAddrHandle(), hand, values, joints[hand], head)
    val pinch = pinches[hand]
    this.seen[hand] = seen
    if (!seen) {
      pinch.reset()
      poses[hand].reset()
      return null
    }
    val said = values[4].toInt()
    calls[hand] = said and SYSTEM_GESTURE != 0
    guessed[hand] = said and GUESSED != 0
    // The palm turned to the face calls the headset's own menu: that pinch isn't for the app.
    if (calls[hand]) {
      pinch.reset()
      return false
    }
    return pinch.update(values[0], values[1], values[2], values[3], seen = said and MIDDLE_PINCHING != 0)
  }

  private val lookValues = FloatArray(5)
  private val lookJoints = FloatArray(FistShape.JOINTS * FistShape.STRIDE)
  private val lookHead = FloatArray(10)

  /** How [hand] is held by a head at [eyes] in the cinema, for one that [middle] isn't asked about. Null while it can't be seen. */
  @OptIn(SpatialSDKExperimentalAPI::class)
  fun look(scene: Scene, hand: Int, eyes: HandPose.Eyes): HandPose? {
    if (!loaded || !read(scene.getOpenXrInstanceHandle(), scene.getOpenXrSessionHandle(), scene.getOpenXrGetInstanceProcAddrHandle(), hand, lookValues, lookJoints, lookHead)) return null
    return pose(hand, eyes, lookJoints, lookHead)
  }

  /** How [hand] was held when [middle] last saw it, by a head at [eyes] in the cinema. */
  fun pose(hand: Int, eyes: HandPose.Eyes): HandPose? = pose(hand, eyes, joints[hand], head)

  private fun pose(hand: Int, eyes: HandPose.Eyes, joints: FloatArray, head: FloatArray): HandPose? {
    if (head[3] == 0f || head[8] == 0f && head[7] == 0f && head[9] == 0f) return null
    // (OpenXR has z behind.)
    fun part(from: Int) = V3(head[from], head[from + 1], -head[from + 2])
    return HandPose.of(hand == 1, joints, ahead = -1f)?.carried(HandPose.Eyes(part(0), part(4), part(7)), eyes)
  }

  private external fun read(instance: Long, session: Long, find: Long, hand: Int, out: FloatArray, joints: FloatArray, head: FloatArray): Boolean

  // OpenXR's XR_FB_hand_tracking_aim.
  private const val MIDDLE_PINCHING = 0x8
  private const val SYSTEM_GESTURE = 0x40
  // Ours (hands.cpp).
  private const val GUESSED = 0x10000
}
