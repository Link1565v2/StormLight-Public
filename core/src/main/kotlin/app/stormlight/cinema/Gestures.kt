package app.stormlight.cinema

import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.asin
import kotlin.math.min
import kotlin.math.sqrt
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

/**
 * Moves that set something off, in the order Settings shows them. [id] is what is saved. Rooms send one as its number, so
 * new ones go last. [hands] and [pads]: how it's done with bare hands, and with controllers. [adult]: only while Hide NSFW
 * is off, for the viewer's own as for those of friends.
 */
enum class Gesture(val id: String, val title: String, val hands: String, val pads: String, val adult: Boolean = false) {
  FingerGuns("finger-guns", "Finger guns", "Point with your thumb up, then drop your thumb or flick up", "Hold grip and flick up"),
  Clap("clap", "Clap", "Clap. Keep going for more confetti", "Bring both together quickly, stopping short of touching"),
  Throw("throw", "Throw a tomato", "Throw overarm with an empty hand", "Hold grip, swing overarm and let go"),
  EnergyBall("energy-ball", "Energy ball", "Cup your hands around a ball, wait, then push it forward", "Hold both grips close together, wait, then push forward"),
  Whip("whip", "Whip crack", "Raise a fist over your head and flick it forward", "Hold grip over your head and flick forward"),
  Fart("fart", "Fart cloud", "Squat and come back up, or lean to one side and back", "Squat and come back up, or lean to one side and back"),
  MiddleFinger("middle-finger", "Middle finger", "You know this one", "Hold grip and point straight up, still", adult = true);

  companion object {
    fun of(number: Int): Gesture? = entries.getOrNull(number)
  }
}

/** Which moves the viewer has switched off. [saved] is an earlier value, and [save] keeps a new one. */
class GestureSettings(saved: String? = null, private val save: (String) -> Unit = {}) {
  private val _off = MutableStateFlow(saved.orEmpty().split(' ').mapNotNull { id -> Gesture.entries.find { it.id == id } }.toSet())
  val off: StateFlow<Set<Gesture>> = _off.asStateFlow()

  fun set(gesture: Gesture, on: Boolean) {
    _off.value = if (on) _off.value - gesture else _off.value + gesture
    save(_off.value.joinToString(" ") { it.id })
  }
}

/** A move that was made: from [at], the way it goes, and how much of it there is, from 0 to 1. */
class GestureMove(val gesture: Gesture, val at: V3, val way: V3, val strength: Float = 1f)

/**
 * Finds the [Gesture]s in how the viewer's head and hands move. It controls nothing. The same for every headset version: a
 * [Hand] says how it is held, by its own fingers when it is bare ([Hand.tracked]) or else round a controller. Times are in
 * milliseconds, places in metres with Y up.
 */
class GestureReader {
  private class Moment(val time: Long, val at: V3, val forward: V3)

  private class Side {
    /** Where it was in the last moments, the latest last. */
    val trail = ArrayDeque<Moment>()
    var seenAt = 0L
    var bare = false
    var grip = false
    var fingers = HandPose.Rest
    var palm = V3(0f, 0f, 0f)
    /** Since when, and until when at least, it is held like a gun. */
    var gunSince = 0L
    var gunAt = 0L
    /** How far up the thumb was, and whether it has been since the last shot. */
    var thumb = 0f
    /** How straight its first finger was: in a pinch that bends too. */
    var index = 0f
    var cocked = false
    /** After a flick, it has to come down again before the next. */
    var peak = 0f
    var flicked = false
    var shotAt = -LONG
    /** When it was last up and ready to swing, and how. */
    var raisedAt = -LONG
    var overhead = false
    var fist = false
    var fastest = 0f
    var fastestAt = 0L
    var swing = V3(0f, 0f, 0f)
    var swungAt = -LONG
    /** Since when it shows its middle finger. */
    var rude = 0L
    var rudeAt = -LONG
    var ownedUntil = 0L

