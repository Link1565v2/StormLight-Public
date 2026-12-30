package app.stormlight

import app.stormlight.cinema.CinemaLayout
import app.stormlight.cinema.CinemaSettings
import app.stormlight.cinema.Collider
import app.stormlight.cinema.Environment
import app.stormlight.cinema.Figure
import app.stormlight.cinema.FigureBatch
import app.stormlight.cinema.FistShape
import app.stormlight.cinema.Hand
import app.stormlight.cinema.LetGo
import app.stormlight.cinema.ItemArt
import app.stormlight.cinema.ItemMenu
import app.stormlight.cinema.Items
import app.stormlight.cinema.Mesh3
import app.stormlight.cinema.Motion
import app.stormlight.cinema.ScreenPlacement
import app.stormlight.cinema.Shown
import app.stormlight.cinema.Snack
import app.stormlight.cinema.SnackModels
import app.stormlight.cinema.Snacks
import app.stormlight.cinema.Surface
import app.stormlight.cinema.Thrown
import app.stormlight.cinema.V3
import app.stormlight.cinema.hit
import app.stormlight.cinema.scenery
import app.stormlight.party.ThrowGate
import java.io.File
import kotlin.math.abs
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertSame
import org.junit.Assert.assertTrue
import org.junit.Test

/** The Items menu: how each thing flies and lands, how many there may be, whose hand it goes to, and what others may throw. */
class ItemsTest {
  private val frame = 1 / 72f

  /** An empty hall 40 m long: a floor at 0, and a wall at 20. */
  private fun hall(): Collider {
    val s = 25f
    val floor = floatArrayOf(-s, 0f, -s, s, 0f, -s, s, 0f, s, -s, 0f, s)
    val wall = floatArrayOf(-s, 0f, 20f, s, 0f, 20f, s, 12f, 20f, -s, 12f, 20f)
    return Collider(Mesh3(floor + wall, FloatArray(24), FloatArray(16), IntArray(8), intArrayOf(0, 1, 2, 0, 2, 3, 4, 5, 6, 4, 6, 7)))
  }

  private fun inHall() = Snacks().also {
    it.collider = hall()
    it.look = V3(0f, 0f, 1f)
  }

  private fun hand(at: V3 = V3(0f, 1.2f, 0f), grip: Boolean = false, id: Int = 0) = listOf(Hand(id, at, grip, bare = true, tracked = true))

  private fun Snacks.run(seconds: Float, hands: List<Hand> = emptyList(), each: () -> Unit = {}) =
      repeat((seconds * 72).toInt()) {
        step(hands, frame)
        each()
      }

  private fun Snacks.thrown(kind: Snack, velocity: V3, from: V3 = V3(0f, 1.2f, 0f)) = launch(List(1) { Thrown(kind, from, velocity) })

  private fun Snacks.one(kind: Snack): Shown? = shown().find { it.kind == kind }

  @Test
  fun everyItemIsHeldFliesAndComesToRestOrBreaks() {
    for (item in Items.all) {
      val snacks = inHall()
      snacks.give(item.kind, hand()[0])
      snacks.run(0.3f, hand())
      assertEquals(item.name, item.kind, snacks.holding(0))
      snacks.fling(0, V3(0f, 3f, 7f))
      assertNull(item.name, snacks.holding(0))
      val count = snacks.shown().size
      assertEquals(item.name, Motion.of(item.kind).handful, count)
      var far = 0f
      snacks.run(16f) { for (one in snacks.shown()) far = maxOf(far, one.at.z) }
      assertTrue("${item.name} only got to $far", far > 0.5f)
      val mark = Motion.of(item.kind).mark
      if (mark != null) assertNull("${item.name} broke", snacks.one(item.kind))
      else {
        assertEquals(item.name, count, snacks.shown().size)
        for (one in snacks.shown()) {
          if (item.kind == Snack.SuctionDildo) assertEquals(0f, one.place(V3(0f, 0f, -0.105f)).y, 0.003f)
          else assertTrue("${item.name} lies at ${one.at.y}", one.at.y in 0f..(item.kind.radius + 0.02f))
          if (Motion.of(item.kind).posed) assertTrue("${item.name} upright", abs(one.pitch) < 1f && abs(one.roll) < 1f)
        }
        // Lying still, it is the same list each frame, which costs nothing.
        val before = snacks.figures()
        snacks.run(0.1f)
        assertSame(item.name, before, snacks.figures())
      }
    }
  }

  @Test
  fun aFoamBallBouncesHigherThanACushion() {
    fun bounce(kind: Snack): Float {
      val snacks = inHall()
      snacks.thrown(kind, V3(0f, 0f, 0f))
      var landed = false
      var high = 0f
      snacks.run(2.5f) {
        val y = snacks.one(kind)!!.at.y - kind.radius
        if (y < 0.02f) landed = true else if (landed) high = maxOf(high, y)
      }
      return high
    }
    assertTrue("${bounce(Snack.FoamBall)}", bounce(Snack.FoamBall) > 0.5f)
    assertTrue("${bounce(Snack.Cushion)}", bounce(Snack.Cushion) < 0.05f)
  }

  /** How long [kind] stays up from 2 m at 6 m/s forwards, and how far it gets. */
  @Test
  fun aBallNeitherSinksInNorJumpsWhenItLands() {
    for (kind in listOf(Snack.BeachBall, Snack.FoamBall)) for (speed in listOf(1f, 4f, 9f)) {
      val snacks = inHall()
      snacks.thrown(kind, V3(0f, 1f, speed))
      var last = snacks.one(kind)!!.at
      var fastest = 0f
      snacks.run(12f) {
        val at = snacks.one(kind)!!.at
        assertTrue("$kind at ${at.y}", at.y >= kind.radius - 0.002f)
        fastest = maxOf(fastest, (at - last).length() / frame)
        last = at
      }
      assertTrue("$kind thrown at $speed went $fastest", fastest < speed + 5.5f)
      assertTrue("$kind lies at ${last.y}", abs(last.y - kind.radius) < 0.003f)
    }
  }

