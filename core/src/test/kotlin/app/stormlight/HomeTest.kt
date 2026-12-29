package app.stormlight

import app.stormlight.files.Files
import app.stormlight.files.LocalFiles
import app.stormlight.files.LocalRoot
import app.stormlight.cinema.Snack
import app.stormlight.cinema.Thrown
import app.stormlight.cinema.V3
import app.stormlight.party.Relay
import app.stormlight.party.RoomMode
import app.stormlight.party.Together
import app.stormlight.playback.DeviceCapabilities
import app.stormlight.playback.PlaybackPlan
import app.stormlight.plex.MediaItem
import app.stormlight.plex.MediaStream
import app.stormlight.plex.PlexAccount
import java.util.concurrent.CountDownLatch
import java.util.concurrent.TimeUnit
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.cancel
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeout
import okhttp3.OkHttpClient
import okhttp3.mockwebserver.Dispatcher
import okhttp3.mockwebserver.MockResponse
import okhttp3.mockwebserver.MockWebServer
import okhttp3.mockwebserver.RecordedRequest
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test

/** Switching between the people of a Plex Home, against a stand-in where each has tokens and libraries of their own. */
class HomeTest {
  private class Someone(val id: Int, val name: String, val pin: String?, val library: String)

  private val sam = Someone(1, "Sam", "1234", "Everything")
  private val kit = Someone(2, "Kit", null, "Cartoons")
  private var people = listOf(sam, kit)
  /** Who the Home's list names, when that isn't everyone with a token. */
  private var listed: List<Someone>? = null
  private val web = MockWebServer()

  /** "path who" for each request; who is null for a token nobody has. */
  private val asked = ArrayList<Pair<String, String?>>()
  private var ended = emptySet<Someone>()
  private var homeStatus = 200

  /** Kept waiting until counted down: a slow reply to [slowPath]. */
  @Volatile private var slowPath: String? = null
  private val slow = CountDownLatch(1)

  private class Memory : Store {
    val map = HashMap<String, String>()

    override fun get(key: String) = map[key]

    override fun set(key: String, value: String?) {
      if (value == null) map.remove(key) else map[key] = value
    }
  }

  private class Screen : Player {
    var loaded: PlaybackPlan? = null
    override val positionMs = 60_000L
    override val durationMs = 600_000L

    override fun load(plan: PlaybackPlan) {
      loaded = plan
    }

    override fun setPlaying(playing: Boolean) {}

    override fun seekTo(positionMs: Long) {}

    override fun stop() {
      loaded = null
    }

    override fun setBoost(boost: VolumeBoost) {}
  }

  private object Everything : DeviceCapabilities {
    override val maxAudioChannels = 2

    override fun canOpen(container: String) = true

    override fun canDecodeVideo(stream: MediaStream) = true

    override fun canDecodeAudio(stream: MediaStream) = true

    override fun canRenderSubtitle(stream: MediaStream) = true
  }

  @Before
  fun start() {
    web.dispatcher =
        object : Dispatcher() {
          override fun dispatch(request: RecordedRequest): MockResponse {
            val url = request.requestUrl!!
            val path = url.encodedPath
            if (path == "/identity") return ok("""{"MediaContainer":{"machineIdentifier":"m1"}}""")
            if (path.startsWith("/api/v2/pins")) return ok("""{"id":5,"code":"AB12"}""")
            // The two kinds of token are never good at the other place.
            val kind = if (path.startsWith("/api/")) "account" else "server"
            val who = people.find { request.getHeader("X-Plex-Token") == "${it.name}-$kind" && it !in ended }
            synchronized(asked) { asked += path to who?.name }
            who ?: return failed(401, 1001)
            if (path == slowPath) slow.await(10, TimeUnit.SECONDS)
            return when {
              path == "/api/v2/user" -> ok("""{"id":${who.id},"uuid":"u${who.id}","username":"${who.name}","title":"${who.name}"}""")
              path == "/api/v2/home/users" ->
                  if (homeStatus != 200) failed(homeStatus, 0)
                  else ok((listed ?: people).joinToString(",", """{"id":9,"users":[""", "]}") {
                    """{"id":${it.id},"uuid":"u${it.id}","title":"${it.name}","friendlyName":null,"protected":${it.pin != null},"restricted":${it == kit}}"""
                  })
              path.endsWith("/switch") -> {
                val to = people.find { "/u${it.id}/" in path } ?: return failed(404, 0)
                if (to.pin != url.queryParameter("pin")) failed(403, PlexAccount.WRONG_PIN)
                else ok("""{"authToken":"${to.name}-account"}""")
              }
              path == "/api/v2/resources" ->
                  ok("""[{"name":"Home","provides":"server","clientIdentifier":"m1","accessToken":"${who.name}-server","owned":${who == sam},
                  "connections":[{"uri":"${web.url("/").toString().trimEnd('/')}","local":true}]}]""")
              path == "/library/sections" -> ok("""{"MediaContainer":{"Directory":[{"key":"${who.id}","type":"movie","title":"${who.library}"},{"key":"9","type":"movie","title":"More"}]}}""")
              path == "/hubs/promoted" -> ok("""{"MediaContainer":{"Hub":[{"title":"For ${who.name}","Metadata":[{"ratingKey":"42","type":"movie"}]}]}}""")
              path == "/library/metadata/42" ->
                  ok("""{"MediaContainer":{"Metadata":[{"ratingKey":"42","type":"movie","title":"${who.name}'s film","duration":600000,"Media":[{"container":"mkv",
                  "Part":[{"id":7,"key":"/library/parts/7/1/film.mkv","container":"mkv","Stream":[{"id":1,"streamType":1,"codec":"h264"}]}]}]}]}}""")
              else -> ok("""{"MediaContainer":{}}""")
            }
          }
        }
    web.start()
  }

