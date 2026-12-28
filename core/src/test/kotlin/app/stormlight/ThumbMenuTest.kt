package app.stormlight

import app.stormlight.cinema.ThumbMenu
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class ThumbMenuTest {
  private val thumbs = ThumbMenu()
  private val button = ThumbMenu.Press(0.25f, 0.75f)

  private fun glide(seconds: Float) = (0 until (seconds * 72).toInt()).map { thumbs.scroll(1 / 72f) }

  @Test
  fun `a tap presses once, where the hand pointed`() {
    thumbs.tap(1, 1000, button)
    assertNull(thumbs.due(1100))
    assertEquals(button, thumbs.due(1150))
    assertNull(thumbs.due(1160))
    // Seen twice, it is still one.
    thumbs.tap(1, 1200, button)
    assertNull(thumbs.due(1500))
    thumbs.tap(1, 1600, null)
    assertNull(thumbs.due(2000))
  }

  @Test
  fun `a pinch before, during or just after a tap presses by itself`() {
    thumbs.pinch(0, 1000, true)
    thumbs.tap(0, 1010, button)
    thumbs.pinch(0, 1100, false)
    thumbs.tap(0, 1200, button)
    assertNull(thumbs.due(3000))
    thumbs.tap(0, 4000, button)
    thumbs.pinch(0, 4100, true)
    assertNull(thumbs.due(4200))
    // The other hand's pinch is its own.
    thumbs.tap(1, 4300, button)
    assertNotNull(thumbs.due(4500))
  }

  @Test
  fun `a swipe glides to a stop, and the other way turns it round at once`() {
    thumbs.swipe(-1, 0)
    val steps = glide(1.5f)
    assertEquals(-5f, steps.sum(), 0.001f)
    assertTrue(steps[0] < steps[10] && steps[10] < 0f)
    assertEquals(0f, thumbs.scroll(1f), 0f)
    repeat(9) { thumbs.swipe(1, 0) }
    assertTrue(thumbs.scroll(1 / 72f) > 0f)
    thumbs.swipe(-1, 0)
    assertEquals(-5f, glide(1.5f).sum(), 0.001f)
  }

  @Test
  fun `closing the menu drops both`() {
    thumbs.swipe(1, 0)
    thumbs.tap(0, 1000, button)
    thumbs.stop()
    assertEquals(0f, thumbs.scroll(0.1f), 0f)
    assertNull(thumbs.due(2000))
  }

  @Test
  fun `nothing scrolls while a thumb resizes, or just after`() {
    thumbs.swipe(1, 900)
    thumbs.resizing(1000)
    thumbs.swipe(1, 1500)
    thumbs.tap(0, 1500, button)
    assertEquals(0f, thumbs.scroll(0.1f), 0f)
    assertNull(thumbs.due(3000))
    thumbs.swipe(1, 1900)
    assertTrue(thumbs.scroll(0.1f) > 0f)
  }
}
