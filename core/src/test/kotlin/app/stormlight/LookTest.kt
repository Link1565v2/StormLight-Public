package app.stormlight

import app.stormlight.cinema.Environment
import app.stormlight.cinema.Look
import app.stormlight.cinema.Seat
import app.stormlight.cinema.Venue
import app.stormlight.cinema.scenery
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class LookTest {
  /** What a headset has to draw, with a little room to spare. Raise one only after measuring it there. */
  private val most =
      mapOf(
          Environment.Theatre to 200_000,
          Environment.Palace to 255_000,
          Environment.Giant to 200_000,
          Environment.Lounge to 170_000,
          Environment.DriveIn to 310_000,
          Environment.Rooftop to 90_000,
          Environment.LivingRoom to 100_000,
          Environment.Club to 155_000,
          Environment.Moon to 145_000,
          Environment.Station to 190_000,
          Environment.Premiere to 200_000,
          Environment.Colossus to 220_000,
          Environment.DeepSea to 150_000,
      )

  @Test
  fun `no place has more triangles than its share`() {
    for ((place, most) in most) {
      val chairs = Seat.entries.map(Venue.of(place)!!::chairOf)
      for (chair in chairs) {
        val count = scenery(place, chair)!!.mesh.indices.size / 3
        assertTrue("$place from chair $chair: $count", count <= most)
      }
    }
  }

  @Test
  fun `house lights are dimmed while a film plays, never out where there is a room`() {
    for (place in Environment.entries.filter { Venue.of(it) != null }) {
      assertTrue("$place", Look.of(place).dimmed in 0.03f..0.3f)
    }
    assertEquals(0f, Look.of(Environment.Void).dimmed)
  }

  @Test
  fun `plain stand-ins are plain themselves`() {
    for ((costly, plain) in Look.PLAIN) assertTrue("$costly", plain !in Look.PLAIN)
  }
}
