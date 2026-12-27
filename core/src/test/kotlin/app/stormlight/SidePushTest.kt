package app.stormlight

import app.stormlight.cinema.SidePush
import app.stormlight.cinema.SidePush.Does
import org.junit.Assert.assertEquals
import org.junit.Test

class SidePushTest {
  private val stick = SidePush()

  /** What a push held for two seconds does, by the frame. */
  private fun hold(barOpen: Boolean, from: Long = 0L) = (0L until 2000L step 10).map { stick.push(1, barOpen, from + it) }

  @Test
  fun `it turns with the bar away and skips with it open`() {
    assertEquals(Does.Turn, stick.push(-1, false, 0))
    assertEquals(Does.Nothing, stick.push(0, false, 10))
    assertEquals(Does.Skip, stick.push(-1, true, 20))
    // The other way at once is a push of its own.
    assertEquals(Does.Skip, stick.push(1, true, 30))
  }

  @Test
  fun `held, it repeats, and skips more slowly than it turns`() {
    // At once, after 450 ms, then every 250 ms.
    assertEquals(8, hold(barOpen = false).count { it == Does.Turn })
    stick.push(0, true, 2000)
    val skips = hold(barOpen = true, from = 3000)
    // At once, after 450 ms, then every 400 ms.
    assertEquals(5, skips.count { it == Does.Skip })
    assertEquals(0, skips.count { it == Does.Turn })
  }

  @Test
  fun `the bar coming or going under a held push changes nothing until it is let go`() {
    stick.push(1, false, 0)
    assertEquals(0, hold(barOpen = true, from = 1000).count { it == Does.Skip })
    stick.push(0, true, 4000)
    assertEquals(Does.Skip, stick.push(1, true, 4010))
    assertEquals(Does.Nothing, stick.push(1, false, 6000))
  }
}