  @Test
  fun aBallRollsAsFarAsItTurns() {
    for (kind in listOf(Snack.BeachBall, Snack.FoamBall)) {
      val snacks = inHall()
      snacks.thrown(kind, V3(1f, 0f, 1.5f), V3(0f, kind.radius + 0.001f, 0f))
      snacks.run(0.7f)
      var before = snacks.one(kind)!!
      var rolled = 0
      snacks.run(0.5f) {
        val now = snacks.one(kind)!!
        val moved = now.at - before.at
        // What was at its very bottom has hardly moved: it doesn't slip.
        val local = V3(0f, -1f, 0f).let { down -> V3(before.turn(V3(1f, 0f, 0f)).dot(down), before.turn(V3(0f, 1f, 0f)).dot(down), before.turn(V3(0f, 0f, 1f)).dot(down)) }
        val slip = (now.place(local * kind.radius) - before.place(local * kind.radius)).length()
        assertTrue("$kind slipped $slip of ${moved.length()}", slip < moved.length() * 0.35f)
        if (moved.length() > 0.001f) rolled++
        before = now
      }
      assertTrue("$kind", rolled > 20)
    }
  }

  @Test
  fun aBallStaysInTheRoomAndEndsUpLyingOnSomething() {
    for (environment in Environment.entries) {
      val settings = CinemaSettings(environment)
      val room = Collider(scenery(environment) ?: continue)
      val eye = CinemaLayout.floor(settings) + V3(0f, CinemaLayout.eyeHeight(settings), 0f)
      for (kind in listOf(Snack.BeachBall, Snack.FoamBall)) for (way in listOf(V3(0.4f, 1f, 5f), V3(-3f, 0f, 3f), V3(2f, 0f, -2f))) {
        val snacks = Snacks().also { it.arrange(settings, true, room, CinemaLayout.screen(settings, 1.78f)) }
        snacks.launch(listOf(Thrown(kind, eye + V3(0f, 0f, 0.3f), way)))
        var last = eye + V3(0f, 0f, 0.3f)
        var still = 0
        snacks.run(16f) {
          val at = snacks.one(kind)?.at
          if (at != null) {
            assertNull("$kind went through something in $environment", room.hit(last, at))
            still = if ((at - last).length() < 1e-5f) still + 1 else 0
            last = at
          }
        }
        assertTrue("$kind never lay still in $environment", still > 72)
        val sunk = room.touch(last, kind.radius)?.let { kind.radius - (last - it.point).length() } ?: 0f
        assertTrue("$kind sank $sunk in $environment", sunk < 0.005f)
      }
    }
  }

  private fun flight(kind: Snack): Pair<Float, Float> {
    val snacks = inHall()
    snacks.thrown(kind, V3(0f, 0f, 6f), V3(0f, 2f, 0f))
    var up = 0f
    var far = 0f
    var down = false
    snacks.run(10f) {
      val at = snacks.one(kind)?.at
      if (at == null || at.y < kind.radius + 0.03f) down = true
      if (!down) {
        up += frame
        far = at!!.z
      }
    }
    return up to far
  }

  @Test
  fun lightThingsFloatAndAPlaneGlides() {
    val (duck, duckFar) = flight(Snack.Duck)
    val (beach, _) = flight(Snack.BeachBall)
    val (scrap, scrapFar) = flight(Snack.Confetti)
    val (_, planeFar) = flight(Snack.PaperPlane)
    assertTrue("beach ball $beach s, duck $duck s", beach > duck * 1.6f)
    assertTrue("confetti $scrap s", scrap > duck * 1.3f)
    assertTrue("confetti went $scrapFar m", scrapFar < 2.5f)
    assertTrue("plane went $planeFar m, duck $duckFar m", planeFar > duckFar * 1.6f)
  }

  @Test
  fun aPieAndABalloonLeaveTheirMarksAndTheyGoAgain() {
    for ((kind, mark) in listOf(Snack.Pie to Snack.Cream, Snack.WaterBalloon to Snack.Wet, Snack.Tomato to Snack.Splat)) {
      val snacks = inHall()
      snacks.screen = ScreenPlacement(0f, 3f, 8f, 6f, 4f, null)
      snacks.thrown(kind, V3(0f, 6f, 14f))
      var drops = 0
      snacks.run(2f) { drops = maxOf(drops, snacks.shown().count { it.kind == Snack.Drop }) }
      val left = snacks.one(mark)
      assertNotNull("$kind", left)
      assertEquals("in front of the film", 8f - Snacks.SCREEN_GAP, left!!.at.z, 0.001f)
      assertEquals(Motion.of(kind).drops, drops)
      assertNull(snacks.one(kind))
      snacks.run(16f)
      assertTrue("$kind: ${snacks.shown().map { it.kind }}", snacks.shown().isEmpty())
    }
  }

  @Test
  fun aMarkGoesWithTheFilmItIsOn() {
    val snacks = inHall()
    val screen = ScreenPlacement(0f, 3f, 8f, 6f, 4f, null)
    snacks.screen = screen
    snacks.thrown(Snack.Pie, V3(0f, 6f, 14f))
    snacks.run(1f)
    snacks.screen = screen.copy() // The same place: it stays.
    assertNotNull(snacks.one(Snack.Cream))
    snacks.screen = screen.copy(width = 8f)
    assertNull(snacks.one(Snack.Cream))
  }

