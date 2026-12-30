package app.stormlight

import app.stormlight.cinema.CinemaSettings
import app.stormlight.cinema.Collider
import app.stormlight.cinema.Environment
import app.stormlight.cinema.Gesture
import app.stormlight.cinema.GestureMove
import app.stormlight.cinema.GestureReader
import app.stormlight.cinema.GestureSettings
import app.stormlight.cinema.GestureShow
import app.stormlight.cinema.Hand
import app.stormlight.cinema.HandPose
import app.stormlight.cinema.MeshBuilder
import app.stormlight.cinema.MotionGestures
import app.stormlight.cinema.RepSettings
import app.stormlight.cinema.Snack
import app.stormlight.cinema.Snacks
import app.stormlight.cinema.Surface
import app.stormlight.cinema.V3
import app.stormlight.party.FriendGestures
import app.stormlight.party.Wire
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.sin
import kotlin.random.Random
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class GesturesTest {
  private val eye = V3(0f, 1.2f, 0f)
  private val ahead = V3(0f, 0f, 1f)
  private val above = V3(0f, 1f, 0f)
  private val reader = GestureReader()
  private val random = Random(4)
  private var now = 10_000L
  private var look = ahead
  private var busy = false
  private var aims = false
  private var wants: (Gesture) -> Boolean = { true }

  private val gun = floatArrayOf(65f, 5f, 5f, 0f, 5f, 8f) + HandPose.Fist.copyOfRange(6, 15)
  private val gunDown = gun.copyOf().also { it[0] = 24f }
  private val rude = HandPose.Fist.copyOf().also { it[7] = 5f; it[8] = 6f }

  /** For [seconds], hands (t from 0 to 1), 72 times a second, with the shake of a real one. */
  private fun run(seconds: Float, hands: (Float) -> List<Hand> = { emptyList() }): List<GestureMove> {
    val out = ArrayList<GestureMove>()
    val frames = (seconds * 72).toInt()
    for (i in 0 until frames) {
      now += if (i % 9 == 8) 15 else 14
      out += reader.read(now, eye, look, hands(i / frames.toFloat()), wants, { aims }) { busy }
    }
    return out
  }

  private fun shake() = V3(random.nextFloat() - 0.5f, random.nextFloat() - 0.5f, random.nextFloat() - 0.5f) * 0.003f

  private fun bare(at: V3, fingers: FloatArray, right: Boolean = true, forward: V3 = ahead, back: V3 = above) =
      (eye + at + shake()).let { Hand(if (right) 1 else 0, it, false, bare = true, tracked = true, pose = HandPose(right, it, forward, back, fingers)) }

  private fun pad(at: V3, grip: Boolean, right: Boolean = true, pitch: Float = 0f): Hand {
    val p = pitch * PI.toFloat() / 180
    val place = eye + at + shake()
    return Hand(if (right) 1 else 0, place, grip, pose = HandPose.controller(right, place, V3(0f, sin(p), cos(p)), V3(0f, cos(p), -sin(p)), false, grip))
  }

  private fun List<GestureMove>.kinds() = map { it.gesture }

  private fun flick(t: Float) = if (t < 0.5f) 0f else ((t - 0.5f) * 5f).coerceAtMost(1f) * 40

  private fun kicked(fingers: FloatArray, at: V3 = V3(0.2f, -0.2f, 0.4f)) = run(0.4f) { t ->
    val k = (t * 3).coerceAtMost(1f)
    listOf(turned(at + V3(0f, 0.1f * k, -0.05f * k), fingers, 35 * k))
  }

  /** A hand whose knuckles point [up] degrees over level. */
  private fun turned(at: V3, fingers: FloatArray, up: Float, right: Boolean = true): Hand {
    val a = up * PI.toFloat() / 180
    return bare(at, fingers, right, V3(0f, sin(a), cos(a)), V3(0f, cos(a), -sin(a)))
  }

  @Test fun onlyAKickFires() {
    val at = V3(0.2f, -0.2f, 0.4f)
    run(0.6f) { listOf(bare(at, gun)) }
    assertTrue("a thumb that drops", run(0.3f) { listOf(bare(at, gunDown)) }.isEmpty())
    val shots = kicked(gun)
    assertEquals(listOf(Gesture.FingerGuns), shots.kinds())
    assertTrue("where it pointed before", shots[0].way.z > 0.95f)
    assertTrue("a pinch it may look like isn't one", reader.owns(1, now - 200))
    assertFalse(reader.owns(0, now))
    // Fingers only loosely folded, the thumb anyhow, while it points at a menu.
    aims = true
    val loose = floatArrayOf(10f, 5f, 12f, 0f, 22f, 26f, 0f, 48f, 52f, 0f, 46f, 50f, 0f, 40f, 44f)
    now += 1_000
    run(0.5f) { listOf(bare(at, loose)) }
    assertEquals(listOf(Gesture.FingerGuns), kicked(loose).kinds())
    assertFalse("a pinch on a menu still counts", reader.owns(1, now))
  }

  @Test fun anOpenOrPointingHandIsNoGun() {
    val at = V3(0.2f, -0.2f, 0.4f)
    val points = floatArrayOf(40f, 10f, 10f, 4f, 10f, 14f, 1f, 26f, 40f, -2f, 28f, 42f, -6f, 26f, 40f)
    for (fingers in listOf(HandPose.Rest, points)) {
      run(0.5f) { listOf(bare(at, fingers)) }
      assertTrue(run(0.3f) { listOf(bare(at, fingers.copyOf().also { it[0] = 15f })) }.isEmpty())
    }
  }

  @Test fun aPinchIsNoShot() {
    val at = V3(0.2f, -0.2f, 0.4f)
    run(0.6f) { listOf(bare(at, gun)) }
    val moves = run(0.3f) { t ->
      val k = (t * 2).coerceAtMost(1f)
      listOf(bare(at, gun.copyOf().also { it[0] = 65 - 40 * k; it[4] = 5 + 45 * k; it[5] = 8 + 40 * k }))
    }
    assertTrue("${moves.kinds()}", moves.isEmpty())
  }

  @Test fun aFlickFiresOnceEachWayUp() {
    val at = V3(0.2f, -0.2f, 0.4f)
    run(0.4f) { listOf(pad(at, true)) }
    val moves = run(0.5f) { listOf(pad(at, true, pitch = flick(it))) }
    assertEquals(listOf(Gesture.FingerGuns), moves.kinds())
    assertTrue("where it pointed before", moves[0].way.y < 0.25f)
    assertTrue(run(0.4f) { listOf(pad(at, true, pitch = 40 * (1 - it))) }.isEmpty())
    assertEquals(1, run(0.5f) { listOf(pad(at, true, pitch = flick(it))) }.size)
    // Not without the grip, nor when it is busy.
    run(0.4f) { listOf(pad(at, false)) }
    assertTrue(run(0.5f) { listOf(pad(at, false, pitch = flick(it))) }.isEmpty())
    run(0.4f) { listOf(pad(at, true)) }
    busy = true
    assertTrue(run(0.5f) { listOf(pad(at, true, pitch = flick(it))) }.isEmpty())
  }

  private fun clap(pads: Boolean, near: Float, wide: Float = 0.4f, seen: (Boolean, Float) -> Boolean = { _, _ -> true }): List<GestureMove> = run(0.35f) { t ->
    val gap = near + wide * kotlin.math.abs(1 - 2 * t)
    listOf(false, true).filter { seen(it, gap) }.map { right ->
      val at = V3((if (right) 0.5f else -0.5f) * gap, -0.3f, 0.35f)
      if (pads) pad(at, false, right) else bare(at, HandPose.Rest, right, above, V3(if (right) 1f else -1f, 0f, 0f))
    }
  }

  @Test fun clapsAddUp() {
    aims = true // (Hands that clap point anywhere, also at a menu.)
    for ((pads, near) in listOf(false to 0.04f, false to 0.09f, true to 0.12f, true to 0.2f)) {
      reader.forget()
      now += 3_000
      val all = List(6) { clap(pads, near) }.flatten()
      assertEquals("$pads $near", List(6) { Gesture.Clap }, all.kinds())
      assertTrue(all.last().strength > all.first().strength)
      now += 1_500
    }
    // Small and quick, as applause is.
    reader.forget()
    assertEquals(5, List(5) { clap(false, 0.06f, 0.14f) }.flatten().size)
  }

  @Test fun aClapWhoseHandsHideEachOther() {
    // The headset loses one of them, or both, a good while before they touch.
    for ((one, from) in listOf(true to 0.12f, false to 0.12f, true to 0.17f, false to 0.17f)) {
      reader.forget()
      now += 3_000
      assertEquals("$one $from", List(4) { Gesture.Clap }, List(4) { clap(false, 0.05f, 0.5f) { right, gap -> gap > from || one && right } }.flatten().kinds())
    }
    // It says that one is still where it was.
    reader.forget()
    now += 3_000
    val stuck = HashMap<Boolean, Hand>()
    val moves = run(0.35f) { t ->
      val gap = 0.05f + 0.4f * kotlin.math.abs(1 - 2 * t)
      listOf(false, true).map { right ->
        if (gap < 0.17f && right in stuck) stuck[right]!!
        else bare(V3((if (right) 0.5f else -0.5f) * gap, -0.3f, 0.35f), HandPose.Rest, right, above, V3(if (right) 1f else -1f, 0f, 0f)).also { stuck[right] = it }
      }
    }
    assertEquals(listOf(Gesture.Clap), moves.kinds())
  }

  @Test fun handsPutTogetherAreNoClap() {
    fun both(gap: Float, y: Float, down: Boolean) = listOf(false, true).map { bare(V3((if (it) 0.5f else -0.5f) * gap, y, 0.3f), HandPose.Rest, it, ahead, if (down) above else V3(if (it) 1f else -1f, 0f, 0f)) }
    assertTrue("slowly", run(1.5f) { both(0.5f - 0.44f * it, -0.3f, false) }.isEmpty())
    now += 3_000
    assertTrue("in the lap", run(0.3f) { both(0.5f - 0.44f * it, -0.75f, false) }.isEmpty())
    now += 3_000
    assertTrue("palms that stop short", run(0.6f) { both((0.5f - 1.4f * it).coerceAtLeast(0.14f), -0.2f, false) }.isEmpty())
    now += 3_000
    val guns = run(0.6f) { t -> listOf(false, true).map { bare(V3((if (it) 0.5f else -0.5f) * (0.5f - 1.4f * t).coerceAtLeast(0.08f), -0.2f, 0.3f), HandPose.Fist, it, ahead, V3(if (it) 1f else -1f, 0f, 0f)) } }
    assertTrue("fists", guns.isEmpty())
    now += 3_000
    assertTrue("flat beside each other", run(0.3f) { both(0.5f - 0.35f * it, -0.4f, true) }.isEmpty())
  }

  /** From above and behind the shoulder to out in front, in 0.25 seconds. */
  private fun arc(t: Float, high: Float = 0.22f): V3 = (110 - 100 * t).let { it * PI.toFloat() / 180 }.let { a -> V3(0.2f, high - 0.45f + 0.5f * sin(a), 0.6f * cos(a) + 0.1f) }

  @Test fun aControllerCracksOnlyWithTheGrip() {
    run(0.4f) { listOf(pad(arc(0f, 0.3f), true)) }
    assertEquals(listOf(Gesture.Whip), (run(0.22f) { listOf(pad(arc(it, 0.3f), true)) } + run(0.5f) { listOf(pad(arc(1f, 0.3f), true)) }).kinds())
    now += 1_000
    run(0.4f) { listOf(pad(arc(0f, 0.05f), false)) }
    assertTrue(run(0.22f) { listOf(pad(arc(it, 0.05f), false)) }.isEmpty())
  }

  @Test fun aFistOverheadCracks() {
    run(0.4f) { listOf(bare(arc(0f, 0.3f), HandPose.Fist)) }
    val moves = run(0.22f) { listOf(bare(arc(it, 0.3f), HandPose.Fist)) } + run(0.4f) { listOf(bare(arc(1f, 0.3f), HandPose.Fist)) }
    assertEquals(listOf(Gesture.Whip), moves.kinds())
  }

  /** Down from [from] degrees by the wrist, in 0.2 seconds, as someone in an armchair does it. */
  private fun wrist(fingers: FloatArray, high: Float = -0.05f, from: Float = 65f, seconds: Float = 0.2f, gun: Boolean = false): List<GestureMove> {
    val other = if (gun) listOf(bare(V3(-0.2f, -0.05f, 0.4f), this.gun, false)) else emptyList()
    return run(0.4f) { other + turned(V3(0.2f, high, 0.35f), fingers, from) } +
        run(seconds) { other + turned(V3(0.2f, high - 0.05f * it, 0.35f + 0.05f * it), fingers, from - 50 * it) } +
        run(0.6f) { other + turned(V3(0.2f, high - 0.05f, 0.4f), fingers, from - 50) }
  }

  @Test fun aFistCracksFromTheWrist() {
    val loose = floatArrayOf(10f, 5f, 12f, 0f, 45f, 48f, 0f, 46f, 50f, 0f, 46f, 50f, 0f, 44f, 46f)
    for (fist in listOf(HandPose.Fist, loose)) {
      assertEquals(listOf(Gesture.Whip), wrist(fist).kinds())
      now += 1_000
    }
    assertTrue("slowly", wrist(HandPose.Fist, seconds = 0.8f).isEmpty())
    assertTrue("low", wrist(HandPose.Fist, high = -0.3f).isEmpty())
    assertTrue("open", wrist(HandPose.Rest).isEmpty())
    assertTrue("level", wrist(HandPose.Fist, from = 35f).isEmpty())
    assertTrue("beside a gun", wrist(HandPose.Fist, gun = true).isEmpty())
    // A gun that comes down after it fired.
    run(0.4f) { listOf(bare(V3(0.2f, -0.05f, 0.35f), gun)) }
    assertEquals(listOf(Gesture.FingerGuns), (kicked(gun, V3(0.2f, -0.05f, 0.35f)) + wrist(gun)).kinds().distinct())
  }

  @Test fun wavingHelloDoesNothing() {
    for (hand in listOf<(V3) -> Hand>({ bare(it, HandPose.Rest) }, { pad(it, false) })) {
      reader.forget()
      assertEquals(emptyList<Gesture>(), run(3f) { listOf(hand(V3(0.3f + 0.15f * sin(it * 50), 0.05f, 0.3f))) }.kinds())
    }
  }

  private fun raised(pads: Boolean, two: Boolean, at: V3): List<Hand> = (if (two) listOf(false, true) else listOf(true)).map { right ->
    val place = V3(if (right) at.x else -at.x, at.y, at.z)
    if (pads) pad(place, false, right, pitch = 70f) else bare(place, HandPose.Rest, right, above, ahead * -1f)
  }

  @Test fun aBallGrowsOverheadAndIsThrown() {
    look = V3(0.3f, 0.1f, 0.9f).normalized()
    for (pads in listOf(false, true)) for (two in listOf(false, true)) {
      val case = "$pads $two"
      reader.forget()
      now += 4_000
      assertTrue(run(2f) { raised(pads, two, V3(0.2f, 0.35f, 0.1f)) }.isEmpty())
      val half = reader.ball!!
      assertTrue(case, half.second in 0.3f..0.6f && half.first.y > eye.y + 0.3f)
      assertTrue(reader.owns(1, now) && reader.owns(0, now) == two)
      assertTrue(run(3f) { raised(pads, two, V3(0.2f, 0.35f, 0.1f)) }.isEmpty())
      assertEquals(case, 1f, reader.ball!!.second, 0f)
      val moves = run(0.25f) { raised(pads, two, V3(0.2f, 0.35f - 0.45f * it, 0.1f + 0.4f * it)) } + run(0.5f) { raised(pads, two, V3(0.2f, -0.1f, 0.5f)) }
      assertEquals(case, listOf(Gesture.EnergyBall), moves.kinds())
      assertTrue("where the viewer looks", moves[0].way.dot(look) > 0.99f && moves[0].strength == 1f)
      assertEquals(null, reader.ball)
    }
  }

  @Test fun aBallNeedsNoLongArms() {
    // A palm only just over the eyes, as it is in an armchair, and one that is at the headset or holds the head.
    run(2f) { raised(false, false, V3(0.2f, 0.08f, 0.25f)) }
    assertTrue("${reader.ball}", reader.ball!!.second > 0.3f)
    assertEquals(listOf(Gesture.EnergyBall), (run(0.2f) { raised(false, false, V3(0.2f, 0.08f - 0.15f * it, 0.25f + 0.35f * it)) } + run(0.5f) { raised(false, false, V3(0.2f, -0.1f, 0.6f)) }).kinds())
    reader.forget()
    now += 3_000
    run(2f) { raised(false, true, V3(0.1f, 0.05f, 0.08f)) }
    assertEquals(null, reader.ball)
    now += 3_000
    run(0.25f) { listOf(bare(V3(0.2f, -0.2f + 0.3f * it, 0.25f), HandPose.Holding)) }
    run(3f)
    assertEquals("a half closed hand that goes up to the hair", null, reader.ball)
  }

  @Test fun aBallWaitsForHandsTooHighToSee() {
    // Up and out of sight, for a few seconds, and back in front.
    run(0.25f) { raised(false, false, V3(0.2f, -0.2f + 0.4f * it, 0.25f)) }
    assertTrue(run(3f).isEmpty())
    assertTrue("${reader.ball}", reader.ball!!.second > 0.6f)
    assertEquals(listOf(Gesture.EnergyBall), run(0.3f) { raised(false, false, V3(0.2f, -0.05f - 0.1f * it, 0.5f)) }.kinds())
    // It never comes back.
    now += 3_000
    run(0.25f) { raised(false, false, V3(0.2f, -0.2f + 0.4f * it, 0.25f)) }
    assertTrue(run(12f).isEmpty())
    assertEquals(null, reader.ball)
  }

  @Test fun aBallIsPutAwayByLoweringTheHand() {
    run(2f) { raised(false, false, V3(0.2f, 0.35f, 0.1f)) }
    assertTrue(reader.ball != null)
    assertTrue(run(2.5f) { raised(false, false, V3(0.25f, 0.35f - 0.95f * it, 0.1f)) }.isEmpty())
    assertEquals(null, reader.ball)
    // A fist, or a grip, is for the whip.
    now += 3_000
    run(2f) { listOf(bare(V3(0.2f, 0.35f, 0.1f), HandPose.Fist)) }
    assertEquals(null, reader.ball)
  }

  @Test fun oneFingerShowsOnceAndOnlyWhenWanted() {
    val at = V3(0.2f, -0.1f, 0.4f)
    assertEquals(listOf(Gesture.MiddleFinger), run(1.5f) { listOf(bare(at, rude, forward = above, back = ahead)) }.kinds())
    now += 5_000
    assertEquals(listOf(Gesture.MiddleFinger), run(1.5f) { listOf(pad(at, true, pitch = 85f)) }.kinds())
    now += 5_000
    wants = { !it.adult }
    assertTrue(run(1.5f) { listOf(bare(at, rude, forward = above, back = ahead)) }.isEmpty())
  }

  @Test fun aMiddleFingerOutOfViewIsNone() {
    assertTrue(run(1.5f) { listOf(bare(V3(0.25f, -0.5f, 0.15f), rude, forward = above, back = ahead)) }.isEmpty())
  }

  @Test fun reallyWatchingAFilmSetsNothingOff() {
    val rest = run(60f) { t ->
      listOf(false, true).map { bare(V3((if (it) 0.18f else -0.18f) + 0.02f * sin(t * 60), -0.65f + 0.05f * sin(t * 90), 0.3f), HandPose.Rest, it) }
    }
    assertEquals(emptyList<Gesture>(), rest.kinds())
  }

  // ---- What comes of it ----

  private val nothing = GestureShow.Around(null, null)

  @Test fun everythingEndsAndStaysSmall() {
    for (gesture in Gesture.entries) for (own in listOf(true, false)) {
      val show = GestureShow()
      show.play(GestureMove(gesture, eye, ahead), own)
      var most = 0
      var time = 0f
      while (show.running && time < 10f) {
        show.step(1 / 72f, nothing)
        time += 1 / 72f
        val figures = show.figures()
        most = maxOf(most, figures.size)
        assertTrue(figures.all { it.at.length().isFinite() && it.scale > 0f && it.mesh.vertexCount > 0 })
      }
      assertTrue("$gesture ends", time < 7f)
      assertTrue("$gesture shows", most > 0)
      assertTrue("$gesture: $most", most <= 40)
      assertTrue(show.figures().isEmpty())
    }
    // However much goes on at once.
    val show = GestureShow()
    repeat(40) {
      show.play(GestureMove(Gesture.entries[it % 5], eye, ahead), true)
      show.step(1 / 72f, nothing)
      assertTrue("${show.figures().size}", show.figures().size <= GestureShow.MOST * 14 + GestureShow.BITS)
    }
  }

  @Test fun shotsHitWallsAndHeads() {
    val wall = Collider(MeshBuilder().apply { wall(V3(-3f, -1f, 4f), V3(6f, 0f, 0f), V3(0f, 4f, 0f), Surface.Wall, V3(0f, 0f, 0f)) }.build(emptyList(), V3(1f, 1f, 1f)))
    fun farthest(around: GestureShow.Around): Float {
      val show = GestureShow()
      show.play(GestureMove(Gesture.FingerGuns, eye + ahead * 0.5f, ahead), true)
      var far = 0f
      repeat(200) {
        show.step(1 / 72f, around)
        far = maxOf(far, show.figures().maxOfOrNull { it.at.z } ?: 0f)
      }
      return far
    }
    assertTrue(farthest(GestureShow.Around(wall, null)) in 3.5f..4.05f)
    assertTrue(farthest(GestureShow.Around(wall, null, listOf(eye, eye + ahead * 2f))) in 1.5f..2.6f)
    assertTrue(farthest(nothing) > 18f)
  }

  @Test fun switchedOffIsGoneAndIsRemembered() {
    var kept: String? = null
    val settings = GestureSettings(null) { kept = it }
    assertTrue(settings.off.value.isEmpty())
    settings.set(Gesture.Clap, false)
    settings.set(Gesture.Whip, false)
    settings.set(Gesture.Whip, true)
    assertEquals(setOf(Gesture.Clap), GestureSettings(kept).off.value)
    assertEquals(emptySet<Gesture>(), GestureSettings("what is this").off.value)
    val reps = RepSettings()
    val motions = MotionGestures(settings, reps)
    assertFalse(motions.wants(Gesture.Clap) || motions.wants(Gesture.MiddleFinger))
    assertTrue(motions.wants(Gesture.EnergyBall) && motions.wants(Gesture.Whip))
    reps.hide(false)
    assertTrue(motions.wants(Gesture.MiddleFinger))
  }

  @Test fun whatIsDoneIsTold() {
    val snacks = Snacks().also { it.arrange(CinemaSettings(environment = Environment.Void), true, null, null) }
    val told = ArrayList<Gesture>()
    val motions = MotionGestures(GestureSettings(), RepSettings())
    for (gesture in listOf(null, Gesture.Clap, Gesture.MiddleFinger)) {
      gesture?.let(motions::pretend)
      now += 14
      motions.update(now, 0.014f, true, Environment.Void, eye, ahead, emptyList(), { false }, { false }, snacks, nothing) { told += it.gesture }
    }
    assertEquals(listOf(Gesture.Clap), told)
    assertTrue(motions.figures().isNotEmpty())
    motions.update(now, 0.014f, false, Environment.Void, eye, ahead, emptyList(), { false }, { false }, snacks, nothing) { }
    assertTrue("not in a film all round", motions.figures().isEmpty())
  }

  @Test fun nothingComesOfMovesWithSomethingToThrow() {
    val snacks = Snacks().also { it.arrange(CinemaSettings(environment = Environment.Void), true, null, null) }
    val motions = MotionGestures(GestureSettings(), RepSettings())
    fun kicks(): Int {
      var told = 0
      for (i in 0 until 60) {
        now += 14
        val k = ((i - 30) / 8f).coerceIn(0f, 1f)
        val hands = listOf(turned(V3(0.2f, -0.1f + 0.1f * k, 0.4f), gun, 35 * k))
        motions.update(now, 0.014f, true, Environment.Void, eye, ahead, hands, { false }, { false }, snacks, nothing) { told++ }
      }
      return told
    }
    assertEquals(1, kicks())
    // The other hand has it.
    val left = bare(V3(-0.2f, -0.2f, 0.4f), HandPose.Holding, false)
    snacks.give(Snack.Duck, left)
    assertEquals(0, kicks())
    assertFalse(motions.owns(1, now))
    snacks.takeAway(left.id)
    assertEquals("the swing that let go of it", 0, kicks())
    assertEquals(1, kicks())
  }

  @Test fun friendsAreOnlyBelievedSoFar() {
    val friends = FriendGestures()
    fun drawn(wants: (Gesture) -> Boolean = { true }) = ArrayList<app.stormlight.cinema.Figure>().also {
      friends.draw(1_000L, 0.014f, Environment.Void, { id -> if (id == 3) V3(2f, 0f, 0f) to 90f else null }, wants, nothing, it)
    }
    for (unknown in listOf(2, 5, 99)) friends.heard(3, unknown, 1f, eye, ahead, 1_000L)
    friends.heard(3, 0, 1f, V3(50f, 0f, 0f), ahead, 1_000L)
    friends.heard(3, 0, 1f, V3(Float.NaN, 0f, 0f), ahead, 1_000L)
    friends.heard(3, 0, 1f, eye, V3(0f, 0f, 0f), 1_000L)
    friends.heard(4, 0, 1f, eye, ahead, 1_000L)
    assertTrue(drawn().isEmpty())
    friends.heard(3, Gesture.MiddleFinger.number, 1f, eye, ahead, 1_000L)
    assertTrue("hidden here", drawn { !it.adult }.isEmpty())
    friends.heard(3, Gesture.FingerGuns.number, 1f, eye, ahead, 1_000L)
    val bolt = drawn().first()
    assertTrue("from their seat, the way they face", bolt.at.x > 2.1f && bolt.at.z in -0.1f..0.1f)
    repeat(100) { friends.heard(3, Gesture.Whip.number, 1f, eye, ahead, 1_000L) }
    assertTrue(drawn().size <= GestureShow.MOST * 14 + GestureShow.BITS)
  }

  @Test fun theRoomPassesOnlyWholeOnes() {
    fun message(gesture: Int, strength: Int, more: Int = 0) = Wire.write(Wire.EMOTE) {
      writeByte(Wire.EMOTE_GESTURE)
      writeByte(gesture)
      writeByte(strength)
      repeat(6) { writeFloat(1f) }
      repeat(more) { writeByte(0) }
    }
    assertTrue(Wire.wellFormed(message(3, 100)))
    for (bad in listOf(message(3, 101), message(200, 5), message(3, 5, 1), message(3, 5).copyOf(20))) assertFalse(Wire.wellFormed(bad))
  }
}
