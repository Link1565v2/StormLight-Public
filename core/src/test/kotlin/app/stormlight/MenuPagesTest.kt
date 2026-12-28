package app.stormlight

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class MenuPagesTest {
  private val pages = MenuPages()

  private fun open() = pages.state.value.open

  @Test
  fun `every page goes back to the one it was opened from`() {
    for (page in SidePage.entries - SidePage.Settings) {
      pages.choose(SidePage.Settings)
      pages.enter(page)
      // (a second press of the same row, before the page has changed)
      pages.enter(page)
      assertEquals(page, pages.state.value.page)
      assertTrue(pages.back())
      assertEquals(listOf(SidePage.Settings), open())
      assertTrue(pages.back())
      assertFalse(pages.back())
    }
  }

  @Test
  fun `the menu's own list starts again from the page pressed`() {
    pages.choose(SidePage.Settings)
    pages.enter(SidePage.Sound)
    pages.choose(SidePage.Settings)
    assertEquals(listOf(SidePage.Settings), open())
    pages.choose(SidePage.Settings)
    assertEquals(emptyList<SidePage>(), open())
    // Files has a row of its own: from there it isn't Settings' page.
    pages.choose(SidePage.Settings)
    pages.choose(SidePage.Files)
    pages.back()
    assertEquals(emptyList<SidePage>(), open())
  }

  @Test
  fun `the places go over any page and back to it`() {
    pages.choose(SidePage.Settings)
    pages.enter(SidePage.Sound)
    pages.choose(SidePage.Cinema)
    assertTrue(pages.state.value.inSettings)
    pages.choose(SidePage.Cinema)
    assertEquals(listOf(SidePage.Settings, SidePage.Sound), open())
    // Closed by two things at once, it goes back once.
    pages.choose(SidePage.Cinema)
    pages.close(SidePage.Cinema)
    pages.close(SidePage.Cinema)
    assertEquals(listOf(SidePage.Settings, SidePage.Sound), open())
  }
}
