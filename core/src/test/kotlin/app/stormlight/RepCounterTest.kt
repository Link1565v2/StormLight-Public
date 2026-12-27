package app.stormlight

import app.stormlight.cinema.FistShape
import app.stormlight.cinema.RepArt
import app.stormlight.cinema.RepCounter
import app.stormlight.cinema.RepSettings
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.sin
import kotlin.random.Random
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class RepCounterTest {
  private val reps = RepCounter(RepSettings().also { it.hide(false) })
  private var now = 80_000L

  /** A hand, by how it is and where, in metres from a head at 1.2. */
  private class At(val y: Float, val x: Float = 0.2f, val z: Float = 0.3f, val fist: Boolean? = true, val busy: Boolean = false)

  /** [seconds] at 72 frames a second. */
  private fun run(seconds: Float, head: (Float) -> Float = { 0f }, left: ((Float) -> At)? = null, right: (Float) -> At) {
    val start = now
    while (now - start < seconds * 1000) {
      val t = (now - start) / 1000f
      for ((i, hand) in listOf(left, right).withIndex()) {
        val at = hand?.invoke(t) ?: At(0f, fist = null)
        reps.hand(i, now, at.fist, at.busy, at.x, 1.2f + at.y, at.z, 0f, 1.2f + head(t), 0f)
      }
      reps.step(now)
      now += 14
    }
  }

  /** Up from the bottom and down again every [period] seconds. */
  private fun pump(t: Float, period: Float, travel: Float = 0.3f) = -0.4f + travel * (0.5f - 0.5f * cos(2 * PI.toFloat() * t / period))

  private fun rest(seconds: Float) = run(seconds) { At(-0.5f, fist = false) }

  @Test fun countsQuickAndSlowerReps() {
    for (period in listOf(0.3f, 0.5f, 0.8f, 1.2f, 1.4f)) {
      run(period * 8) { At(pump(it, period)) }
      assertEquals("every $period s", 8, reps.shown)
      rest(8f)
    }
  }

  @Test fun countsShortAndVeryQuickReps() {
    for (travel in listOf(0.08f, 0.12f, 0.2f)) for (period in listOf(0.17f, 0.2f, 0.25f, 0.4f, 0.8f)) {
      run(period * 20) { At(pump(it, period, travel)) }
      assertTrue("$travel m every $period s: ${reps.shown}", reps.shown in 19..20)
      rest(8f)
    }
  }

  @Test fun showsOnlyFromTheThirdAndThenAllOfThem() {
    run(1.2f) { At(pump(it, 0.6f)) }
    assertEquals(0, reps.shown)
    run(0.6f) { At(pump(it, 0.6f)) }
    assertEquals(3, reps.shown)
  }

  @Test fun tooSlowIsNoExercise() {
    run(15f) { At(pump(it, 2.5f)) }
    assertEquals(0, reps.shown)
  }

  @Test fun smallMovesDoNotCount() {
    val shake = Random(3)
    run(10f) { At(pump(it, 0.5f, travel = 0.04f) + shake.nextFloat() * 0.01f) }
    assertEquals(0, reps.shown)
  }

  @Test fun aTrembleDoesNotCountTwice() {
    val shake = Random(4)
    run(6f) { At(pump(it, 0.75f) + shake.nextFloat() * 0.03f) }
    assertEquals(8, reps.shown)
  }

  @Test fun wavingDoesNotCount() {
    // A fist that swings from side to side rises in the middle.
    run(10f) { t ->
      val angle = 0.7f * sin(2 * PI.toFloat() * t / 0.8f)
      At(-0.5f + 0.5f * cos(angle), x = 0.6f * sin(angle))
    }
    run(10f) { At(pump(it, 0.6f, travel = 0.2f), x = 0.6f * cos(2 * PI.toFloat() * it / 1.2f)) }
    assertEquals(0, reps.shown)
  }

  @Test fun anOpenHandDoesNotCount() {
    run(6f) { At(pump(it, 0.6f), fist = false) }
    assertEquals(0, reps.shown)
    assertFalse(reps.owns(1, now))
  }

  @Test fun noddingAndBouncingDoNotCount() {
    // The head moves and the fist rests, then both go up and down together.
    run(6f, head = { pump(it, 0.6f, travel = 0.2f) }) { At(-0.5f) }
    assertEquals(0, reps.shown)
    run(6f, head = { pump(it, 0.6f) }) { At(-0.5f + pump(it, 0.6f)) }
    assertEquals(0, reps.shown)
  }

  @Test fun reachingOutDoesNotCount() {
    run(1f) { At(-0.5f + 0.5f * it, z = 0.2f + 0.4f * it) }
    run(2f) { At(0f, z = 0.6f, fist = false) }
    run(1f) { At(-0.5f * it, z = 0.6f - 0.4f * it) }
    assertEquals(0, reps.shown)
  }

  @Test fun aBusyHandDoesNotCount() {
    run(6f) { At(pump(it, 0.6f), busy = true) }
    assertEquals(0, reps.shown)
    assertFalse(reps.owns(1, now))
  }

  @Test fun aBlurredHandCarriesOn() {
    // Lost for 100 ms in the quickest part, both ways, and taken for open once in a while.
    run(6f) { t ->
      val part = (t % 0.6f) / 0.6f
      At(pump(t, 0.6f), fist = if (part in 0.2f..0.36f) null else if (part in 0.7f..0.8f) false else true)
    }
    assertEquals(10, reps.shown)
  }

  @Test fun aHandThatIsLostForLongStartsAgain() {
    // Seen only for the way up, each time.
    run(8f) { t -> At(pump(t, 1f), fist = if (t % 1f < 0.45f) true else null) }
    assertEquals(0, reps.shown)
  }

  @Test fun aJumpOfTheTrackingIsNoRep() {
    run(6f) { At(if ((it * 5).toInt() % 2 == 0 && it % 0.2f < 0.05f) 0.3f else -0.4f) }
    assertEquals(0, reps.shown)
  }

  @Test fun bothHandsTogetherAreOneRep() {
    run(6f, left = { At(pump(it - 0.05f, 0.6f), x = -0.2f) }) { At(pump(it, 0.6f)) }
    assertEquals(10, reps.shown)
    rest(8f)
    // The lead changes hands on the way.
    run(6f, left = { At(pump(it + 0.06f * sin(it * 2), 0.6f), x = -0.2f) }) { At(pump(it, 0.6f)) }
    assertTrue("${reps.shown}", reps.shown in 9..10)
  }

  @Test fun armsThatTakeTurnsCountEach() {
    run(6.2f, left = { At(pump(maxOf(0f, it - 0.4f), 0.8f), x = -0.2f) }) { At(pump(it, 0.8f)) }
    assertTrue("${reps.shown}", reps.shown in 14..15)
  }

  @Test fun goesAwayAndStartsAgain() {
    run(3f) { At(pump(it, 0.6f)) }
    assertEquals(5, reps.shown)
    rest(2.5f)
    assertEquals(5, reps.shown)
    assertEquals(RepArt.FINALE, reps.label(now))
    assertTrue("the finale comes", reps.takeFinale())
    assertFalse("only once", reps.takeFinale())
    assertEquals(1f, reps.strength(now), 0.01f)
    // Going on in time adds to it.
    run(0.6f) { At(pump(it, 0.6f)) }
    assertEquals(6, reps.shown)
    assertEquals(0, reps.label(now))
    assertFalse(reps.takeFinale())
    rest(8f)
    assertEquals(0, reps.shown)
    run(1.2f) { At(pump(it, 0.6f)) }
    assertEquals(0, reps.shown)
  }

  @Test fun noFinaleWithoutACount() {
    run(1.2f) { At(pump(it, 0.6f)) }
    rest(4f)
    assertFalse(reps.takeFinale())
  }

  @Test fun handsMeanNothingElseMeanwhile() {
    run(0.3f) { At(pump(it, 0.6f)) }
    assertTrue(reps.moves(1, now))
    assertFalse("one quick move is no exercise yet", reps.owns(1, now))
    run(0.3f) { At(pump(it + 0.3f, 0.6f)) }
    assertTrue(reps.owns(1, now))
    assertFalse(reps.owns(0, now))
    run(3f) { At(pump(it, 0.6f)) }
    assertTrue(reps.owns(1, now))
    rest(1f)
    assertFalse(reps.owns(1, now))
  }

  @Test fun saysSomethingAtMilestones() {
    run(5.9f) { At(pump(it, 0.6f)) }
    assertEquals(10, reps.shown)
    assertEquals(1, reps.label(now))
    run(3f) { At(pump(it, 0.6f)) }
    assertEquals(0, reps.label(now))
    assertEquals(listOf(10, 25, 50, 100, 200), (1..200).filter { RepArt.milestone(it) != 0 })
  }

  // ---- The fist ----

  /** A hand whose fingertips are this many times as far from the wrist as their knuckles. */
  private fun hand(index: Float, others: Float) = FloatArray(FistShape.JOINTS * FistShape.STRIDE).also {
    for ((finger, curl) in listOf(7 to index, 12 to others, 17 to others, 22 to others)) {
      it[finger * 4 + 1] = 0.09f
      it[(finger + 3) * 4 + 1] = 0.09f * curl
    }
  }

  @Test fun tellsAFistFromOtherHands() {
    val fist = hand(0.7f, 0.7f)
    assertTrue(FistShape().update(fist, false, now))
    assertFalse("open", FistShape().update(hand(1.9f, 2f), false, now))
    assertFalse("pointing", FistShape().update(hand(1.9f, 0.7f), false, now))
    assertFalse("pinching", FistShape().update(hand(1.15f, 1.6f), true, now))
    assertFalse("pinching, other fingers curled", FistShape().update(hand(1.12f, 0.8f), true, now))
  }

  @Test fun aFistThatLooksLikeAPinchIsStillAFist() {
    assertTrue(FistShape().update(hand(0.7f, 0.7f), true, now))
    // But a pinch that closes later is still that pinch, until it is let go.
    val shape = FistShape()
    repeat(40) { shape.update(hand(1.15f, 1.5f), true, now); now += 14 }
    assertFalse(shape.update(hand(0.8f, 0.8f), true, now))
    assertTrue(shape.update(hand(0.8f, 0.8f), false, now + 14))
  }

  // ---- The look ----

  @Test fun everyNumberAndLabelHasAShape() {
    assertEquals(10, RepArt.digits.size)
    assertEquals(RepArt.LABELS.size, RepArt.labels.size)
    for (shape in RepArt.digits) {
      assertTrue(shape.isNotEmpty() && shape.size % 6 == 0)
      assertTrue(shape.all { it.isFinite() && it in -0.75f..0.75f })
    }
    for (shape in RepArt.labels) assertTrue(shape.isNotEmpty() && shape.all { it.isFinite() && it in -3.5f..3.5f })
    // Each letter was drawn, not skipped.
    RepArt.LABELS.zip(RepArt.labels).forEach { (text, shape) -> assertTrue(text, shape.size / 12 >= text.count { it != ' ' }) }
  }
}