  @After
  fun stop() {
    slow.countDown()
    web.shutdown()
  }

  private fun ok(body: String) = MockResponse().setBody(body)

  private fun failed(status: Int, code: Int) =
      MockResponse().setResponseCode(status).setBody("""{"errors":[{"code":$code,"message":"No","status":$status}]}""")

  private fun run(store: Memory, test: suspend CoroutineScope.(AppModel, Screen) -> Unit) = runBlocking {
    val scope = CoroutineScope(coroutineContext + Job())
    val screen = Screen()
    val model = AppModel(scope, store, Everything, "Test", "Test", "1", screen) { PlexAccount(it, web.url("/api/v2")) }
    try {
      scope.test(model, screen)
    } finally {
      scope.cancel()
    }
  }

  private fun linked(vararg more: Pair<String, String>) = Memory().apply { map += mapOf("token" to "Sam-account", *more) }

  private suspend fun AppModel.until(what: (BrowseState) -> Boolean) = withTimeout(8000) { browse.first(what) }

  private suspend fun AppModel.page(what: (Route.Who) -> Boolean = { !it.busy }) =
      until { (it.route as? Route.Who)?.let(what) == true }.route as Route.Who

  private suspend fun AppModel.homeOf(someone: Someone) = until { s -> s.route == Route.Home && s.hubs.any { it.title == "For ${someone.name}" } }

  private suspend fun AppModel.pick(someone: Someone) = chooseUser(page().people.first { it.name == someone.name })

  private suspend fun AppModel.become(someone: Someone) {
    if (browse.value.route !is Route.Who) whoIsWatching()
    pick(someone)
    someone.pin?.let(::typePin)
    homeOf(someone)
  }

  @Test
  fun `an account with nobody else is never asked`() {
    people = listOf(sam)
    val store = linked()
    run(store) { model, _ ->
      val routes = ArrayList<Route>()
      launch { model.browse.collect { routes += it.route } }
      model.start()
      model.homeOf(sam)
      assertTrue("$routes", routes.none { it is Route.Who })
      assertFalse(model.home.value.shared)
    }
    // The next start doesn't even wait for the list.
    run(store) { model, _ ->
      assertFalse(model.choosing)
      model.start()
      model.homeOf(sam)
    }
  }

