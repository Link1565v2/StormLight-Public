package app.stormlight

import app.stormlight.cinema.FistShape
import app.stormlight.cinema.RepCounter
import app.stormlight.cinema.RepSettings
import app.stormlight.cinema.V3
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.sin
import kotlin.random.Random
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/** Reps with something like a ball between both hands. */
class BallRepsTest {
  private val reps = RepCounter(RepSettings().also { it.hide(false) })
  private var now = 80_000L
  private val fists = List(2) { FistShape() }
  private val shake = Random(6)

  /** Where the middle of the ball is, how big it is, and how the hands are. */
  private class Ball(
      val y: Float, val gap: Float = 0.24f, val left: Float = 0f, val curve: Float = 0.03f, val outward: Boolean = false,
      val palmsDown: Boolean = false, val pinching: Boolean = false, val busy: Boolean = false, val seen: Boolean = true, val under: Boolean = false,
  )

  private fun joints(side: Int, ball: Ball) = FloatArray(FistShape.JOINTS * FistShape.STRIDE).also { out ->
    val way = if (side == 0) 1f else -1f // to the other hand
    fun put(joint: Int, across: Float, up: Float, ahead: Float) {
      // (With one hand under the ball and the other on top, what was across is up.)
      val x = -way * ball.gap / 2 + across * way
      val at = if (ball.under) V3(up, x, ahead) else V3(x, up, ahead)
      val noise = { (shake.nextFloat() - 0.5f) * 0.006f }
      out[joint * 4] = at.x + noise()
      out[joint * 4 + 1] = 1.2f + ball.y + at.y + (if (side == 0) ball.left else 0f) + noise()
      out[joint * 4 + 2] = 0.35f + at.z + noise()
    }
    val curve = if (ball.outward) -ball.curve else ball.curve
    put(0, 0f, 0f, 0f)
    put(1, 0f, 0f, -0.08f)
    listOf(7, 12, 17, 22).forEachIndexed { i, knuckle ->
      val beside = 0.035f - i * 0.023f
      if (ball.palmsDown) {
        put(knuckle, beside, 0f, 0.02f)
        put(knuckle + 3, beside, -ball.curve, 0.09f)
      } else {
        put(knuckle, 0f, beside, 0.02f)
        put(knuckle + 3, curve, beside, 0.09f)
      }
    }
  }

  /** [seconds] at 72 frames a second, as both headset versions call it. */
  private fun run(seconds: Float, order: List<Int> = listOf(0, 1), at: (Float) -> Ball) {
    val start = now
    while (now - start < seconds * 1000) {
      val ball = at((now - start) / 1000f)
      for (side in order) {
        if (!ball.seen) {
          reps.hand(side, now, null, false, 0f, 0f, 0f, 0f, 0f, 0f)
          continue
        }
        val joints = joints(side, ball)
        reps.hand(side, now, fists[side].update(joints, ball.pinching, now), ball.pinching, ball.busy, joints, 0f, 1.5f, 0f)
      }
      reps.step(now)
      now += 14
    }
  }

  private fun pump(t: Float, period: Float, travel: Float = 0.2f) = -0.3f + travel * (0.5f - 0.5f * cos(2 * PI.toFloat() * t / period))

  private fun rest() = run(8f) { Ball(-0.3f, seen = false) }

  @Test fun countsBallsOfAllSizes() {
    for (gap in listOf(0.1f, 0.24f, 0.45f)) for (period in listOf(0.25f, 0.5f, 1f)) for (order in listOf(listOf(0, 1), listOf(1, 0))) {
      run(0.3f, order) { Ball(-0.3f, gap) }
      run(period * 10, order) { Ball(pump(it, period), gap) }
      assertTrue("$gap m every $period s: ${reps.shown}", reps.shown in 9..10)
      rest()
      assertEquals(0, reps.shown)
    }
  }

  @Test fun countsShortOnesAndOneHandUnderTheBall() {
    run(0.3f) { Ball(-0.3f) }
    run(4f) { Ball(pump(it, 0.4f, travel = 0.09f)) }
    assertTrue("${reps.shown}", reps.shown in 9..10)
    rest()
    run(0.3f) { Ball(-0.3f, under = true) }
    run(4f) { Ball(pump(it, 0.4f), under = true) }
    assertTrue("${reps.shown}", reps.shown in 9..10)
  }

  @Test fun bothHandsMeanNothingElseMeanwhile() {
    run(3f) { Ball(pump(it, 0.6f)) }
    assertTrue(reps.owns(0, now) && reps.owns(1, now))
    // What looks like a pinch now is only the grip on the ball.
    run(1.2f) { Ball(pump(it, 0.6f), pinching = it in 0.3f..0.6f) }
    assertTrue("${reps.shown}", reps.shown in 6..7)
    rest()
    assertFalse(reps.owns(0, now) || reps.owns(1, now))
  }

  @Test fun aMomentOutOfSightDoesNotEndIt() {
    run(6f) { Ball(pump(it, 0.6f), seen = it % 0.6f !in 0.12f..0.22f) }
    assertTrue("${reps.shown}", reps.shown in 9..10)
  }

  private fun counts(what: String, at: (Float) -> Ball) {
    run(8f, at = at)
    assertEquals(what, 0, reps.shown)
    assertFalse(what, reps.owns(0, now) || reps.owns(1, now))
    rest()
  }

  @Test fun otherHandsDoNotCount() {
    counts("not moving") { Ball(-0.3f) }
    counts("slow") { Ball(pump(it, 3f)) }
    counts("clapping") { Ball(pump(it, 0.6f), gap = 0.2f + 0.15f * sin(2 * PI.toFloat() * it / 0.6f)) }
    counts("taking turns") { Ball(pump(it, 0.6f), left = -2 * 0.2f * (0.5f - 0.5f * cos(2 * PI.toFloat() * it / 0.6f))) }
    counts("palms outwards") { Ball(pump(it, 0.6f), outward = true) }
    counts("palms down, as on a drum") { Ball(pump(it, 0.6f), palmsDown = true) }
    counts("flat hands") { Ball(pump(it, 0.6f), curve = 0f) }
    counts("too far apart") { Ball(pump(it, 0.6f), gap = 0.8f) }
    counts("pinching, to stretch the screen") { Ball(pump(it, 0.6f), pinching = true) }
    counts("holding something else") { Ball(pump(it, 0.6f), busy = true) }
  }
}
