package app.stormlight.cinema

import kotlin.math.roundToInt
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

/**
 * How high the viewer has set their own head, on top of where each place puts it. Kept for every place, and
 * each device's own. [saved] is an earlier value, and [save] keeps a new one.
 */
class HeadHeight(saved: String?, private val save: (String) -> Unit) {
  private val _raise = MutableStateFlow(saved?.toFloatOrNull()?.takeIf(Float::isFinite)?.let(::sensible) ?: 0f)
  /** In metres: up is more than 0. */
  val raise: StateFlow<Float> = _raise.asStateFlow()

  /** Only where a head is tracked is there anything to set: the headset versions switch this on. */
  val offered = MutableStateFlow(false)

  /** Counts the times the viewer asked to be measured again. */
  @Volatile
  var asked = 0
    private set

  fun set(metres: Float) {
    _raise.value = sensible(metres)
    save("${_raise.value}")
  }

  /** However the viewer sits, stands or lies now becomes the height their eyes belong at. */
  fun measureAgain() {
    asked++
  }

  companion object {
    const val MOST = 0.6f
    const val STEP = 0.05f

    /** Whole centimetres, so that it reads back as it was set. */
    private fun sensible(metres: Float) = (metres.coerceIn(-MOST, MOST) * 100).roundToInt() / 100f
  }
}