  @Test
  fun `a switch takes everything along and leaves nothing behind`() {
    val store = linked("incognito" to "true", "libraries_m1" to "9=0")
    run(store) { model, screen ->
      model.start()
      assertNull("nobody is watching yet, so nobody's sign-in is given out", model.plexAccountToken())
      model.become(sam)
      assertEquals(listOf("Everything"), model.browse.value.sections.map { it.title })
      assertTrue(model.incognito.value)
      assertEquals("Sam-account", model.plexAccountToken())

      model.search("mine")
      model.play(MediaItem(ratingKey = "42", type = "movie"))
      withTimeout(8000) { model.playing.first { it?.plan != null } }
      val hooks = ArrayList<String?>()
      model.onSignOut { hooks += model.plexAccountToken() }
      model.become(kit)

      assertEquals("told while it was still Sam", listOf<String?>("Sam-account"), hooks)
      assertNull(model.playing.value)
      assertNull(screen.loaded)
      val shown = model.browse.value
      assertEquals("", shown.query)
      // (Sam hid "More" and turned incognito on: neither is Kit's doing)
      assertEquals(listOf("Cartoons", "More"), shown.sections.map { it.title })
      assertFalse(model.incognito.value)
      assertEquals("Kit-server", model.server?.token)
      assertEquals("Kit-account", model.plexAccountToken())
      assertEquals("Kit", model.accountName())
      assertEquals("the room announcements stay this account's", "Sam-account", model.deviceToken())
      assertEquals("Kit-server" to false, model.serverAccess("m1"))
      delay(300)
      assertTrue("$asked", synchronized(asked) { asked.none { it.second == null } })
      assertEquals("the main sign-in is kept as it was", "Sam-account", store.get("token"))
      // Back to the main user, whose own choices are still there.
      model.become(sam)
      assertEquals(listOf("Everything"), model.browse.value.sections.map { it.title })
      assertTrue(model.incognito.value)
      model.become(kit)
    }
    // Remembered on this device.
    run(store) { model, _ ->
      model.start()
      model.homeOf(kit)
      assertEquals("Kit", model.home.value.watching?.name)
      // Asked for at the start: nobody until someone is picked, whoever watched last.
      model.setAskAtStart(true)
    }
    run(store) { model, _ ->
      assertEquals(AppModel.NOBODY, model.person)
      model.start()
      model.page()
      assertNull(model.plexAccountToken())
      assertNull(model.serverAccess("m1"))
      model.pickServer(autoConnect = true)
      model.openHome()
      model.whoIsWatching()
      model.page()
      assertNull(model.server)
      model.back()
      // "Always use this user" on the page isn't a way past anyone's PIN: it counts once somebody is let in.
      model.askOnPage(false)
      assertFalse(model.page().ask)
      assertEquals("true", store.get("home_ask_at_start"))
      model.become(sam)
      assertNull(store.get("home_ask_at_start"))
    }
  }

  @Test
  fun `a wrong PIN is said, isn't kept, and lets nobody in`() {
    val store = linked()
    run(store) { model, _ ->
      model.start()
      model.become(kit)
      model.whoIsWatching()
      model.pick(sam)
      assertEquals("Sam", model.page().asking?.name)
      model.typePin("9x99")
      assertEquals(3, model.page().digits)
      model.erasePin()
      assertEquals(2, model.page().digits)
      model.typePin("99")
      val said = model.page { !it.busy && it.error != null }
      assertEquals("That PIN isn't right. Try again.", said.error)
      assertEquals(0, said.digits)
      assertEquals("Kit-account", model.plexAccountToken())
      // Back to the people, and from there to Kit's home.
      model.back()
      assertNull(model.page().asking)
      model.back()
      model.homeOf(kit)
      assertFalse("$store", store.map.values.any { "9999" in it })
      assertFalse(model.browse.value.toString().contains("9999"))
    }
  }

  @Test
  fun `going back from the choice of user or server returns to Settings`() {
    run(linked()) { model, _ ->
      model.start()
      model.become(kit)
      val pages = model.pages
      fun open() = pages.state.value.open
      suspend fun servers() = model.until { (it.route as? Route.PickServer)?.busy == false }.route as Route.PickServer
      pages.choose(SidePage.Settings)
      model.whoIsWatching()
      assertEquals(emptyList<SidePage>(), open())
      assertTrue(model.page().canLeave)
      // From a PIN to the people, and only then to Settings.
      model.pick(sam)
      model.back()
      assertNull(model.page().asking)
      assertEquals(emptyList<SidePage>(), open())
      model.back()
      assertEquals(Route.Home, model.browse.value.route)
      assertEquals(listOf(SidePage.Settings), open())

      // The server that was open stays open.
      val server = model.server
      model.pickServer()
      assertTrue(servers().canLeave)
      // Switch user is on that page too, and goes back to it.
      model.whoIsWatching()
      model.page()
      model.back()
      assertTrue(servers().canLeave)
      assertTrue(model.canGoBack)
      model.back()
      assertEquals(Route.Home, model.browse.value.route)
      assertEquals(listOf(SidePage.Settings), open())
      assertTrue(server != null && server === model.server)

      // Someone chosen goes on to Home, not back.
      model.whoIsWatching()
      model.pick(sam)
      model.typePin("1234")
      model.homeOf(sam)
      assertEquals(MenuPages.State(), pages.state.value)
    }
  }

