package app.stormlight

import app.stormlight.cinema.Environment
import app.stormlight.cinema.MeshBuilder
import app.stormlight.cinema.Shadows
import app.stormlight.cinema.Surface
import app.stormlight.cinema.V3
import app.stormlight.cinema.Venue
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class ShadowsTest {
  private val up = V3(0f, 1f, 0f)

  /** A shelf two metres square, a metre above the middle of the floor. */
  private val shelf =
      Shadows(
          MeshBuilder()
              .apply { sheet(4, 4, Surface.Carpet, facing = V3(0f, 50f, 0f)) { u, v -> V3(u * 2 - 1, 1f, v * 2 - 1) } }
              .shape())

  @Test
  fun `a ray stops at what it meets`() {
    assertEquals(1f, shelf.free(0.1f, 0f, 0.1f, 0f, 1f, 0f, 5f), 0.01f)
    assertTrue(shelf.free(3f, 0f, 3f, 0f, 1f, 0f, 5f) >= 5f)
    assertTrue(shelf.free(0.1f, 0f, 0.1f, 0f, -1f, 0f, 5f) >= 5f)
  }

  @Test
  fun `it is darker under a shelf than beside it`() {
    val under = shelf.openness(V3(0f, 0f, 0f), up, 3f)
    val edge = shelf.openness(V3(1.1f, 0f, 0f), up, 3f)
    val away = shelf.openness(V3(6f, 0f, 0f), up, 3f)
    assertTrue("$under $edge $away", under < edge - 0.05f && edge < away - 0.05f)
    assertEquals(1f, away, 0.01f)
  }

  @Test
  fun `the shelf hides a light above it only from below`() {
    val light = listOf(V3(0f, 4f, 0f))
    assertEquals(0f, shelf.seen(V3(0f, 0f, 0f), up, light, 5f), 0f)
    assertEquals(1f, shelf.seen(V3(0f, 1.1f, 0f), up, light, 5f), 0f)
  }

  @Test
  fun `halls stay light enough for a Quest from any row`() {
    for (environment in listOf(Environment.Theatre, Environment.Palace, Environment.Giant)) {
      val venue = Venue.of(environment)!!
      for (seat in venue.chairs.indices step 9) {
        val triangles = venue.build(seat).mesh.indices.size / 3
        assertTrue("$environment from $seat: $triangles", triangles < 290_000)
      }
    }
  }
}
