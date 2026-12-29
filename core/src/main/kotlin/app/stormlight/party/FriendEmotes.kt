package app.stormlight.party

import app.stormlight.cinema.CinemaLayout
import app.stormlight.cinema.Collider
import app.stormlight.cinema.Environment
import app.stormlight.cinema.Figure
import app.stormlight.cinema.Finale
import app.stormlight.cinema.FinaleKind
import app.stormlight.cinema.Finales
import app.stormlight.cinema.Mesh3
import app.stormlight.cinema.RepArt
import app.stormlight.cinema.Shown
import app.stormlight.cinema.Surface
import app.stormlight.cinema.V3
import java.util.concurrent.ConcurrentHashMap
import kotlin.math.PI
import kotlin.math.atan2

/**
 * The motion emotes of the others in the room: how many reps each has done, over their head, and the finale that comes
 * after. What they are is heard on any thread; all of the drawing is on one. Times are in milliseconds.
 */
class FriendEmotes {
  private class Friend {
    @Volatile var count = 0
    @Volatile var countedAt = 0L
    /** A finale that is to begin, and when it was heard. */
    @Volatile var asked: FinaleKind? = null
    @Volatile var askedAt = 0L
    // Only for the thread that draws.
    var playing: Finale? = null
    var began = 0L
    var place: Environment? = null
  }

  private val friends = ConcurrentHashMap<Int, Friend>()

  fun counted(from: Int, count: Int, now: Long) {
    val friend = friends.getOrPut(from) { Friend() }
    friend.count = count.coerceIn(0, RepArt.MOST)
    friend.countedAt = now
  }

  /** One this version doesn't have, or that isn't for others to see, is left out. */
  fun finale(from: Int, id: String, now: Long) {
    val kind = Finales.all.find { it.id == id && it.shared && it.make != null } ?: return
    val friend = friends.getOrPut(from) { Friend() }
    if (now - friend.askedAt < AGAIN) return
    friend.askedAt = now
    friend.asked = kind
  }

  fun gone(from: Int) {
    friends.remove(from)
  }

  fun clear() = friends.clear()

  /** Adds to [out] what [from] is doing. [eye] and [look]: their head. [beside]: the tub at their seat. [viewer]: who sees it. */
  fun draw(
      from: Int, now: Long, seconds: Float, place: Environment, eye: V3, look: V3, beside: Shown?, viewer: V3,
      collider: Collider?, out: MutableList<Figure>,
  ) {
    val friend = friends[from] ?: return
    if (friend.place != place) {
      friend.playing = null
      friend.place = place
    }
    friend.asked?.let { kind ->
      friend.asked = null
      // (Heard while nothing was drawn, it is over by now.)
      if (now - friend.askedAt < LATE) {
        // Each piece is drawn by itself on a Quest, so not everyone's at once.
        val others = friends.values.filter { it !== friend && it.playing?.running == true }
        if (others.size >= AT_ONCE) others.minByOrNull { it.began }?.playing = null
        friend.playing = kind.make?.invoke()?.also { it.start(eye, look, beside, collider) }
        friend.began = now
      }
    }
    friend.playing?.let {
      it.step(seconds, collider)
      if (it.running) out += it.figures() else friend.playing = null
    }
    if (friend.count <= 0 || now - friend.countedAt > FORGOTTEN) return
    // Turned to whoever looks, over the head.
    val at = eye + V3(0f, UP, 0f)
    val yaw = atan2(at.x - viewer.x, at.z - viewer.z) * 180 / PI.toFloat()
    val digits = friend.count.toString()
    digits.forEachIndexed { i, digit ->
      val aside = CinemaLayout.turn(V3(RepArt.digitAt(i, digits.length) * SIZE, 0f, 0f), yaw, 0f)
      out += Figure("rep$digit", numbers[digit - '0'], at + aside, yaw, 0f, 0f, SIZE)
    }
  }

  /** Every frame, after [draw]: those who aren't [here] have nothing going on. */
  fun keep(here: Set<Int>) {
    for ((id, friend) in friends) if (id !in here) {
      friend.playing = null
      friend.asked = null
    }
  }

  companion object {
    /** How many friends' finales go on at one time. */
    const val AT_ONCE = 2
    /** How tall a number is over a head, and how far above the eyes. */
    private const val SIZE = 0.11f
    private const val UP = 0.3f
    /** Nobody's finales come quicker than this. */
    private const val AGAIN = 1_500L
    private const val LATE = 2_000L
    /** Longer than any count stays by itself: whoever sent it has put their headset down. */
    private const val FORGOTTEN = 40_000L

    /** The digits, 1 tall and glowing, to be seen from both sides. */
    private val numbers: List<Mesh3> by lazy {
      RepArt.digits.map { shape ->
        val corners = shape.size / 2
        Mesh3(
            FloatArray(corners * 3) { if (it % 3 == 2) 0f else shape[it / 3 * 2 + it % 3] },
            FloatArray(corners * 3) { if (it % 3 == 2) -1f else 0f },
            FloatArray(corners * 2) { if (it % 2 == 0) Surface.WarmLight.ordinal.toFloat() else 1f },
            IntArray(corners) { -1 },
            IntArray(corners) { it },
        )
      }
    }
  }
}
