package app.stormlight.cinema

import java.util.concurrent.ConcurrentLinkedQueue
import kotlin.math.abs
import kotlin.math.exp
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

/**
 * How big the menu or the player bar is, against its usual size. What the viewer [asked] for is kept
 * even where there is no room for it: there it only shows as big as [limits] allow.
 */
class PanelSize {
  @Volatile var asked = 1f
    private set

  /** The size to draw, which follows gently ([step]). */
  @Volatile var shown = 1f
    private set

  /** How small and how big it may be where it is now. */
  @Volatile var limits = LEAST..MOST

  /** Whether it is as small or as big as it can be here. */
  val atLeast get() = asked <= limits.start + 0.005f
  val atMost get() = asked >= limits.endInclusive - 0.005f

  fun set(size: Float) {
    if (size.isFinite()) asked = size.coerceIn(LEAST, MOST)
  }

  /** As it was kept: there at once. */
  fun restore(size: Float) {
    set(size)
    shown = asked
  }

  /** Bigger for a positive [amount], from the size it really has. */
  fun grow(amount: Float) {
    if (amount != 0f && amount.isFinite()) asked = (asked.coerceIn(limits) * exp(amount)).coerceIn(limits)
  }

  /** Moves on by a frame. True while the size still changes. */
  fun step(seconds: Float): Boolean {
    val goal = asked.coerceIn(limits)
    if (shown == goal) return false
    val next = shown + (goal - shown) * (1 - exp(-seconds * 18))
    shown = if (abs(goal - next) < 0.001f) goal else next
    return true
  }

  companion object {
    const val LEAST = 0.5f
    const val MOST = 2f

    // Seen from the viewer's eyes in a headset: a panel's width against how far away it is.
    /** About 75 degrees, so there is always something to see round it. */
    private const val WIDEST = 1.55f
    /** About 28 degrees: any smaller and the text can't be read. */
    private const val NARROWEST = 0.5f
    private const val LEAST_WORN = 0.7f

    /** The sizes that suit a headset for a panel usually [width] metres wide and [distance] away. Its usual size always does. */
    fun worn(width: Float, distance: Float): ClosedFloatingPointRange<Float> =
        (NARROWEST * distance / width).coerceIn(LEAST_WORN, 1f)..(WIDEST * distance / width).coerceIn(1f, MOST)

    /**
     * The sizes that suit a window: [across] and [tall] are how much of its width and height the panel usually takes up
     * (what shows of it, with its bar), and [pixels] how many of the window's pixels each of the panel's own units gets.
     */
    fun windowed(across: Float, tall: Float, pixels: Float): ClosedFloatingPointRange<Float> =
        (0.6f / pixels).coerceIn(LEAST, 0.85f)..minOf(0.94f / across, 0.92f / tall).coerceIn(1f, MOST)
  }
}

/** What Settings shows of the panels' sizes, and what is picked there for whatever places the panels to [take]. */
class PanelSizes {
  private val _asked = MutableStateFlow(listOf(1f, 1f))
  /** The menu's size and the player bar's. */
  val asked: StateFlow<List<Float>> = _asked.asStateFlow()

  /** Not on a phone, where nothing floats: the versions with panels switch this on. */
  val offered = MutableStateFlow(false)

  private val picks = ConcurrentLinkedQueue<Pair<Int, Float>>()

  /** Panel [index], 0 the menu or 1 the player bar, is to be this [size]. */
  fun pick(index: Int, size: Float) {
    picks += index to size
  }

  /** Both are to go back to their usual places and sizes. */
  fun pickUsual() {
    picks += -1 to 1f
  }

  fun take(set: (index: Int, size: Float) -> Unit, reset: () -> Unit) {
    while (true) {
      val (index, size) = picks.poll() ?: return
      if (index < 0) reset() else set(index, size)
    }
  }

  fun show(menu: Float, bar: Float) {
    val now = _asked.value
    if (now[0] != menu || now[1] != bar) _asked.value = listOf(menu, bar)
  }
}

/**
 * Which hand holds the bar under a panel, and which other one has joined it: two hands make the panel bigger or smaller
 * between them. A press that has begun this way is for the panel alone until it is let go, whatever the rest of the
 * app would do with it. A headset loses sight of a bare hand's pinch now and then, above all with the other hand in
 * front of it, so one that seems to let go still holds for a moment. [H] is what a version calls a hand.
 */
class BarHands<H : Any> {
  var holder: H? = null
    private set

  var helper: H? = null
    private set

  /** The hands that press something, and the frame each began in. */
  private val closed = HashMap<H, Long>()
  /** Hands that joined and haven't let go since, though the bar has been. */
  private val spent = HashSet<H>()
  private var frame = 0L
  private var heldSince = 0L
  private var bareHolder = false
  /** When the holding hand's pinch was lost, or null while it is seen. */
  private var slippedAt: Long? = null
  private var helperBare = false
  private var helpsSince = 0L

  /** Whether the holding hand may have let go: the panel waits where it is. */
  val slipping
    get() = slippedAt != null

  /** The other hand once it really stretches the panel: a thumb that slides over its finger looks like a short pinch. */
  fun stretcher(now: Long): H? = helper?.takeIf { !helperBare || now - helpsSince >= SURE }

  fun nextFrame() {
    frame++
  }

  /**
   * Follows a [hand], [pressing] a trigger, pinch or grip or not. One that begins on a bar holds it: [take] says whether it
   * did. The other then joins by pressing anywhere, but not with a press from before. [allowed]: not for locked hands.
   * [bare]: not a controller. [now] is in milliseconds. Returns whether the press is the panel's.
   */
  fun follow(
      hand: H,
      pressing: Boolean,
      allowed: Boolean,
      take: () -> Boolean,
      release: () -> Unit,
      bare: Boolean = false,
      now: Long = 0,
  ): Boolean {
    if (hand == holder && pressing) slippedAt = null
    if (!pressing) {
      if (hand == holder && allowed && slips(now)) return true
      closed.remove(hand)
      spent.remove(hand)
      if (hand == helper) helper = null
      if (hand == holder) letGo(release)
      return false
    }
    val began = hand !in closed
    if (began) closed[hand] = frame
    if (holder == null) {
      if (began && allowed && take()) {
        holder = hand
        heldSince = frame
        bareHolder = bare
        slippedAt = null
      }
    } else if (hand != holder && helper == null && allowed && closed.getValue(hand) >= heldSince) {
      helper = hand
      helperBare = bare
      helpsSince = now
    }
    return owns(hand)
  }

  /** Hands that aren't in [seen] have let go. */
  fun keep(seen: Collection<H>, release: () -> Unit, now: Long = 0) {
    val hidden = holder?.takeIf { it !in seen }
    if (hidden != null && slips(now)) {
      closed.keys.retainAll(seen + hidden)
      spent.retainAll(seen)
      if (helper !in seen) helper = null
      return
    }
    closed.keys.retainAll(seen)
    spent.retainAll(seen)
    if (helper !in seen) helper = null
    if (holder != null && holder !in seen) letGo(release)
  }

  fun owns(hand: H) = hand == holder || hand == helper || hand in spent

  /** Whether the holding hand, not seen to pinch now, has been so for too short to count. */
  private fun slips(now: Long): Boolean {
    if (!bareHolder) return false
    val since = slippedAt ?: now.also { slippedAt = it }
    return now - since < SLIP
  }

  private companion object {
    const val SLIP = 350L
    const val SURE = 250L
  }

  private fun letGo(release: () -> Unit) {
    holder = null
    slippedAt = null
    helper?.let { spent += it }
    helper = null
    release()
  }
}