  @Test
  fun aFloatingScreenIsHitWhereverItIsTurned() {
    for ((yaw, pitch) in listOf(0f to 0f, 50f to 0f, -30f to 20f, 170f to -15f)) for (curve in listOf(null, 9f)) {
      val eye = V3(0f, 1.2f, 0f)
      val way = CinemaLayout.turn(V3(0f, 0f, 1f), yaw, pitch)
      val centre = eye + way * 5f
      val screen = ScreenPlacement(centre.x, centre.y, centre.z, 4f, 2.25f, curve, yaw, pitch)
      val met = screen.hit(eye, eye + way * 7f)
      assertNotNull("$yaw $pitch $curve", met)
      assertTrue("$yaw $pitch: ${(met!!.point - centre).length()}", (met.point - centre).length() < 0.02f)
      assertTrue("faces the viewer", met.normal.dot(way) < -0.99f)
      val beside = CinemaLayout.turn(V3(0.6f, 0f, 1f), yaw, pitch)
      assertNull(screen.hit(eye, eye + beside * 7f))
    }
  }

  @Test
  fun thereAreOnlySoManyAndTheOldestGoFirst() {
    for (item in Items.all) {
      val snacks = inHall()
      val most = Motion.of(item.kind).most
      repeat(most * 2) {
        snacks.thrown(item.kind, V3(0f, 0f, 0f), V3((it % 20) * 0.3f - 3f, 0.1f, it / 20 * 0.3f))
        snacks.step(emptyList(), frame)
      }
      assertEquals(item.name, most, snacks.shown().count { it.kind == item.kind })
    }
    val snacks = inHall()
    snacks.thrown(Snack.Duck, V3(0f, 0f, 0f), V3(5f, 0.05f, 5f))
    snacks.run(1f)
    repeat(Motion.of(Snack.Duck).most) { snacks.thrown(Snack.Duck, V3(0f, 0f, 0f), V3(-5f + it, 0.05f, 0f)) }
    assertTrue("the first is gone", snacks.shown().none { it.at.x > 4.9f && it.at.z > 4.9f })
    // Of everything together, too.
    repeat(200) { n -> for (item in Items.all) snacks.thrown(item.kind, V3(0f, 0f, 0f), V3(n % 20 - 10f, 0.1f, n / 20f)) }
    assertTrue("${snacks.shown().size}", snacks.shown().size <= Snacks.MAX_ALL)
  }

  @Test
  fun everythingIsGoneInTheEnd() {
    val snacks = inHall()
    for (item in Items.all) snacks.thrown(item.kind, V3(0f, 2f, 3f))
    snacks.run(152f)
    assertTrue("${snacks.shown().map { it.kind }}", snacks.isEmpty)
  }

  // ---- Choosing it, and only then throwing it ----

  @Test
  fun thePinchThatChoosesItNeitherDropsNorThrowsIt() {
    val snacks = inHall()
    val menu = ItemMenu()
    fun frames(seconds: Float, at: V3 = V3(0f, 1.2f, 0f), grip: Boolean) =
        repeat((seconds * 72).toInt()) {
          val hands = hand(at, grip)
          menu.follow(snacks, hands, 0, true, frame)
          snacks.step(hands, frame)
        }
    menu.choose(Snack.Duck)
    frames(0.4f, grip = true) // Still pinching from the click.
    assertEquals(Snack.Duck, snacks.holding(0))
    frames(0.05f, grip = false)
    frames(0.03f, grip = true) // It flickers.
    frames(0.5f, V3(0.1f, 1.3f, 0.2f), grip = false)
    assertEquals("still in the open hand", Snack.Duck, snacks.holding(0))
    assertTrue(snacks.waits(0))
    assertEquals(Snack.Duck, menu.held.value)
    // Now it closes, swings and opens.
    frames(0.1f, grip = true)
    assertFalse(snacks.waits(0))
    for (i in 1..10) frames(frame * 1.5f, V3(0f, 1.3f, i * 0.05f), grip = true)
    frames(0.1f, V3(0f, 1.3f, 0.5f), grip = false)
    assertTrue("thrown at ${snacks.lastThrow}", snacks.lastThrow > 2f)
    assertTrue(snacks.shown().any { it.kind == Snack.Duck && it.at.z > 0.6f })
    // Another comes by itself, but not at once.
    assertNull(snacks.holding(0))
    frames(0.5f, grip = false)
    assertEquals(Snack.Duck, snacks.holding(0))
    menu.putAway()
    frames(0.1f, grip = false)
    assertNull(snacks.holding(0))
    assertNull(menu.held.value)
    frames(1f, grip = false)
    assertNull("and stays away", snacks.holding(0))
    assertEquals(Snack.Duck, menu.last.value)
  }

  /**
   * Gives a bare hand a duck and swings it forwards, at up to [peak] metres a second, and to a stop. [grip] and [loose]: what is
   * made of the hand at each moment, from 0 at the start of the swing to 1 at its end. Returns how far on the throw came, or null.
   */
  private fun swing(peak: Float, way: V3 = V3(0f, 0f, 1f), grip: (Float) -> Boolean, loose: (Float) -> Boolean = { false }): Pair<Snacks, Float?> {
    val snacks = inHall()
    var at = V3(0f, 1.3f, 0f)
    fun next(t: Float) = snacks.step(listOf(Hand(0, at, grip(t), bare = true, tracked = true, loosens = loose(t))), frame)
    snacks.give(Snack.Duck, hand(at)[0])
    repeat(30) { snacks.step(hand(at), frame) }
    repeat(20) { next(-1f) }
    var thrown: Float? = null
    val steps = 22 // 0.3 s
    for (i in 1..steps + 20) {
      val t = i / steps.toFloat()
      if (t <= 1f) at += way * (peak * kotlin.math.sin(t * Math.PI.toFloat()) * frame)
      next(t)
      if (thrown == null && snacks.holding(0) == null) thrown = t
    }
    return snacks to thrown
  }

