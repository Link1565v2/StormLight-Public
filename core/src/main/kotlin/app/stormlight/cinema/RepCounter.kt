package app.stormlight.cinema

import kotlin.math.abs
import kotlin.math.sqrt

/**
 * Whether a bare hand is closed into a fist, from its 26 joints in OpenXR's order ([STRIDE] floats each, the place first).
 * Only how far the fingers are curled counts, so the size of the hand doesn't matter.
 */
class FistShape {
  private var closed = false
  private var pinchedFor = 0L
  private var last = 0L

  /**
   * [pinching]: the headset or the app takes the hand for one that pinches. Fingertips meet the thumb in many a fist too,
   * so that only rules a fist out when the pinch was there first.
   */
  fun update(joints: FloatArray, pinching: Boolean, now: Long): Boolean {
    val wasClosed = closed
    // (A pointing or pinching finger reaches past its knuckle, a curled one doesn't.)
    closed = curl(joints, INDEX) < (if (wasClosed) INDEX_OPENS else INDEX_CLOSES)
    for (finger in INDEX + 5..LITTLE step 5) closed = closed && curl(joints, finger) < (if (wasClosed) OPENS else CLOSES)
    val step = (now - last).coerceIn(0L, 100L)
    last = now
    if (!pinching) pinchedFor = 0L else if (!closed) pinchedFor += step
    return closed && pinchedFor < PINCH
  }

  /** How far a fingertip is from the wrist, beside how far its knuckle is: about 2 for a straight finger, 0.7 in a fist. */
  private fun curl(joints: FloatArray, knuckle: Int): Float = apart(joints, knuckle + 3) / apart(joints, knuckle).coerceAtLeast(0.01f)

  private fun apart(joints: FloatArray, joint: Int): Float {
    val x = joints[joint * STRIDE] - joints[WRIST * STRIDE]
    val y = joints[joint * STRIDE + 1] - joints[WRIST * STRIDE + 1]
    val z = joints[joint * STRIDE + 2] - joints[WRIST * STRIDE + 2]
    return sqrt(x * x + y * y + z * z)
  }

  companion object {
    const val STRIDE = 4
    const val JOINTS = 26
    private const val WRIST = 1
    private const val INDEX = 7
    private const val LITTLE = 22
    private const val INDEX_CLOSES = 1.0f
    private const val INDEX_OPENS = 1.2f
    private const val CLOSES = 1.1f
    private const val OPENS = 1.35f
    /** A pinch seen this long before the hand closes is a pinch, in milliseconds. */
    private const val PINCH = 250L
  }
}

/**
 * A hidden extra: counts exercises done with a closed bare fist, with a ball
 * (real or not) between both hands, or with a controller, up and down. It controls nothing, and nothing of it is
 * kept. Give it each hand every frame, then ask what to show. Times are in milliseconds, places in metres with Y up.
 */
class RepCounter(private val settings: RepSettings = RepSettings()) {
  private class Fist {
    var following = false
    var seenAt = 0L
    /** The way it moves: 1 up, -1 down, 0 not known yet. */
    var way = 0
    var x = 0f
    var y = 0f
    var z = 0f
    val low = Turn()
    val high = Turn()
    var roseAt = 0L
    var movingUntil = 0L
    var ownedUntil = 0L
  }

  /** The lowest or highest a fist has been since it last turned. */
  private class Turn {
    /** Beside the head, so that nodding and bouncing don't count. */
    var x = 0f
    var y = 0f
    var z = 0f
    /** In the room, so that moving only the head doesn't count either. */
    var roomY = 0f
    /** When the fist was last about there. */
    var at = 0L

    fun set(x: Float, y: Float, z: Float, roomY: Float, now: Long) {
      this.x = x
      this.y = y
      this.z = z
      this.roomY = roomY
      at = now
    }
  }

  /** The left and right fist, and then what both hands hold between them. */
  private val fists = Array(3) { Fist() }
  private val ball = BallShape()
  private val joints = List(2) { FloatArray(FistShape.JOINTS * FistShape.STRIDE) }
  /** When each hand was last seen in the shape of one that may hold a ball. */
  private val openAt = LongArray(2)
  private var count = 0
  private var lastRep = 0L
  private var lastHand = -1
  private var messageAt = 0L
  private var message = 0
  private var finished = false
  private var finale = false

  /** Reps that stop for this long are over, and the finale comes. */
  private val stopped: Long
    get() = settings.seconds.value * 1_000L

  /** The reps to show, or 0 for nothing. */
  val shown: Int
    get() = if (count >= SHOW_AFTER) count else 0

  /** What to write under the number: a place in [RepArt.LABELS]. */
  fun label(now: Long): Int = if (finished) RepArt.FINALE + Finales.all.indexOf(settings.finale.value) else if (message != 0 && now - messageAt < MESSAGE) message else 0

