package app.stormlight.cinema

import kotlin.math.PI
import kotlin.math.asin
import kotlin.math.atan2
import kotlin.math.exp
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

/**
 * Watching lying down: the screen comes to where the viewer looks, on the ceiling or wherever that is. [saved] is
 * an earlier value, and [save] keeps a new one.
 */
class Recline(saved: String?, private val save: (String) -> Unit) {
  private val _lying = MutableStateFlow(saved == "true")
  /** What the viewer picked. */
  val lying: StateFlow<Boolean> = _lying.asStateFlow()

  private val _seconds = MutableStateFlow(0)
  /** The seconds left to lie back and look at the right place, or 0. */
  val seconds: StateFlow<Int> = _seconds.asStateFlow()

  /** Whether a whole cinema can lean back with the viewer. Where not, only a floating screen goes overhead. */
  @Volatile var roomsLean = true

  /** What is in effect: a pick only is once its seconds are over. */
  @Volatile var settled = _lying.value
    private set

  private var wanted = false
  private var dueAt: Long? = null

  fun set(on: Boolean) {
    _lying.value = on
    save("$on")
    aim()
  }

  /** The viewer is about to look at where the screen should be. */
  @Synchronized
  fun aim() {
    wanted = true
    dueAt = null
    _seconds.value = if (_lying.value) WAIT / 1000 else 0
  }

  /** Every frame, with the time in milliseconds. True once, when the viewer is to be measured as they are now. */
  @Synchronized
  fun due(now: Long): Boolean {
    if (!wanted) return false
    // (Someone who sits up again needs no time to aim.)
    val at = dueAt ?: (now + if (_lying.value) WAIT else 0).also { dueAt = it }
    _seconds.value = ((at - now + 999) / 1000).toInt().coerceAtLeast(0)
    if (now < at) return false
    wanted = false
    dueAt = null
    settled = _lying.value
    return true
  }

  companion object {
    const val WAIT = 3000

    /**
     * Which way a head looks, in degrees to the right and up. Looking straight up there is no left or right in that, so
     * then it is where the chin points: [up] is the way the top of the head does.
     */
    fun heading(forward: V3, up: V3): Pair<Float, Float> {
      val x = forward.x - up.x * forward.y
      val z = forward.z - up.z * forward.y
      return atan2(x, z) * 180 / PI.toFloat() to asin(forward.y.coerceIn(-1f, 1f)) * 180 / PI.toFloat()
    }
  }
}

/**
 * Where the eyes are that the menu and the player bar float round, as an [offset] from where the seat has them. A
 * viewer who slid down their sofa, or whose chair isn't quite where they recentred, would have them too far away or
 * too high otherwise. The panels stay still while the viewer only moves a little, or a pointer couldn't hit them.
 */
class PanelEye {
  var offset = V3(0f, 0f, 0f)
    private set

  private var shown = false
  private var last = offset
  private var since: Long? = null
  private var gliding = false

  /**
   * Every frame. [head] is where the viewer's head is, or null while that isn't known, and [eye] where the seat has it.
   * [shows]: a panel does. [held]: one is being moved. [now] is in milliseconds. True when [offset] changed.
   */
  fun follow(head: V3?, eye: V3, shows: Boolean, held: Boolean, now: Long, seconds: Float): Boolean {
    if (!shows) {
      shown = false
      return false
    }
    val want = ((head ?: return false) - eye).takeIf { it.length() < FURTHEST } ?: return false
    // Just opened, or the viewer was put somewhere else, which no head can move as fast as.
    val put = !shown || (want - last).length() > PUT
    last = want
    if (put) {
      shown = true
      since = null
      gliding = false
      val changed = (offset - want).length() > 0.001f
      offset = want
      return changed
    }
    if (held) {
      since = null
      gliding = false
      return false
    }
    val far = (want - offset).length()
    if (!gliding) {
      if (far < AWAY) {
        since = null
        return false
      }
      val start = since ?: now.also { since = it }
      if (now - start < AFTER) return false
      gliding = true
      since = null
    }
    offset += (want - offset) * (1 - exp(-seconds * 5))
    if ((want - offset).length() < 0.02f) gliding = false
    return true
  }

  private companion object {
    /** Any further is a head from before a jump to another place. */
    const val FURTHEST = 2.5f
    const val PUT = 0.2f
    /** How far the viewer moves before the panels come along, and for how long. */
    const val AWAY = 0.3f
    const val AFTER = 1_200L
  }
}
