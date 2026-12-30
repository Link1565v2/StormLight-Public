package app.stormlight.cinema

import kotlin.math.PI
import kotlin.math.asin
import kotlin.math.cos
import kotlin.math.min
import kotlin.math.sin
import kotlin.math.sqrt
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

/**
 * Moves that set something off, in the order Settings shows them. [id] is what is saved. Rooms send one as its [number], so
 * that never changes (2 and 5 were others once). [hands] and [pads]: how it's done with bare hands, and with controllers.
 * [adult]: only while Hide NSFW is off, for the viewer's own as for those of friends.
 */
enum class Gesture(val number: Int, val id: String, val title: String, val hands: String, val pads: String, val adult: Boolean = false) {
  FingerGuns(0, "finger-guns", "Finger guns", "Make a gun and kick it up, as if it fired", "Hold grip and flick up"),
  Clap(1, "clap", "Clap", "Clap with flat hands. Keep going for more confetti", "Bring both together quickly, stopping short of touching"),
  EnergyBall(3, "energy-ball", "Energy ball", "Hold an open hand up over your eyes until it grows, then throw it", "Hold up over your eyes, no grip, then swing forward"),
  Whip(4, "whip", "Whip crack", "Raise a fist to your eyes and flick it forward", "Hold grip, raise to your eyes and flick forward"),
  MiddleFinger(6, "middle-finger", "Middle finger", "You know this one", "Hold grip and point straight up, still", adult = true);

