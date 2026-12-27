package app.stormlight

import app.stormlight.cinema.ChampagneFinale
import app.stormlight.cinema.Collider
import app.stormlight.cinema.Figure
import app.stormlight.cinema.Mesh3
import app.stormlight.cinema.Snack
import app.stormlight.cinema.V3
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class ChampagneFinaleTest {
  private val finale = ChampagneFinale()
  private val eye = V3(0f, 1.2f, 0f)

  private fun run(seconds: Float, collider: Collider? = null) = repeat((seconds * 72).toInt()) { finale.step(1 / 72f, collider) }

  private fun all(name: String): List<Figure> = finale.figures().filter { it.name == name }

  /** A floor 8 m wide at height 0. */
  private fun floor() = Collider(Mesh3(
      floatArrayOf(-4f, 0f, -4f, 4f, 0f, -4f, -4f, 0f, 4f, 4f, 0f, 4f), FloatArray(12) { if (it % 3 == 1) 1f else 0f },
      FloatArray(8), IntArray(4) { -1 }, intArrayOf(0, 1, 2, 1, 3, 2)))

  @Test fun popsFoamsAndGoesAway() {
    finale.start(eye, V3(0f, 0f, 1f), null, null)
    run(ChampagneFinale.POPS - 0.1f)
    assertTrue("nothing flies before the cork", all("champagne-foam").isEmpty() && all(Snack.Confetti.name).isEmpty())
    val before = all("champagne-cork").single().at
    run(0.4f)
    assertTrue("the cork flies up", all("champagne-cork").single().at.y > before.y + 0.4f)
    assertTrue(all("champagne-foam").isNotEmpty())
    assertEquals(ChampagneFinale.SCRAPS, all(Snack.Confetti.name).size)
    run(ChampagneFinale.FOAMS + 1.2f)
    assertTrue("the bottle is empty", all("champagne-foam").isEmpty())
    run(ChampagneFinale.LASTS)
    assertFalse(finale.running)
    assertTrue(finale.figures().isEmpty())
  }

  @Test fun standsBeforeTheViewerWhereverTheyLook() {
    for (look in listOf(V3(0f, 0f, 1f), V3(1f, 0f, 0f), V3(-0.6f, -0.5f, -0.6f), V3(0f, -1f, 0f))) {
      finale.start(eye, look, null, null)
      run(1f)
      val ahead = if (look.y == -1f) V3(0f, 0f, 1f) else V3(look.x, 0f, look.z).normalized()
      for (name in listOf("champagne-cup", "champagne-bottle")) {
        val way = all(name).single().at - eye
        assertTrue("$name", way.dot(ahead) in 1.1f..1.4f && way.y in -0.4f..0f)
      }
    }
  }

  @Test fun paperLiesOnTheFloor() {
    finale.start(eye, V3(0f, 0f, 1f), null, floor())
    run(ChampagneFinale.LASTS - ChampagneFinale.LEAVES - 0.1f, floor())
    val scraps = all(Snack.Confetti.name)
    assertTrue("none through the floor", scraps.all { it.at.y >= 0f })
    assertTrue("most have landed: ${scraps.count { it.at.y < 0.05f }}", scraps.count { it.at.y < 0.05f } > scraps.size * 3 / 4)
  }
}