  @Test
  fun `no connection and an ended sign-in are said`() {
    val store = linked()
    run(store) { model, _ ->
      model.start()
      model.become(kit)
      // Kit's sign-in ends: it doesn't fall back to the main user, and the device stays linked.
      ended = setOf(kit)
      model.pickServer(autoConnect = true)
      val page = model.page { !it.busy && it.error != null }
      assertEquals("Kit's sign-in has ended. Choose who's watching again.", page.error)
      assertFalse(page.canLeave)
      assertNull(model.plexAccountToken())
      assertEquals("Sam-account", store.get("token"))
      ended = emptySet()
      model.become(kit)
      // The main one ends too: linked again from the start, and Sam's own things aren't there for whoever does it.
      ended = setOf(sam)
      model.whoIsWatching()
      val out = model.until { (it.route as? Route.SignIn)?.code != null }.route as Route.SignIn
      assertEquals("Your Plex sign-in has ended. Link this device again to carry on.", out.note)
      assertNull(store.get("token"))
      assertNull(store.get("home_user"))
      assertEquals(AppModel.NOBODY, model.person)
    }
    ended = emptySet()
    val other = linked()
    run(other) { model, _ ->
      model.start()
      model.page()
      web.shutdown()
      model.pick(kit)
      assertEquals("No connection. Check your network and try again.", model.page { !it.busy && it.error != null }.error)
      assertTrue(model.choosing)
    }
  }

  @Test
  fun `a slow reply for the last person never reaches the next`() {
    run(linked()) { model, _ ->
      model.start()
      model.become(sam)
      slowPath = "/library/metadata/42"
      model.openItem(MediaItem(ratingKey = "42", type = "movie"))
      model.followOpen("42", 0, true)
      withTimeout(8000) { while (synchronized(asked) { asked.count { it.first == slowPath } } < 2) delay(10) }
      model.become(kit)
      slowPath = null
      slow.countDown()
      delay(500)
      assertNull(model.playing.value)
      assertNull(model.browse.value.detail)
      assertEquals(listOf("For Kit"), model.browse.value.hubs.map { it.title })
    }
  }

  @Test
  fun `someone taken out of the Home has to choose again`() {
    val store = linked()
    run(store) { model, _ ->
      model.start()
      model.become(kit)
    }
    // Their token still works, but the list no longer has them in it.
    listed = listOf(sam, Someone(3, "Pat", null, "Pat's"))
    run(store) { model, _ ->
      model.start()
      val page = model.page { !it.busy && it.error != null }
      assertEquals("Kit isn't in your Plex Home any more.", page.error)
      assertNull(model.server)
    }
  }

  @Test
  fun `own files and rooms are each person's`() {
    val store = linked("room_address" to "sams-friend.example", "room_code" to "ABCDEF", "room_houses" to "")
    run(store) { model, _ ->
      val device =
          object : LocalFiles {
            override val label = "This"

            override fun roots() = emptyList<LocalRoot>()
          }
      model.start()
      model.become(sam)
      val files = Files(this, model, store, device)
      val together = Together(model, this, store, OkHttpClient())
      files.add(app.stormlight.files.FoundServer(app.stormlight.files.ServerKind.Dlna, "NAS", "http://127.0.0.1:1/d.xml"))
      assertEquals(1, files.state.value.servers.size)
      assertEquals("ABCDEF", together.state.value.code6)
      model.become(kit)
      assertEquals(0, files.state.value.servers.size)
      assertEquals("", together.state.value.code6)
      assertEquals(RoomMode.Off, together.state.value.mode)
      // Signing out as Kit doesn't bring Sam's servers back either.
      model.signOut()
      assertEquals(0, files.state.value.servers.size)
      store.set("token", "Sam-account")
      model.whoIsWatching()
      model.become(sam)
      assertEquals(1, files.state.value.servers.size)
      assertEquals("ABCDEF", together.state.value.code6)
      files.close()
    }
  }