  @Test
  fun aSwingThrowsThoughTheHandWasNeverSeenToClose() {
    val (snacks, at) = swing(3f, grip = { false })
    assertTrue("left at $at", at != null && at < 1f)
    assertTrue("only ${snacks.lastThrow}", snacks.lastThrow > 2f)
    assertNotNull(swing(3f, grip = { it > 0.5f }).second)
    // Slower than a throw, to the side, back, or in one leap that is only the tracking: it stays.
    assertNull(swing(1.2f, grip = { false }).second)
    for (way in listOf(V3(1f, 0f, 0f), V3(0f, 0f, -1f), V3(0f, -1f, 0f))) assertNull(swing(3f, way, { false }).second)
    val still = inHall()
    still.give(Snack.Duck, hand()[0])
    still.run(0.5f, hand())
    still.run(0.5f, hand(V3(0f, 1.3f, 0.3f)))
    still.run(0.05f)
    still.run(0.5f, hand(V3(0f, 1.3f, 0.7f)))
    assertEquals(Snack.Duck, still.holding(0))
  }

  @Test
  fun aHandThatIsSeenToOpenLateThrowsAllTheSame() {
    // However late, a swing of a gentle throw is enough.
    for (peak in listOf(1.8f, 2.5f, 5f)) {
      val (snacks, at) = swing(peak, grip = { true })
      assertTrue("$peak left at $at", at != null && at < 1f)
      assertTrue("$peak only ${snacks.lastThrow}", snacks.lastThrow > peak * 0.75f)
    }
    // Fingers that begin to open let a slow one go too, right then, and one to the side.
    val slow = swing(1.2f, grip = { true }, loose = { it > 0.6f }).second
    assertTrue("$slow", slow != null && slow < 0.7f)
    val side = swing(3f, V3(1f, 0f, 0f), { true }, { it > 0.5f }).second
    assertTrue("$side", side != null && side < 0.6f)
    // But a hand that only wavers while it holds something still, or carries it, keeps it.
    assertNull(swing(0f, grip = { true }, loose = { true }).second)
    assertNull(swing(0.6f, grip = { true }, loose = { true }).second)
    assertNull(swing(1.2f, grip = { true }).second)
  }

  @Test
  fun oneThrowAfterAnotherNeedsNoOpenHandBetween() {
    val snacks = inHall()
    val menu = ItemMenu()
    menu.choose(Snack.FoamBall)
    var throws = 0
    snacks.onThrow = { throws++ }
    var z = 0f
    // It swings forwards and slowly back, taken for a fist all along but for the first moment.
    for (i in 0 until 72 * 6) {
      val t = i % 144
      if (t in 100..121) z += 3f * kotlin.math.sin((t - 99) / 22f * Math.PI.toFloat()) * frame else if (t < 90) z *= 0.93f
      val hands = hand(V3(0f, 1.3f, z), grip = i > 20)
      menu.follow(snacks, hands, 0, true, frame)
      snacks.step(hands, frame)
    }
    assertEquals(3, throws)
  }

  @Test
  fun fingersThatComeApartAreNoticedBeforeTheHandIsOpen() {
    /** A hand with its fingertips [reach] times as far from the wrist as the knuckles, and [gap] from finger to thumb. */
    fun joints(gap: Float, reach: Float) = FloatArray(FistShape.JOINTS * FistShape.STRIDE).also {
      for (finger in 0..3) {
        val knuckle = 7 + finger * 5
        it[knuckle * 4 + 1] = 0.09f
        it[(knuckle + 3) * 4 + 1] = 0.09f * reach
      }
      it[5 * 4] = gap
      it[5 * 4 + 1] = 0.09f * reach
    }
    val hand = LetGo()
    assertFalse(hand.update(joints(0.08f, 1.8f), false))
    for (gap in listOf(0.02f, 0.012f, 0.01f, 0.014f, 0.02f)) assertFalse("$gap", hand.update(joints(gap, 1.4f), true))
    assertTrue("a pinch", hand.update(joints(0.028f, 1.4f), true))
    assertFalse(hand.update(joints(0.03f, 1.4f), false))
    assertFalse(hand.update(joints(0.03f, 0.8f), true))
    assertFalse(hand.update(joints(0.03f, 0.9f), true))
    assertTrue("a fist", hand.update(joints(0.03f, 1.05f), true))
  }

  @Test
  fun puttingItDownOrSwitchingItOffBringsNoOther() {
    for (again in listOf(true, false)) {
      var kept = ""
      val snacks = inHall()
      val menu = ItemMenu { kept = it }
      if (!again) menu.setAgain(false)
      menu.choose(Snack.Cup)
      fun frames(seconds: Float, grip: Boolean) =
          repeat((seconds * 72).toInt()) {
            menu.follow(snacks, hand(grip = grip), 0, true, frame)
            snacks.step(hand(grip = grip), frame)
          }
      frames(0.3f, false)
      frames(0.3f, true)
      if (again) frames(0.3f, false) else snacks.fling(0, V3(0f, 3f, 9f))
      frames(1f, false)
      assertNull(snacks.holding(0))
      assertNull(menu.held.value)
      if (!again) assertFalse(ItemMenu(kept).again.value)
    }
    assertTrue(ItemMenu(null).again.value)
  }

  @Test
  fun choosingAnotherSwapsItAndTheHandThatChoseHasIt() {
    val snacks = inHall()
    val menu = ItemMenu()
    val both = hand(id = 4) + hand(V3(0.4f, 1.2f, 0f), id = 9)
    fun next(on: Boolean = true) {
      menu.follow(snacks, both, 9, on, frame)
      snacks.step(both, frame)
    }
    menu.choose(Snack.Popcorn)
    next()
    assertEquals(Snack.Popcorn, snacks.holding(9))
    assertNull(snacks.holding(4))
    menu.choose(Snack.Pie)
    next()
    assertEquals(listOf(Snack.Pie), snacks.shown().map { it.kind })
    menu.choose(Snack.Splat) // Nothing to hold.
    next()
    assertEquals(Snack.Pie, snacks.holding(9))
    // Nothing is thrown in a film that is all round the viewer.
    next(on = false)
    assertTrue(snacks.isEmpty)
    assertNull(menu.held.value)
  }

