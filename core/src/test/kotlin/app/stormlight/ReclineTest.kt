package app.stormlight

import app.stormlight.cinema.CinemaLayout
import app.stormlight.cinema.CinemaSettings
import app.stormlight.cinema.Environment
import app.stormlight.cinema.PanelEye
import app.stormlight.cinema.Recline
import app.stormlight.cinema.V3
import app.stormlight.cinema.Venue
import app.stormlight.cinema.Collider
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class ReclineTest {
  @Test
  fun thereAreThreeSecondsToLieBack() {
    var kept: String? = null
    val recline = Recline(null) { kept = it }
    assertFalse(recline.due(0))
    recline.set(true)
    assertEquals("true", kept)
    assertFalse(recline.due(1_000))
    assertFalse(recline.due(3_900))
    assertEquals(1, recline.seconds.value)
    assertFalse(recline.settled)
    assertTrue(recline.due(4_000))
    assertTrue(recline.settled)
    assertEquals(0, recline.seconds.value)
    assertFalse(recline.due(4_100))
    // Sitting up is at once.
    recline.set(false)
    assertTrue(recline.due(5_000))
    assertFalse(recline.settled)
    assertTrue(Recline("true") {}.settled)
  }

  @Test
  fun lookingStraightUpStillHasAWayAhead() {
    val (yaw, pitch) = Recline.heading(V3(0f, 1f, 0f), V3(-1f, 0f, 0f)) // Chin to the right.
    assertEquals(90f, yaw, 0.01f)
    assertEquals(90f, pitch, 0.01f)
    assertEquals(0f, Recline.heading(V3(0f, 0f, 1f), V3(0f, 1f, 0f)).first, 0.01f)
  }

  @Test
  fun panelsOpenRoundTheViewersOwnHead() {
    val eyes = PanelEye()
    val seat = V3(3f, 1.2f, 5f)
    val slid = seat + V3(0.1f, -0.25f, -0.6f)
    assertTrue(eyes.follow(slid, seat, shows = true, held = false, now = 0, seconds = 0.014f))
    assertEquals(0f, (seat + eyes.offset - slid).length(), 0.001f)
    // A small move leaves them still, for as long as it lasts.
    var now = 0L
    fun run(head: V3, held: Boolean = false, ms: Int = 3_000) = repeat(ms / 14) { now += 14; eyes.follow(head, seat, true, held, now, 0.014f) }
    run(slid + V3(0.15f, 0f, 0f))
    assertEquals(0f, (seat + eyes.offset - slid).length(), 0.001f)
    // A big one brings them along, but not while one is held.
    val back = slid + V3(0.17f, 0f, -0.3f)
    for (i in 0..20) run(slid + V3(0.15f, 0f, 0f) + V3(0.02f, 0f, -0.3f) * (i / 20f), held = true, ms = 14)
    run(back, held = true)
    assertEquals(0f, (seat + eyes.offset - slid).length(), 0.001f)
    run(back, ms = 1_000)
    assertEquals(0f, (seat + eyes.offset - slid).length(), 0.001f)
    run(back)
    assertEquals(0f, (seat + eyes.offset - back).length(), 0.03f)
    // Recentred: there at once.
    eyes.follow(seat, seat, true, false, now, 0.014f)
    assertEquals(0f, eyes.offset.length(), 0.001f)
  }

  @Test
  fun panelsAreWithinASeatedViewersReachAndFaceThem() {
    for (settings in Environment.entries.map { CinemaSettings(it) } + CinemaSettings(Environment.Void, yaw = 40f, pitch = 70f)) {
      val menu = CinemaLayout.menuSpot(settings)
      val bar = CinemaLayout.traySpot(settings)
      assertTrue("${settings.environment} menu ${menu.offset.length()}", menu.offset.length() < 1.4f)
      val low = Math.toDegrees(kotlin.math.asin(bar.offset.y / bar.offset.length()).toDouble()) - settings.pitch
      assertTrue("${settings.environment} bar at $low", settings.pitch != 0f || low > -20f)
      val out = CinemaLayout.turn(V3(0f, 0f, 1f), menu.yaw, -menu.tilt)
      assertTrue("${settings.environment} faces away", out.dot(menu.offset.normalized()) > 0.93f)
    }
  }

  /** Where a place stays level, the panels go up under its ceiling and no further. */
  @Test
  fun leanedPanelsStayBelowTheCeiling() {
    val hidden = ArrayList<String>()
    for (environment in Environment.entries) {
      val settings = CinemaSettings(environment)
      val venue = Venue.of(environment) ?: continue
      val lean = CinemaLayout.leanMost(settings).takeIf { it > 0 } ?: continue
      val collider = Collider(venue.build(CinemaLayout.modelSeat(settings).takeIf { it >= 0 }))
      val eye = CinemaLayout.floor(settings) + V3(0f, CinemaLayout.eyeHeight(settings), 0f)
      val place = CinemaLayout.panels(settings)
      for ((spot, half) in listOf(
          CinemaLayout.menuSpot(settings, lean) to V3(0.975f, 0.61f, 0f) * place.menuScale,
          CinemaLayout.traySpot(settings, lean) to V3(0.4f, 0.2475f, 0f) * place.trayScale)) {
        for (u in -4..4) for (v in -4..4) {
          val at = eye + spot.offset + CinemaLayout.turn(V3(half.x * u / 4, half.y * v / 4, 0f), spot.yaw, -spot.tilt)
          collider.hit(eye, at)?.let { hidden += "$environment at $u $v" }
        }
      }
    }
    assertTrue(hidden.joinToString("\n"), hidden.isEmpty())
  }
}