  /** Two whole apps in one room: what one throws arrives at the other as it was, and nonsense is left out. */
  @Test
  fun `what is thrown reaches the other app`() {
    run(linked()) { model, _ ->
      Relay(0, "ABC234", "secret", bindAddress = "127.0.0.1").use { relay ->
        val (one, two) = List(2) { Together(model, this, Memory(), OkHttpClient()) }
        for (app in listOf(one, two)) app.join("127.0.0.1:${relay.port}", "ABC234")
        withTimeout(8000) { for (app in listOf(one, two)) app.state.first { it.mode == RoomMode.Guest && it.people.size == 2 } }
        val at = V3(0f, 1.2f, 0f)
        one.threw(listOf(Thrown(Snack.Pie, at, V3(Float.NaN, 0f, 0f)), Thrown(Snack.Splat, at, at)))
        one.threw(listOf(Thrown(Snack.Pie, at, V3(0f, 3f, 8f)), Thrown(Snack.Duck, at, at)))
        val got = ArrayList<Thrown>()
        withTimeout(8000) {
          while (got.size < 2) {
            got += two.takeThrown()
            delay(20)
          }
        }
        assertEquals(listOf(Snack.Pie, Snack.Duck), got.map { it.kind })
        assertEquals(8f, got[0].velocity.z, 0.01f)
        assertEquals(0, one.takeThrown().size)
        // The other hits it, and then takes it in hand: the first hears which one that was.
        val hit = Thrown(Snack.Duck, V3(0f, 1.5f, 0f), V3(0f, 4f, 1f), got[1])
        two.threw(listOf(hit))
        two.threw(listOf(Thrown(Snack.Duck, hit.at, hit.velocity, gone = true)))
        val heard = ArrayList<Thrown>()
        withTimeout(8000) {
          while (heard.size < 2) {
            heard += one.takeThrown()
            delay(20)
          }
        }
        assertTrue(Thrown(Snack.Duck, at, at).same(heard[0].was))
        assertTrue(heard[1].gone && heard[1].same(hit))
        one.leave()
        two.leave()
      }
    }
  }

  /** Two whole apps in one room: what one does shows at the other, but only once they stop hiding such things. */
  @Test
  fun `a friend's emotes show to whoever doesn't hide them`() {
    run(linked()) { model, _ ->
      Relay(0, "ABC234", "secret", bindAddress = "127.0.0.1").use { relay ->
        val (one, two) = List(2) { Together(model, this, Memory(), OkHttpClient()) }
        for (app in listOf(one, two)) app.join("127.0.0.1:${relay.port}", "ABC234")
        withTimeout(8000) { for (app in listOf(one, two)) app.state.first { it.mode == RoomMode.Guest && it.people.size == 2 } }
        val cinema = app.stormlight.cinema.CinemaSettings(environment = app.stormlight.cinema.Environment.Void)
        val head = app.stormlight.party.Head(V3(0f, 1.2f, 0f), V3(0f, 0f, 1f), V3(0f, 1f, 0f))
        suspend fun names(seconds: Float): Set<String> {
          val out = HashSet<String>()
          repeat((seconds / 0.02f).toInt()) {
            for (app in listOf(one, two)) app.update(cinema, head, emptyList())
            out += two.figures(cinema, 0.02f).map { it.name }
            delay(20)
          }
          return out
        }
        val popcorn = app.stormlight.cinema.Finales.of("popcorn")
        assertTrue(model.reps.hidden.value)
        one.showReps(7)
        one.showFinale(popcorn)
        val hidden = names(1f)
        assertTrue("$hidden", hidden.any { it.startsWith("head") } && "rep7" !in hidden && "Popcorn" !in hidden)
        model.reps.hide(false)
        val late = names(0.6f)
        assertTrue("the count goes on, the finale was missed: $late", "rep7" in late && "Popcorn" !in late)
        delay(1000)
        one.showReps(12)
        one.showFinale(popcorn)
        val shown = names(1f)
        assertTrue("$shown", shown.containsAll(listOf("rep1", "rep2", "Popcorn")))
        assertTrue("not at the one who does it", one.figures(cinema, 0.02f).none { it.name.startsWith("rep") || it.name == "Popcorn" })
        model.reps.hide(true)
        assertTrue(names(0.2f).none { it.startsWith("rep") || it == "Popcorn" })
        model.reps.hide(false)
        one.showReps(0)
        names(0.3f)
        assertTrue(names(0.2f).none { it.startsWith("rep") || it == "Popcorn" })
        one.leave()
        two.leave()
      }
    }
  }