  @Test
  fun theNextOneComesToTheHandThatThrew() {
    val snacks = inHall()
    val menu = ItemMenu()
    val left = hand(V3(-0.3f, 1.2f, 0f), id = 4)
    val right = hand(V3(0.3f, 1.2f, 0f), id = 9)
    fun frames(seconds: Float, hands: List<Hand>, chooser: Int?) =
        repeat((seconds * 72).toInt()) {
          menu.follow(snacks, hands, chooser, true, frame)
          snacks.step(hands, frame)
        }
    menu.choose(Snack.Duck)
    frames(0.5f, left + right, 9)
    // The other hand points now, and the one that throws is out of sight for a while.
    repeat(3) {
      snacks.fling(9, V3(0f, 3f, 6f))
      frames(3f, left, 4)
      assertNull(snacks.holding(4))
      frames(0.5f, left + right, 4)
      assertEquals(Snack.Duck, snacks.holding(9))
      assertNull(snacks.holding(4))
    }
    // Choosing with the other hand moves it there.
    menu.choose(Snack.Cup)
    frames(0.5f, left + right, 4)
    assertEquals(Snack.Cup, snacks.holding(4))
    assertNull(snacks.holding(9))
    // A hand that never comes back, and a mouse instead of hands, don't leave it waiting for ever.
    snacks.fling(4, V3(0f, 3f, 6f))
    frames(21f, right, 9)
    assertEquals(Snack.Cup, snacks.holding(9))
    snacks.fling(9, V3(0f, 3f, 6f))
    frames(0.5f, listOf(Hand(7, V3(0f, 1.2f, 0f), false, solid = false)), 7)
    assertEquals(Snack.Cup, snacks.holding(7))
  }

  @Test
  fun reloadingBringsBackWhatWasThrownLast() {
    val snacks = inHall()
    val menu = ItemMenu("once")
    val both = hand(V3(-0.3f, 1.2f, 0f), id = 4) + hand(V3(0.3f, 1.2f, 0f), id = 9)
    fun frames(seconds: Float) =
        repeat((seconds * 72).toInt()) {
          menu.follow(snacks, both, 9, true, frame)
          snacks.step(both, frame)
        }
    menu.reload(4)
    frames(0.2f)
    assertTrue("nothing yet to bring", snacks.isEmpty)
    menu.choose(Snack.Duck)
    frames(0.2f)
    snacks.fling(9, V3(0f, 3f, 6f))
    frames(1f)
    assertNull(snacks.holding(9))
    // Into the hand that asks, whichever points.
    menu.reload(4)
    frames(0.2f)
    assertEquals(Snack.Duck, snacks.holding(4))
    assertNull(snacks.holding(9))
    // One that holds something keeps it, and the last throw counts rather than the last choice.
    menu.choose(Snack.Cup)
    frames(0.2f)
    menu.reload(9)
    frames(0.2f)
    assertEquals(Snack.Cup, snacks.holding(9))
    menu.putAway()
    frames(0.2f)
    menu.reload(9)
    frames(0.2f)
    assertEquals(Snack.Duck, snacks.holding(9))
  }

  @Test
  fun aHandOutOfSightKeepsWhatItWasGiven() {
    val snacks = inHall()
    snacks.give(Snack.BeachBall, hand()[0])
    snacks.run(0.5f, hand())
    snacks.run(1f)
    assertTrue("not left hanging in the air", snacks.figures().isEmpty())
    snacks.run(0.1f, hand(V3(0f, 1f, 0.3f)))
    assertEquals(Snack.BeachBall, snacks.holding(0))
    assertEquals(1, snacks.figures().size)
    snacks.run(10f)
    assertTrue(snacks.isEmpty)
  }

  @Test
  fun itWorksInEveryPlaceAndANewSeatKeepsIt() {
    for (place in Environment.entries) {
      val snacks = Snacks()
      val settings = CinemaSettings(place, snacks = false) // The bowls are off: the menu still works.
      val room = if (place.hasScenery) hall() else null
      fun arrange(with: CinemaSettings) = snacks.arrange(with, true, room, CinemaLayout.screen(with, 1.78f))
      arrange(settings)
      assertNull(snacks.tray)
      snacks.give(Snack.FoamBall, hand()[0])
      snacks.run(0.3f, hand())
      arrange(settings.copy(chair = 1))
      snacks.run(0.1f, hand())
      assertEquals("$place", Snack.FoamBall, snacks.holding(0))
      snacks.fling(0, V3(1f, 1f, -2f))
      snacks.run(6f)
      val at = snacks.one(Snack.FoamBall)!!.at.y
      if (room == null) assertEquals("$place", CinemaLayout.floor(settings).y + Snack.FoamBall.radius, at, 0.02f)
      arrange(settings.copy(environment = if (place == Environment.Void) Environment.Room else Environment.Void))
      assertTrue("$place left", snacks.isEmpty)
    }
  }

  // ---- Hitting what is in the air ----

  private val told = ArrayList<Thrown>()

  private fun Snacks.telling() = also { it.onThrow = { list -> told += list } }

  /** A hand that swings from [from] to [to] in [seconds], then stays there for a moment. */
  private fun Snacks.swing(from: V3, to: V3, seconds: Float, grip: Boolean = false) {
    val frames = (seconds * 72).toInt()
    for (i in 0..frames) step(hand(from + (to - from) * (i / frames.toFloat()), grip), frame)
  }

