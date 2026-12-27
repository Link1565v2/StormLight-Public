package app.stormlight

import app.stormlight.cinema.Collider
import app.stormlight.cinema.Mesh3
import app.stormlight.cinema.MoneyShotFinale
import app.stormlight.cinema.V3
import kotlin.random.Random
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class MoneyShotFinaleTest {
  @Test fun spraySticksToWallAndFacesBackIntoRoom() {
    val wall = Collider(Mesh3(
        floatArrayOf(-3f, -3f, 0.6f, 3f, -3f, 0.6f, -3f, 3f, 0.6f, 3f, 3f, 0.6f),
        FloatArray(12), FloatArray(8), IntArray(4), intArrayOf(0, 2, 1, 1, 2, 3)))
    val finale = MoneyShotFinale(Random(5))
    val ahead = V3(0f, 0f, 1f)
    finale.start(V3(0f, 1.2f, 0f), ahead, null, wall)
    finale.step(0.1f, wall)
    assertTrue(finale.figures().size in 1..20)
    finale.step(2f, wall)
    val marks = finale.figures()
    assertEquals(60, marks.size)
    for (mark in marks) {
      assertEquals(0.598f, mark.at.z, 0.001f)
      assertTrue(mark.turn(ahead).z < -0.99f)
    }
    finale.step(10f, wall)
    assertTrue(marks.zip(finale.figures()).all { (a, b) -> a.same(b) })
  }
}
