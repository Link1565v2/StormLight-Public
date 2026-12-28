package app.stormlight

import app.stormlight.cinema.BarHands
import app.stormlight.cinema.CinemaLayout
import app.stormlight.cinema.PanelMove
import app.stormlight.cinema.PanelSize
import app.stormlight.cinema.PanelSizes
import app.stormlight.cinema.V3
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class PanelMoveTest {
  private val saved = HashMap<String, String?>()
  private val eye = V3(1f, 1.2f, -3f)
  private val offset = V3(0f, -0.05f, 1.75f)

  private fun mover() = PanelMove({ saved[it] }, { key, value -> saved[key] = value })

  private fun way(from: V3, to: V3) = (to - from).let { it * (1 / it.length()) }

  private fun PanelMove.menu(yaw: Float = 0f) = pose(0, eye, CinemaLayout.turn(offset, yaw, 0f), yaw, 0f, 1.95f, 1.22f)

  @Test
  fun `the bar is under its panel and never on it`() {
    val pose = mover().menu()
    val bar = PanelMove.bar(pose, 1.95f, 1.22f)
    assertNotNull(PanelMove.hit(bar, eye, way(eye, bar.centre)))
    assertNull(PanelMove.hit(bar, eye, way(eye, pose.centre + V3(0f, -0.60f, 0f))))
    assertNull(PanelMove.hit(bar, eye, way(eye, pose.centre + V3(0.8f, -0.68f, 0f))))
    assertNull(PanelMove.hit(bar, eye, way(bar.centre, eye)))
    // A pointer's line ends on the bar, just in front, also when it points beside it or right away from it.
    for (at in listOf(bar.centre, bar.centre + V3(1f, -0.4f, 0f), bar.centre + V3(-0.2f, 0.05f, 0f), V3(0f, 1.2f, -5f))) {
      val end = PanelMove.touch(bar, eye, way(eye, at)) - bar.centre
      assertTrue(kotlin.math.abs(end.dot(CinemaLayout.turn(V3(1f, 0f, 0f), bar.yaw, bar.pitch))) <= bar.width / 2)
      assertTrue(kotlin.math.abs(end.dot(CinemaLayout.turn(V3(0f, 1f, 0f), bar.yaw, bar.pitch))) <= bar.height / 2)
      assertTrue(end.dot(CinemaLayout.turn(V3(0f, 0f, 1f), bar.yaw, bar.pitch)) in -0.01f..0f)
    }
  }

  @Test
  fun `a held bar stays under the pointer of a hand beside the viewer`() {
    for (facing in listOf(0f, 40f, -170f)) {
      val move = mover()
      val hand = eye + V3(0.25f, -0.4f, 0.3f)
      val start = PanelMove.bar(move.menu(facing), 1.95f, 1.22f).centre
      move.take(0, eye, start, hand, way(hand, start))
      val goal = eye + CinemaLayout.turn(start - eye, 50f, 0f) + V3(0f, 0.4f, 0f)
      repeat(200) { move.drag(eye, hand, way(hand, goal), 0f, null, 1 / 72f) }
      val pose = move.menu(facing)
      val bar = PanelMove.bar(pose, 1.95f, 1.22f)
      assertNotNull("facing $facing", PanelMove.hit(bar, hand, way(hand, goal)))
      // As far away as before, and still facing the viewer.
      assertEquals(offset.length(), (pose.centre - eye).length(), 0.001f)
      val normal = CinemaLayout.turn(V3(0f, 0f, 1f), pose.yaw, -pose.tilt)
      assertTrue(normal.dot(way(eye, pose.centre)) > 0.995f)
    }
  }

  @Test
  fun `its place is kept, and reset puts it back`() {
    val move = mover()
    val start = PanelMove.bar(move.menu(), 1.95f, 1.22f).centre
    move.take(0, eye, start, eye, way(eye, start))
    repeat(100) { move.drag(eye, eye, way(eye, start + V3(1f, 0.5f, 0f)), 0f, null, 1 / 72f) }
    move.release()
    val left = move.menu().centre
    assertTrue((left - (eye + offset)).length() > 0.5f)
    assertEquals(0f, (mover().menu().centre - left).length(), 0.001f)
    // The player bar didn't move with it.
    assertEquals(0f, (move.pose(1, eye, offset, 0f, 22f, 0.8f, 0.495f).centre - (eye + offset)).length(), 0f)
    move.reset()
    assertEquals(0f, (mover().menu().centre - (eye + offset)).length(), 0.001f)
  }

  @Test
  fun `it can't be pushed out of reach`() {
    val move = mover()
    val start = PanelMove.bar(move.menu(), 1.95f, 1.22f).centre
    move.take(0, eye, start, eye, way(eye, start))
    repeat(500) { move.drag(eye, eye, V3(0f, 1f, 0f), 0.1f, null, 1 / 72f) }
    val at = move.menu().centre - eye
    assertTrue(at.length() <= offset.length() * 1.5f)
    assertTrue(at.z > 0.2f)
  }

  /** Holds the menu's bar for a while, with the stick or a second hand. */
  private fun PanelMove.hold(grow: Float = 0f, apart: (Int) -> Float? = { null }, frames: Int = 400) {
    menu()
    val start = PanelMove.bar(menu(), 1.95f * menu().size, 1.22f * menu().size).centre
    take(0, eye, start, eye, way(eye, start))
    repeat(frames) {
      drag(eye, eye, way(eye, start), grow, apart(it), 1 / 72f)
      step(1 / 72f)
      menu()
    }
    release()
  }

  private fun PanelMove.menuBar() = menu().let { PanelMove.bar(it, 1.95f * it.size, 1.22f * it.size) }

  @Test
  fun `the stick resizes it between limits, about its bar`() {
    val move = mover()
    val before = move.menuBar()
    move.hold(grow = 0.01f)
    val big = move.menu()
    assertTrue("${big.size}", big.size in 1.3f..1.45f)
    // The bar is still where the hand holds it, and as much bigger as the panel is.
    assertEquals(0f, (move.menuBar().centre - before.centre).length(), 0.002f)
    assertEquals(before.width * big.size, move.menuBar().width, 0.001f)
    assertNotNull(PanelMove.hit(move.menuBar(), eye, way(eye, before.centre + V3(before.width * 0.75f * big.size * 0.98f, 0f, 0f))))
    // Never wide enough to fill the view, and no lower than it was.
    assertTrue(1.95f * big.size / (offset.length()) < 1.6f)
    move.hold(grow = -0.01f)
    assertEquals(0.7f, move.menu().size, 0.01f)
    assertEquals(0f, (move.menuBar().centre - before.centre).length(), 0.002f)
    // The player bar is a panel of its own.
    assertEquals(1f, move.pose(1, eye, offset, 0f, 22f, 0.8f, 0.495f).size, 0f)
  }

  @Test
  fun `two hands resize it by how far apart they move, and it stays put`() {
    val move = mover()
    val before = move.menuBar().centre
    move.hold(apart = { 0.4f + 0.1f * (it / 100f).coerceAtMost(1f) })
    assertEquals(1.25f, move.menu().size, 0.01f)
    assertEquals(0f, (move.menuBar().centre - before).length(), 0.002f)
    move.hold(apart = { 0.5f - 0.1f * (it / 100f).coerceAtMost(1f) })
    assertEquals(1f, move.menu().size, 0.01f)
    // The second hand coming and going changes nothing by itself.
    move.hold(apart = { if (it < 100) 0.3f else if (it < 200) null else 0.8f })
    assertEquals(1f, move.menu().size, 0.01f)
  }

  @Test
  fun `its size is kept with its place, and reset with it`() {
    val move = mover()
    move.hold(grow = 0.01f, frames = 20)
    val size = move.menu().size
    assertTrue(size > 1.05f)
    assertEquals(size, mover().menu().size, 0.001f)
    move.reset()
    repeat(200) { move.step(1 / 72f) }
    assertEquals(1f, move.menu().size, 0f)
    assertEquals(1f, mover().menu().size, 0f)
    // As an earlier version kept it, without a size.
    saved["menu_place"] = "10.0,5.0,0.8"
    assertEquals(offset.length() * 0.8f, (mover().menu().centre - eye).length(), 0.001f)
    // One that was pushed away, which nothing can undo by hand now, comes back.
    saved["menu_place"] = "10.0,5.0,1.5"
    assertEquals(offset.length(), (mover().menu().centre - eye).length(), 0.001f)
    assertEquals(1f, mover().menu().size, 0f)
  }

  @Test
  fun `a size picked in Settings is heeded, and shown there`() {
    val move = mover()
    val sizes = PanelSizes()
    sizes.pick(1, 0.8f)
    assertTrue(move.heed(sizes))
    assertEquals(listOf(1f, 0.8f), sizes.asked.value)
    assertFalse(move.heed(sizes))
    sizes.pickUsual()
    move.heed(sizes)
    assertEquals(listOf(1f, 1f), sizes.asked.value)
  }

  @Test
  fun `the usual size is always allowed, and a size without room for it comes back where there is`() {
    for (distance in listOf(0.2f, 1f, 9f)) assertTrue(1f in PanelSize.worn(1.95f, distance))
    for (pixels in listOf(0.2f, 1f, 3f)) assertTrue(1f in PanelSize.windowed(0.99f, 0.99f, pixels))
    val size = PanelSize()
    size.limits = 0.5f..2f
    size.set(1.6f)
    repeat(200) { size.step(1 / 72f) }
    assertEquals(1.6f, size.shown, 0f)
    size.limits = 0.7f..1.2f
    repeat(200) { size.step(1 / 72f) }
    assertEquals(1.2f, size.shown, 0f)
    size.limits = 0.5f..2f
    repeat(200) { size.step(1 / 72f) }
    assertEquals(1.6f, size.shown, 0f)
  }

  @Test
  fun `a second hand joins only once the first is on a bar`() {
    val hands = BarHands<String>()
    var released = 0
    fun frame(left: Boolean, right: Boolean, onBar: String? = null, allowed: Boolean = true) {
      hands.nextFrame()
      for ((hand, pressing) in listOf("left" to left, "right" to right)) {
        hands.follow(hand, pressing, allowed, { hand == onBar }, { released++ })
      }
    }
    // Two pinches at nothing are the screen's.
    frame(true, true)
    assertFalse(hands.owns("left") || hands.owns("right"))
    // Nor does one of them take hold of a bar it comes across, or join the other that does.
    frame(true, false)
    frame(true, true, onBar = "right")
    assertEquals("right", hands.holder)
    frame(true, true, onBar = "left")
    assertNull(hands.helper)
    assertFalse(hands.owns("left"))
    // Pressed afresh, it joins; let go, the panel is still held.
    frame(false, true)
    frame(true, true)
    assertEquals("left", hands.helper)
    frame(false, true)
    assertEquals("right", hands.holder)
    assertNull(hands.helper)
    // With the bar let go first, the other's press still means nothing else until it ends.
    frame(true, true)
    frame(true, false)
    assertEquals(1, released)
    assertTrue(hands.owns("left"))
    frame(false, false)
    assertFalse(hands.owns("left"))
    // Locked hands do neither.
    frame(true, true, onBar = "left", allowed = false)
    assertNull(hands.holder)
  }

  @Test
  fun `a bare hand's pinch that is lost for a moment still holds`() {
    val hands = BarHands<String>()
    var released = 0
    fun frame(now: Long, left: Boolean, right: Boolean, bare: Boolean = true) {
      hands.nextFrame()
      hands.follow("left", left, true, { true }, { released++ }, bare, now)
      hands.follow("right", right, true, { false }, { released++ }, bare, now)
    }
    frame(0, true, false)
    frame(100, false, false)
    assertEquals("left", hands.holder)
    assertTrue(hands.slipping)
    frame(300, true, false)
    assertFalse(hands.slipping)
    // Out of sight altogether is the same.
    hands.keep(listOf("right"), { released++ }, 1000)
    hands.keep(listOf("right"), { released++ }, 1200)
    assertEquals("left", hands.holder)
    frame(1300, true, false)
    // A thumb that slides is a short pinch, which stretches nothing.
    frame(1400, true, true)
    assertNull(hands.stretcher(1400))
    assertEquals("right", hands.stretcher(1700))
    assertEquals(0, released)
    frame(2000, false, false)
    frame(2400, false, false)
    assertNull(hands.holder)
    assertEquals(1, released)
    // A controller's trigger is never lost: it lets go at once.
    frame(3000, true, false, bare = false)
    frame(3010, false, false, bare = false)
    assertNull(hands.holder)
  }
}
