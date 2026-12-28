package app.stormlight

import app.stormlight.scene.lyingAnchor
import org.joml.Matrix4f
import org.joml.Vector3f
import org.junit.Assert.assertEquals
import org.junit.Test

class LyingDownTest {
  private fun degrees(d: Float) = Math.toRadians(d.toDouble()).toFloat()

  /** Where a head turned [yaw] to the left, looking [pitch] up and lying [roll] on its side sees what the room calls [way]. */
  private fun check(yaw: Float, pitch: Float, roll: Float, look: Vector3f = Vector3f(0f, 0f, -1f)) {
    val head = Matrix4f().translation(0.4f, 0.5f, -0.3f).rotateY(degrees(yaw)).rotateX(degrees(pitch)).rotateZ(degrees(roll))
    val seen = lyingAnchor(head).mul(head)
    val name = "yaw $yaw pitch $pitch roll $roll"
    assertEquals(name, 0f, seen.getTranslation(Vector3f()).length(), 0.001f)
    val forward = seen.transformDirection(Vector3f(0f, 0f, -1f))
    assertEquals("$name: $forward", 0f, forward.distance(look), 0.001f)
  }

  @Test
  fun whereverTheyLookIsAhead() {
    for (yaw in listOf(0f, 70f, 180f)) for (pitch in listOf(20f, 60f, 89.9f, 90f)) check(yaw, pitch, 0f)
    for (side in listOf(-90f, 90f)) check(30f, 0f, side)
  }

  @Test
  fun aHeadThatIsNearlyLevelLeavesTheFloorLevel() {
    val head = Matrix4f().rotateY(1f).rotateX(degrees(6f)).rotateZ(degrees(5f))
    val up = lyingAnchor(head).transformDirection(Vector3f(0f, 1f, 0f))
    assertEquals(1f, up.y, 0.0001f)
  }

  @Test
  fun aSlightlyCrookedHeadGetsAStraightScreen() {
    val head = Matrix4f().rotateX(degrees(70f)).rotateZ(degrees(8f))
    val up = lyingAnchor(head).transformDirection(Vector3f(0f, 1f, 0f))
    assertEquals("The room's up is straight up or down the screen", 0f, up.x, 0.05f)
  }
}