    fun forget() {
      trail.clear()
      gunSince = 0L
      cocked = false
      rest()
      rude = 0L
    }

    fun rest() {
      raisedAt = -LONG
      fastest = 0f
      fist = false
      overhead = false
    }

    fun fold(finger: Int) = fingers[finger * 3 + 1] + fingers[finger * 3 + 2]

    /** How fast it moves, in metres a second, over about the last [span]. */
    fun velocity(now: Long, span: Long = 60L): V3 {
      val last = trail.lastOrNull() ?: return NONE
      val from = trail.lastOrNull { now - it.time >= span } ?: trail.first()
      return if (last.time <= from.time) NONE else (last.at - from.at) * (1000f / (last.time - from.time))
    }
  }

  private val sides = List(2) { Side() }
  private val out = ArrayList<GestureMove>()

  private class Pose(val time: Long, val at: V3, val tilt: Float)

  private val heads = ArrayDeque<Pose>()
  private var fartAt = -LONG

  private var apart = 1f
  private var clapReady = false
  private var clapAt = -LONG
  private var claps = 0

  private var cupSince = 0L
  private var cupAt = 0L
  private var charge = 0f
  private var last = 0L

  /** A ball that grows between the hands: where, and how much of it there is from 0 to 1. Null without one. */
  var ball: Pair<V3, Float>? = null
    private set

  /** Whether [side] (0 left, 1 right) is making a move, so that its thumb and pinches mean nothing else. */
  fun owns(side: Int, now: Long): Boolean = now < sides[side].ownedUntil

  /**
   * One frame. [wants]: moves the viewer has on; [busy]: a hand that holds or points at something, or exercises. Only asked
   * when it matters. Returns what was done now.
   */
  fun read(now: Long, eye: V3, look: V3, up: V3, hands: List<Hand>, wants: (Gesture) -> Boolean, busy: (Hand) -> Boolean): List<GestureMove> {
    out.clear()
    if (now - last > GAP || now < last) forget()
    val seconds = (now - last).coerceIn(0L, 100L) / 1000f
    last = now
    val level = sqrt(look.x * look.x + look.z * look.z)
    val ahead = if (level < 0.05f) V3(0f, 0f, 1f) else V3(look.x / level, 0f, look.z / level)
    val seen = arrayOfNulls<Hand>(2)
    for (hand in hands) {
      val pose = hand.pose ?: continue
      val side = if (pose.right) 1 else 0
      if (seen[side] != null) continue
      seen[side] = hand
      val it = sides[side]
      val before = it.trail.lastOrNull()
      // It was found somewhere else: that wasn't a move.
      if (it.bare != hand.tracked || before != null && (now - before.time > LOST || (hand.at - before.at).length() > FASTEST * (now - before.time).coerceAtLeast(14L) / 1000)) it.forget()
      it.bare = hand.tracked
      it.grip = hand.grip
      it.fingers = pose.fingers
      it.palm = pose.back * -1f
      it.seenAt = now
      it.trail += Moment(now, hand.at, pose.forward.normalized())
      while (now - it.trail.first().time > KEPT) it.trail.removeFirst()
    }
    if (wants(Gesture.EnergyBall)) energy(now, seconds, eye, look, ahead, seen, busy) else drop()
    if (wants(Gesture.Clap)) clap(now, seen, busy)
    for (side in 0..1) {
      val it = sides[side]
      val hand = seen[side]
      if (charge > 0f) {
        it.gunSince = 0L
        it.rest()
        continue
      }
      swing(now, it, hand, eye, look, ahead, wants, busy)
      if (hand == null) continue
      if (wants(Gesture.FingerGuns)) gun(now, it, hand, busy) else it.gunSince = 0L
      if (wants(Gesture.MiddleFinger)) rude(now, it, hand, eye, ahead, busy) else it.rude = 0L
    }
    if (wants(Gesture.Fart)) seat(now, eye, look, up, ahead) else heads.clear()
    return out
  }

