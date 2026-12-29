package app.stormlight

import app.stormlight.cinema.RepCounter
import app.stormlight.cinema.RepSettings
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.sin
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/** Reps with a controller in the hand, which has no fingers to tell a fist by. */
class ControllerRepsTest {
  private val settings = RepSettings().also { it.hide(false) }
  private val reps = RepCounter(settings)
  private var now = 50_000L

  private class At(val x: Float, val y: Float, val z: Float = 0.3f, val busy: Boolean = false)

  /** [seconds] at [rate] frames a second, with the head at 1.2 and the controllers given beside it. */
  private fun run(seconds: Float, rate: Int = 72, head: (Float) -> Float = { 0f }, left: ((Float) -> At)? = null, right: ((Float) -> At)?) {
    val frames = (seconds * rate).toInt()
    val from = now
    for (frame in 0 until frames) {
      now = from + frame * 1000L / rate
      val t = frame / rate.toFloat()
      for ((i, hand) in listOf(left, right).withIndex()) {
        val at = hand?.invoke(t)
        if (at == null) reps.hand(i, now, null, false, 0f, 0f, 0f, 0f, 0f, 0f)
        else reps.controller(i, now, at.busy, at.x, 1.2f + at.y, at.z, 0f, 1.2f + head(t), 0f)
      }
      reps.step(now)
    }
    now = from + (seconds * 1000).toLong()
  }

  private fun pump(t: Float, period: Float, travel: Float) = -0.4f + travel * (0.5f - 0.5f * cos(2 * PI.toFloat() * t / period))

  @Test fun eachHandCountsAtEveryHeadsetsRate() {
    for (rate in listOf(72, 90, 120, 144)) for (travel in listOf(0.1f, 0.3f)) for (period in listOf(0.2f, 0.5f, 1.1f)) {
      run(period * 10, rate) { At(0.2f, pump(it, period, travel)) }
      assertTrue("right, $rate, $travel m every $period s: ${reps.shown}", reps.shown in 9..10)
      run(8f, rate) { At(0.2f, -0.4f) }
      assertEquals(0, reps.shown)
      run(period * 10, rate, left = { At(-0.2f, pump(it, period, travel)) }, right = null)
      assertTrue("left, $rate, $travel m every $period s: ${reps.shown}", reps.shown in 9..10)
      run(8f, rate, left = { At(-0.2f, -0.4f) }, right = null)
    }
  }

  @Test fun bothTogetherAreOneRep() {
    run(5f, left = { At(-0.2f, pump(it, 0.5f, 0.25f)) }) { At(0.2f, pump(it, 0.5f, 0.25f)) }
    assertTrue("${reps.shown}", reps.shown in 9..10)
  }

  @Test fun theFinaleComesWhenItStops() {
    run(3f) { At(0.2f, pump(it, 0.5f, 0.25f)) }
    assertTrue(!reps.takeFinale())
    run(RepSettings.USUAL + 0.5f) { At(0.2f, -0.4f) }
    assertTrue(reps.takeFinale())
    assertTrue(settings.found.value)
  }

  @Test fun oneThatHoldsOrMovesSomethingDoesNotCount() {
    run(5f) { At(0.2f, pump(it, 0.5f, 0.3f), busy = true) }
    assertEquals(0, reps.shown)
  }

  @Test fun pointingAndRestingDoNotCount() {
    // Held still, by a hand that shakes a little.
    run(10f) { At(0.2f + 0.004f * sin(it * 50), -0.4f + 0.006f * sin(it * 40)) }
    assertEquals("still", 0, reps.shown)
    // From side to side over a menu.
    run(10f) { At(0.25f * sin(it * 6), -0.3f + 0.03f * sin(it * 12)) }
    assertEquals("sideways", 0, reps.shown)
    // In a lap, while the viewer nods.
    run(10f, head = { 0.05f * sin(it * 8) }) { At(0.2f, -0.6f) }
    assertEquals("nodding", 0, reps.shown)
    // Up to point at something, and down again after a while.
    run(24f) { At(0.2f, if (abs(it % 8 - 4) < 2) -0.2f else -0.6f) }
    assertEquals("raised now and then", 0, reps.shown)
  }

  @Test fun carriesOnFromAFistToAController() {
    val start = now
    while (now - start < 2_500) {
      now += 14
      reps.hand(1, now, true, false, 0.2f, 1.2f + pump((now - start) / 1000f, 0.5f, 0.25f), 0.3f, 0f, 1.2f, 0f)
      reps.step(now)
    }
    val before = reps.shown
    assertTrue("$before", before >= 4)
    run(2.5f) { At(0.2f, pump(it, 0.5f, 0.25f)) }
    assertTrue("$before, then ${reps.shown}", reps.shown >= before + 4)
  }
}