  @Test
  fun aHandHitsABeachBallUpAgain() {
    val snacks = inHall().telling()
    snacks.thrown(Snack.BeachBall, V3(0f, 0f, 0f), V3(0f, 1.6f, 0.5f))
    snacks.swing(V3(0f, 0.9f, 0.5f), V3(0f, 1.35f, 0.5f), 0.2f)
    var top = 0f
    snacks.run(1f) { top = maxOf(top, snacks.one(Snack.BeachBall)!!.at.y) }
    assertTrue("$top", top > 1.95f)
    assertTrue("${told.size} told", told.size in 1..3)
    // And again, many times, without it ever being two.
    repeat(6) {
      val ball = snacks.one(Snack.BeachBall)!!.at
      snacks.swing(ball + V3(0f, -0.7f, 0f), ball + V3(0f, -0.1f, 0f), 0.2f)
      snacks.run(0.4f)
      assertEquals(1, snacks.shown().count { it.kind == Snack.BeachBall })
      assertTrue(snacks.one(Snack.BeachBall)!!.at.y > ball.y)
    }
  }

  @Test
  fun aFastHandDoesNotSlipThrough() {
    val snacks = inHall()
    snacks.thrown(Snack.FoamBall, V3(0f, 2f, 0f), V3(0f, 1.4f, 0.5f))
    // 9 m/s: more than its own size in each frame.
    snacks.swing(V3(0f, 1.5f, -0.4f), V3(0f, 1.6f, 1.4f), 0.2f)
    snacks.run(0.3f)
    assertTrue("${snacks.one(Snack.FoamBall)!!.at}", snacks.one(Snack.FoamBall)!!.at.z > 2.2f)
  }

  @Test
  fun everythingHeldOneAtATimeCanBeHit() {
    for (item in Items.all) {
      if (item.kind == Snack.Popcorn || item.kind == Snack.Confetti) continue
      val snacks = inHall().telling()
      told.clear()
      snacks.thrown(item.kind, V3(0f, 1f, 0f), V3(0f, 1.5f, 0.5f))
      snacks.swing(V3(0f, 0.9f, 0.5f), V3(0f, 1.5f, 0.5f), 0.25f)
      assertTrue(item.name, told.isNotEmpty())
      assertTrue(item.name, told.all { it.velocity.length() < 13f })
    }
  }

  @Test
  fun reachingForSomethingDoesNotPushItAway() {
    val snacks = inHall().telling()
    snacks.thrown(Snack.FoamBall, V3(0f, 0f, 0f), V3(0f, 0.3f, 0.5f))
    snacks.run(12f)
    val lies = snacks.one(Snack.FoamBall)!!.at
    snacks.swing(lies + V3(0f, 0.5f, 0f), lies, 1f)
    assertTrue(told.isEmpty())
    snacks.run(0.1f, hand(lies, grip = true))
    assertEquals(Snack.FoamBall, snacks.holding(0))
  }

  @Test
  fun aThrownThingDoesNotHitTheHandThatThrewIt() {
    val snacks = inHall().telling()
    val from = V3(0f, 1.2f, 0f)
    snacks.give(Snack.BeachBall, hand(from)[0])
    snacks.run(0.3f, hand(from))
    snacks.run(0.2f, hand(from, grip = true))
    snacks.swing(from, V3(0f, 1.6f, 0.5f), 0.12f, grip = true)
    snacks.swing(V3(0f, 1.6f, 0.5f), V3(0f, 1.5f, 0.9f), 0.2f)
    assertEquals(1, told.size)
    assertNull(told[0].was)
  }

  @Test
  fun aFriendsBallIsHitAndCaughtForEveryone() {
    val here = inHall().telling()
    val there = inHall()
    val start = V3(0f, 1.6f, 0.5f)
    // They threw it, and it is on its way for both.
    val list = listOf(Thrown(Snack.BeachBall, start, V3(0f, 0.2f, 0f)))
    here.launch(list)
    there.launch(list)
    here.swing(V3(0f, 0.9f, 0.5f), V3(0f, 1.4f, 0.5f), 0.2f)
    assertTrue(told.isNotEmpty())
    there.launch(told)
    here.run(0.3f)
    there.run(0.3f)
    assertEquals(1, there.shown().size)
    assertTrue((here.one(Snack.BeachBall)!!.at - there.one(Snack.BeachBall)!!.at).length() < 0.25f)
    // Caught here: it is gone there, and back once it is thrown.
    told.clear()
    here.run(0.1f, hand(here.one(Snack.BeachBall)!!.at, grip = true))
    assertEquals(Snack.BeachBall, here.holding(0))
    assertTrue(told.single().gone)
    there.launch(told)
    assertNull(there.one(Snack.BeachBall))
  }

  @Test
  fun twoWhoHitItAtOnceStillSeeOneBallInOnePlace() {
    val first = Thrown(Snack.BeachBall, V3(0f, 1.6f, 0.5f), V3(0f, 0.2f, 0f))
    val a = Thrown(Snack.BeachBall, V3(0f, 1.7f, 0.5f), V3(1f, 3f, 0f), first)
    val b = Thrown(Snack.BeachBall, V3(0f, 1.6f, 0.4f), V3(-2f, 2f, 0f), first)
    val seen = listOf(listOf(a, b), listOf(b, a)).map { order ->
      inHall().run {
        launch(listOf(first))
        order.forEach { launch(listOf(it)) }
        assertEquals(1, shown().size)
        one(Snack.BeachBall)!!.at
      }
    }
    assertEquals(seen[0].x, seen[1].x, 0f)
    assertEquals(seen[0].y, seen[1].y, 0f)
    assertEquals(seen[0].z, seen[1].z, 0f)
  }

  @Test
  fun aClickKnocksItUp() {
    for (kind in listOf(Snack.BeachBall, Snack.FoamBall, Snack.Duck)) {
      val snacks = inHall().telling()
      snacks.thrown(kind, V3(0f, 0f, 0f), V3(0f, 0.5f, 6f))
      snacks.run(0.3f)
      val eye = V3(0f, 1.2f, 0f)
      val at = snacks.one(kind)!!.at
      val way = (at - eye).normalized()
      assertFalse(snacks.canTap(eye, V3(0f, 0f, -1f)))
      assertTrue(snacks.tap(eye, way))
      assertFalse("not twice at once", snacks.tap(eye, way))
      var top = 0f
      snacks.run(1f) { top = maxOf(top, snacks.one(kind)!!.at.y) }
      assertTrue("$kind $top", top - at.y in 0.8f..2.5f)
    }
  }

