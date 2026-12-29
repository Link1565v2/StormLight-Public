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
  private var busy = false
  private var wants: (Gesture) -> Boolean = { true }

  private val gun = floatArrayOf(65f, 5f, 5f, 0f, 5f, 8f) + HandPose.Fist.copyOfRange(6, 15)
  private val gunDown = gun.copyOf().also { it[0] = 24f }
  private val rude = HandPose.Fist.copyOf().also { it[7] = 5f; it[8] = 6f }

  /** For [seconds], hands (t from 0 to 1) and a head, 72 times a second, with the shake of a real one. */
  private fun run(seconds: Float, head: (Float) -> Pair<V3, V3> = { eye to above }, hands: (Float) -> List<Hand> = { emptyList() }): List<GestureMove> {
    val out = ArrayList<GestureMove>()
    val frames = (seconds * 72).toInt()
    for (i in 0 until frames) {
      now += if (i % 9 == 8) 15 else 14
      val (at, up) = head(i / frames.toFloat())
      out += reader.read(now, at, ahead, up, hands(i / frames.toFloat()), wants) { busy }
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

  @Test fun aThumbThatDropsFires() {
    val at = V3(0.2f, -0.2f, 0.4f)
    assertTrue(run(0.6f) { listOf(bare(at, gun)) }.isEmpty())
    val shots = run(0.3f) { listOf(bare(at, gunDown)) }
    assertEquals(listOf(Gesture.FingerGuns), shots.kinds())
    assertTrue(shots[0].way.z > 0.95f)
    // Again only once the thumb has been up.
    assertTrue(run(0.5f) { listOf(bare(at, gunDown)) }.isEmpty())
    run(0.3f) { listOf(bare(at, gun)) }
    assertEquals(1, run(0.3f) { listOf(bare(at, gunDown)) }.size)
    assertTrue("a pinch it may look like isn't one", reader.owns(1, now - 200))
    assertFalse(reader.owns(0, now))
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

  private fun clap(pads: Boolean, near: Float): List<GestureMove> = run(0.35f) { t ->
    val gap = near + 0.4f * kotlin.math.abs(1 - 2 * t)
    listOf(false, true).map { right ->
      val at = V3((if (right) 0.5f else -0.5f) * gap, -0.3f, 0.35f)
      if (pads) pad(at, false, right) else bare(at, HandPose.Rest, right, above, V3(if (right) 1f else -1f, 0f, 0f))
    }
  }

  @Test fun clapsAddUp() {
    for ((pads, near) in listOf(false to 0.05f, true to 0.14f)) {
      reader.forget()
      now += 3_000
      val all = List(6) { clap(pads, near) }.flatten()
      assertEquals("$pads", List(6) { Gesture.Clap }, all.kinds())
      assertTrue(all.last().strength > all.first().strength)
      now += 1_500
    }
  }

  @Test fun aClapWhoseHandsHideEachOther() {
    val found = run(0.35f) { t ->
      val gap = 0.05f + 0.4f * kotlin.math.abs(1 - 2 * t)
      listOf(false, true).filter { it || gap > 0.17f }.map { bare(V3((if (it) 0.5f else -0.5f) * gap, -0.3f, 0.35f), HandPose.Rest, it, above, V3(if (it) 1f else -1f, 0f, 0f)) }
    }
    assertEquals(listOf(Gesture.Clap), found.kinds())
  }

  /** From above and behind the shoulder to out in front, in 0.25 seconds. */
  private fun arc(t: Float, high: Float = 0.22f): V3 = (110 - 100 * t).let { it * PI.toFloat() / 180 }.let { a -> V3(0.2f, high - 0.45f + 0.5f * sin(a), 0.6f * cos(a) + 0.1f) }

  @Test fun anEmptyHandThrows() {
    run(0.4f) { listOf(bare(arc(0f), HandPose.Rest)) }
    val moves = run(0.22f) { listOf(bare(arc(it), HandPose.Rest)) } + run(0.4f) { listOf(bare(arc(1f), HandPose.Rest)) }
    assertEquals(listOf(Gesture.Throw), moves.kinds())
    assertTrue(moves[0].way.z > 0.8f)
    // Lost from sight on the way.
    now += 1_000
    run(0.4f) { listOf(bare(arc(0f), HandPose.Rest)) }
    assertEquals(listOf(Gesture.Throw), (run(0.17f) { listOf(bare(arc(it * 0.8f), HandPose.Rest)) } + run(0.3f)).kinds())
  }

  @Test fun aControllerThrowsWhenItIsLetGoAndElseCracks() {
    run(0.4f) { listOf(pad(arc(0f, 0.3f), true)) }
    val thrown = run(0.22f) { listOf(pad(arc(it, 0.3f), it < 0.8f)) } + run(0.5f) { listOf(pad(arc(1f, 0.3f), false)) }
    assertEquals(listOf(Gesture.Throw), thrown.kinds())
    now += 1_000
    run(0.4f) { listOf(pad(arc(0f, 0.3f), true)) }
    val cracked = run(0.22f) { listOf(pad(arc(it, 0.3f), true)) } + run(0.5f) { listOf(pad(arc(1f, 0.3f), true)) }
    assertEquals(listOf(Gesture.Whip), cracked.kinds())
  }

  @Test fun aFistOverheadCracks() {
    run(0.4f) { listOf(bare(arc(0f, 0.3f), HandPose.Fist)) }
    val moves = run(0.22f) { listOf(bare(arc(it, 0.3f), HandPose.Fist)) } + run(0.4f) { listOf(bare(arc(1f, 0.3f), HandPose.Fist)) }
    assertEquals(listOf(Gesture.Whip), moves.kinds())
  }

  @Test fun wavingHelloDoesNothing() {
    for (hand in listOf<(V3) -> Hand>({ bare(it, HandPose.Rest) }, { pad(it, false) })) {
      reader.forget()
      assertEquals(emptyList<Gesture>(), run(3f) { listOf(hand(V3(0.3f + 0.15f * sin(it * 50), 0.05f, 0.3f))) }.kinds())
    }
  }

  @Test fun aBallGrowsAndIsPushedAway() {
    for (pads in listOf(false, true)) {
      reader.forget()
      now += 4_000
      fun both(z: Float) = listOf(false, true).map { right ->
        val at = V3(if (right) 0.12f else -0.12f, -0.3f, z)
        if (pads) pad(at, true, right) else bare(at, HandPose.Rest, right, ahead, V3(if (right) 1f else -1f, 0f, 0f))
      }
      assertTrue(run(1.6f) { both(0.25f) }.isEmpty())
      assertTrue(reader.ball!!.second > 0.4f)
      if (!pads) assertTrue(reader.owns(0, now) && reader.owns(1, now))
      val moves = run(0.2f) { both(0.25f + 0.32f * it) }
      assertEquals("$pads", listOf(Gesture.EnergyBall), moves.kinds())
      assertEquals(null, reader.ball)
      // Put down instead, it goes away.
      now += 2_000
      run(1f) { both(0.25f) }
      assertTrue(run(1f) { t -> listOf(false, true).map { pad(V3(if (it) 0.4f else -0.4f, -0.6f, 0.2f), false, it) } }.isEmpty())
      assertEquals(null, reader.ball)
    }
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

  @Test fun aSquatIsDownAndUpAgain() {
    fun at(down: Float) = (eye + V3(0f, -down, 0.02f)) to above
    run(0.5f, { at(0f) })
    val down = run(0.6f, { at(0.4f * it) }) + run(0.3f, { at(0.4f) })
    assertTrue("sitting down is only that", down.isEmpty())
    assertEquals(listOf(Gesture.Fart), run(0.6f, { at(0.4f * (1 - it)) }).kinds())
    // Down for good.
    now += 5_000
    run(0.5f, { at(0f) })
    assertTrue(run(0.6f, { at(0.4f * it) }).isEmpty() && run(4f, { at(0.4f) }).isEmpty())
    // A look at the floor in front, and a new seat.
    assertTrue(run(0.5f, { eye + V3(0f, -0.3f * it, 0.35f * it) to above }).isEmpty() && run(0.5f, { eye + V3(0f, -0.3f * (1 - it), 0.35f * (1 - it)) to above }).isEmpty())
    assertTrue(run(0.3f, { eye + V3(0f, -0.4f, 0f) to above }).isEmpty() && run(0.3f, { eye to above }).isEmpty())
  }

  @Test fun aLeanIsThereAndBack() {
    fun at(lean: Float) = (lean * 28 * PI.toFloat() / 180).let { eye + V3(0.5f * sin(it), 0.5f * cos(it) - 0.5f, 0f) to V3(sin(it), cos(it), 0f) }
    run(0.5f, { at(0f) })
    assertTrue(run(0.4f, { at(it) }).isEmpty() && run(0.6f, { at(1f) }).isEmpty())
    val moves = run(0.4f, { at(1 - it) })
    assertEquals(listOf(Gesture.Fart), moves.kinds())
    assertTrue("out on the side that came up", moves[0].way.x < -0.5f)
    // Only tipping the head, or staying there.
    now += 5_000
    run(0.5f, { at(0f) })
    assertTrue(run(0.5f, { eye to at(it).second }).isEmpty() && run(0.5f, { eye to at(1 - it).second }).isEmpty())
    assertTrue(run(0.4f, { at(it) }).isEmpty() && run(4f, { at(1f) }).isEmpty() && run(0.4f, { at(1 - it) }).isEmpty())
  }

  @Test fun reallyWatchingAFilmSetsNothingOff() {
    val rest = run(60f, { t -> eye + V3(0.03f * sin(t * 40), 0.02f * sin(t * 25), 0.03f * sin(t * 33)) to V3(0.1f * sin(t * 30), 1f, 0f).normalized() }) { t ->
      listOf(false, true).map { bare(V3((if (it) 0.18f else -0.18f) + 0.02f * sin(t * 60), -0.65f + 0.05f * sin(t * 90), 0.3f), HandPose.Rest, it) }
    }
    assertEquals(emptyList<Gesture>(), rest.kinds())
  }

  // ---- What comes of it ----

  private val nothing = GestureShow.Around(null, null)

  @Test fun everythingEndsAndStaysSmall() {
    for (gesture in Gesture.entries - Gesture.Throw) for (own in listOf(true, false)) {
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
      show.play(GestureMove(Gesture.entries[it % 7], eye, ahead), true)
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
    assertTrue(motions.wants(Gesture.Fart) && motions.wants(Gesture.Whip))
    reps.hide(false)
    assertTrue(motions.wants(Gesture.MiddleFinger))
  }

  @Test fun aThrowIsARealTomatoAndTheRestIsTold() {
    val snacks = Snacks().also { it.arrange(CinemaSettings(environment = Environment.Void), true, null, null) }
    val thrown = ArrayList<Any>()
    val told = ArrayList<Gesture>()
    snacks.onThrow = { thrown.addAll(it) }
    val motions = MotionGestures(GestureSettings(), RepSettings())
    for (gesture in listOf(null, Gesture.Throw, Gesture.Clap, Gesture.MiddleFinger)) {
      gesture?.let(motions::pretend)
      now += 14
      motions.update(now, 0.014f, true, Environment.Void, eye, ahead, above, emptyList(), { false }, snacks, nothing) { told += it.gesture }
    }
    assertEquals(1, thrown.size)
    assertEquals(listOf(Gesture.Clap), told)
    assertTrue(motions.figures().isNotEmpty())
    motions.update(now, 0.014f, false, Environment.Void, eye, ahead, above, emptyList(), { false }, snacks, nothing) { }
    assertTrue("not in a film all round", motions.figures().isEmpty())
  }

  @Test fun friendsAreOnlyBelievedSoFar() {
    val friends = FriendGestures()
    fun drawn(wants: (Gesture) -> Boolean = { true }) = ArrayList<app.stormlight.cinema.Figure>().also {
      friends.draw(1_000L, 0.014f, Environment.Void, { id -> if (id == 3) V3(2f, 0f, 0f) to 90f else null }, wants, nothing, it)
    }
    friends.heard(3, 99, 1f, eye, ahead, 1_000L)
    friends.heard(3, 0, 1f, V3(50f, 0f, 0f), ahead, 1_000L)
    friends.heard(3, 0, 1f, V3(Float.NaN, 0f, 0f), ahead, 1_000L)
    friends.heard(3, 0, 1f, eye, V3(0f, 0f, 0f), 1_000L)
    friends.heard(4, 0, 1f, eye, ahead, 1_000L)
    assertTrue(drawn().isEmpty())
    friends.heard(3, Gesture.MiddleFinger.ordinal, 1f, eye, ahead, 1_000L)
    assertTrue("hidden here", drawn { !it.adult }.isEmpty())
    friends.heard(3, Gesture.FingerGuns.ordinal, 1f, eye, ahead, 1_000L)
    val bolt = drawn().single()
    assertTrue("from their seat, the way they face", bolt.at.x > 2.1f && bolt.at.z in -0.1f..0.1f)
    repeat(100) { friends.heard(3, Gesture.Fart.ordinal, 1f, eye, ahead, 1_000L) }
    assertTrue(drawn().size <= GestureShow.MOST * 14)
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