  fun forget() {
    for (it in sides) {
      it.forget()
      it.ownedUntil = 0L
    }
    heads.clear()
    drop()
    clapReady = false
    apart = 1f
  }

  private fun did(gesture: Gesture, at: V3, way: V3, strength: Float = 1f) {
    out += GestureMove(gesture, at, way, strength)
  }

  // ---- Finger guns ----

  private fun gun(now: Long, it: Side, hand: Hand, busy: (Hand) -> Boolean) {
    val shaped = if (it.bare) it.fold(INDEX) < STRAIGHT && it.fold(MIDDLE) > FOLDED && it.fold(RING) > FOLDED && it.fold(LITTLE) > FOLDED - 10 else it.grip
    if (shaped) {
      if (it.gunSince == 0L) {
        it.gunSince = now
        it.cocked = false
        it.flicked = false
        it.thumb = 0f
        it.index = it.fold(INDEX)
      }
      it.gunAt = now
    } else if (now - it.gunAt > SHAPE_LOST) it.gunSince = 0L
    if (it.gunSince == 0L || !shaped) return
    val thumb = it.fingers[0]
    if (it.bare) {
      // (Pointing at a menu with the thumb along the finger is no gun.)
      if (thumb > THUMB_UP) {
        it.index = if (it.cocked) min(it.index, it.fold(INDEX)) else it.fold(INDEX)
        it.cocked = true
        it.thumb = maxOf(it.thumb, thumb)
      }
    } else it.cocked = true
    if (!it.cocked || now - it.gunSince < STANCE) return
    if (now - it.shotAt < AGAIN) return
    var way: V3? = null
    if (it.bare && thumb < it.thumb - THUMB_DROPS) {
      // (A pinch takes the thumb down as well, but the finger comes to meet it.)
      if (it.fold(INDEX) < it.index + PINCHES) way = it.trail.last().forward
      it.cocked = false
      it.thumb = 0f
    }
    val pitch = asin(it.trail.last().forward.y.coerceIn(-1f, 1f))
    if (it.flicked) {
      it.peak = maxOf(it.peak, pitch)
      if (pitch < it.peak - FLICK / 2) it.flicked = false
    } else if (way == null) {
      val from = it.trail.filter { m -> now - m.time <= FLICK_TIME && m.time >= it.gunSince }.minByOrNull { m -> m.forward.y }
      if (from != null && pitch - asin(from.forward.y.coerceIn(-1f, 1f)) > FLICK && it.velocity(now).length() < STEADY) {
        way = from.forward
        it.flicked = true
        it.peak = pitch
      }
    }
    if (way == null || busy(hand)) return
    it.shotAt = now
    // (The thumb that comes down may look like a pinch with the next finger.)
    if (it.bare) it.ownedUntil = now + OWNED
    did(Gesture.FingerGuns, hand.at + way * 0.12f, way)
  }

  // ---- Overarm: a throw, or a whip ----

