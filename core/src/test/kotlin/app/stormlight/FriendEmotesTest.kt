package app.stormlight

import app.stormlight.cinema.Environment
import app.stormlight.cinema.Figure
import app.stormlight.cinema.Finales
import app.stormlight.cinema.V3
import app.stormlight.party.FriendEmotes
import app.stormlight.party.Wire
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class FriendEmotesTest {
  private val emotes = FriendEmotes()
  private var now = 100_000L

  private fun draw(from: Int, place: Environment = Environment.Void, x: Float = 1f): List<Figure> =
      ArrayList<Figure>().also { emotes.draw(from, now, 0.014f, place, V3(x, 1.2f, 0f), V3(0f, 0f, 1f), null, V3(0f, 1.2f, 0f), null, it) }

  private fun Figure.digit() = name.takeIf { it.matches(Regex("rep\\d")) }?.last()

  @Test fun theCountStandsOverTheHeadTheRightWayRound() {
    emotes.counted(1, 27, now)
    // Seen by someone who looks to their right at the friend: further back is to the left, along z.
    val (two, seven) = draw(1)
    assertEquals("27", "${two.digit()}${seven.digit()}")
    assertTrue(two.at.y > 1.4f && two.at.z > seven.at.z)
    assertEquals(90f, two.yaw, 15f)
    assertTrue("nobody else has one", draw(2).isEmpty())
    emotes.counted(1, 0, now)
    assertTrue(draw(1).isEmpty())
    // One whose headset was put down in the middle.
    emotes.counted(1, 5, now)
    now += 60_000
    assertTrue(draw(1).isEmpty())
  }

  @Test fun onlyFinalesForOthersToSeeBegin() {
    for (kind in Finales.all) {
      now += 10_000
      emotes.finale(1, kind.id, now)
      assertEquals(kind.id, kind.shared && kind.make != null, runs(1))
      emotes.clear()
    }
    emotes.finale(1, "one-from-a-later-version", now)
    assertFalse(runs(1))
  }

  private fun runs(from: Int): Boolean = (0 until 20).count { now += 14; draw(from).isNotEmpty() } > 0

  @Test fun notMoreThanAFewAtOnce() {
    for (id in 1..5) {
      now += 100
      emotes.finale(id, "popcorn", now)
      draw(id)
    }
    repeat(20) { now += 14; for (id in 1..5) draw(id) }
    assertEquals(listOf(4, 5), (1..5).filter { draw(it).isNotEmpty() })
  }

  @Test fun endsWithThePlaceOrThePerson() {
    emotes.finale(1, "popcorn", now)
    assertTrue(runs(1))
    assertTrue(draw(1, Environment.StarVoid).isEmpty())
    now += 5_000
    emotes.finale(1, "popcorn", now)
    assertTrue(runs(1))
    emotes.keep(emptySet())
    assertTrue(draw(1).isEmpty())
    now += 5_000
    emotes.finale(1, "popcorn", now)
    emotes.counted(1, 9, now)
    emotes.gone(1)
    assertTrue(draw(1).isEmpty())
  }

  @Test fun theRoomPassesOnOnlyWhatIsWellMade() {
    fun count(n: Int) = Wire.write(Wire.EMOTE) { writeByte(Wire.EMOTE_COUNT); writeShort(n) }
    fun finale(id: String) = Wire.write(Wire.EMOTE) { writeByte(Wire.EMOTE_FINALE); writeUTF(id) }
    assertTrue(Wire.isPassed(Wire.EMOTE) && !Wire.isDroppable(Wire.EMOTE))
    assertTrue(Wire.wellFormed(count(999)))
    for (kind in Finales.all) assertTrue(kind.id, Wire.wellFormed(finale(kind.id)))
    for (bad in listOf(
        count(1).copyOf(3), count(1).copyOf(9), finale(""), finale("Has Space"), finale("x".repeat(41)), finale("popcorn").copyOf(6),
        finale("popcorn").copyOf(30), Wire.write(Wire.EMOTE) {}, Wire.write(Wire.EMOTE) { writeByte(7); writeShort(1) },
    )) assertFalse(bad.contentToString(), Wire.wellFormed(bad))
  }
}