  /** How big to draw it, 1 being its usual size: it swells for a moment with every rep. */
  fun pop(now: Long): Float {
    val left = 1 - ((now - lastRep).toFloat() / POP).coerceIn(0f, 1f)
    return 1 + 0.3f * left * left
  }

  /** How much of it is there still, from 1 to 0 while it goes away. */
  fun strength(now: Long): Float = 1 - ((now - lastRep - stopped - STAY).toFloat() / FADE).coerceIn(0f, 1f)

  /** Whether [hand] (0 or 1) may have begun to exercise, so that it isn't holding still to lock the hands. */
  fun moves(hand: Int, now: Long): Boolean = now < maxOf(fists[hand].movingUntil, fists[BALL].movingUntil)

  /** Whether [hand] is exercising, from its first rep on, so that its thumb and pinches mean nothing. */
  fun owns(hand: Int, now: Long): Boolean = now < maxOf(fists[hand].ownedUntil, fists[BALL].ownedUntil)

  /**
   * One [hand] in this frame, by its [joints]: as a fist, and with the other as two that hold a ball. [pinching]: it seems to.
   * Both hands belong here every frame, the left one first or not, and one that can't be seen in the other [hand].
   */
  fun hand(hand: Int, now: Long, fist: Boolean, pinching: Boolean, busy: Boolean, joints: FloatArray, headX: Float, headY: Float, headZ: Float) {
    hand(hand, now, fist, busy, joints[0], joints[1], joints[2], headX, headY, headZ)
    if (busy || (pinching && now >= fists[BALL].ownedUntil)) {
      // Two hands that pinch stretch the screen.
      openAt[hand] = 0L
      hand(BALL, now, null, true, 0f, 0f, 0f, 0f, 0f, 0f)
      return
    }
    if (fist) {
      openAt[hand] = 0L
      hand(BALL, now, false, false, 0f, 0f, 0f, 0f, 0f, 0f)
      return
    }
    joints.copyInto(this.joints[hand])
    openAt[hand] = now
    // Once a frame, when the second of them is known.
    val other = openAt[1 - hand]
    if (hand == 0 || other == 0L) return
    if (now - other > TOGETHER_SEEN) return hand(BALL, now, null, false, 0f, 0f, 0f, 0f, 0f, 0f)
    val (left, right) = this.joints
    hand(BALL, now, ball.update(left, right, now), false,
        (left[0] + right[0]) / 2, (left[1] + right[1]) / 2, (left[2] + right[2]) / 2, headX, headY, headZ)
  }

  /**
   * One [hand] in this frame that has a controller, [x], [y], [z]: any will do, however it is held, since there are no fingers
   * to go by. Two that move together are one rep, as two fists are. [busy]: it moves or holds something.
   */
  fun controller(hand: Int, now: Long, busy: Boolean, x: Float, y: Float, z: Float, headX: Float, headY: Float, headZ: Float) {
    openAt[hand] = 0L
    hand(hand, now, true, busy, x, y, z, headX, headY, headZ)
  }

  /**
   * One [hand] in this frame. [fist] is null while it can't be seen. [busy]: it pinches, drags or holds something.
   * The place is the palm's, then the head's.
   */
  fun hand(
      hand: Int, now: Long, fist: Boolean?, busy: Boolean,
      x: Float, y: Float, z: Float, headX: Float, headY: Float, headZ: Float,
  ) {
    val it = fists[hand]
    // (While it is hidden, no hand is ever one that exercises.)
    if (busy || settings.hidden.value) {
      it.following = false
      it.movingUntil = 0L
      it.ownedUntil = 0L
      return
    }
    if (fist != true) {
      // (A fast hand blurs, and is lost or looks open for a moment.)
      if (it.following && now - it.seenAt > (if (fist == null) LOST else OPEN)) letGo(it, now)
      return
    }
    val fromX = x - headX
    val fromY = y - headY
    val fromZ = z - headZ
    if (it.following) {
      val gap = now - it.seenAt
      if (gap <= 0L) return
      if (gap > LOST) letGo(it, now)
      // No arm is that fast: the headset guessed wrong.
      else if (far(x - it.x, y - it.y, z - it.z) > FASTEST * gap / 1000) return
    }
    it.seenAt = now
    it.x = x
    it.y = y
    it.z = z
    if (!it.following) {
      it.following = true
      it.way = 0
      it.low.set(fromX, fromY, fromZ, y, now)
      it.high.set(fromX, fromY, fromZ, y, now)
      return
    }
    if (it.way >= 0) follow(it.high, 1, fromX, fromY, fromZ, y, now)
    if (it.way <= 0) follow(it.low, -1, fromX, fromY, fromZ, y, now)
    if (it.way <= 0 && moved(it.low, 1, fromX, fromY, fromZ, y)) {
      it.way = 1
      it.roseAt = it.low.at
      it.high.set(fromX, fromY, fromZ, y, now)
      turned(it, now)
    } else if (it.way >= 0 && moved(it.high, -1, fromX, fromY, fromZ, y)) {
      val rose = it.way == 1
      it.way = -1
      it.low.set(fromX, fromY, fromZ, y, now)
      turned(it, now)
      // From leaving the bottom to leaving the top is half of it.
      if (rose) rep(hand, 2 * (it.high.at - it.roseAt), now - it.high.at, now)
    }
  }