  @Test
  fun whatWasCaughtIsNotSwappedForTheNextOne() {
    val snacks = inHall()
    val menu = ItemMenu()
    val at = V3(0f, 1.2f, 0f)
    fun frames(seconds: Float, where: V3 = at, grip: Boolean = false) =
        repeat((seconds * 72).toInt()) {
          val hands = hand(where, grip)
          menu.follow(snacks, hands, 0, true, frame)
          snacks.step(hands, frame)
        }
    menu.choose(Snack.Duck)
    frames(0.3f)
    frames(0.1f, grip = true)
    for (i in 0..9) frames(frame * 1.01f, at + V3(0f, 0.01f * i, 0.06f * i), grip = true)
    frames(0.1f, at + V3(0f, 0.1f, 0.6f))
    snacks.launch(listOf(Thrown(Snack.BeachBall, at, V3(0f, 0.5f, 0f))))
    frames(1.5f, grip = true)
    assertEquals(Snack.BeachBall, snacks.holding(0))
    frames(1f)
    assertEquals("and then the next comes", Snack.Duck, snacks.holding(0))
  }

  @Test
  fun aHitIsSentSoThatOlderAppsTakeNoNotice() {
    val at = V3(1f, 1f, 1f)
    val first = Thrown(Snack.Duck, at, V3(0f, 1f, 0f))
    val sent = ThrowGate.sent(listOf(Thrown(Snack.Duck, at, V3(0f, 2f, 0f), first), Thrown(Snack.Duck, at, at, gone = true)))
    assertEquals(listOf(255, Snack.Duck.ordinal, 254), sent.map { it.first })
    assertTrue(Snack.entries.size < 200)
    val got = ThrowGate().take(1, sent, 0L)
    assertTrue(got[0].was!!.same(first))
    assertTrue(got[1].gone)
    // Something wrong with the first half doesn't make the second half nonsense.
    assertNull(ThrowGate().take(1, listOf(Triple(255, V3(Float.NaN, 0f, 0f), at), Triple(Snack.Duck.ordinal, at, at)), 0L)[0].was)
  }

  // ---- What others throw ----

  @Test
  fun whatOthersThrowIsCheckedFirst() {
    val gate = ThrowGate()
    val at = V3(1f, 1f, 1f)
    val duck = Snack.Duck.ordinal
    fun take(kind: Int, a: V3 = at, v: V3 = at) = gate.take(1, listOf(Triple(kind, a, v)), 0L).map { it.kind }
    assertEquals(listOf(Snack.Duck), take(duck))
    // One that a later version has, and ones that nobody throws.
    for (kind in listOf(Snack.entries.size, 200, 255, Snack.Splat.ordinal, Snack.Tub.ordinal, Snack.Cream.ordinal, Snack.Drop.ordinal)) {
      assertTrue("$kind", take(kind).isEmpty())
    }
    assertTrue(take(duck, V3(Float.NaN, 0f, 0f)).isEmpty())
    assertTrue(take(duck, v = V3(0f, Float.POSITIVE_INFINITY, 0f)).isEmpty())
    assertTrue(take(duck, V3(5000f, 0f, 0f)).isEmpty())
    assertTrue(take(duck, v = V3(0f, 0f, 900f)).isEmpty())
  }

  @Test
  fun onePersonCanOnlyThrowSoMuch() {
    val gate = ThrowGate()
    val list = List(20) { Triple(Snack.Tomato.ordinal, V3(0f, 1f, 0f), V3(0f, 0f, 5f)) }
    var taken = 0
    for (i in 0 until 100) taken += gate.take(1, list, i * 10L).size // 2,000 in a second.
    assertTrue("$taken", taken <= (ThrowGate.BURST + ThrowGate.EACH_SECOND + 1).toInt())
    assertEquals("someone else isn't held back", 20, gate.take(2, list, 1000L).size)
    assertEquals("nor they, later", 20, gate.take(1, list, 9000L).size)
  }

  @Test
  fun numbersOnTheWireStayAsOlderAppsKnowThem() {
    assertEquals(
        listOf("Tomato", "Popcorn", "Splat", "Basket", "Tub", "FoamBall", "PaperPlane", "BeachBall", "Duck", "Cushion", "Pie", "WaterBalloon",
            "Confetti", "GlowStick", "Cup", "Cream", "Wet", "Drop", "Bra", "Panties", "Dildo", "PocketPussy",
            "SuctionDildo", "InflatableDoll", "CreamCan", "PinkCuffs", "CreamPuff"),
        Snack.entries.map { it.name })
  }

  @Test
  fun adultItemsRespectHideNsfw() {
    assertEquals(listOf(Snack.Bra, Snack.Panties, Snack.Dildo, Snack.PocketPussy,
        Snack.SuctionDildo, Snack.InflatableDoll, Snack.CreamCan, Snack.PinkCuffs), Items.all.filter { it.adult }.map { it.kind })
    var hides = true
    val menu = ItemMenu(hides = { hides })
    val snacks = Snacks().also { it.arrange(CinemaSettings(environment = Environment.Void), true, null, null) }
    val hands = listOf(Hand(1, V3(0.2f, 1.1f, 0.4f), false))
    fun held() = menu.follow(snacks, hands, 1, true, 0.02f).let { snacks.holding(1) }
    menu.choose(Snack.Dildo)
    assertEquals(null, held())
    menu.choose(Snack.PocketPussy)
    assertEquals(null, held())
    menu.choose(Snack.Bra)
    assertEquals(null, held())
    menu.choose(Snack.Duck)
    assertEquals(Snack.Duck, held())
    hides = false
    menu.choose(Snack.Panties)
    assertEquals(Snack.Panties, held())
    menu.choose(Snack.Dildo)
    assertEquals(Snack.Dildo, held())
    menu.choose(Snack.PocketPussy)
    assertEquals(Snack.PocketPussy, held())
    // Hidden while it is in a hand, and then asked for again.
    hides = true
    assertEquals(null, held())
    menu.reload(1)
    assertEquals(null, held())
  }

