package app.stormlight

import app.stormlight.cinema.FingerHold
import app.stormlight.cinema.FingerHold.Result
import app.stormlight.cinema.MiddlePinch
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class FingerHoldTest {
  private val hold = FingerHold { 2_000 }
  private var now = 50_000L

  /** What came of [ms] of a hand like this, at about 72 frames a second. */
  private fun run(pinched: Boolean?, ms: Long): List<Result> {
    val end = now + ms
    val out = ArrayList<Result>()
    while (now < end) {
      now += 14
      hold.update(pinched, now).takeIf { it != Result.None }?.let(out::add)
    }
    return out
  }

  @Test
  fun `a short pinch is a tap, once let go`() {
    assertEquals(emptyList<Result>(), run(true, 200))
    assertNull(hold.progress)
    assertEquals(listOf(Result.Tap), run(false, 500))
    assertEquals(emptyList<Result>(), run(false, 2_000))
  }

  @Test
  fun `a long one counts once, and letting go does nothing more`() {
    assertEquals(emptyList<Result>(), run(true, 1_900))
    assertEquals(listOf(Result.Held), run(true, 300))
    assertNull(hold.progress)
    assertEquals(emptyList<Result>(), run(true, 5_000))
    assertEquals(emptyList<Result>(), run(false, 500))
    // And again, to unlock.
    assertEquals(listOf(Result.Held), run(true, 2_100))
  }

  @Test
  fun `hands lock after one second and unlock after two`() {
    var locked = false
    val lock = FingerHold { FingerHold.lockMs(locked) }
    fun held(from: Long) = (0L..4_000L step 10).first { lock.update(true, from + it) == Result.Held }
    assertEquals(1_000f, held(now).toFloat(), 20f)
    locked = true
    // Still held after it locked: that is no start of unlocking.
    assertTrue((0L..5_000L step 10).all { lock.update(true, now + 1_100 + it) == Result.None })
    (0L..200L step 10).forEach { lock.update(false, now + 6_200 + it) }
    assertEquals(2_000f, held(now + 6_500).toFloat(), 20f)
  }

  @Test
  fun `letting go part way does nothing, and the next one starts afresh`() {
    assertEquals(emptyList<Result>(), run(true, 1_500))
    assertEquals(0.75f, hold.progress!!, 0.02f)
    assertEquals(emptyList<Result>(), run(false, 300))
    assertNull(hold.progress)
    assertEquals(emptyList<Result>(), run(true, 1_900))
  }

  @Test
  fun `a brief dropout neither ends a hold nor counts towards it`() {
    for (gap in listOf(null to 400L, false to 60L)) {
      hold.reset()
      assertEquals(emptyList<Result>(), run(true, 1_000))
      assertEquals(emptyList<Result>(), run(gap.first, gap.second))
      assertNotNull(hold.progress)
      assertEquals(emptyList<Result>(), run(true, 900))
      assertEquals(listOf(Result.Held), run(true, 250))
    }
  }

  @Test
  fun `a hand lost for good is neither a tap nor a hold`() {
    run(true, 300)
    assertEquals(emptyList<Result>(), run(null, 2_000))
    assertEquals(emptyList<Result>(), run(false, 500))
    // A long wait between two frames is no holding.
    run(true, 300)
    now += 10_000
    assertEquals(Result.None, hold.update(true, now))
  }

  @Test
  fun `a pinch spent on something else is no tap and no hold`() {
    run(true, 200)
    hold.spend()
    assertEquals(emptyList<Result>(), run(true, 3_000) + run(false, 500))
    assertEquals(listOf(Result.Tap), run(true, 200) + run(false, 200))
  }

  @Test
  fun `only the middle finger is a middle-finger pinch`() {
    val far = 0.07f
    fun pinch(index: Float, middle: Float, ring: Float, little: Float, seen: Boolean = false) =
        MiddlePinch().update(index, middle, ring, little, seen)
    assertTrue(pinch(0.04f, 0.012f, 0.04f, far))
    assertFalse("index", pinch(0.01f, 0.03f, far, far))
    assertFalse("ring", pinch(far, 0.03f, 0.01f, 0.04f))
    assertFalse("little", pinch(far, 0.05f, 0.03f, 0.01f))
    // The middle fingertip comes along with its neighbours, near enough to count by itself.
    assertFalse("index, with the middle one along", pinch(0.01f, 0.02f, 0.04f, far))
    assertFalse("ring, with the middle one along", pinch(far, 0.02f, 0.01f, 0.03f))
    assertFalse("ring, though the headset says middle", pinch(far, 0.02f, 0.01f, 0.03f, seen = true))
    assertTrue("half hidden, but the headset sees it", pinch(0.06f, 0.03f, 0.05f, far, seen = true))
    assertFalse("open", pinch(far, 0.04f, far, far))
  }

  @Test
  fun `a pinch doesn't flutter at its edge`() {
    val pinch = MiddlePinch()
    assertFalse(pinch.update(0.06f, 0.03f, 0.06f, 0.07f))
    assertTrue(pinch.update(0.06f, 0.02f, 0.06f, 0.07f))
    assertTrue(pinch.update(0.06f, 0.03f, 0.06f, 0.07f))
    assertTrue(pinch.update(0.02f, 0.021f, 0.06f, 0.07f))
    assertFalse(pinch.update(0.06f, 0.04f, 0.06f, 0.07f))
  }
}