  /** Every frame, after the hands: forgets the count once it has gone away. */
  fun step(now: Long) {
    if (settings.hidden.value) {
      forget()
      finale = false
      return
    }
    if (count == 0) return
    if (shown > 0) settings.find()
    if (shown > 0 && !finished && now - lastRep > stopped) {
      finished = true
      finale = true
    }
    if (now - lastRep > (if (shown > 0) stopped + STAY + FADE else NEXT)) forget()
  }

  /** True once each time the reps have stopped for a while: time for the [ChosenFinale]. */
  fun takeFinale(): Boolean = finale.also { finale = false }

  private fun rep(hand: Int, took: Long, falling: Long, now: Long) {
    if (took < FASTEST_REP || took > SLOWEST_REP || falling > SLOWEST_REP / 2) {
      if (shown == 0) count = 0
      return
    }
    fists[hand].ownedUntil = now + OWNED
    // Both fists together are one rep. (Arms that take turns are half a rep apart.)
    if (count > 0 && lastHand != hand && now - lastRep < took * TOGETHER) return
    if (shown == 0 && now - lastRep > NEXT) count = 0
    count = minOf(count + 1, RepArt.MOST)
    lastRep = now
    lastHand = hand
    finished = false
    finale = false
    val reached = RepArt.milestone(count)
    if (reached != 0) {
      message = reached
      messageAt = now
    }
  }

  private fun forget() {
    count = 0
    message = 0
    finished = false
    lastHand = -1
  }

  private fun turned(it: Fist, now: Long) {
    it.movingUntil = now + OWNED
    if (now < it.ownedUntil) it.ownedUntil = now + OWNED
  }

  private fun letGo(it: Fist, now: Long) {
    it.following = false
    it.movingUntil = minOf(it.movingUntil, now + AFTER)
    // A hand that opens may look like one that lets go of a pinch.
    it.ownedUntil = minOf(it.ownedUntil, now + AFTER)
  }

  /** Moves [turn] along while the fist goes further [way]. */
  private fun follow(turn: Turn, way: Int, x: Float, y: Float, z: Float, roomY: Float, now: Long) {
    val past = (y - turn.y) * way
    if (past >= 0) turn.set(x, y, z, roomY, now) else if (past > -NEAR) turn.at = now
  }

  /** Whether the fist has gone far enough [way] from [turn], and mostly up or down. */
  private fun moved(turn: Turn, way: Int, x: Float, y: Float, z: Float, roomY: Float): Boolean {
    val travel = (y - turn.y) * way
    return travel >= TRAVEL && (roomY - turn.roomY) * way >= TRAVEL * HAND_PART && far(x - turn.x, 0f, z - turn.z) <= travel * SIDEWAYS
  }

  private fun far(x: Float, y: Float, z: Float) = if (abs(x) + abs(y) + abs(z) < 1e-6f) 0f else sqrt(x * x + y * y + z * z)

  companion object {
    // ---- What to change if it counts too easily, or not easily enough ----

    /** How far a fist must go up, and down again, in metres. */
    const val TRAVEL = 0.06f
    /** The quickest and the slowest that one rep, up and down, may be. */
    const val FASTEST_REP = 130L
    const val SLOWEST_REP = 1_500L
    /** The count shows from this many in a row. */
    const val SHOW_AFTER = 3
    /** How long the count stays once the reps are over ([RepSettings.seconds] after the last), and then takes to go away. */
    const val STAY = 4_500L
    const val FADE = 500L

    /** Until the count shows, reps further apart than this aren't in a row. */
    private const val NEXT = 2_000L
    /** How much further than up or down a fist may go sideways or forwards: a curl swings forward too. */
    private const val SIDEWAYS = 1.25f
    /** The part of [TRAVEL] that has to be the hand's own and not the head's. */
    private const val HAND_PART = 0.6f
    /** Within this of where a fist turned, it hasn't left yet. */
    private const val NEAR = 0.015f
    /** Two hands closer together in time than this part of a rep do it together. */
    private const val TOGETHER = 0.3f
    private const val FASTEST = 7f
    private const val LOST = 400L
    /** The place in [fists] of what both hands hold. */
    private const val BALL = 2
    /** Hands seen this close together in time were seen together. */
    private const val TOGETHER_SEEN = 40L
    private const val OPEN = 150L
    private const val OWNED = 1_200L
    private const val AFTER = 400L
    private const val MESSAGE = 2_500L
    private const val POP = 260L
  }
}