  /** Whole apps in one room, the last of which comes late: each sees the others as they made themselves, and how they hold their hands. */
  @Test
  fun `everyone in a room sees everyone's avatar`() {
    run(linked()) { model, _ ->
      Relay(0, "ABC234", "secret", bindAddress = "127.0.0.1").use { relay ->
        val other = AppModel(this, linked(), Everything, "Test", "Test", "1", Screen()) { PlexAccount(it, web.url("/api/v2")) }
        val late = AppModel(this, linked(), Everything, "Test", "Test", "1", Screen()) { PlexAccount(it, web.url("/api/v2")) }
        val looks = List(3) { app.stormlight.cinema.Avatar.random(kotlin.random.Random(it)) }
        val (one, two, three) = listOf(model, other, late).map { Together(it, this, Memory(), OkHttpClient()) }
        model.avatar.save(looks[0])
        suspend fun Together.enter(people: Int) {
          join("127.0.0.1:${relay.port}", "ABC234")
          withTimeout(8000) { state.first { it.mode == RoomMode.Guest && it.people.size == people } }
        }
        fun Together.others() = state.value.people.filter { !it.me }.map { it.avatar }.toSet()
        suspend fun Together.see(vararg wanted: app.stormlight.cinema.Avatar) =
            withTimeout(8000) { state.first { s -> s.people.filter { !it.me }.map { it.avatar }.toSet() == wanted.toSet() } }
        one.enter(1)
        two.enter(2)
        two.see(looks[0])
        // The second hasn't made one, so the room gives them one.
        assertTrue(one.others().single() in List(8) { app.stormlight.cinema.Avatar.starter(it) })
        // Made while in the room.
        other.avatar.save(looks[1])
        one.see(looks[1])
        // Several quick changes: the last is what counts.
        repeat(12) { model.avatar.save(app.stormlight.cinema.Avatar.random(kotlin.random.Random(100 + it))) }
        model.avatar.save(looks[2])
        two.see(looks[2])
        three.enter(3)
        three.see(looks[2], looks[1])

        val cinema = app.stormlight.cinema.CinemaSettings(environment = app.stormlight.cinema.Environment.Void)
        val head = app.stormlight.party.Head(V3(0f, 1.2f, 0f), V3(0f, 0f, 1f), V3(0f, 1f, 0f))
        val at = V3(0.2f, 1.1f, 0.4f)
        val fist = app.stormlight.cinema.HandPose(true, at, V3(0f, 1f, 0f), V3(0f, 0f, -1f), app.stormlight.cinema.HandPose.Fist)
        var seen = emptyList<app.stormlight.cinema.Figure>()
        repeat(60) {
          one.update(cinema, head, listOf(app.stormlight.party.HandState(at, null, fist)))
          two.update(cinema, head, emptyList())
          seen = two.figures(cinema, 0.02f)
          delay(20)
        }
        // Two hands each for the one who sent some; the late one has sent no place yet.
        val hands = seen.filter { it.name.startsWith("hand") }
        assertEquals("${seen.map { it.name }}", 2, hands.size)
        val right = hands.single { it.name.endsWith(".1") }
        // A fist is shorter than a hand at rest.
        fun reach(figure: app.stormlight.cinema.Figure) = (0 until figure.mesh.vertexCount).maxOf { figure.mesh.positions[it * 3 + 2] }
        assertTrue("${reach(right)}", reach(right) < reach(hands.single { it !== right }) - 0.02f)
        assertEquals("it points up", 90f, right.pitch, 4f)
        for (app in listOf(one, two, three)) app.leave()
        assertTrue(two.figures(cinema, 0.02f).isEmpty())
      }
    }
  }

  @Test
  fun `a Plex that can't list Homes changes nothing for the account`() {
    homeStatus = 404
    run(linked()) { model, _ ->
      model.start()
      model.homeOf(sam)
      assertEquals("Sam-account", model.plexAccountToken())
      assertEquals("", model.person)
    }
  }

  @Test
  fun `a picture's request carries only the sign-in of the server it is on`() {
    run(linked()) { model, _ ->
      model.start()
      model.become(kit)
      assertEquals(mapOf("X-Plex-Token" to "Kit-server"), model.pictureHeaders(web.url("/photo/x").toString()))
      assertEquals(emptyMap<String, String>(), model.pictureHeaders("https://plex.tv/users/u2/avatar"))
      assertEquals(emptyMap<String, String>(), model.pictureHeaders("https://${web.hostName}:${web.port}/x"))
    }
  }
}
