package app.stormlight

import app.stormlight.cinema.PadButton
import app.stormlight.cinema.PadMap
import app.stormlight.cinema.PanelMove
import app.stormlight.scene.Board
import app.stormlight.scene.HandInput
import app.stormlight.scene.PanelBars
import app.stormlight.scene.Ray
import org.joml.Vector3f
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertSame
import org.junit.Assert.assertTrue
import org.junit.Test

class PanelBarsTest {
  private val eye = Vector3f(0f, 1.2f, 0f)
  private val from = Vector3f(0.2f, 0.9f, 0.3f)
  private val usual = Board(Vector3f(0f, 1.15f, 1.75f), 1.95f, 1.22f)
  private val bars = PanelBars(PanelMove({ null }, { _, _ -> })) { now }
  private var now = 0L
  private val hands = listOf(HandInput(0), HandInput(1))
  private val hand = hands[1]
  private var menu: Board? = null

  /** One frame: the hand points at [at] with [buttons] held. */
  private fun frame(at: Vector3f, buttons: Int, locked: Boolean = false) {
    now += 14
    menu = bars.place(0, usual, eye)
    bars.place(1, null, eye)
    hand.ray = Ray(Vector3f(from), Vector3f(at).sub(from).normalize())
    hand.hold(buttons, PadMap())
    bars.hands(hands, 1 / 72f, locked)
  }

  private fun bar() = bars.shown.single().first.centre.let { Vector3f(it.x, it.y, it.z) }

  private fun drags(button: Int) {
    frame(eye, 0)
    val start = bar()
    frame(start, button)
    assertSame(hand, bars.hand)
    // Nothing else in the app sees the press.
    assertFalse(hand.select || hand.selectPressed || hand.grip)
    val goal = Vector3f(0.9f, 1f, 1.4f)
    repeat(100) { frame(goal, button) }
    // (A bare hand's pinch may only be out of sight for a moment.)
    repeat(if (hand.bare) 30 else 1) { frame(goal, 0) }
    assertNull(bars.hand)
    assertTrue("moved to ${menu!!.centre}", menu!!.centre.x > 0.7f)
    assertEquals(usual.centre.distance(eye), menu!!.centre.distance(eye), 0.001f)
  }

  @Test
  fun `the line of a hand that holds a bar ends on it, however far the hand has run ahead`() {
    frame(eye, 0)
    assertNull(bars.line(hand))
    val start = bar()
    frame(start, PadButton.Trigger.bit)
    frame(Vector3f(0.9f, 1f, 1.4f), PadButton.Trigger.bit)
    val held = bars.shown.single().first
    assertNull("still on its way", bars.at(hand.ray!!))
    val (ray, length) = bars.line(hand)!!
    assertSame(hand.ray!!.origin, ray.origin)
    assertTrue(ray.at(length).distance(bar()) <= held.width / 2 + 0.01f)
  }

  @Test fun `the trigger drags it`() = drags(PadButton.Trigger.bit)

  @Test fun `the grip drags it`() = drags(PadButton.Grip.bit)

  @Test
  fun `a pinch drags it, but not with the hands locked`() {
    hand.bare = true
    frame(eye, 0)
    frame(bar(), PadButton.Trigger.bit, locked = true)
    assertNull(bars.hand)
    frame(bar(), 0)
    drags(PadButton.Trigger.bit)
  }

  @Test
  fun `a press that starts elsewhere doesn't take hold of it`() {
    frame(usual.centre, PadButton.Trigger.bit)
    assertTrue(hand.select)
    frame(bar(), PadButton.Trigger.bit)
    assertNull(bars.hand)
    assertTrue(hand.select)
  }

  @Test
  fun `the stick resizes a held panel, and nothing else sees it`() {
    frame(eye, 0)
    frame(bar(), PadButton.Trigger.bit)
    val start = bar()
    repeat(200) {
      hand.y = -1f
      hands[0].x = 1f
      frame(start, PadButton.Trigger.bit)
      assertEquals(0f, hand.y, 0f)
      assertEquals(0f, hands[0].x, 0f)
    }
    // (Where it is points and clicks go by the same board, so they fit its new size.)
    assertTrue("${menu!!.width}", menu!!.width > usual.width * 1.3f)
    assertEquals(0f, bar().distance(start), 0.01f)
    assertEquals(menu!!.width * 0.2f, bars.shown.single().first.width, 0.001f)
    assertTrue(menu!!.hit(Ray(eye, menu!!.point(0.02f, 0.02f).sub(eye).normalize()))!!.inside)
  }

  @Test
  fun `a second pinch resizes a held panel, and is no pinch to anything else`() {
    val other = hands[0]
    fun both(apart: Float, buttons: Int, held: Int = PadButton.Trigger.bit) {
      other.ray = Ray(Vector3f(from.x - apart, from.y, from.z), Vector3f(0f, 0f, 1f))
      other.hold(buttons, PadMap())
      other.swiped = HandInput.LEFT
      frame(bar(), held)
    }
    for (one in hands) one.bare = true
    frame(eye, 0)
    both(0.4f, 0)
    // (A short pinch could be a thumb that slides.)
    repeat(20) { both(0.4f, PadButton.Trigger.bit) }
    repeat(100) {
      both(0.5f, PadButton.Trigger.bit)
      assertFalse(other.select || other.selectPressed)
      assertEquals(0, other.swiped)
    }
    assertEquals(usual.width * 1.25f, menu!!.width, 0.02f)
    // The first lets go: the second's pinch is still spoken for.
    repeat(30) { both(0.5f, PadButton.Trigger.bit, held = 0) }
    assertNull(bars.hand)
    assertFalse(other.select)
    both(0.9f, 0, held = 0)
    both(0.9f, PadButton.Trigger.bit, held = 0)
    assertTrue(other.select)
  }

  @Test
  fun `the other thumb's swipes resize a held panel, and the holding one's don't`() {
    val other = hands[0]
    for (one in hands) one.bare = true
    fun swipe(one: HandInput, way: Int, held: Int = PadButton.Trigger.bit) {
      one.swiped = way
      frame(bar(), held)
      assertEquals(if (held == 0) way else 0, one.swiped)
      one.swiped = 0
      repeat(100) { frame(bar(), held) }
    }
    frame(eye, 0)
    swipe(other, HandInput.FORWARD, held = 0)
    assertEquals(usual.width, menu!!.width, 0.001f)
    frame(bar(), PadButton.Trigger.bit)
    swipe(hand, HandInput.FORWARD)
    swipe(other, HandInput.LEFT)
    assertEquals(usual.width, menu!!.width, 0.001f)
    swipe(other, HandInput.FORWARD)
    assertEquals(usual.width / 1.1275f, menu!!.width, 0.01f)
    swipe(other, HandInput.BACK)
    swipe(other, HandInput.BACK)
    assertEquals(usual.width * 1.1275f, menu!!.width, 0.01f)
  }

  @Test
  fun `two pinches off the bar leave the panel alone`() {
    for (one in hands) one.bare = true
    hands[0].ray = Ray(Vector3f(-0.2f, 0.9f, 0.3f), Vector3f(0f, 0f, 1f))
    frame(eye, 0)
    hands[0].hold(PadButton.Trigger.bit, PadMap())
    frame(usual.centre, PadButton.Trigger.bit)
    frame(bar(), PadButton.Trigger.bit)
    assertNull(bars.hand)
    assertTrue(hands.all { it.select })
    assertEquals(usual.width, menu!!.width, 0f)
  }
}
