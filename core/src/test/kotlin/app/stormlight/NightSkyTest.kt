package app.stormlight

import app.stormlight.cinema.CinemaLayout
import app.stormlight.cinema.CinemaSettings
import app.stormlight.cinema.Environment
import app.stormlight.cinema.NightSky
import app.stormlight.cinema.ScreenMemory
import app.stormlight.cinema.V3
import app.stormlight.cinema.scenery
import kotlin.math.abs
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class NightSkyTest {
  private val black = CinemaSettings(Environment.Void, screenScale = 1.3f, distance = 7f, yaw = 25f, pitch = -10f, curve = 0.4f)
  private val starry = black.copy(environment = Environment.StarVoid)

  /** The Starry void is the Black void with stars: the same free screen, handle, eyes and panels. */
  @Test
  fun itBehavesLikeTheBlackVoid() {
    val place = Environment.StarVoid
    assertTrue(place.isFree && place.isSpace)
    assertFalse(place.hasSeats || place.hasScenery || place.stars)
    assertNull(scenery(place))
    assertEquals(CinemaLayout.sizes(Environment.Void), CinemaLayout.sizes(place))
    for (aspect in listOf(1.33f, 1.78f, 2.39f)) {
      val screen = CinemaLayout.screen(starry, aspect)
      assertEquals(CinemaLayout.screen(black, aspect), screen)
      val (mine, its) = listOf(starry, black).map { CinemaLayout.handle(it, screen)!! }
      assertEquals(its.width, mine.width, 0f)
      assertEquals(0f, (its.centre - mine.centre).length(), 0f)
    }
    assertEquals(CinemaLayout.eyeHeight(black), CinemaLayout.eyeHeight(starry), 0f)
    assertEquals(-1, CinemaLayout.chair(starry))
    assertEquals(CinemaLayout.heading(black), CinemaLayout.heading(starry))
    assertEquals(CinemaSettings(place, distance = 7f, curve = 0.4f), CinemaLayout.reset(starry))
  }

  @Test
  fun itKeepsItsOwnScreen() {
    val memory = ScreenMemory(null)
    val other = memory.change(starry, starry.copy(environment = Environment.Void))
    assertEquals(CinemaSettings(Environment.Void), other)
    assertEquals(starry, ScreenMemory("$memory").change(other, other.copy(environment = Environment.StarVoid)))
  }

  @Test
  fun theTwoVoidsAreSideBySideInTheMenu() {
    val menu = Environment.menu
    assertEquals(menu.indexOf(Environment.Void) + 1, menu.indexOf(Environment.StarVoid))
    assertEquals(Environment.entries.size, menu.size)
    assertEquals(menu.size, menu.map { it.label }.toSet().size)
  }

  @Test
  fun starsAreEverywhereAndDiffer() {
    val stars = List(NightSky.STARS) { i -> FloatArray(NightSky.PARTS) { NightSky.stars[i * NightSky.PARTS + it] } }
    val eighths = IntArray(8)
    for (s in stars) {
      assertEquals(1f, V3(s[0], s[1], s[2]).length(), 0.001f)
      assertTrue(s.all { it.isFinite() } && s.drop(3).all { it > 0f } && s[6] in 1f..2f)
      eighths[(if (s[0] > 0) 1 else 0) + (if (s[1] > 0) 2 else 0) + (if (s[2] > 0) 4 else 0)]++
    }
    assertTrue("${eighths.toList()}", eighths.all { it > 300 })
    val light = stars.map { maxOf(it[3], it[4], it[5]) }.sorted()
    assertTrue("a few bright ones among many faint", light.last() > 8 * light[light.size / 2])
    assertTrue("blue ones and orange ones", stars.any { it[3] < 0.7f * it[5] } && stars.any { it[5] < 0.6f * it[3] })
  }

  /** The left and right edges of the glow's picture meet behind the viewer, and its top and bottom rows are single spots. */
  @Test
  fun theGlowHasNoSeam() {
    val width = NightSky.GLOW_WIDTH
    val height = NightSky.GLOW_HEIGHT
    val picture = NightSky.picture()
    fun shade(x: Int, y: Int) = listOf(16, 8, 0).map { picture[y * width + x] shr it and 255 }
    fun jump(a: List<Int>, b: List<Int>) = a.zip(b).maxOf { (x, y) -> abs(x - y) }
    for (y in 0 until height) assertTrue("row $y", jump(shade(0, y), shade(width - 1, y)) <= 4)
    for (y in listOf(0, height - 1)) for (x in 1 until width) assertTrue("column $x", jump(shade(0, y), shade(x, y)) <= 4)
    assertTrue("dim enough to watch a film by", picture.maxOf { it shr 8 and 255 } < 90)
  }

  @Test
  fun theSkyIsLightEnoughForAQuest() {
    val dome = NightSky.dome()
    val squares = NightSky.squares()
    assertTrue(dome.indices.size / 3 + squares.indices.size / 3 < 25_000)
    for (mesh in listOf(dome, squares)) {
      assertTrue(mesh.indices.all { it in 0 until mesh.vertexCount })
      assertTrue(mesh.uvs.all { it in 0f..1f })
    }
    assertEquals(NightSky.SPOTS_SIZE * NightSky.SPOTS_SIZE, NightSky.spots().size)
  }
}
