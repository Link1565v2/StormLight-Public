package app.stormlight.party

import app.stormlight.cinema.CinemaLayout
import app.stormlight.cinema.Environment
import app.stormlight.cinema.Figure
import app.stormlight.cinema.Gesture
import app.stormlight.cinema.GestureMove
import app.stormlight.cinema.GestureShow
import app.stormlight.cinema.V3
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.ConcurrentLinkedQueue

/**
 * The moves of the others in the room, and what comes of them. They are heard on any thread, and drawn on one. Times are in
 * milliseconds.
 */
class FriendGestures {
  /** [at] and [way] are relative to the seat of [from]. */
  private class Heard(val from: Int, val gesture: Gesture, val strength: Float, val at: V3, val way: V3, val time: Long)

  private class Share(var left: Float, var at: Long)

  private val waiting = ConcurrentLinkedQueue<Heard>()
  private val shares = ConcurrentHashMap<Int, Share>()
  private val show = GestureShow()
  private var place: Environment? = null

  /** One this version doesn't know, that comes from nowhere near, or that is one too many, is left out. */
  fun heard(from: Int, number: Int, strength: Float, at: V3, way: V3, now: Long) {
    val gesture = Gesture.of(number) ?: return
    // (What is thrown comes as that.)
    if (gesture == Gesture.Throw) return
    fun fine(v: V3, most: Float) = v.x.isFinite() && v.y.isFinite() && v.z.isFinite() && v.length() <= most
    if (!fine(at, NEAR) || !fine(way, 1.5f) || way.length() < 0.5f) return
    val share = shares.getOrPut(from) { Share(BURST, now) }
    synchronized(share) {
      share.left = minOf(BURST, share.left + (now - share.at).coerceIn(0L, 60_000L) / 1000f * EACH_SECOND)
      share.at = now
      if (share.left < 1f) return
      share.left -= 1f
    }
    if (waiting.size < 40) waiting += Heard(from, gesture, strength.coerceIn(0f, 1f), at, way, now)
  }

  /** Adds to [out] what goes on. [seat]: where someone's seat is and the way it faces, or null for one who isn't here. */
  fun draw(
      now: Long, seconds: Float, place: Environment, seat: (Int) -> Pair<V3, Float>?, wants: (Gesture) -> Boolean,
      around: GestureShow.Around, out: MutableList<Figure>,
  ) {
    if (this.place != place) show.clear()
    this.place = place
    while (true) {
      val it = waiting.poll() ?: break
      // (Heard while nothing was drawn, it is over by now.)
      if (now - it.time > LATE || !wants(it.gesture)) continue
      val (origin, facing) = seat(it.from) ?: continue
      show.play(GestureMove(it.gesture, origin + CinemaLayout.turn(it.at, facing, 0f), CinemaLayout.turn(it.way, facing, 0f), it.strength), own = false)
    }
    show.stop { !wants(it) }
    show.step(seconds, around)
    out += show.figures()
  }

  fun clear() {
    waiting.clear()
    shares.clear()
    show.clear()
  }

  companion object {
    /** The furthest from their seat that anyone's hands are, in metres. */
    const val NEAR = 3f
    private const val BURST = 10f
    private const val EACH_SECOND = 8f
    private const val LATE = 1_500L
  }
}