  private fun swing(now: Long, it: Side, hand: Hand?, eye: V3, look: V3, ahead: V3, wants: (Gesture) -> Boolean, busy: (Hand) -> Boolean) {
    if (hand != null) {
      if (now - it.swungAt < SWUNG) return
      val high = hand.at.y - eye.y
      val v = it.velocity(now, 40L)
      val speed = v.length()
      val fist = if (it.bare) (INDEX..LITTLE).all { f -> it.fold(f) > FOLDED } else it.grip
      val ready = if (it.bare) fist || it.fold(MIDDLE) < OPEN else it.grip
      if (high > RAISED && speed < SWING * 0.8f && it.fastest == 0f && ready) {
        if (now - it.raisedAt > RAISE_HOLDS) it.overhead = false
        it.raisedAt = now
        it.fist = fist
        it.overhead = it.overhead || high > OVERHEAD
      }
      if (now - it.raisedAt > RAISE_HOLDS && it.fastest == 0f) return
      // Forward, and not a wave from side to side.
      if (speed > SWING && v.dot(ahead) > speed * 0.5f && speed > it.fastest) {
        if (it.fastest == 0f && busy(hand)) return it.rest()
        it.fastest = speed
        it.fastestAt = now
        it.swing = v
      }
      if (it.fastest == 0f) return
      if (!it.bare && !it.grip) return if (now - it.fastestAt < LET_GO) thrown(now, it, hand.at, look, wants) else it.rest()
      if (speed > it.fastest * 0.6f) return
      if (it.bare && !it.fist) thrown(now, it, hand.at, look, wants)
      // (A grip that is let go a little late is still a throw.)
      else if (it.bare || now - it.fastestAt > LET_GO) cracked(now, it, hand.at, ahead, wants)
      return
    }
    // A fast bare hand is often lost from sight on the way.
    if (it.fastest == 0f || now - it.seenAt < BLURRED || now - it.swungAt < SWUNG) return
    val at = it.trail.lastOrNull()?.at ?: return it.rest()
    if (it.bare && !it.fist) thrown(now, it, at, look, wants) else if (it.bare) cracked(now, it, at, ahead, wants) else it.rest()
  }

  private fun thrown(now: Long, it: Side, at: V3, look: V3, wants: (Gesture) -> Boolean) {
    // Where the hand went, helped towards where the viewer looks, and a little up since it falls.
    val way = (it.swing.normalized() * 0.4f + look.normalized() * 0.6f + V3(0f, 0.12f, 0f)).normalized()
    if (wants(Gesture.Throw)) did(Gesture.Throw, at, way, (it.fastest / 6f).coerceIn(0.3f, 1f))
    it.swungAt = now
    it.rest()
  }

  private fun cracked(now: Long, it: Side, at: V3, ahead: V3, wants: (Gesture) -> Boolean) {
    if (it.overhead && wants(Gesture.Whip)) did(Gesture.Whip, at, ahead)
    it.swungAt = now
    it.rest()
  }

  // ---- Both hands ----

  private fun clap(now: Long, seen: Array<Hand?>, busy: (Hand) -> Boolean) {
    val (left, right) = sides
    val bare = left.bare && right.bare
    val near = if (bare) CLAP_HANDS else CLAP_PADS
    val both = seen[0] != null && seen[1] != null
    // (Hands that meet hide each other from the headset, which then loses one.)
    if (!both && !(clapReady && apart < near + 0.12f && now - minOf(left.seenAt, right.seenAt) < LOST)) {
      if (now - minOf(left.seenAt, right.seenAt) > LOST) clapReady = false
      return
    }
    val a = left.trail.lastOrNull() ?: return
    val b = right.trail.lastOrNull() ?: return
    if (both) {
      apart = (a.at - b.at).length()
      if (apart > near + 0.07f) clapReady = true
    }
    if (!clapReady) return
    val between = (b.at - a.at).normalized()
    val closing = (left.velocity(now) - right.velocity(now)).dot(between)
    val open = !bare || (left.fold(MIDDLE) < FOLDED && right.fold(MIDDLE) < FOLDED)
    if ((both && apart > near) || closing < CLAPS || !open) return
    clapReady = false
    if (seen.any { it != null && busy(it) }) return
    claps = if (now - clapAt < IN_A_ROW) claps + 1 else 1
    clapAt = now
    drop()
    did(Gesture.Clap, (a.at + b.at) * 0.5f, V3(0f, 1f, 0f), (claps / 5f).coerceAtMost(1f))
  }

