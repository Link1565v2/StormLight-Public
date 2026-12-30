package app.stormlight

import app.stormlight.cinema.ChosenFinale
import app.stormlight.cinema.Finales
import app.stormlight.cinema.RepArt
import app.stormlight.cinema.RepCounter
import app.stormlight.cinema.RepSettings
import app.stormlight.cinema.V3
import kotlin.math.PI
import kotlin.math.cos
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class FinaleTest {
  @Test fun choicesAreKept() {
    var kept: String? = null
    val first = RepSettings(null) { kept = it }
    assertEquals("popcorn", first.finale.value.id)
    assertEquals(RepSettings.USUAL, first.seconds.value)
    assertFalse(first.found.value)
    first.choose(Finales.of("none"))
    first.wait(9)
    first.find()
    val again = RepSettings(kept)
    assertEquals("none", again.finale.value.id)
    assertEquals(9, again.seconds.value)
    assertTrue(again.found.value)
  }

  @Test fun hiddenUntilSwitchedOff() {
    var kept: String? = null
    // Also for whoever had found it before there was a switch.
    for (saved in listOf(null, "", "popcorn 2 found")) assertTrue("$saved", RepSettings(saved).hidden.value)
    val it = RepSettings("none 9 found") { kept = it }
    it.hide(false)
    val again = RepSettings(kept)
    assertFalse(again.hidden.value)
    assertEquals("none", again.finale.value.id)
    assertEquals(9, again.seconds.value)
    again.hide(true)
    assertTrue(again.hidden.value)
  }

  @Test fun itHasASwitchOfItsOwn() {
    var kept: String? = null
    val it = RepSettings("none 9 found shown") { kept = it }
    assertTrue("on for whoever had it", it.on.value && !it.silent)
    it.set(false)
    val again = RepSettings(kept) { kept = it }
    assertTrue(!again.on.value && again.silent && !again.hidden.value && again.seconds.value == 9)
    val reps = RepCounter(again)
    var now = 1_000L
    fun pump() = repeat(600) { i ->
      now += 10
      reps.hand(1, now, true, false, 0.2f, 1f + 0.1f * cos(2 * PI * i / 60).toFloat(), 0.4f, 0f, 1.5f, 0f)
      reps.step(now)
    }
    pump()
    assertTrue(reps.shown == 0 && !reps.owns(1, now) && !reps.takeFinale())
    again.set(true)
    assertFalse(RepSettings(kept).silent)
    pump()
    assertTrue(reps.shown > 0)
  }

  @Test fun hiddenCountsNothingAndPlaysNothing() {
    val settings = RepSettings()
    val reps = RepCounter(settings)
    var now = 1_000L
    fun pump(times: Int) = repeat(times * 60) { i ->
      now += 10
      reps.hand(1, now, true, false, 0.2f, 1f + 0.1f * cos(2 * PI * i / 60).toFloat(), 0.4f, 0f, 1.5f, 0f)
      reps.step(now)
    }
    pump(10)
    assertEquals(0, reps.shown)
    assertFalse(reps.owns(1, now) || reps.moves(1, now) || reps.takeFinale())
    assertFalse("nor is it found", settings.found.value)
    val finale = ChosenFinale(settings)
    finale.start(V3(0f, 1.2f, 0f), V3(0f, 0f, 1f), null, null)
    assertFalse(finale.running)

    settings.hide(false)
    pump(10)
    assertTrue("${reps.shown}", reps.shown >= 8)
    finale.start(V3(0f, 1.2f, 0f), V3(0f, 0f, 1f), null, null)
    assertTrue(finale.running)

    // Hidden again in the middle of both.
    settings.hide(true)
    reps.step(now)
    finale.step(1 / 72f, null)
    assertEquals(0, reps.shown)
    assertFalse(finale.running || reps.takeFinale())
  }

  @Test fun nonsenseIsTheUsual() {
    for (saved in listOf("", "gone 5 found", "popcorn x", "popcorn 9999 found")) {
      val it = RepSettings(saved)
      assertEquals("popcorn", it.finale.value.id)
      assertTrue(it.seconds.value in RepSettings.LEAST..RepSettings.MOST)
    }
    val it = RepSettings()
    it.wait(0)
    assertEquals(RepSettings.LEAST, it.seconds.value)
    it.wait(99)
    assertEquals(RepSettings.MOST, it.seconds.value)
  }

  /** Every one in the list, also those added later: it shows something, ends by itself, and can be cleared. */
  @Test fun everyFinaleRunsAndEnds() {
    assertEquals("ids are their own", Finales.all.size, Finales.all.map { it.id }.toSet().size)
    for (kind in Finales.all) {
      assertFalse("${kind.id}: no spaces, which is how it is saved", ' ' in kind.id)
      val settings = RepSettings().also { it.hide(false); it.choose(kind) }
      val finale = ChosenFinale(settings)
      val start = { finale.start(V3(0f, 1.2f, 0f), V3(0f, 0f, 1f), null, null) }
      start()
      assertEquals(kind.id, kind.make != null, finale.running)
      var most = 0
      var frames = 0
      while (finale.running && frames++ < 72 * 60) {
        finale.step(1 / 72f, null)
        most = maxOf(most, finale.figures().size)
      }
      assertFalse("${kind.id} ends within a minute", finale.running)
      assertTrue("${kind.id} shows something, and not too much for a Quest", kind.make == null || most in 1..100)
      assertTrue(finale.figures().isEmpty())
      start()
      finale.clear()
      assertFalse(finale.running)
    }
  }

  @Test fun comesAfterTheChosenSeconds() {
    for (kind in Finales.all) for (wait in listOf(2, 7)) {
      val settings = RepSettings().also { it.hide(false); it.choose(kind); it.wait(wait) }
      val reps = RepCounter(settings)
      var now = 1_000L
      var cameAt = 0L
      var lastRep = 0L
      var before = 0
      while (now < 20_000L) {
        now += 14
        val t = (now - 1_000L) / 1000f
        // Five reps of 0.6 s, then still.
        val y = if (t < 3f) 1f - 0.15f * cos(2 * PI.toFloat() * t / 0.6f) else 0.85f
        reps.hand(1, now, true, false, 0.2f, y, 0.4f, 0f, 1.5f, 0f)
        reps.step(now)
        if (reps.shown > before) lastRep = now
        before = reps.shown
        if (reps.takeFinale()) {
          assertEquals(0L, cameAt)
          cameAt = now
          assertEquals(kind.words, RepArt.LABELS[reps.label(now)])
          assertEquals("the count is there still", 1f, reps.strength(now), 0.01f)
        }
      }
      assertEquals(wait * 1_000f, (cameAt - lastRep).toFloat(), 40f)
      assertEquals("and goes away", 0, reps.shown)
      assertTrue(settings.found.value)
    }
  }
}
