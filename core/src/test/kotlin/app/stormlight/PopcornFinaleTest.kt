package app.stormlight

import app.stormlight.cinema.Collider
import app.stormlight.cinema.Figure
import app.stormlight.cinema.Mesh3
import app.stormlight.cinema.PopcornFinale
import app.stormlight.cinema.Shown
import app.stormlight.cinema.Snack
import app.stormlight.cinema.V3
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class PopcornFinaleTest {
  private val finale = PopcornFinale()
  private val eye = V3(0f, 1.2f, 0f)
  private val ahead = V3(0f, 0f, 1f)

  private fun run(seconds: Float, collider: Collider? = null) = repeat((seconds * 72).toInt()) { finale.step(1 / 72f, collider) }

  private fun kernels(): List<Figure> = finale.figures().filter { it.name == Snack.Popcorn.name }

  /** A floor 6 m wide at height 0. */
  private fun floor() = Collider(Mesh3(
      floatArrayOf(-3f, 0f, -3f, 3f, 0f, -3f, -3f, 0f, 3f, 3f, 0f, 3f), FloatArray(12) { if (it % 3 == 1) 1f else 0f },
      FloatArray(8), IntArray(4) { -1 }, intArrayOf(0, 1, 2, 1, 3, 2)))

  private fun lands(collider: Collider?, floor: Float) {
    run(PopcornFinale.POPPING + 3f, collider)
    val all = kernels()
    assertEquals(PopcornFinale.KERNELS, all.size)
    assertTrue("on the floor", all.all { it.at.y in floor..floor + 0.12f })
    assertTrue("near the viewer", all.all { (it.at - V3(0f, floor, if (collider == null) 1.1f else 0.75f)).length() < 1.6f })
    assertTrue("some on top of others", all.count { it.at.y > floor + 0.03f } >= 5)
    assertTrue("still", kernels().zip(all.also { run(0.2f, collider) }).all { (a, b) -> a.same(b) })
  }

  @Test fun pilesUpOnTheFloorOfAPlace() {
    val seat = Shown(Snack.Tub, V3(0.4f, 0.6f, 0.2f), 0f, 0f, 0f)
    finale.start(eye, ahead, seat, floor())
    lands(floor(), 0f)
    assertEquals("the seat has its own tub", 0, finale.figures().count { it.name == Snack.Tub.name })
  }

  @Test fun bringsATubWhereThereIsNone() {
    finale.start(eye, ahead, null, null)
    assertEquals(1, finale.figures().count { it.name == Snack.Tub.name })
    lands(null, 0.05f)
  }

  @Test fun popsOneAfterAnotherAndGoesAway() {
    finale.start(eye, ahead, null, null)
    run(PopcornFinale.POPPING / 2)
    assertTrue(kernels().size in PopcornFinale.KERNELS / 3..PopcornFinale.KERNELS * 2 / 3)
    run(PopcornFinale.POPPING / 2 + PopcornFinale.STAY + PopcornFinale.LEAVE + 0.2f)
    assertFalse(finale.running)
    assertTrue(finale.figures().isEmpty())
  }
}