  private fun energy(now: Long, seconds: Float, eye: V3, look: V3, ahead: V3, seen: Array<Hand?>, busy: (Hand) -> Boolean) {
    val (left, right) = seen
    if (left == null || right == null) {
      if (now - cupAt > SHAPE_LOST) drop()
      return
    }
    val (a, b) = sides
    val across = right.at - left.at
    val gap = across.length()
    val middle = (left.at + right.at) * 0.5f
    val way = across.normalized()
    val cupped = a.bare == b.bare && middle.y > eye.y - 0.6f && (middle - eye).dot(ahead) > 0.12f &&
        if (a.bare) gap in 0.13f..0.4f && a.palm.dot(way) > 0.4f && b.palm.dot(way) < -0.4f && a.fold(MIDDLE) < FOLDED && b.fold(MIDDLE) < FOLDED
        else a.grip && b.grip && gap < 0.42f
    val v = (a.velocity(now) + b.velocity(now)) * 0.5f
    if (charge == 0f && (!cupped || v.length() > 0.5f || busy(left) || busy(right))) {
      cupSince = 0L
      ball = null
      return
    }
    if (cupSince == 0L) cupSince = now
    if (cupped) cupAt = now
    if (now - cupAt > PUSHES || gap > 0.7f) return drop()
    if (now - cupSince < CUPS) return
    if (cupped) charge = min(1f, charge + seconds / FULL)
    a.ownedUntil = now + OWNED
    b.ownedUntil = now + OWNED
    ball = middle to charge
    val push = v.dot(ahead)
    if (charge >= LEAST && push > PUSH && push > v.length() * 0.6f) {
      did(Gesture.EnergyBall, middle, (v.normalized() * 0.4f + look.normalized() * 0.6f).normalized(), charge)
      drop()
    }
  }

  private fun drop() {
    charge = 0f
    cupSince = 0L
    ball = null
  }

  // ---- One finger ----

  private fun rude(now: Long, it: Side, hand: Hand, eye: V3, ahead: V3, busy: (Hand) -> Boolean) {
    val up = it.trail.last().forward.y
    val shown = if (it.bare) it.fold(MIDDLE) < STRAIGHT && it.fold(INDEX) > FOLDED && it.fold(RING) > FOLDED && it.fold(LITTLE) > FOLDED - 10 && up > 0.5f
        else it.grip && up > 0.92f && it.velocity(now, 200L).length() < 0.2f && hand.at.y > eye.y - 0.5f && now - it.shotAt > 1_000L
    if (!shown) {
      it.rude = 0L
      return
    }
    if (it.rude == 0L) it.rude = now
    if (it.bare) it.ownedUntil = now + OWNED
    // Once for each time it goes up.
    if (it.rude < 0L || now - it.rude < (if (it.bare) RUDE else RUDE_PAD) || now - it.rudeAt < RUDE_AGAIN) return
    it.rude = -1L
    if (busy(hand)) return
    it.rudeAt = now
    did(Gesture.MiddleFinger, eye, ahead)
  }

  // ---- With the seat of the trousers ----

  /** Down and up again, or over to one side and back. Whoever only sits down, or lies on one side, stays there. */
  private fun seat(now: Long, eye: V3, look: V3, up: V3, ahead: V3) {
    val right = V3(ahead.z, 0f, -ahead.x)
    val before = heads.lastOrNull()
    // Another seat, or the view was put straight: nobody moves like that.
    if (before != null && ((eye - before.at).length() > 0.25f || now - before.time > 500L)) heads.clear()
    heads += Pose(now, eye, asin(up.normalized().dot(right).coerceIn(-1f, 1f)))
    while (now - heads.first().time > SEAT_TIME) heads.removeFirst()
    if (now - fartAt < SEAT_AGAIN || abs(look.y) > 0.8f) return
    val low = heads.minByOrNull { it.at.y } ?: return
    val high = heads.filter { it.time < low.time }.maxByOrNull { it.at.y }
    if (high != null) {
      val fell = high.at.y - low.at.y
      val aside = (low.at - high.at).let { sqrt(it.x * it.x + it.z * it.z) }
      if (fell > SQUAT && aside < fell * 0.7f && eye.y - low.at.y > fell * 0.3f) return release(now, eye, ahead, right)
    }
    val most = heads.maxByOrNull { abs(it.tilt) } ?: return
    val way = if (most.tilt > 0) 1f else -1f
    if (most.tilt * way < LEAN || heads.last().tilt * way > LEAN * 0.4f) return
    val start = heads.filter { it.time < most.time && it.tilt * way < LEAN * 0.4f }.maxByOrNull { it.time } ?: return
    // Held for a moment, and with the whole body.
    val held = heads.count { it.time > start.time && it.tilt * way > LEAN * 0.8f } * (now - start.time) / heads.count { it.time > start.time }.coerceAtLeast(1)
    if (held > LEAN_HOLDS && (most.at - start.at).dot(right) * way > LEAN_ASIDE) release(now, eye, ahead, right * -way)
  }

