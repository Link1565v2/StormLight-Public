package app.stormlight.desktop

import app.stormlight.AppModel
import app.stormlight.Player
import app.stormlight.PlayingState
import app.stormlight.Store
import app.stormlight.VolumeBoost
import app.stormlight.discord.DiscordShown
import app.stormlight.discord.DiscordStatus
import app.stormlight.playback.PlaybackPlan
import app.stormlight.plex.MediaItem
import app.stormlight.stormamp.BookItem
import app.stormlight.stormamp.Music
import app.stormlight.stormamp.NowPlaying
import app.stormlight.stormamp.StormAmpLink
import app.stormlight.stormamp.Track
import java.io.File
import java.util.UUID
import java.util.concurrent.Callable
import java.util.concurrent.Executors
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.asCoroutineDispatcher
import kotlinx.coroutines.cancel
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import kotlinx.serialization.json.long
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class DiscordTest {
  private val windows = System.getProperty("os.name").startsWith("Windows")
  private val where =
      if (windows) "stormlight-test-${UUID.randomUUID()}-" else kotlin.io.path.createTempDirectory("discord").toString()
  private val open = ArrayList<AutoCloseable>()

  @After fun tidy() = open.asReversed().forEach(AutoCloseable::close)

  private fun discord(refuses: Boolean = false) = FakeDiscord(where, refuses).also { open += it }

  private fun link(
      gap: Long = 50, id: String = "42",
      pipes: () -> Sequence<DiscordPipe> = { if (windows) WindowsDiscordPipe.all(where) else UnixDiscordPipe.all(listOf(File(where))) },
  ) = DiscordLink(id, pipes, DiscordLink.Pace(gap, pause = 150, tick = 30, retry = 50, retryMost = 100)).also { open += it }

  private fun until(what: String, test: () -> Boolean) {
    repeat(300) {
      if (test()) return
      Thread.sleep(20)
    }
    throw AssertionError("never happened: $what")
  }

  private fun film(
      key: String = "11", type: String = "movie", title: String = "The Long Night", buffering: Boolean = false, playing: Boolean = true,
      show: String? = null, year: Int? = 1999, positionMs: Long = 60_000, error: String? = null,
  ) =
      PlayingState(
          item = MediaItem(ratingKey = key, type = type, title = title, grandparentTitle = show, year = year, parentIndex = 2, index = 5),
          playing = playing, buffering = buffering, positionMs = positionMs, durationMs = 600_000, error = error)

  private val track =
      Track(ratingKey = "1001", title = "A Song", artist = "A Band", album = "An Album", duration = 200_000)

  private fun song(track: Track = this.track, book: BookItem? = null) =
      NowPlaying(listOf(track), 0, "from", buffering = false, positionMs = 20_000, durationMs = 200_000, book = book)

  private fun shown(state: PlayingState, at: Long = 1_000_000) = DiscordShown.of(state, null, at)

  private fun JsonObject.text(key: String) = this[key]?.jsonPrimitive?.content

  // ---- What is said ----

  @Test
  fun aFilm() {
    val said = shown(film())!!.activity()
    assertEquals("3", said.text("type"))
    assertEquals("The Long Night", said.text("details"))
    assertEquals("1999", said.text("state"))
    val times = said.getValue("timestamps").jsonObject
    assertEquals(940_000, times.getValue("start").jsonPrimitive.long)
    assertEquals(1_540_000, times.getValue("end").jsonPrimitive.long)
  }

  @Test
  fun anEpisode() {
    val said = shown(film(type = "episode", title = "Pilot", show = "Some Show"))!!.activity()
    assertEquals("Some Show", said.text("details"))
    assertEquals("S2 E5 · Pilot", said.text("state"))
  }

  @Test
  fun aSongAndAMusicVideo() {
    val said = DiscordShown.of(null, song(), 1_000_000)!!.activity()
    assertEquals("2", said.text("type"))
    assertEquals("A Song", said.text("details"))
    assertEquals("A Band", said.text("state"))
    assertEquals("An Album", said.getValue("assets").jsonObject.text("large_text"))
    val video = shown(film(key = "outside:video/101/v9", title = "A Clip", show = "A Band"))!!.activity()
    assertEquals("3", video.text("type"))
    assertEquals("A Band", video.text("state"))
  }

  @Test
  fun lengthsDiscordTakes() {
    val long = shown(film(title = "x".repeat(126) + "\uD83D\uDE00 and more"))!!.activity().text("details")!!
    assertTrue(long.length <= 128)
    assertTrue(long.endsWith("x…"))
    assertEquals("M ", shown(film(title = "M"))!!.activity().text("details"))
  }

  @Test
  fun theViewersOwnFilesAreNeverShown() {
    for (type in listOf("movie", "episode", "clip", "photo", "track", "")) {
      val own = film(key = AppModel.OWN_FILE + "smb://nas/private/Holiday.mkv", type = type, title = "Holiday.mkv")
      assertNull(shown(own))
      // Nor what played before it, should that still be about.
      assertNull(DiscordShown.of(own, song(), 0))
    }
  }

  @Test
  fun nothingUnknownIsShown() {
    assertNull("a photo of Plex's", shown(film(key = "outside:photo/12", type = "photo")))
    assertNull("a home video in a photo library", shown(film(type = "clip")))
    assertNull("something new that isn't Plex's", shown(film(key = "outside:dlna/7")))
    assertNull("no key", shown(film(key = "")))
    assertNull("it failed", shown(film(error = "No.")))
    assertNull(DiscordShown.of(null, null, 0))
  }

  @Test
  fun onlyTheseThingsAreSent() {
    val state =
        film().let {
          it.copy(item = it.item.copy(summary = "secret", thumb = "http://10.0.0.5:32400/t?X-Plex-Token=secret", key = "/library/secret", art = "secret"))
        }
    val said = shown(state)!!.activity()
    assertEquals(setOf("type", "details", "state", "assets", "timestamps"), said.keys)
    assertEquals("stormlight", said.getValue("assets").jsonObject.text("large_image"))
    assertFalse("secret" in said.toString() || "http" in said.toString())
  }

  // ---- Telling Discord ----

  @Test
  fun itIsShownAndTakenOff() {
    val discord = discord()
    val link = link()
    link.show(true, shown(film()))
    until("shown") { discord.statuses.size == 1 }
    assertEquals("42", discord.said[0].second.text("client_id"))
    assertEquals(DiscordState.Connected, link.state.value)
    link.show(true, null)
    until("taken off") { discord.statuses.size == 2 }
    assertNull(discord.statuses[1])
  }

  @Test
  fun theClockTickingOnIsNoNewsButAJumpIs() {
    val discord = discord()
    val link = link()
    for (second in 0..20) {
      link.show(true, shown(film(positionMs = 60_000L + second * 1000), at = 1_000_000L + second * 1000 + second % 3 * 200))
      Thread.sleep(15)
    }
    until("shown") { discord.statuses.size == 1 }
    link.show(true, shown(film(positionMs = 300_000)))
    until("the jump") { discord.statuses.size == 2 }
    Thread.sleep(200)
    assertEquals(2, discord.statuses.size)
  }

  @Test
  fun aPauseTakesItOffButAShortOneDoesNot() {
    val discord = discord()
    val link = link()
    link.show(true, shown(film()))
    until("shown") { discord.statuses.size == 1 }
    link.show(true, shown(film(playing = false)))
    Thread.sleep(50)
    link.show(true, shown(film()))
    Thread.sleep(300)
    assertEquals(1, discord.statuses.size)
    link.show(true, shown(film(playing = false)))
    until("taken off") { discord.statuses.size == 2 && discord.statuses[1] == null }
    link.show(true, shown(film()))
    until("back") { discord.statuses.size == 3 && discord.statuses[2] != null }
  }

  @Test
  fun loadingWaitsForTheRightPlaceAndAStallLeavesItUp() {
    val discord = discord()
    val link = link()
    link.show(true, shown(film(buffering = true, positionMs = 0)))
    until("connected") { link.state.value == DiscordState.Connected }
    Thread.sleep(100)
    assertEquals(0, discord.statuses.size)
    link.show(true, shown(film()))
    until("shown") { discord.statuses.size == 1 }
    link.show(true, shown(film(buffering = true)))
    Thread.sleep(300)
    assertEquals(1, discord.statuses.size)
  }

  @Test
  fun changesAreHeldToDiscordsPaceAndTheLastOneCounts() {
    val discord = discord()
    val link = link(gap = 400)
    link.show(true, shown(film(key = "1", title = "One")))
    until("shown") { discord.statuses.size == 1 }
    link.show(true, shown(film(key = "2", title = "Two")))
    Thread.sleep(100)
    link.show(true, shown(film(key = "3", title = "Three")))
    Thread.sleep(100)
    assertEquals(1, discord.statuses.size)
    until("the last") { discord.statuses.size == 2 }
    assertEquals("Three", discord.statuses[1]!!.text("details"))
  }

  @Test
  fun switchedOffItGoesAtOnce() {
    val discord = discord()
    val link = link(gap = 60_000)
    link.show(true, shown(film()))
    until("shown") { discord.statuses.size == 1 }
    link.show(false, shown(film()))
    until("taken off") { discord.statuses.size == 2 && discord.statuses[1] == null }
    until("off") { link.state.value == DiscordState.Off }
    link.show(false, shown(film(key = "12")))
    Thread.sleep(150)
    assertEquals(2, discord.statuses.size)
  }

  @Test
  fun theSwitchIncognitoAndOwnFilesInTheAppItself() {
    val discord = discord()
    val kept = HashMap<String, String?>()
    val store =
        object : Store {
          override fun get(key: String) = kept[key]

          override fun set(key: String, value: String?) {
            kept[key] = value
          }
        }
    val player =
        object : Player {
          override val positionMs = 5000L
          override val durationMs = 600_000L

          override fun load(plan: PlaybackPlan) {}

          override fun setPlaying(playing: Boolean) {}

          override fun seekTo(positionMs: Long) {}

          override fun stop() {}

          override fun setBoost(boost: VolumeBoost) {}
        }
    val executor = Executors.newSingleThreadExecutor()
    val scope = CoroutineScope(SupervisorJob() + executor.asCoroutineDispatcher())
    open += AutoCloseable { scope.cancel(); executor.shutdown() }
    fun <T> onUi(action: () -> T): T = executor.submit(Callable { action() }).get()
    val model = onUi { AppModel(scope, store, DesktopCapabilities, "Windows", "PC", "1", player) }
    // What a headset would be told, which connects to the PC only while it's allowed.
    val told = java.util.concurrent.CopyOnWriteArrayList<Pair<Boolean, app.stormlight.discord.DiscordShown?>>()
    val status = onUi {
      val music = Music(scope, model, StormAmpLink(scope, store, { null }, { null }, { null }, "Test"))
      val link = link()
      val both = object : app.stormlight.discord.DiscordSink {
        override fun show(allowed: Boolean, shown: app.stormlight.discord.DiscordShown?) {
          told += allowed to shown
          link.show(allowed, shown)
        }
      }
      DiscordStatus(scope, model, music, both).also { it.start() }
    }
    fun watch(key: String, title: String) = onUi {
      model.playOutside(MediaItem(ratingKey = key, type = "movie", title = title), "http://127.0.0.1:1/v", emptyMap())
      model.onBuffering(false)
    }
    assertFalse("off until asked for", status.on.value)
    watch(Music.VIDEO + "1/2", "A Clip")
    Thread.sleep(200)
    assertEquals(0, discord.said.size)

    onUi { status.set(true) }
    until("shown") { discord.statuses.size == 1 && discord.statuses[0]!!.text("details") == "A Clip" }
    watch(AppModel.OWN_FILE + "x", "Holiday.mkv")
    until("the viewer's own file takes it off") { discord.statuses.size == 2 && discord.statuses[1] == null }
    watch(Music.VIDEO + "1/3", "Another Clip")
    until("back") { discord.statuses.size == 3 }
    onUi { model.setIncognito(true) }
    Thread.sleep(300)
    assertEquals("incognito is for the viewer's own files", 3, discord.statuses.size)
    watch(Music.VIDEO + "1/4", "Still Shown")
    until("shown in incognito too") { discord.statuses.size == 4 && discord.statuses[3]!!.text("details") == "Still Shown" }
    watch(AppModel.OWN_FILE + "y", "Holiday 2.mkv")
    until("never an own file") { discord.statuses.size == 5 && discord.statuses[4] == null }
    assertEquals("still allowed, with nothing to show", true to null, told.last())
    assertFalse("Holiday" in discord.said.toString() || "127.0.0.1" in discord.said.toString())
    assertEquals("true", kept["discord"])
  }

  @Test
  fun discordStartingLateAndStartingAgain() {
    val link = link()
    link.show(true, shown(film()))
    until("waiting") { link.state.value == DiscordState.Waiting }
    val first = discord()
    until("shown") { first.statuses.size == 1 }
    first.close()
    until("noticed") { link.state.value == DiscordState.Waiting }
    val second = discord()
    until("shown again") { second.statuses.size == 1 }
    assertNotNull(second.statuses[0])
  }

  @Test
  fun aPingIsAnswered() {
    val discord = discord()
    link().show(true, null)
    until("connected") { discord.said.size == 1 }
    discord.send(3, """{"n":7}""")
    until("answered") { discord.said.any { it.first == 4 && it.second.text("n") == "7" } }
  }

  @Test
  fun aWrongApplicationIdIsSaidAndNotTriedAgain() {
    val discord = discord(refuses = true)
    val link = link()
    link.show(true, shown(film()))
    until("refused") { link.state.value is DiscordState.Refused }
    assertEquals("Invalid Client ID", (link.state.value as DiscordState.Refused).why)
    Thread.sleep(400)
    assertEquals(1, discord.said.size)
  }

  @Test
  fun closingTakesItOff() {
    val discord = discord()
    val link = link(gap = 60_000)
    link.show(true, shown(film()))
    until("shown") { discord.statuses.size == 1 }
    link.close()
    until("taken off") { discord.statuses.size == 2 && discord.statuses[1] == null }
  }

  @Test
  fun aStuckDiscordHoldsNothingUp() {
    val stuck =
        object : DiscordPipe {
          override fun write(bytes: ByteArray) = Thread.sleep(60_000)

          override fun read() = ByteArray(0)

          override fun close() {}
        }
    val link = link { sequenceOf(stuck) }
    val began = System.nanoTime()
    repeat(100) { link.show(true, shown(film(key = "$it"))) }
    assertTrue("showing didn't wait", System.nanoTime() - began < 500_000_000)
    link.close()
    assertTrue("nor did closing, for long", System.nanoTime() - began < 2_500_000_000)
  }

  @Test
  fun withoutAnApplicationIdOrTheSwitchDiscordIsntLookedFor() {
    var looked = false
    val pipes = { looked = true; emptySequence<DiscordPipe>() }
    link(id = "", pipes = pipes).show(true, shown(film()))
    link(pipes = pipes).show(false, shown(film()))
    Thread.sleep(200)
    assertFalse(looked)
  }

  @Test
  fun whereLinuxKeepsIt() {
    val found = UnixDiscordPipe.folders(mapOf("XDG_RUNTIME_DIR" to "/run/user/1000")).map { it.path.replace('\\', '/') }
    assertEquals("/run/user/1000", found.first())
    assertTrue("/run/user/1000/snap.discord" in found && "/run/user/1000/app/com.discordapp.Discord" in found)
    assertEquals("/tmp", found.last())
  }
}
