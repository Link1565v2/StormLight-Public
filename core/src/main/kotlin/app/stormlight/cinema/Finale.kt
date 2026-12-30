package app.stormlight.cinema

import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

/** Something to look at when the reps stop (see [RepCounter]). Every headset version draws its [figures]. */
interface Finale {
  /** From [start] until it is over by itself, or cleared. */
  val running: Boolean

  /**
   * Begins again. [eye] and [look]: where the viewer's head is and which way it looks, in metres with Y up. [beside]: the
   * popcorn tub at their seat, if there is one. [collider]: the place's floor and seats, or null where there is no place.
   */
  fun start(eye: V3, look: V3, beside: Shown?, collider: Collider?)

  /** Moves it on by a frame. */
  fun step(seconds: Float, collider: Collider?)

  /** What to draw now. Copies of one thing share a name and a mesh. */
  fun figures(): List<Figure>

  /** Gone at once: the viewer went somewhere else. */
  fun clear()
}

/**
 * A finale to choose in Settings. [id] is what is saved, so it stays as it is. [words] stand under the final count: capital
 * letters that [RepArt] can draw. [shared]: friends in a room see it too, in front of the one whose it is, unless they hide
 * such things. [make] is null for none at all.
 */
class FinaleKind(val id: String, val name: String, val words: String, val shared: Boolean = false, val make: (() -> Finale)?)

/**
 * The finales there are, in the order Settings shows them. To add one, write a class that is a [Finale] and put a line for it
 * here: Settings, the words under the count and both headset versions follow this list.
 */
object Finales {
  val all = listOf(
      FinaleKind("popcorn", "Popcorn", "POPCORN BURNED!", shared = true) { PopcornFinale() },
      FinaleKind("champagne", "Champagne", "CHAMPION!", shared = true) { ChampagneFinale() },
      FinaleKind("money-shot", "The Money Shot", "MONEY SHOT!") { MoneyShotFinale() },
      FinaleKind("none", "None", "REPS", make = null),
  )

  fun of(id: String?): FinaleKind = all.find { it.id == id } ?: all[0]
}

/** What the viewer chose for the rep counter. [saved] is an earlier value, and [save] keeps a new one. */
class RepSettings(saved: String? = null, private val save: (String) -> Unit = {}) {
  private val parts = saved.orEmpty().split(' ')
  private val _finale = MutableStateFlow(Finales.of(parts[0]))
  val finale: StateFlow<FinaleKind> = _finale.asStateFlow()

  private val _seconds = MutableStateFlow((parts.getOrNull(1)?.toIntOrNull() ?: USUAL).coerceIn(LEAST, MOST))
  /** How long after the last rep the finale comes. */
  val seconds: StateFlow<Int> = _seconds.asStateFlow()

  private val _found = MutableStateFlow(parts.getOrNull(2) == FOUND)
  /** Whether the counter has ever shown itself: until then Settings doesn't give it away. */
  val found: StateFlow<Boolean> = _found.asStateFlow()

  private val _hidden = MutableStateFlow(parts.getOrNull(3) != SHOWN)
  /** Hide NSFW, which is on until the viewer switches it off: then nothing is counted, and no finale comes. */
  val hidden: StateFlow<Boolean> = _hidden.asStateFlow()

  private val _on = MutableStateFlow(parts.getOrNull(4) != OFF)
  /** Whether the viewer wants the counter at all, their own and those of friends, as for any other motion emote. */
  val on: StateFlow<Boolean> = _on.asStateFlow()

  /** Nothing is counted, and no finale comes. */
  val silent: Boolean
    get() = _hidden.value || !_on.value

  /** Only where there is a headset to move about in: it switches this on. */
  val offered = MutableStateFlow(false)

  /** Friends in a room are drawn here, and their emotes with them unless [hidden]: with a headset or without. */
  val sees = MutableStateFlow(false)

  fun choose(kind: FinaleKind) {
    _finale.value = kind
    keep()
  }

  fun wait(seconds: Int) {
    _seconds.value = seconds.coerceIn(LEAST, MOST)
    keep()
  }

  fun hide(on: Boolean) {
    _hidden.value = on
    keep()
  }

  fun set(on: Boolean) {
    _on.value = on
    keep()
  }

  fun find() {
    if (_found.value) return
    _found.value = true
    keep()
  }

  private fun keep() = save("${_finale.value.id} ${_seconds.value} ${if (_found.value) FOUND else "-"} ${if (_hidden.value) "-" else SHOWN} ${if (_on.value) "-" else OFF}")

  companion object {
    /** (Any sooner, and it would come between two slow reps.) */
    const val LEAST = 2
    const val MOST = 30
    const val USUAL = 2
    private const val FOUND = "found"
    private const val SHOWN = "shown"
    private const val OFF = "off"
  }
}

/** Runs whichever finale is chosen when the reps stop. */
class ChosenFinale(private val settings: RepSettings) {
  private var now: Finale? = null

  val running: Boolean
    get() = now?.running == true

  fun start(eye: V3, look: V3, beside: Shown?, collider: Collider?) {
    clear()
    if (settings.silent) return
    now = settings.finale.value.make?.invoke()?.also { it.start(eye, look, beside, collider) }
  }

  fun step(seconds: Float, collider: Collider?) {
    if (settings.silent) return clear()
    now?.step(seconds, collider)
  }

  fun figures(): List<Figure> = now?.figures().orEmpty()

  fun clear() {
    now?.clear()
    now = null
  }
}