  /** Out to that side, and forward enough for the one who did it to see. */
  private fun release(now: Long, eye: V3, ahead: V3, aside: V3) {
    fartAt = now
    heads.clear()
    did(Gesture.Fart, eye + V3(0f, -0.7f, 0f) - ahead * 0.1f, (aside + ahead * 1.2f).normalized())
  }

  companion object {
    private val NONE = V3(0f, 0f, 0f)
    private const val LONG = 100_000L
    private const val INDEX = 1
    private const val MIDDLE = 2
    private const val RING = 3
    private const val LITTLE = 4
    private const val RADIAN = PI.toFloat() / 180

    // ---- What to change if a move is missed, or comes by itself ----

    /** Bent less than this in all, in degrees, a finger is straight; more than that, folded away; and less than the last, open. */
    private const val STRAIGHT = 60f
    private const val FOLDED = 100f
    private const val OPEN = 95f
    /** How far out the thumb is on a gun, and how far it falls to fire, in degrees. */
    private const val THUMB_UP = 42f
    private const val THUMB_DROPS = 16f
    private const val PINCHES = 14f
    /** How long a gun is held before it fires, how far up it flicks and in what time, and how soon it fires again. */
    private const val STANCE = 180L
    private const val FLICK = 17 * RADIAN
    private const val FLICK_TIME = 140L
    private const val AGAIN = 170L
    /** A hand that moves as a whole faster than this isn't flicking, in metres a second. */
    private const val STEADY = 0.9f
    /** How high over the eyes a hand begins an overarm throw, and a whip. */
    private const val RAISED = -0.12f
    private const val OVERHEAD = 0.05f
    private const val RAISE_HOLDS = 450L
    /** The slowest swing, in metres a second. */
    private const val SWING = 2.2f
    private const val LET_GO = 170L
    private const val SWUNG = 500L
    private const val CLAP_HANDS = 0.12f
    /** (Controllers stop further apart, or they would knock together.) */
    private const val CLAP_PADS = 0.2f
    private const val CLAPS = 0.8f
    private const val IN_A_ROW = 800L
    /** How long hands are cupped before a ball begins, how long until it is full in seconds, and how much of it can fly. */
    private const val CUPS = 350L
    private const val FULL = 2f
    private const val LEAST = 0.2f
    private const val PUSH = 0.9f
    private const val PUSHES = 450L
    private const val RUDE = 350L
    private const val RUDE_PAD = 700L
    private const val RUDE_AGAIN = 3_500L
    /** How far down a squat goes. */
    private const val SQUAT = 0.25f
    private const val SEAT_TIME = 2_600L
    private const val SEAT_AGAIN = 3_000L
    private const val LEAN = 18 * RADIAN
    private const val LEAN_ASIDE = 0.09f
    private const val LEAN_HOLDS = 300L

    private const val OWNED = 350L
    private const val KEPT = 400L
    private const val SHAPE_LOST = 120L
    private const val BLURRED = 90L
    private const val LOST = 200L
    private const val GAP = 500L
    private const val FASTEST = 14f
  }
}