  companion object {
    fun of(number: Int): Gesture? = entries.find { it.number == number }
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
  /** [aim]: the way its first finger points. */
  private class Moment(val time: Long, val at: V3, val forward: V3, val aim: V3)

  private class Side {
    /** Where it was in the last moments, the latest last. */
    val trail = ArrayDeque<Moment>()
    var seenAt = 0L
    /** When it came back after it was out of sight. */
    var foundAt = -LONG
    var bare = false
    var grip = false
    var fingers = HandPose.Rest
    var palm = V3(0f, 0f, 0f)
    /** Since when, and until when at least, it is held like a gun. */
    var gunSince = 0L
    var gunAt = 0L
    /** After a flick, it has to come down again before the next. */
    var peak = 0f
    var flicked = false
    var shotAt = -LONG
    /** When it was last a fist, or had the grip. */
    var fistAt = -LONG
    /** When it was last up and ready to swing, and how. */
    var raisedAt = -LONG
    var overhead = false
    var fastest = 0f
    var swungAt = -LONG
    /** Since when it shows its middle finger. */
    var rude = 0L
    var rudeAt = -LONG
    var ownedUntil = 0L

    fun forget() {
      trail.clear()
      gunSince = 0L
      fistAt = -LONG
      rest()
      rude = 0L
    }

    /** Seen in this frame, or so lately that it makes no difference. */
    fun fresh(now: Long) = now - seenAt <= FRESH

    fun rest() {
      raisedAt = -LONG
      fastest = 0f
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

  /** How far apart the hands are, and whether their palms face each other. */
  private class Gap(val time: Long, val gap: Float, val facing: Boolean)

  private val gaps = ArrayDeque<Gap>()
  private var clapReady = true
  /** The nearest they came since the last clap. */
  private var closest = 1f
  private var closing = 0f
  private var fastest = 0f
  private var fastestAt = 0L
  private var clapAt = -LONG
  private var claps = 0

  /** The hands that hold a ball up, since when, when they last did, and where. */
  private val holds = BooleanArray(2)
  private var heldSince = 0L
  private var heldAt = 0L
  private var held = V3(0f, 0f, 0f)
  private var highest = 0f
  private var charge = 0f
  private var last = 0L

  /** What grows over the viewer's head: the hands under it, and how much of it there is from 0 to 1. Null without one. */
  val ball: Pair<V3, Float>?
    get() = if (charge > 0f) held to charge else null

  /** Whether [side] (0 left, 1 right) is making a move, so that its thumb and pinches mean nothing else. */
  fun owns(side: Int, now: Long): Boolean = now < sides[side].ownedUntil

  /**
   * One frame. [wants]: moves the viewer has on; [busy]: a hand that holds something, or exercises. [aims]: one that points at a
   * menu, where its pinches go on counting. Only asked when it matters. Returns what was done now.
   */
  fun read(
      now: Long, eye: V3, look: V3, hands: List<Hand>, wants: (Gesture) -> Boolean, aims: (Hand) -> Boolean = { false }, busy: (Hand) -> Boolean,
  ): List<GestureMove> {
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
      // (Where a bare hand points from is made up, and lost first. Its palm is what the cameras see.)
      val at = if (hand.tracked) pose.at else hand.at
      val before = it.trail.lastOrNull()
      // A bare hand is never quite still: one that is can't be seen now.
      if (hand.tracked && it.bare && before != null && (at - before.at).length() < 1e-6f) {
        if (!it.fresh(now)) seen[side] = null
        continue
      }
      // It was found somewhere else: that wasn't a move.
      if (it.bare != hand.tracked || before != null && (now - before.time > LOST || (at - before.at).length() > FASTEST * (now - before.time).coerceAtLeast(14L) / 1000)) it.forget()
      if (now - it.seenAt > HIDDEN) it.foundAt = now
      it.bare = hand.tracked
      it.grip = hand.grip
      it.fingers = pose.fingers
      it.palm = pose.back * -1f
      it.seenAt = now
      val forward = pose.forward.normalized()
      val bend = if (hand.tracked) pose.fingers[INDEX * 3 + 1] * RADIAN else 0f
      it.trail += Moment(now, at, forward, (forward * cos(bend) - pose.back.normalized() * sin(bend)).normalized())
      while (now - it.trail.first().time > KEPT) it.trail.removeFirst()
    }
    if (wants(Gesture.EnergyBall)) hold(now, seconds, eye, look, ahead, seen, busy) else drop()
    if (wants(Gesture.Clap)) clap(now, eye, seen, busy)
    for (side in 0..1) {
      val it = sides[side]
      val hand = seen[side]
      if (charge > 0f && holds[side]) {
        it.gunSince = 0L
        it.rest()
        continue
      }
      if (wants(Gesture.Whip)) whip(now, it, sides[1 - side], hand, eye, ahead, busy) else it.rest()
      if (hand == null) continue
      if (wants(Gesture.FingerGuns)) gun(now, it, hand, aims, busy) else it.gunSince = 0L
      if (wants(Gesture.MiddleFinger)) rude(now, it, hand, eye, look, ahead, busy) else it.rude = 0L
    }
    return out
  }

  fun forget() {
    for (it in sides) {
      it.forget()
      it.ownedUntil = 0L
    }
    drop()
    gaps.clear()
    clapReady = true
    closest = 1f
    fastest = 0f
  }

  /** What is seen of the hands, in numbers, to find out why a move is missed. */
  fun describe(now: Long, eye: V3): String? {
    if (sides.none { it.fresh(now) && it.trail.isNotEmpty() && it.trail.last().at.y > eye.y - TRACED }) return null
    val parts = sides.mapIndexedNotNull { i, it ->
      val at = it.trail.lastOrNull()?.at ?: return@mapIndexedNotNull null
      val folds = (INDEX..LITTLE).joinToString("/") { f -> it.fold(f).toInt().toString() }
      "${"LR"[i]}${if (it.bare) "" else " pad"}${if (it.fresh(now)) "" else " lost"} palm ${(it.palm.y * 100).toInt()} up ${((at.y - eye.y) * 100).toInt()} thumb ${it.fingers[0].toInt()}+${it.fingers[2].toInt()} folds $folds" +
          " pitch ${(asin(it.trail.last().forward.y.coerceIn(-1f, 1f)) / RADIAN).toInt()}${if (it.gunSince != 0L) " gun" else ""}"
    }
    if (parts.isEmpty()) return null
    val gap = gaps.lastOrNull()?.let { " gap ${(it.gap * 100).toInt()} closing ${(fastest * 100).toInt()}${if (it.facing) " facing" else ""}" }.orEmpty()
    return parts.joinToString(" | ") + gap + if (charge > 0f) " ball ${(charge * 100).toInt()}" else ""
  }

  private fun did(gesture: Gesture, at: V3, way: V3, strength: Float = 1f) {
    out += GestureMove(gesture, at, way, strength)
  }

  // ---- Finger guns ----

  private fun gun(now: Long, it: Side, hand: Hand, aims: (Hand) -> Boolean, busy: (Hand) -> Boolean) {
    // (The cameras hardly see fingers that are folded behind the hand, so all three count together.)
    val others = (it.fold(MIDDLE) + it.fold(RING) + it.fold(LITTLE)) / 3
    val shaped = if (it.bare) it.fold(INDEX) < POINTS && others > TUCKED && others > it.fold(INDEX) + POINTS_OUT else it.grip
    if (shaped) {
      if (it.gunSince == 0L) {
        it.gunSince = now
        it.flicked = false
      }
      it.gunAt = now
    } else if (now - it.gunAt > SHAPE_LOST) it.gunSince = 0L
    if (it.gunSince == 0L) return
    if (now - it.gunSince < STANCE || now - it.shotAt < AGAIN) return
    var way: V3? = null
    val pitch = asin(it.trail.last().forward.y.coerceIn(-1f, 1f))
    if (it.flicked) {
      it.peak = maxOf(it.peak, pitch)
      if (pitch < it.peak - FLICK / 2) it.flicked = false
    } else {
      val from = it.trail.filter { m -> now - m.time <= FLICK_TIME && m.time >= it.gunSince }.minByOrNull { m -> m.forward.y }
      // From the wrist, or from the elbow, which takes the hand up with it.
      val v = it.velocity(now)
      val speed = v.length()
      if (from != null && pitch - asin(from.forward.y.coerceIn(-1f, 1f)) > FLICK && (speed < STEADY || v.y > speed * 0.5f)) {
        way = from.aim
        it.flicked = true
        it.peak = pitch
      }
    }
    if (way == null || busy(hand)) return
    it.shotAt = now
    // (A thumb that moves along may look like a pinch with the next finger. On a menu it may well be one.)
    if (it.bare && !aims(hand)) it.ownedUntil = now + OWNED
    did(Gesture.FingerGuns, it.trail.last().at + way * 0.14f, way)
  }

  // ---- A whip ----

  /** A fist whose knuckles go from up to forward, by the wrist alone or with the whole arm. */
  private fun whip(now: Long, it: Side, other: Side, hand: Hand?, eye: V3, ahead: V3, busy: (Hand) -> Boolean) {
    val at = it.trail.lastOrNull()?.at ?: return
    if (now - it.swungAt < SWUNG) return
    if (hand == null) {
      // A fast bare hand is often lost from sight on the way.
      if (it.fastest > 0f && now - it.seenAt >= BLURRED) if (it.bare) cracked(now, it, at, ahead) else it.rest()
      return
    }
    val v = it.velocity(now, 40L)
    val speed = v.length()
    val high = at.y - eye.y
    val ready = if (it.bare) it.fold(INDEX) > FIST && (it.fold(MIDDLE) + it.fold(RING) + it.fold(LITTLE)) / 3 > FIST && it.fold(MIDDLE) > FIST * 0.8f else it.grip
    if (ready) it.fistAt = now
    // (Beside a gun a fist swings along with it, and a gun itself comes down again after it fired.)
    if (now - it.fistAt < WHIP_TIME && charge == 0f && other.gunSince == 0L && now - it.shotAt > 700L) {
      val from = it.trail.filter { m -> now - m.time <= WHIP_TIME }.maxByOrNull { m -> m.forward.y }
      val way = it.trail.last().forward
      if (from != null && from.at.y - eye.y > (if (it.bare) WHIP_HIGH else WHIP_HIGH_PAD) && way.dot(ahead) > 0.4f) {
        val up = asin(from.forward.y.coerceIn(-1f, 1f))
        if (up > WHIP_UP && up - asin(way.y.coerceIn(-1f, 1f)) > WHIP_FLICK) {
          if (!busy(hand)) did(Gesture.Whip, at, ahead)
          it.swungAt = now
          return it.rest()
        }
      }
    }
    if (high > RAISED && speed < SWING * 0.8f && it.fastest == 0f && ready) {
      if (now - it.raisedAt > RAISE_HOLDS) it.overhead = false
      it.raisedAt = now
      it.overhead = it.overhead || high > OVERHEAD
    }
    if (now - it.raisedAt > RAISE_HOLDS && it.fastest == 0f) return
    // Forward, and not a wave from side to side.
    if (speed > SWING && v.dot(ahead) > speed * 0.5f && speed > it.fastest) {
      if (it.fastest == 0f && busy(hand)) return it.rest()
      it.fastest = speed
    }
    if (it.fastest == 0f) return
    if (!it.bare && !it.grip) return it.rest()
    if (speed < it.fastest * 0.6f) cracked(now, it, at, ahead)
  }

  private fun cracked(now: Long, it: Side, at: V3, ahead: V3) {
    if (it.overhead) did(Gesture.Whip, at, ahead)
    it.swungAt = now
    it.rest()
  }

  // ---- Both hands ----

  private fun clap(now: Long, eye: V3, seen: Array<Hand?>, busy: (Hand) -> Boolean) {
    val (left, right) = sides
    val a = left.trail.lastOrNull()?.at
    val b = right.trail.lastOrNull()?.at
    while (gaps.isNotEmpty() && now - gaps.first().time > KEPT) gaps.removeFirst()
    if (a == null || b == null || left.bare != right.bare) return
    val bare = left.bare
    val slowest = if (bare) CLAPS_HANDS else CLAPS_PADS
    val both = left.seenAt == now && right.seenAt == now
    if (both) {
      val gap = (a - b).length()
      val between = (b - a).normalized()
      gaps += Gap(now, gap, !bare || left.palm.dot(between) - right.palm.dot(between) > FACING && flat(left) && flat(right))
      closing = gaps.lastOrNull { now - it.time >= 40L }?.let { (it.gap - gap) * 1000 / (now - it.time) } ?: 0f
      if (closing > fastest || now - fastestAt > CLAP_TIME) {
        fastest = closing
        fastestAt = now
      }
      closest = min(closest, gap)
      if (gap > closest + REOPENS) clapReady = true
    }
    val latest = gaps.lastOrNull() ?: return
    if (!clapReady || fastest < slowest || gaps.none { it.facing && now - it.time < CLAP_TIME }) return
    val middle = (a + b) * 0.5f
    if (middle.y < eye.y - CLAP_LOW) return
    // They meet: they stop short, or are as near as can be.
    // (Quick ones have parted again by the time they surely stopped.)
    val nearest = gaps.filter { now - it.time <= 50L }.minOfOrNull { it.gap } ?: latest.gap
    val met = if (both) nearest < (if (bare) CLAP_HANDS else CLAP_PADS) && closing < fastest * 0.35f || bare && latest.gap < TOUCHING
        // Hands that meet hide each other from the headset, which then loses one or both.
        else bare && now - latest.time > FRESH && latest.gap < CLAP_HIDDEN && closing >= CLAPS_HIDDEN
    if (!met) return
    clapReady = false
    closest = if (both) latest.gap else TOUCHING
    fastest = 0f
    gaps.clear()
    if (seen.any { it != null && busy(it) }) return
    claps = if (now - clapAt < IN_A_ROW) claps + 1 else 1
    clapAt = now
    did(Gesture.Clap, middle, V3(0f, 1f, 0f), (claps / 5f).coerceAtMost(1f))
  }

  /**
   * An open hand, or both, held up over the head: something grows above it, and goes where the viewer looks when the hand comes
   * forward. Straight up there the headset may not see it, so one that went up and out of sight is still there.
   */
  private fun hold(now: Long, seconds: Float, eye: V3, look: V3, ahead: V3, seen: Array<Hand?>, busy: (Hand) -> Boolean) {
    var count = 0
    var sum = V3(0f, 0f, 0f)
    /** How much higher than it was last seen a hand is taken to be. */
    var beyond = 0f
    var hidden = false
    for (side in 0..1) {
      val it = sides[side]
      val hand = seen[side]
      val at = it.trail.lastOrNull()?.at
      val up = when {
        at == null -> holds[side] && now - it.seenAt < OUT_OF_SIGHT
        // (One that was on its way down when it was lost isn't up there.)
        hand == null || !it.fresh(now) -> (holds[side] && (charge == 0f || at.y > highest - LOWERED / 2) || at.y > eye.y + HIGH_LOST && it.velocity(now).y > 0.3f && open(it) && (at - eye).length() > BESIDE) && now - it.seenAt < OUT_OF_SIGHT
        charge > 0f -> holds[side] && at.y > highest - LOWERED && it.velocity(now).length() < CALM * 1.5f
        // (Not one at the headset, or at the viewer's hair.)
        else -> at.y > eye.y + HIGH && (at - eye).length() > BESIDE && open(it) && it.velocity(now).length() < CALM && !busy(hand)
      }
      val visible = at != null && hand != null && it.fresh(now)
      if (up) {
        if (!visible) hidden = true
        if (visible) {
          sum += at!!
          count++
        } else if (!holds[side] && at != null) {
          sum += at + V3(0f, 0.1f, 0f)
          beyond = 0.1f
          count++
        }
        if (charge == 0f) holds[side] = true
      } else if (charge == 0f) holds[side] = false
      if (up || !holds[side] || !visible || charge == 0f) continue
      // It comes down: thrown forward, or only lowered.
      val v = it.velocity(now)
      val swept = v.dot((ahead + V3(0f, -0.6f, 0f)).normalized())
      val front = (at!! - eye).dot(ahead) > 0.12f
      val back = now - it.foundAt < 400L && at.y > eye.y - 0.25f
      if (swept > THROWN || front && at.y < highest - LOWERED && (back || swept > THROWN * 0.5f)) {
        if (charge >= LEAST) {
          // (Whoever still looks up at it means straight ahead.)
          did(Gesture.EnergyBall, held, if (look.y > 0.45f) ahead else look.normalized(), charge)
          for (i in 0..1) if (holds[i]) sides[i].ownedUntil = now + OWNED
        }
        return drop()
      }
      if (at.y < highest - LOWERED * 1.6f) holds[side] = false
    }
    if (count > 0) {
      val at = sum * (1f / count)
      highest = if (heldSince == 0L) at.y - beyond else maxOf(highest, at.y - beyond)
      // Steadier than a hand.
      held = if (heldSince == 0L) at else held + (at - held) * min(1f, seconds * 8)
    }
    if (count > 0 || hidden) {
      heldAt = now
      if (heldSince == 0L) heldSince = now
    } else if (now - heldAt > PUSHES || holds.none { it }) return drop()
    if (heldSince == 0L || now - heldSince < BEGINS || now != heldAt) return
    charge = min(1f, charge + seconds / FULL)
    for (i in 0..1) if (holds[i]) sides[i].ownedUntil = now + OWNED
  }

  private fun flat(it: Side) = it.fold(MIDDLE) + it.fold(RING) < OPEN * 2

  private fun open(it: Side) = if (it.bare) flat(it) else !it.grip

  private fun drop() {
    charge = 0f
    heldSince = 0L
    holds.fill(false)
  }

  // ---- One finger ----

  private fun rude(now: Long, it: Side, hand: Hand, eye: V3, look: V3, ahead: V3, busy: (Hand) -> Boolean) {
    val up = it.trail.last().forward.y
    val shown = if (it.bare) it.fold(MIDDLE) < STRAIGHT && it.fold(INDEX) > FOLDED && it.fold(RING) > FOLDED && it.fold(LITTLE) > FOLDED - 10 && up > 0.5f && (it.trail.last().at - eye).normalized().dot(look.normalized()) > IN_VIEW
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
    private const val OPEN = 60f
    /** A gun: how bent its first finger may be, and how bent the others are, by themselves and beside that. */
    private const val POINTS = 75f
    private const val TUCKED = 78f
    private const val POINTS_OUT = 40f
    /** How long a gun is held before it fires, how far up it flicks and in what time, and how soon it fires again. */
    private const val STANCE = 150L
    private const val FLICK = 14 * RADIAN
    private const val FLICK_TIME = 170L
    private const val AGAIN = 170L
    /** A hand that moves as a whole faster than this isn't flicking, in metres a second. */
    private const val STEADY = 0.9f
    /** How high over the eyes a hand begins a swing, and a whip. */
    private const val RAISED = -0.12f
    private const val OVERHEAD = 0f
    private const val RAISE_HOLDS = 450L
    /** The slowest swing, in metres a second. */
    private const val SWING = 2.2f
    private const val SWUNG = 500L
    /** A whip by the wrist: how high beside the eyes it begins, how far up its knuckles point there, and how far they come down in what time. */
    private const val WHIP_HIGH = -0.16f
    private const val WHIP_HIGH_PAD = -0.05f
    private const val WHIP_UP = 45 * RADIAN
    private const val WHIP_FLICK = 35 * RADIAN
    private const val WHIP_TIME = 250L
    /** How bent the fingers of a loose fist are. */
    private const val FIST = 85f
    /** How near palms are when they clap, when they surely touch, and at most when the headset loses them on the way. */
    private const val CLAP_HANDS = 0.11f
    private const val TOUCHING = 0.07f
    private const val CLAP_HIDDEN = 0.2f
    /** (Controllers stop further apart, or they would knock together.) */
    private const val CLAP_PADS = 0.25f
    /** The slowest claps, in metres a second for both hands together, and how far below the eyes they may be. */
    private const val CLAPS_HANDS = 0.6f
    private const val CLAPS_HIDDEN = 1.2f
    private const val CLAPS_PADS = 1.2f
    private const val CLAP_LOW = 0.45f
    private const val CLAP_TIME = 300L
    /** How much palms face each other, up to 2, and how far they part before the next clap. */
    private const val FACING = 0.5f
    private const val REOPENS = 0.05f
    private const val IN_A_ROW = 900L
    /** How high over the eyes a hand holds up a ball, how high it was at least if it then went out of sight, and how still it is. */
    private const val HIGH = 0.04f
    private const val HIGH_LOST = 0.02f
    /** Nearer to the eyes than this, a hand is busy with the head. */
    private const val BESIDE = 0.22f
    private const val CALM = 0.7f
    /** How long until it begins, how long until it is full in seconds, and how much of it can fly. */
    private const val BEGINS = 300L
    private const val FULL = 3.5f
    private const val LEAST = 0.1f
    private const val OUT_OF_SIGHT = 8_000L
    /** How fast a hand throws it, in metres a second, and how far it comes down. */
    private const val THROWN = 1.2f
    private const val LOWERED = 0.16f
    private const val PUSHES = 700L
    /** The cosine of how far from the middle of the view a middle finger may be: fingers out of sight are only guessed. */
    private const val IN_VIEW = 0.64f
    private const val RUDE = 350L
    private const val RUDE_PAD = 700L
    private const val RUDE_AGAIN = 3_500L
    private const val OWNED = 350L
    private const val KEPT = 400L
    private const val SHAPE_LOST = 150L
    private const val BLURRED = 90L
    private const val FRESH = 45L
    private const val HIDDEN = 150L
    private const val LOST = 200L
    private const val GAP = 500L
    /** Lower than this below the eyes, hands only rest or type, and aren't noted. */
    private const val TRACED = 0.3f
    private const val FASTEST = 14f
  }
}