  @Test fun movingToysHaveDistinctLightweightPoses() {
    for (kind in listOf(Snack.PinkCuffs, Snack.InflatableDoll)) {
      val poses = (0..8).map { Figure.of(Shown(kind, V3(0f, 0f, 0f), 0f, 0f, 0f, flex = it)) }
      assertEquals(9, poses.map { it.name }.distinct().size)
      assertTrue(poses.all { it.mesh.vertexCount <= 720 && it.mesh.positions.all(Float::isFinite) })
      assertFalse(poses.first().mesh.positions.contentEquals(poses.last().mesh.positions))
    }
  }

  @Test fun suctionStaysOnWall() {
    val snacks = inHall()
    snacks.thrown(Snack.SuctionDildo, V3(0f, 0f, 6f), V3(0f, 2f, 19f))
    snacks.run(2f)
    val stuck = snacks.one(Snack.SuctionDildo)!!
    assertEquals(20f, stuck.place(V3(0f, 0f, -0.105f)).z, 0.003f)
    assertTrue(stuck.turn(V3(0f, 0f, 1f)).z < -0.99f)
  }

  @Test fun creamSpraysOnlyWhilePressedAndLeavesMarks() {
    val snacks = inHall()
    val at = V3(0f, 1.2f, 0f)
    snacks.give(Snack.CreamCan, Hand(0, at, false))
    snacks.run(0.3f, hand(at))
    assertNull(snacks.one(Snack.CreamPuff))
    snacks.run(0.4f, listOf(Hand(0, at, false, spray = true)))
    assertTrue(snacks.shown().count { it.kind == Snack.CreamPuff } in 4..7)
    snacks.run(2f, hand(at))
    assertNull(snacks.one(Snack.CreamPuff))
    assertNotNull(snacks.one(Snack.Cream))
    assertEquals(Snack.CreamCan, snacks.holding(0))
    assertFalse(Items.throwable(Snack.CreamPuff))
  }

  // ---- How they look ----

  @Test
  fun theModelsAreLightAndHaveAPicture() {
    for (kind in Snack.entries) {
      val mesh = SnackModels.of(kind)
      if (kind != Snack.Basket && kind != Snack.Tub) assertTrue("$kind has ${mesh.vertexCount} corners", mesh.vertexCount in 3..720)
      assertTrue("$kind", mesh.positions.all { it.isFinite() } && mesh.normals.all { it.isFinite() })
    }
    for (item in Items.all) {
      val facets = ItemArt.of(item.kind)
      assertTrue("${item.name}: ${facets.size}", facets.size > 4)
      assertTrue(item.name, facets.all { f -> listOf(f.ax, f.ay, f.bx, f.by, f.cx, f.cy).all { it in 0f..1f } })
      for (surface in SnackModels.of(item.kind).uvs.toList().chunked(2) { Surface.entries[it[0].toInt()] }.toSet()) {
        assertTrue("${item.name}: $surface has no colour", surface in ItemArt.colours)
      }
    }
  }

  @Test
  fun thePicturesHaveTheRoomsColours() {
    val shader = listOf("../quest/src/shaders/theatreLighting.glsl", "quest/src/shaders/theatreLighting.glsl").map(::File).first { it.exists() }
    val palette = Regex("""vec4\(([\d.]+), ([\d.]+), ([\d.]+), [\d.]+\),?\s*// (\w+)""").findAll(shader.readText())
        .associate { it.groupValues[4] to it.groupValues.subList(1, 4).map(String::toFloat) }
    for ((surface, colour) in ItemArt.colours) assertEquals("$surface", palette[surface.name], colour.toList())
  }

  @Test
  fun aBatchIsTheSameMeshAndOnlyRedoesWhatMoved() {
    val figures = listOf(Snack.Duck, Snack.Tomato, Snack.Pie).mapIndexed { i, kind ->
      Figure.of(Shown(kind, V3(i * 1f, 2f, -i * 3f), 40f * i, 25f, -70f + i, 1f + i))
    }
    val batch = FigureBatch()
    assertEquals(FigureBatch.Change.Remade, batch.update(figures))
    val mesh = Figure.combine(figures)
    assertEquals(mesh.indices.toList(), batch.indices.toList())
    for (i in 0 until mesh.vertexCount) for (k in 0..2) {
      assertEquals(mesh.positions[i * 3 + k], batch.vertices[i * FigureBatch.SIZE + k], 1e-4f)
      assertEquals(mesh.normals[i * 3 + k], batch.vertices[i * FigureBatch.SIZE + 3 + k], 1e-4f)
    }
    assertEquals(FigureBatch.Change.None, batch.update(figures))
    assertEquals(FigureBatch.Change.None, batch.update(figures.toList()))
    val moved = figures.toMutableList().also { it[1] = Figure.of(Shown(Snack.Tomato, V3(9f, 9f, 9f), 0f, 0f, 0f)) }
    val arrays = batch.vertices to batch.indices
    assertEquals(FigureBatch.Change.Moved, batch.update(moved))
    assertSame(arrays.first, batch.vertices)
    assertSame(arrays.second, batch.indices)
    val corner = SnackModels.duck().vertexCount * FigureBatch.SIZE
    assertEquals(9f, batch.vertices[corner], 0.1f)
    assertEquals(mesh.positions[0], batch.vertices[0], 1e-4f)
    // One fewer: the arrays are kept, with less of them used.
    assertEquals(FigureBatch.Change.Remade, batch.update(moved.take(2)))
    assertSame(arrays.first, batch.vertices)
  }

  private fun SnackModels.duck() = of(Snack.Duck)
}
