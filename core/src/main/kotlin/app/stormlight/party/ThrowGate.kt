package app.stormlight.party

import app.stormlight.cinema.Items
import app.stormlight.cinema.Snack
import app.stormlight.cinema.Thrown
import app.stormlight.cinema.V3
import kotlin.math.min

/**
 * What other people in the room threw, before it is believed. Something this version doesn't know, or that nobody can
 * throw, is left out, and so are numbers that aren't numbers, or are nowhere near; and one person can only throw so much.
 */
internal class ThrowGate {
  private class Share(var left: Float, var at: Long)

  private val shares = HashMap<Int, Share>()

  /** What there is to show of [list], which [from] threw at [now], in milliseconds: each a number for what, where and how fast. */
  fun take(from: Int, list: List<Triple<Int, V3, V3>>, now: Long): List<Thrown> {
    val share = shares.getOrPut(from) { Share(BURST, now) }
    share.left = min(BURST, share.left + (now - share.at).coerceIn(0L, 60_000L) / 1000f * EACH_SECOND)
    share.at = now
    val out = ArrayList<Thrown>(list.size)
    var was: Thrown? = null
    for ((number, at, velocity) in list) {
      val before = was
      was = null
      if ((number == WAS || number == GONE) && (!near(at, FAR) || !near(velocity, FAST))) continue
      if (number == WAS) {
        was = Thrown(Snack.Drop, at, velocity)
        continue
      }
      if (number == GONE) {
        if (share.left < 1f) break
        share.left -= 1f
        out += Thrown(Snack.Drop, at, velocity, gone = true)
        continue
      }
      val kind = Snack.entries.getOrNull(number)
      if (!Items.throwable(kind) || !near(at, FAR) || !near(velocity, FAST)) continue
      if (share.left < 1f) break
      share.left -= 1f
      out += Thrown(kind!!, at, velocity, before)
    }
    return out
  }

  fun clear() = shares.clear()

  private fun near(v: V3, most: Float) = v.x.isFinite() && v.y.isFinite() && v.z.isFinite() && v.length() <= most

  companion object {
    /**
     * Instead of what was thrown: the next one in the list is this one, hit by a hand; or this one was picked up. Both say
     * how it was thrown. Numbers nothing will ever have, so an older app takes no notice.
     */
    const val WAS = 255
    const val GONE = 254

    /** [list] as it is sent. */
    fun sent(list: List<Thrown>): List<Triple<Int, V3, V3>> =
        list.flatMap { t ->
          listOfNotNull(
              t.was?.let { Triple(WAS, it.at, it.velocity) },
              Triple(if (t.gone) GONE else t.kind.ordinal, t.at, t.velocity),
          )
        }

    /** Pieces a person may throw at once, and each second after: about two handfuls of popcorn a second. */
    const val BURST = 60f
    const val EACH_SECOND = 16f
    /** The furthest from the middle of a place, in metres, and the fastest, in metres a second, that a real throw is. */
    const val FAR = 80f
    const val FAST = 60f
  }
}
