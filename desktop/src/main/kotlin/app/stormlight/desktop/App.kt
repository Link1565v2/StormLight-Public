package app.stormlight.desktop

import app.stormlight.scene.HandInput
import app.stormlight.scene.*

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shadow
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import app.stormlight.AppModel
import app.stormlight.cinema.ChosenFinale
import app.stormlight.cinema.PadAction
import app.stormlight.cinema.PanelMove
import app.stormlight.cinema.PanelSize
import app.stormlight.cinema.RepCounter
import app.stormlight.cinema.GestureShow
import app.stormlight.cinema.SeatPick
import app.stormlight.cinema.SidePush
import app.stormlight.Route
import app.stormlight.cinema.CinemaLayout
import app.stormlight.cinema.CinemaSettings
import app.stormlight.cinema.Hand
import app.stormlight.cinema.HandPose
import app.stormlight.cinema.Items
import app.stormlight.cinema.Motion
import app.stormlight.cinema.Snack
import app.stormlight.cinema.hit
import app.stormlight.cinema.Snacks
import app.stormlight.cinema.Venue
import app.stormlight.cinema.Environment
import app.stormlight.cinema.Projection
import app.stormlight.cinema.V3
import app.stormlight.cinema.VideoFormat
import app.stormlight.plex.PlexAccount
import app.stormlight.ui.BrowsePanel
import app.stormlight.cinema.Figure
import app.stormlight.party.HandState
import app.stormlight.party.Head
import app.stormlight.party.RoomMode
import app.stormlight.party.Together
import app.stormlight.stepBack
import app.stormlight.ui.ControlsPanel
import app.stormlight.stormamp.Music
import app.stormlight.stormamp.StormAmpLink
import app.stormlight.stormamp.Visualiser
import app.stormlight.update.UpdateKind
import app.stormlight.update.UpdateSource
import app.stormlight.update.Updates
import app.stormlight.ui.MusicScreen
import java.util.concurrent.Executors
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Forum
import androidx.compose.material.icons.filled.PowerSettingsNew
import androidx.compose.material.icons.filled.Security
import androidx.compose.material.icons.filled.ViewInAr
import app.stormlight.ui.PcRow
import app.stormlight.ui.PcSettings
import app.stormlight.ui.PcSwitch
import kotlin.math.abs
import kotlin.math.roundToInt
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.asCoroutineDispatcher
import kotlinx.coroutines.cancel
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.launch
import kotlinx.coroutines.runBlocking
import okhttp3.HttpUrl.Companion.toHttpUrl
import org.joml.Quaternionf
import org.joml.Vector3f
import org.lwjgl.openxr.XR10.XR_SESSION_STATE_FOCUSED

/**
 * Connects the app's state, the panels and the input. State and Compose panels live on the UI
 * thread. The public functions here belong to the graphics thread, which reads state and posts
 * input back.
 */
class App(private val options: Options, quit: () -> Unit) {
  private val executor = Executors.newSingleThreadExecutor { Thread(it, "ui") }
  private val dispatcher = executor.asCoroutineDispatcher()
  private val scope = CoroutineScope(SupervisorJob() + dispatcher)

  val player = MpvPlayer(::onUi)
  private val environments = MutableStateFlow(Environment.menu - Environment.Room)
  private val posters = Posters { model }

  lateinit var model: AppModel
    private set

  lateinit var together: Together
    private set
  private lateinit var voice: DesktopVoice

  /** The speakers and microphones, and which to use. */
  lateinit var sound: DesktopSound
    private set

  val boards: List<SceneBoard>

  /** StormAmp, the music player: the link to it, and its part of the menu with the songs it plays. */
  lateinit var stormAmp: StormAmpLink
    private set

  lateinit var music: Music
    private set

  /** The viewer's own files, in the menu. */
  lateinit var files: app.stormlight.files.Files
  private lateinit var updates: Updates
    private set

  /** On Linux, where the tray's icon may have no place to show, its two switches are in Settings as well. */
  private val pcSettings by lazy {
      if (PcSystem.current !== LinuxSystem) PcSettings(discord = discordRow, devices = connectDevice, firewall = firewallRow)
      else {
        val headset = HeadsetSwitch(options.data)
        val startup = PcSystem.current.startup
        PcSettings(
            listOf(
                PcSwitch("Use a VR headset", { if (it) "On: looks for one each time StormLight opens" else "Off: opens on the monitor, from the next time" },
                    Icons.Default.ViewInAr, { headset.on }, { headset.on = it }),
                PcSwitch(PcSystem.current.startupLabel, { if (it) "On: waits in the background and passes friends on to your rooms" else "Off: StormLight runs only when you open it" },
                    Icons.Default.PowerSettingsNew, { startup.on }, startup::set),
            ),
            steamTitle = "Add to Steam",
            discord = discordRow,
            devices = connectDevice)
      }
  }

  /** What plays, on the viewer's Discord profile. */
  private val discordLink =
      DiscordLink(if (options.discord != null) "1" else DISCORD_APP_ID, { if (options.discordOff) emptySequence() else PcSystem.current.discord(options.discord) })
  private lateinit var discord: app.stormlight.discord.DiscordStatus
  private val discordRow = PcRow("Show on Discord", Icons.Default.Forum, { discordAbout() }, { discord.on.collectAsState().value }) { discord.set(!discord.on.value) }

  /** The tray hears headsets and phones, so it connects them too. */
  private val connectDevice = if (options.tray) ({ kotlin.concurrent.thread(isDaemon = true) { Tray.ask("pair") }; Unit }) else null

  private val firewallRow =
      Firewall.offered()?.let { firewall ->
        PcRow(
            "Let other devices in", Icons.Default.Security,
            about = {
              androidx.compose.runtime.LaunchedEffect(Unit) { firewall.look() }
              when (firewall.state.collectAsState().value) {
                Firewall.State.Unknown -> "Looking at Windows Firewall…"
                Firewall.State.Asking -> "Windows is asking on the PC's monitor: say yes there"
                Firewall.State.On -> "On: headsets, phones and friends can reach this PC through Windows Firewall"
                Firewall.State.Off -> "Off: Windows Firewall may keep headsets, phones and friends out. Windows asks before it changes"
                Firewall.State.Blocked -> "Windows Firewall keeps headsets, phones and friends out. Press to let them in"
                Firewall.State.Declined -> "Windows wasn't told yes, so nothing changed. Press to try again"
                Firewall.State.Failed -> "Windows Firewall couldn't be read or changed. Someone else may manage it on this PC"
              }
            },
            on = { firewall.state.collectAsState().value == Firewall.State.On },
            flip = firewall::flip)
      }

  @Composable
  private fun discordAbout(): String {
    val on by discord.on.collectAsState()
    val incognito by model.incognito.collectAsState()
    val state by discordLink.state.collectAsState()
    return when {
      DISCORD_APP_ID.isEmpty() && options.discord == null -> "Not ready yet: StormLight has no Discord application"
      !on -> "Off: can show what you play from Plex and StormAmp, never your files"
      incognito -> "Nothing is shown while incognito is on"
      else ->
          when (val now = state) {
            is DiscordState.Refused -> "Discord said: ${now.why}"
            DiscordState.Connected -> "Connected. Shows Plex and StormAmp, never your own files"
            else -> "Waiting for the Discord app on this PC"
          }
    }
  }

  /** StormAmp's own visualisers on the big screen: a page of its own, only looked at (Chromium, started when first wanted). */
  private val web = WebPanel(1920, 1200, 1.5, options.cache)

  /** [Music.typing] as the UI thread last saw it, for the window's thread to read. */
  @Volatile private var musicSearch = false

  /** True while StormAmp's search is open in the menu: what the keyboard types goes to [Music.type]. */
  val musicTyping
    get() = musicSearch && music.menuOpen

  /** True while a headset shows the cinema: just the film on the monitor isn't offered then. */
  val headsetOn = MutableStateFlow(false)

  /** How the window shows now, and the view just picked from the menu, for the window to take up. */
  val viewMode = MutableStateFlow(app.stormlight.ui.ViewMode.Window)
  @Volatile var viewWanted: app.stormlight.ui.ViewMode? = null
  private val view =
      app.stormlight.ui.ViewSwitch(viewMode) {
        // The window first: it then knows this full screen was asked for, not just the film's own.
        viewWanted = it
        // With a song on, "just the film" is just its visualiser, for this song's while only.
        if (songShown) plainSong = it == app.stormlight.ui.ViewMode.FilmFull
        else model.setPlainFilm(it == app.stormlight.ui.ViewMode.FilmFull)
      }

  /** True while the player bar has the say: a film or a song is on, and the menu isn't asked for over it. */
  val barMode
    get() = music.barMode

  /** True while a song is what the big screen shows. */
  val songShown
    get() = model.playing.value == null && music.onScreen

  /**
   * Just the song's visualiser fills the window, with no cinema or menu round it (F, or Full screen in the
   * menus), until F or Esc. Never kept: the menu is where songs are chosen, so each visit starts in the cinema.
   */
  @Volatile var plainSong = false

  /**
   * Where the player bar goes while the window shows just the film (see
   * [app.stormlight.cinema.PlainView]), or null while it shows the cinema.
   */
  @Volatile var plainBar: Board? = null

  /**
   * Where the player bar goes while the window shows the cinema without a headset: along the
   * bottom of the view. The tray it sits on in a headset is below what a window shows, so on a
   * monitor the bar was never seen. Null in a headset.
   */
  @Volatile var windowBar: Board? = null

  // ---- Moving the menu and the player bar ----

  /**
   * The bars under the menu and the player bar that move them. In a headset a panel goes round the
   * viewer, as in the headset versions ([PanelMove]).
   */
  private lateinit var bars: PanelBars
  val grabBars
    get() = bars.shown

  /** True while the pointer is on one of those bars, or holds it. */
  val onGrabBar
    get() = bars.hovered != null || panelGrip != null

  /** How far a panel has been slid on a monitor, in its usual widths and heights, and how big it is. */
  private class Slide(val key: String) {
    @Volatile var across = 0f
    @Volatile var up = 0f
    val size = PanelSize()

    /** The panel as it is without any of that, or null while it doesn't show. */
    var usual: Board? = null
    /** The height above the bar's middle of the panel's, and how much of the panel is there to be seen. */
    var below = 0f
    var filled = 1f
  }

  /** What the window shows without a headset, from [eye]: half its height and width at a metre away, and its height in pixels. */
  class FlatView(val eye: Vector3f, val forward: Vector3f, val up: Vector3f, val tall: Float, val wide: Float, val pixels: Int)

  @Volatile var flatView: FlatView? = null

  /** What the label beside a bar says while the mouse is on it, or null. */
  private val barTip = MutableStateFlow("")

  /** That label, while it shows. Like [hints] it isn't one of [boards]. */
  lateinit var tip: SceneBoard
    private set

  /**
   * On a monitor the panels lie flat against the view, and turning them about the viewer skews
   * them. So without a headset they slide flat instead, across and up.
   */
  private val slides = arrayOf(Slide("menu_slide"), Slide("bar_slide"))
  private val flat
    get() = !headsetOn.value
  private lateinit var settings: app.stormlight.Store

  /**
   * A panel being slid, by the spot at [u], [v] on it that was taken hold of. [byBar]: that is on the bar under it, where
   * the wheel resizes it.
   */
  private class PanelGrip(val index: Int, var u: Float, var v: Float, val byBar: Boolean)

  private var panelGrip: PanelGrip? = null
  private var panelHeld = false

  /** A panel slid flat, across and up its own plane, and as big as it was made: its bar stays where it is. */
  private fun Slide.placed(): Board? {
    val board = usual ?: return null
    val scale = size.shown
    if (across == 0f && up == 0f && scale == 1f) return board
    val rise = (scale - 1) * below / board.height
    return Board(Vector3f(board.point(0.5f + across, 0.5f - up - rise)), board.width * scale, board.height * scale, board.tilt, board.yaw)
  }

  /** Puts panel [index], usually at [board], where it was slid to. [share]: its bar's length against its width. [units]: its width in its own units. */
  private fun slide(index: Int, board: Board?, share: Float, units: Int, filled: Float = 1f): Board? {
    val slide = slides[index]
    slide.usual = board
    if (board == null) return null
    slide.below = PanelMove.below(board.width, board.height, share)
    slide.filled = filled
    val view = flatView ?: return slide.placed()
    val away = view.eye.distance(board.centre)
    val (wide, tall) = 2 * away * view.wide to 2 * away * view.tall
    val shows = board.height * filled + (slide.below - board.height / 2) * 1.4f
    slide.size.limits =
        PanelSize.windowed(board.width / wide, shows / tall, board.width / tall * view.pixels / units)
    return slide.placed()
  }

  /** Slides a panel that has grown over the window's top edge back down, as far as there is room under it. */
  private fun keepInView(slide: Slide) {
    val view = flatView ?: return
    val usual = slide.usual ?: return
    val board = slide.placed() ?: return
    fun height(v: Float) = Vector3f(board.point(0.5f, v)).sub(view.eye).let { it.dot(view.up) / it.dot(view.forward).coerceAtLeast(0.01f) / view.tall }
    val over = height(1 - slide.filled) - 0.98f
    val under = height(0.5f + slide.below / usual.height * 1.05f) + 0.98f
    val down = minOf(over, under)
    if (down > 0f) slide.up = (slide.up - down * view.tall * view.eye.distance(board.centre) / usual.height).coerceIn(-SLIDE_DOWN, SLIDE_UP)
  }

  /** The menu (0) or the player bar (1) under a pointer, or null. */
  private fun panelUnder(ray: Ray): Int? =
      (0..1)
          .mapNotNull { i -> boards[i].board?.hit(ray)?.takeIf { it.inside && (i == 0 || it.v >= 1 - barFilled) }?.let { i to it.distance } }
          .minByOrNull { it.second }
          ?.first

  /**
   * Moves the menu or the player bar along with the mouse on a monitor. The middle button takes
   * hold anywhere on a panel, and the left one ([pulled]) of the bar under it. While its bar is held, [wheel] makes the
   * panel bigger (more than 0) or smaller. Returns whether a panel is being moved.
   */
  fun movePanel(ray: Ray, middle: Boolean, pulled: Boolean, wheel: Float, seconds: Float): Boolean {
    model.panelSizes.take(
        set = { index, size ->
          slides[index].size.set(size)
          keep(slides[index])
        },
        reset = ::resetPanels)
    bars.hovered = bars.at(ray)?.first
    val held = middle || pulled
    val started = held && !panelHeld
    panelHeld = held
    if (!held) {
      panelGrip?.let { keep(slides[it.index]) }
      panelGrip = null
    } else if (started) {
      val bar = bars.hovered
      val index = bar ?: if (middle) panelUnder(ray) else null
      panelGrip = index?.let { i -> boards[i].board?.hit(ray)?.let { PanelGrip(i, it.u, it.v, byBar = bar != null) } }
    }
    val grip = panelGrip
    if (grip?.byBar == true) slides[grip.index].size.grow(wheel)
    for ((i, slide) in slides.withIndex()) {
      val before = slide.size.shown
      val changed = slide.size.step(seconds)
      if (grip?.index == i) follow(slide, grip, ray)
      if (changed && slide.size.shown > before) {
        keepInView(slide)
        // (The pointer now holds whatever spot of it that put there.)
        if (grip?.index == i) slide.placed()?.hit(ray)?.let {
          grip.u = it.u
          grip.v = it.v
        }
      }
    }
    model.panelSizes.show(slides[0].size.asked, slides[1].size.asked)
    showTip(grip)
    if (grip == null) return false
    bars.hovered = grip.index
    lastActivity = System.nanoTime()
    return true
  }

  /** True while the mouse is on a bar, held or not. */
  val overGrabBar
    get() = bars.hovered != null && panelGrip?.byBar != false

  /** True while the wheel is for the panel whose bar the mouse holds. */
  val wheelSizes
    get() = panelGrip?.byBar == true

  /** The spot of a panel that was taken hold of stays under the pointer. */
  private fun follow(slide: Slide, grip: PanelGrip, ray: Ray) {
    val hit = slide.placed()?.hit(ray) ?: return
    slide.across = (slide.across + (hit.u - grip.u) * slide.size.shown).coerceIn(-SLIDE_ACROSS, SLIDE_ACROSS)
    slide.up = (slide.up - (hit.v - grip.v) * slide.size.shown).coerceIn(-SLIDE_DOWN, SLIDE_UP)
  }

  private fun keep(slide: Slide) {
    val place = "${slide.across},${slide.up},${slide.size.asked}"
    onUi { settings.set(slide.key, place) }
  }

  /** A label beside the bar the mouse is on says what it does, and how big the panel is while it is held. */
  private fun showTip(grip: PanelGrip?) {
    val index = grip?.index ?: bars.hovered
    val view = flatView
    val bar = index?.let { bars.of(it) }
    val board = index?.let { boards[it].board }
    if (view == null || bar == null || board == null || grip?.byBar == false) {
      tip.board = null
      return
    }
    val size = slides[index].size
    val percent = "${(size.asked.coerceIn(size.limits) * 100).roundToInt()}%"
    barTip.value =
        if (grip == null) "Drag to move. Hold and scroll to resize"
        else if (size.atMost) "$percent, as big as fits here"
        else if (size.atLeast) "$percent, any smaller is hard to read"
        else "$percent. Scroll up for smaller, down for bigger"
    // As many of the window's pixels high whatever the panel's size, beside the bar.
    val centre = Vector3f(bar.centre.x, bar.centre.y, bar.centre.z)
    val tall = 2 * view.eye.distance(centre) * view.tall * TIP_TALL
    val wide = tall * tip.panel.width / tip.panel.height
    val right = Vector3f(board.point(1f, 0.5f)).sub(board.point(0f, 0.5f)).normalize()
    tip.board = Board(centre.fma(bar.width / 2 + tall * 0.4f + wide / 2, right), wide, tall, board.tilt, board.yaw)
  }

  /** Puts the menu and the player bar back where they belong, at their usual sizes (the Home key). */
  fun resetPanels() {
    bars.move.reset()
    for (slide in slides) {
      slide.across = 0f
      slide.up = 0f
      slide.size.set(1f)
      onUi { settings.set(slide.key, null) }
    }
  }

  /** The boards a pointer can click: the menu and the player bar. (A song on the big screen is only looked at.) */
  val pointable: List<SceneBoard>
    get() = listOf(boards[0], boards[1])

  init {
    val panels =
        runBlocking(dispatcher) {
          val api = options.account?.toHttpUrl()
          // One copy of the settings: two would each write back their own and lose the other's.
          val store = FileStore(options)
          settings = store
          bars = PanelBars(PanelMove(store::get) { key, value -> onUi { store.set(key, value) } })
          for (slide in slides) {
            val saved = store.get(slide.key)?.split(',')?.mapNotNull { it.toFloatOrNull() }
            if (saved?.size == 2 || saved?.size == 3) {
              slide.across = saved[0].coerceIn(-SLIDE_ACROSS, SLIDE_ACROSS)
              slide.up = saved[1].coerceIn(-SLIDE_DOWN, SLIDE_UP)
              saved.getOrNull(2)?.let(slide.size::restore)
            }
          }
          model =
              AppModel(
                  scope = scope,
                  store = store,
                  device = DesktopCapabilities,
                  platform = PcSystem.current.name,
                  deviceName = "PC VR",
                  version = VERSION,
                  player = player,
                  accountFactory = { if (api != null) PlexAccount(it, api) else PlexAccount(it) },
              )
          player.model = model
          model.panelSizes.offered.value = true
          model.reps.sees.value = true
          together = Together(model, scope, store, model.http.client)
          // Before the panels, which show the sound page.
          voice = DesktopVoice(together)
          sound = DesktopSound(store, player, voice)
          // From the tray, the tray passes rooms on; otherwise this window does.
          if (!options.tray) together.offerForwarding { DevicesDiscord.roomKeys(options) }
          stormAmp =
              StormAmpLink(
                  scope,
                  store,
                  model::plexAccountToken,
                  model::accountName,
                  { model.serverId },
                  "StormLight on PC",
              )
          music = Music(scope, model, stormAmp)
          files = app.stormlight.files.Files(scope, model, store, PcFiles)
          discord = app.stormlight.discord.DiscordStatus(scope, model, music, discordLink)
          updates =
              Updates(
                  scope, store, VERSION, PcSystem.current.updateKind, PcSystem.current.updater(options, quit),
                  options.updates?.let(UpdateSource::local) ?: UpdateSource.GitHub,
                  busy = { model.playing.value != null || together.active || music.state.value.now?.playing == true },
              )
          // Signing out of Plex takes the previous person's StormAmp sign-ins and room with it.
          model.onSignOut {
            stormAmp.personLeaves()
            posters.forget()
            together.leave()
          }
          // StormAmp goes on as whoever is picked.
          model.onPersonChange { stormAmp.follow(model.linked) }
          listOf(
              UiPanel(1280, 800, 1.5f, dispatcher) { Browse() },
              UiPanel(1056, 653, 1.5f, dispatcher) { Controls() },
              UiPanel(1280, 240, 1f, dispatcher) { Subtitles() },
              // The big screen while a song plays, 16:10. Its bars move every frame, so it is drawn at 1280 by
              // 800 rather than the menu's 1920 by 1200: under half the work for the UI thread each time.
              UiPanel(1280, 800, 1f, dispatcher) { DesktopUi(posters) { MusicScreen(music) } },
              UiPanel(420, 34, 2f, dispatcher) { DesktopUi(posters) { BarTip(barTip.collectAsState().value) } },
          )
        }
    player.createRenderer()
    // The menu, the player bar, the subtitles, the song on the big screen (MUSIC), and StormAmp's own
    // visualisers there instead (WEB).
    boards = panels.dropLast(1).map(::SceneBoard) + SceneBoard(web)
    tip = SceneBoard(panels.last())
    web.onTitle = { title -> onUi { music.vizTitle(title) } }
    web.onFailed = { onUi { music.vizFailed() } }
    web.onConsole = { line -> if (line.startsWith(Music.VIZ_SAYS)) onUi { music.vizMessage(line) } }
    // StormAmp's page is open only while it shows; put away, Chromium draws nothing and has no sign-in.
    scope.launch {
      combine(music.state, model.playing) { state, playing ->
            state.visualiser == Visualiser.StormAmp && state.now != null && playing == null
          }
          .distinctUntilChanged()
          .collectLatest { shown ->
            if (!shown) return@collectLatest web.close()
            while (true) {
              // (opening again the page that is open does nothing; another StormAmp's replaces it)
              val url = music.vizUrl
              if (url == null) web.close()
              else {
                web.open(url, music.vizCookie?.second)
                music.vizScript()?.let(web::run)
              }
              delay(500)
            }
          }
    }
    scope.launch { music.vizCommands.collect { web.run(it) } }
    scope.launch {
      while (true) {
        // A panel that isn't showing draws nothing (see UiPanel.tick).
        panels.forEach(UiPanel::tick)
        musicSearch = music.typing
        delay(12)
      }
    }
    scope.launch {
      combine(model.playing, model.cinema) { playing, cinema ->
            Triple(playing?.plan?.session, playing?.format, cinema.subtitleScale)
          }
          .distinctUntilChanged()
          .collect { (_, format, scale) -> format?.let { player.setSubtitleStyle(it, scale) } }
    }
    scope.launch {
      together.state.collect { voice.set(listening = together.active, talking = together.active && it.mic) }
    }
    onUi {
      model.start()
      updates.start()
      discord.start()
    }
  }

  fun onUi(action: () -> Unit) {
    scope.launch { action() }
  }

  /** Passthrough is only offered when the headset can do it. */
  fun setPassthrough(available: Boolean) {
    val offered = if (available) Environment.menu else Environment.menu - Environment.Room
    environments.value = offered
    onUi {
      val cinema = model.cinema.value
      if (cinema.environment !in offered) {
        model.setCinema(cinema.copy(environment = Environment.Theatre))
      }
    }
  }

  fun close() {
    discordLink.close()
    voice.set(listening = false, talking = false)
    runBlocking(dispatcher) {
      together.leave()
      music.stop()
      model.closePlayer()
      files.close()
    }
    Thread.sleep(400) // Time to tell the server where the viewer stopped.
    // Nothing may reach mpv once it's destroyed: the sound devices' thread stops, the UI's work
    // is cancelled, and whatever the UI thread is in the middle of finishes first.
    sound.close()
    scope.cancel()
    web.close()
    runCatching { executor.submit(Runnable {}).get() }
    player.close()
    executor.shutdown()
  }

  // ---- Panel contents ----

  @Composable
  private fun Browse() =
      DesktopUi(posters) {
        val state by model.browse.collectAsState()
        val places by environments.collectAsState()
        val headset by headsetOn.collectAsState()
        BrowsePanel(model, places, together, sound, onClose = music::closeMenu, keyboard = true, stormAmp = stormAmp, music = music, files = files, steam = SteamAgain.action, pc = pcSettings, plain = true, view = view.takeUnless { headset }, updates = updates)
      }

  @Composable
  private fun Controls() =
      DesktopUi(posters) {
        val places by environments.collectAsState()
        val headset by headsetOn.collectAsState()
        ControlsPanel(model, places, onSheet = { sheetOpen = it }, together = together, onFilled = { barFilled = it }, plain = !headset, view = view.takeUnless { headset }, music = music) {
          showControls(false)
        }
      }

  @Composable
  private fun Subtitles() {
    val line by player.subtitle.collectAsState()
    val cinema by model.cinema.collectAsState()
    Box(Modifier.fillMaxSize().padding(8.dp), contentAlignment = Alignment.BottomCenter) {
      Text(
          line,
          style =
              TextStyle(
                  color = Color.White,
                  fontSize = 46.sp * cinema.subtitleScale,
                  lineHeight = 54.sp * cinema.subtitleScale,
                  fontWeight = FontWeight.Medium,
                  textAlign = TextAlign.Center,
                  shadow = Shadow(Color.Black, blurRadius = 8f),
              ),
      )
    }
  }

  /** Makes the card that lists the mouse and keyboard controls, to fit the window. */
  val hintsCard = HintsCard(scope, dispatcher) { DesktopUi(posters, it) }

  /** That card, while the window shows it. It isn't one of [boards]: it goes in front of them all. */
  var hints: SceneBoard? = null

  // ---- Where the panels float ----

  @Volatile private var controlsVisible = false
  @Volatile private var sheetOpen = false

  /**
   * How much of the player bar's panel is filled, from the bottom. The rest, where its settings
   * sheet opens, is see-through, and pointers pass through it.
   */
  @Volatile private var barFilled = 1f
  private var lastActivity = 0L
  /** What the player bar was last up for: nothing (0), a film (1) or a song (2). */
  private var wasPlaying = 0
  private var wasFailed = false
  private var shownInvite: app.stormlight.party.OpenRoom? = null

  /** Once per frame, after [Stage.update]. */
  fun updateBoards(stage: Stage, head: V3? = null, seconds: Float = 0f) {
    placement = stage.placement
    val playing = model.playing.value
    val tune = music.state.value.now.takeIf { playing == null }
    // The bar comes up for a film or a song as it starts, and again when the menu over it is put away.
    val barFor = if (!barMode) 0 else if (playing != null) 1 else 2
    if (barFor == 0) controlsVisible = false else if (barFor != wasPlaying) showControls(true)
    wasPlaying = barFor
    stage.songPlaying = tune?.playing == true && tune.error == null
    // An invitation during a film brings up the player bar, where it shows, and keeps it up.
    val invite = together.state.value.invite
    if (invite != null && playing != null && invite !== shownInvite) showControls(true)
    if (invite != null && playing == null && invite !== shownInvite) onUi { music.openMenu() }
    shownInvite = invite
    // A photo that can't be shown says so on the bar, which may have put itself away.
    if (playing?.isPhoto == true && playing.error != null && !wasFailed) showControls(true)
    wasFailed = playing?.error != null
    val idle = model.barHide.value.due((System.nanoTime() - lastActivity) / 1_000_000)
    if (idle && invite == null && playing?.playing == true && playing.error == null) controlsVisible = false
    if (idle && stage.songPlaying && !sheetOpen) controlsVisible = false

    val eye = if (flat) stage.eye else bars.eyes(head, stage.eye, music.menuOpen || controlsVisible, seconds)
    val (browse, controls, subtitles) = boards
    // The menu gives way to the player bar while a film or a song is on, unless it is asked for over them.
    val justSong = plainSong && songShown && barFor != 0
    browse.board =
        if (music.menuOpen) {
          val cinema = model.cinema.value
          panelBoard(eye, if (flat) CinemaLayout.menuInWindow(cinema) else CinemaLayout.menuSpot(cinema), 1.95f, 1.22f, CinemaLayout.panels(cinema).menuScale)
        } else null
    // Below the screen and tilted up, like a tray, clear of the seat in front.
    controls.board =
        if (controlsVisible && plainBar != null) plainBar
        else if (controlsVisible && windowBar != null) windowBar
        else if (controlsVisible) {
          val cinema = model.cinema.value
          panelBoard(eye, CinemaLayout.traySpot(cinema), 0.8f, 0.495f, CinemaLayout.panels(cinema).trayScale)
        } else null
    // Each where the viewer has moved it to. In a window they are on top of everything, or a seat would hide a low one's bar.
    for (item in listOf(browse, controls, tip)) item.overRoom = flat
    stage.grabBarsOverRoom = flat
    if (flat) {
      browse.board = slide(0, browse.board, share = 0.2f, units = 1280)
      controls.board = slide(1, controls.board, share = 0.12f, units = 1056, filled = barFilled)
      bars.under(0, browse.board)
      // Just the film has the bar along the bottom edge, with no room under it.
      bars.under(1, controls.board.takeIf { plainBar == null }, share = 0.12f)
    } else {
      tip.board = null
      browse.board = bars.place(0, browse.board, eye)
      controls.board = bars.place(1, controls.board, eye)
    }
    val separate = playing != null && playing.format != VideoFormat()
    subtitles.board =
        if (separate && player.subtitle.value.isNotBlank()) subtitleBoard(stage) else null
    hints?.let { it.panel.upload(it.picture) }
    // A song's cover, name and bars where the screen is, 16:10, while one plays and no film does.
    // The screen's frame and curtains fit it while it shows (Stage.page).
    val musicShown = playing == null && music.onScreen
    val screen = if (musicShown) CinemaLayout.page(model.cinema.value.let { if (justSong) app.stormlight.cinema.PlainView.settings(it) else it }) else null
    stage.page = screen
    val song =
        screen?.let {
          Board(Vector3f(it.x, it.y, it.z), it.width, it.height, -toRadians(it.pitch), toRadians(it.yaw))
        }
    // StormAmp's own visualisers, when picked, are its page in the same place instead.
    val page = musicShown && music.state.value.visualiser == Visualiser.StormAmp
    boards[MUSIC].board = song.takeUnless { page }
    boards[WEB].board = song.takeIf { page }
    for (item in boards) {
      item.panel.visible = item.board != null
      if (item.board != null) item.panel.upload(item.picture)
    }
    tip.panel.visible = tip.board != null
    if (tip.board != null) tip.panel.upload(tip.picture)
  }

  private fun panelBoard(eye: Vector3f, spot: CinemaLayout.PanelSpot, width: Float, height: Float, scale: Float) =
      Board(Vector3f(eye).add(spot.offset.x, spot.offset.y, spot.offset.z), width * scale, height * scale, toRadians(spot.tilt), toRadians(spot.yaw))

  private fun subtitleBoard(stage: Stage): Board {
    val eye = stage.eye
    val screen = stage.placement ?: return Board(Vector3f(eye).add(0f, -0.9f, 3f), 2.4f, 0.45f)
    val width = screen.width * 0.8f
    val height = width * 240 / 1280
    // A little in front, so 3D effects rarely poke through the text.
    val away = eye.distance(screen.x, screen.y, screen.z)
    val low = V3(0f, height / 2 - screen.height * 0.48f, -0.05f * away)
    val at = CinemaLayout.turn(low, screen.yaw, screen.pitch)
    val centre = Vector3f(screen.x + at.x, screen.y + at.y, screen.z + at.z)
    return Board(centre, width, height, -toRadians(screen.pitch), toRadians(screen.yaw))
  }

  private fun toRadians(degrees: Float) = Math.toRadians(degrees.toDouble()).toFloat()

  // ---- Tomatoes and popcorn ----

  private val snacks = Snacks()

  /** Moves the snacks on by [seconds], with the controllers' grip buttons as [hands]. */
  fun updateSnacks(stage: Stage, hands: List<Hand>, seconds: Float) {
    val cinema = model.cinema.value
    val flat = (model.playing.value?.format?.projection ?: Projection.Flat) == Projection.Flat
    // (Just the film has no room round it to throw things about in.)
    val shows = flat && plainBar == null
    snacks.arrange(cinema, shows, stage.collider, stage.screenPlacement)
    snacks.onThrow = together::threw
    snacks.launch(together.takeThrown())
    model.items.follow(snacks, hands, if (headsetOn.value) activeHand else MOUSE, shows, seconds)
    snacks.step(hands, seconds)
    showFinale(stage, cinema, shows && headsetOn.value, seconds)
    val collider = stage.collider.takeIf { Venue.of(cinema.environment) != null }
    val head = viewer
    model.motions.update(
        System.nanoTime() / 1_000_000, seconds, shows && (headsetOn.value || scripted), cinema.environment, head?.at, head?.forward ?: V3(0f, 0f, 1f), hands,
        aims = { pointsAtMenu(it.id) }, busy = { exercises(it.id) }, snacks, GestureShow.Around(collider, stage.screenPlacement, together.heads), together::showGesture)
    val more = finale.figures() + model.motions.figures() + if (flat) together.figures(cinema, seconds, collider, stage.screenPlacement) else emptyList()
    val things = snacks.figures()
    stage.snacks = if (more.isEmpty()) things else things + more
  }

  // ---- A hidden extra: a controller that goes up and down counts reps (see RepCounter) ----

  private val reps by lazy { RepCounter(model.reps) }
  private val finale by lazy { ChosenFinale(model.reps) }
  private var finaleIn: Environment? = null
  private var viewer: Head? = null
  private var input: List<HandInput> = emptyList()

  /** A test script moves the hands and the head, as if there were a headset. */
  private var scripted = false

  fun pretend(head: Head) {
    viewer = head
    scripted = true
  }

  /** Whether hand [i] is doing something else than a motion emote: counting reps, or holding a menu or the screen. */
  private fun exercises(i: Int): Boolean {
    val hand = input.getOrNull(i) ?: return false
    return reps.owns(i, System.nanoTime() / 1_000_000) || hand === holdingHand || bars.owns(hand)
  }

  private fun pointsAtMenu(i: Int) = input.getOrNull(i)?.ray?.let { ray -> pointable.any { it.board?.hit(ray)?.inside == true } } == true

  /** Follows both controllers, whose buttons go on doing what they do. */
  private fun countReps(headset: Headset, now: Long) {
    input = headset.input
    viewer = headset.viewerHead
    val head = viewer?.at
    headset.input.forEachIndexed { i, hand ->
      val at = hand.ray?.origin
      if (at == null || head == null) return@forEachIndexed reps.hand(i, now, null, false, 0f, 0f, 0f, 0f, 0f, 0f)
      val busy = hand === holdingHand || bars.owns(hand) || snacks.holding(i) != null || snacks.waits(i)
      reps.controller(i, now, busy, at.x, at.y, at.z, head.x, head.y, head.z)
    }
    reps.step(now)
  }

  fun showReps(stage: Stage) {
    val now = System.nanoTime() / 1_000_000
    stage.reps = reps.shown
    together.showReps(reps.shown)
    stage.repsLabel = reps.label(now)
    stage.repsSize = reps.pop(now)
    stage.repsStrength = reps.strength(now)
  }

  /** When the reps stop, the finale chosen in Settings comes. Not in a film that is all round the viewer, or without a headset. */
  private fun showFinale(stage: Stage, cinema: CinemaSettings, shows: Boolean, seconds: Float) {
    if (!shows || finaleIn != cinema.environment) finale.clear()
    finaleIn = cinema.environment
    val collider = stage.collider.takeIf { Venue.of(cinema.environment) != null }
    val head = viewer
    if (reps.takeFinale() && shows && head != null) {
      finale.start(head.at, head.forward, snacks.tray?.second, collider)
      if (finale.running) together.showFinale(model.reps.finale.value)
    }
    finale.step(seconds, collider)
  }

  // ---- Snacks with a mouse ----

  private var mouseHolding = false
  private var mouseWasDown = false

  /** Holds something from the Items menu out, which a click throws. */
  private var mouseOffers = false

  /** The button that threw something is still down, so it isn't also a click. */
  private var mouseThrew = false

  /** The pointer is on something that was thrown, which a click hits. */
  private var mouseOnThing = false

  /** The pointer is on a menu, which has the clicks then. */
  private var mouseOnPanel = false

  /** Puts a tomato or a handful of popcorn in the mouse's hand, for a key. A click then throws it. */
  fun pick(popcorn: Boolean) {
    if (model.cinema.value.snacks) model.items.choose(if (popcorn) Snack.Popcorn else Snack.Tomato, once = true)
  }

  /** Opens or closes the Items picker, for a key: over the player bar while something plays, or else in the menu. */
  fun pickItem() {
    if (barMode) {
      model.items.ask(bar = true)
      showControls(true)
    } else onUi {
      model.items.ask(bar = false)
      if (!music.menuOpen) music.openMenu()
    }
  }

  /** What was picked from the Items menu goes from the hand. True if there was anything. */
  private fun putAway(): Boolean {
    if (!model.items.busy) return false
    model.items.putAway()
    return true
  }

  /** True while the mouse holds a snack, so its button isn't also a click on anything else. */
  val mouseBusy
    get() = plainBar == null && (mouseThrew || mouseHolding || mouseOnThing || (mouseOffers && !mouseOnPanel))

  /** True while the pointer is on the basket or the tub, where a click picks something up. */
  @Volatile var mouseOnSnacks = false
    private set

  /**
   * The mouse as a hand: press on the basket or the tub to pick up, hold, and let go to throw at
   * whatever the pointer is on; or a click throws what the Items menu put in it. Returns the hand
   * while it holds something, which the room sees.
   */
  fun mouseHands(ray: Ray, down: Boolean, onPanel: Boolean): List<Hand> {
    val clicked = down && !mouseWasDown
    mouseWasDown = down
    mouseOnPanel = onPanel
    if (!down) mouseThrew = false
    val origin = V3(ray.origin.x, ray.origin.y, ray.origin.z)
    val direction = V3(ray.direction.x, ray.direction.y, ray.direction.z)
    // Something big is held further off, and low, so that it doesn't cover what it is thrown at.
    val holds = snacks.holding(MOUSE)
    val size = holds?.takeIf { it != Snack.Tomato && it != Snack.Popcorn }?.let(Items::reach) ?: 0f
    // (Clothing hangs down by itself.)
    val low = if (holds != null && Motion.of(holds).cloth) 0.06f else if (size > 0f) 1.7f * size + 0.03f else 0f
    val held = origin + direction * (HOLD_AWAY + 2 * size) - V3(0f, low, 0f)
    mouseOnThing = false
    // The mouse has one button for these two actions: hold to spray, release to throw.
    if (holds == Snack.CreamCan && down && (mouseHolding || clicked && !onPanel && grip == null)) {
      mouseHolding = true
      val forward = (origin + direction * 3f - held + V3(0f, 0.55f, 0f)).normalized()
      val pose = HandPose(true, held, forward, V3(0f, 1f, 0f))
      return listOf(Hand(MOUSE, held, true, solid = false, pose = pose, spray = true))
    }
    if (mouseHolding) {
      // Lost to a change of place, or not there to begin with.
      if (snacks.holding(MOUSE) == null && down) {
        mouseHolding = false
        return emptyList()
      }
      if (down) return listOf(Hand(MOUSE, held, true, solid = false))
      mouseHolding = false
      snacks.fling(MOUSE, aim(held, origin, direction))
      return emptyList()
    }
    mouseOffers = model.items.wanting || snacks.waits(MOUSE)
    // Something that was thrown goes up again when it is clicked, even with another in the hand.
    mouseOnThing = !onPanel && grip == null && snacks.canTap(origin, direction)
    if (clicked && mouseOnThing && snacks.tap(origin, direction)) {
      mouseThrew = true
      return if (mouseOffers) listOf(Hand(MOUSE, held, false, solid = false)) else emptyList()
    }
    if (mouseOffers) {
      mouseOnSnacks = false
      if (!clicked || onPanel || grip != null || !snacks.waits(MOUSE)) return listOf(Hand(MOUSE, held, false, solid = false))
      mouseThrew = true
      snacks.fling(MOUSE, aim(held, origin, direction))
      return emptyList()
    }
    // The spot in the basket or tub the pointer passes closest to, if it passes close enough.
    val spot =
        if (onPanel || grip != null) null
        else
            snacks.reachSpots()
                .map { spot ->
                  val along = (spot - origin).dot(direction).coerceAtLeast(0f)
                  spot to (origin + direction * along - spot).length()
                }
                .filter { it.second < SPOT_SIZE }
                .minByOrNull { it.second }
                ?.first
    mouseOnSnacks = spot != null
    if (clicked && spot != null) {
      mouseHolding = true
      return listOf(Hand(MOUSE, spot, true, solid = false))
    }
    return emptyList()
  }

  /** How fast to throw from [from] to land where the pointer is: on the film, a wall, a seat. */
  private fun aim(from: V3, origin: V3, direction: V3): V3 {
    val far = origin + direction * 60f
    val target =
        listOfNotNull(snacks.screen?.hit(origin, far), snacks.collider?.hit(origin, far))
            .minByOrNull { it.along }
            ?.point ?: (origin + direction * 12f)
    val kind = snacks.holding(MOUSE)
    if (kind != null && kind != Snack.Tomato) return Snacks.lob(kind, from, target)
    val way = target - from
    // Longer throws get a higher arc; air slows a tomato a little, so it gets a bit extra.
    val time = (way.length() / 12f).coerceIn(0.2f, 1.6f)
    val straight = way * (1 / time)
    val drag = 1 + 0.02f * straight.length() * time / 2
    return V3(straight.x * drag, straight.y + 9.81f * time / 2, straight.z * drag)
  }

  /** Tells the room where the viewer's head and hands are. */
  fun updatePeople(head: Head?, hands: List<Hand>) {
    snacks.look = head?.forward
    together.update(model.cinema.value, head, hands.map { HandState(it.at, snacks.holding(it.id), it.pose) })
  }

  /** The controllers as hands, where their grip buttons pick things up. */
  fun hands(headset: Headset): List<Hand> =
      headset.input.mapIndexedNotNull { i, hand ->
        // As loose as a bare hand on the Quest: a controller's aim point isn't quite where the
        // hand closes.
        // (A grip that moves a menu by its bar takes hold of nothing else.)
        hand.ray?.origin?.let { Hand(i, V3(it.x, it.y, it.z), hand.grip && bars.hand !== hand, bare = true, pose = pose(i, hand),
            spray = hand.select && !music.menuOpen && bars.hand !== hand) }
      }

  /** How a hand holds its controller, for friends to see. */
  private fun pose(i: Int, hand: HandInput): HandPose? {
    val ray = hand.ray ?: return null
    fun v(at: Vector3f) = V3(at.x, at.y, at.z)
    return HandPose.controller(i == 1, v(ray.origin), v(ray.direction), ray.up?.let(::v) ?: V3(0f, 1f, 0f), hand.select, hand.grip, snacks.holding(i) != null)
  }

  // ---- Moving the screen ----

  private class Grip(val from: Vector3f, val start: V3, var settings: CinemaSettings)

  private var grip: Grip? = null

  /** True while there is a screen that floats freely. */
  private val screenMoves: Boolean
    get() {
      val playing = model.playing.value
      return playing?.plan != null &&
          plainBar == null &&
          playing.format.projection == Projection.Flat &&
          model.cinema.value.environment.isFree
    }

  /** Resizes a free screen. Returns false where the stick should scroll instead. */
  fun growScreen(growth: Float): Boolean {
    if (!screenMoves || (sheetOpen && controlsVisible && target != null)) return false
    if (growth != 0f) onUi { model.setCinema(CinemaLayout.resized(model.cinema.value, growth)) }
    return true
  }

  /**
   * Moves the screen along with a pointer that holds it, and grows it by [growth]. Without a
   * [pointer] the screen stays where it is. Returns whether the screen is being moved.
   */
  fun moveScreen(pointer: Vector3f?, growth: Float): Boolean {
    if (pointer == null || !screenMoves) {
      grip = null
      return false
    }
    val grip =
        grip?.takeIf { it.settings.environment == model.cinema.value.environment }
            ?: model.cinema.value
                .let { Grip(Vector3f(pointer), CinemaLayout.direction(it), it) }
                .also { grip = it }
    // The screen turns as much as the pointer did.
    val turn = Quaternionf().rotationTo(grip.from, pointer)
    val goal = turn.transform(Vector3f(grip.start.x, grip.start.y, grip.start.z)).normalize()
    val aimed = CinemaLayout.aimed(grip.settings, V3(goal.x, goal.y, goal.z))
    val settings = CinemaLayout.resized(aimed, growth)
    if (settings != grip.settings) {
      grip.settings = settings
      onUi { model.setCinema(settings) }
    }
    return true
  }

  /** Shows or hides the player bar, or the menu while nothing is on, as a middle click does with the mouse. */
  fun togglePlayerBar() {
    if (barMode) showControls(!controlsVisible)
    else if (!music.mediaOn) onUi { if (music.menuOpen) music.closeMenu() else music.openMenu() }
  }

  /** Puts the player bar away, as a right click does with the mouse; before that, what the Items menu put in a hand. */
  fun hideControls() {
    if (putAway() || hideAim()) return
    if (controlsVisible) showControls(false)
  }

  /** Puts the jump line and halo away until the next click or trigger pull. True if they showed. */
  private fun hideAim(): Boolean {
    val showed = seats.hide(System.nanoTime() / 1_000_000)
    aim = null
    return showed
  }

  private fun showControls(visible: Boolean) {
    controlsVisible = visible
    lastActivity = System.nanoTime()
  }

  // ---- Remote control ----

  fun back() {
    // The jump line goes first, if it shows; the next press goes on to the rest.
    if (hideAim()) return
    // Something from the Items menu goes next, unless a menu is open over it.
    if (!music.menuOpen && !(barMode && controlsVisible) && putAway()) return
    if (barMode) {
      if (controlsVisible) showControls(false)
    } else if (!music.menuOpen) onUi { music.openMenu() }
    else {
      // Up one page, as the menu's own back buttons do; from its first page it closes.
      onUi { if (!model.stepBack(files, music)) music.closeMenu() }
    }
  }

  /** The keyboard's Esc: during a film it shows or hides the player bar, and otherwise goes back. */
  fun escape() {
    if (hideAim()) return
    if (plainSong && songShown) {
      plainSong = false
      return
    }
    if (!music.menuOpen && !(barMode && controlsVisible) && putAway()) return
    if (barMode) showControls(!controlsVisible) else back()
  }

  fun togglePlaying() {
    if (model.playing.value != null) onUi { model.togglePlaying() }
    else if (songShown && !musicTyping) onUi { music.toggle() }
  }

  fun seek(ms: Long) {
    if (model.playing.value != null) onUi { model.seekBy(ms) }
  }

  /** The player bar shows: left and right then skip rather than turn the view. */
  val barOpen
    get() = controlsVisible && barMode

  /** Ten seconds back (-1) or ahead (1), which keeps the player bar up. */
  fun skip(way: Int) {
    lastActivity = System.nanoTime()
    onUi { music.nudge(way) }
  }

  private fun wake() {
    if (barMode) {
      if (!controlsVisible) showControls(true)
    } else if (!music.menuOpen) onUi { music.openMenu() }
  }

  /** The chair the pointer is on, while the pointer shows. */
  val marked: Int?
    get() = seats.marked

  private val seats = SeatPick()

  /** The pointer on [marked], which the curve to it is drawn from. */
  @Volatile var aim: Ray? = null
    private set

  /** Marks the chair [ray] points at, and sits the viewer there when [clicked] (see [SeatPick]). */
  private fun aimAtChair(ray: Ray, clicked: Boolean): Boolean {
    // Not while the main menu is open, where a click just off it would move the viewer.
    if (music.menuOpen) {
      seats.shut()
      aim = null
      return false
    }
    // Seats can be picked with the player bar closed too.
    val cinema = model.cinema.value
    val chair =
        if (grip == null) {
          val origin = V3(ray.origin.x, ray.origin.y, ray.origin.z)
          CinemaLayout.chairAt(cinema, origin, V3(ray.direction.x, ray.direction.y, ray.direction.z), marked)
              ?.takeIf { !together.taken(it) } // Someone else sits there.
        } else null
    val picked = seats.aim(chair, clicked, System.nanoTime() / 1_000_000)
    aim = if (seats.marked != null) ray else null
    if (picked == null) return clicked && seats.marked != null
    lastActivity = System.nanoTime()
    onUi { model.setCinema(CinemaLayout.jumped(model.cinema.value, picked)) }
    return true
  }

  private var target: SceneBoard? = null
  private var pressed = false
  private var wasDown = false

  /** Sends a pointer to the panel it touches. Returns the distance to it, or null. */
  /** [wakes]: a click at nothing brings the player bar up. Neither the mouse (middle click) nor controllers (A or X) use it now. */
  fun point(ray: Ray, down: Boolean, scroll: Float, wakes: Boolean = true): Float? {
    val clicked = down && !wasDown
    wasDown = down
    val hits = pointable.mapNotNull { item -> item.board?.hit(ray)?.let { item to it } }
    val onBar = bars.at(ray)?.second
    // A drag stays on its panel, even when the pointer slips off the edge.
    val found =
        hits.find { pressed && it.first === target }
            ?: hits
                .filter { (item, hit) -> hit.inside && (item !== boards[1] || hit.v >= 1 - barFilled) }
                .minByOrNull { it.second.distance }
                ?.takeIf { bars.hand == null && it.second.distance < (onBar ?: Float.MAX_VALUE) }
    val old = target
    if (old != null && found?.first !== old) {
      val release = pressed
      onUi {
        if (release) old.panel.pointer(PointerKind.Release, -1f, -1f, false)
        old.panel.pointer(PointerKind.Exit, -1f, -1f, false)
      }
      pressed = false
    }
    target = found?.first
    if (found == null) {
      // On the bar under a menu, which moves it: nothing behind that counts.
      onBar?.let { distance ->
        seats.away()
        aim = null
        return distance
      }
      // A click away from an open Full screen menu only closes it, as with a Windows menu.
      if (clicked && view.open) {
        onUi { view.clickedAway() }
        return null
      }
      // With just the film showing there are no seats to pick.
      if (plainBar != null || mouseBusy) { // (Nor while a click is to throw something.)
        seats.away()
        aim = null
      } else if (aimAtChair(ray, clicked)) return null
      if (clicked && wakes) wake()
      return null
    }
    seats.away()
    aim = null
    val (item, hit) = found
    val before = pressed
    // Holding the trigger and sweeping onto a panel must not click it.
    if (clicked) pressed = true else if (!down) pressed = false
    val now = pressed
    if (down || scroll != 0f) lastActivity = System.nanoTime()
    val entered = old !== item
    onUi {
      if (entered) item.panel.pointer(PointerKind.Enter, hit.u, hit.v, false)
      item.panel.pointer(PointerKind.Move, hit.u, hit.v, before)
      if (now != before) {
        val type = if (now) PointerKind.Press else PointerKind.Release
        item.panel.pointer(type, hit.u, hit.v, now)
      }
      if (scroll != 0f) item.panel.pointer(PointerKind.Scroll, hit.u, hit.v, now, scroll)
    }
    return hit.distance
  }

  /** Scrolls the main menu though nothing points at it: the sticks are its own while it is open. */
  internal fun scrollMenu(scroll: Float) {
    val menu = boards[0]
    if (scroll == 0f || menu.board == null) return
    lastActivity = System.nanoTime()
    onUi {
      menu.panel.pointer(PointerKind.Enter, 0.5f, 0.6f, false)
      menu.panel.pointer(PointerKind.Scroll, 0.5f, 0.6f, false, scroll)
      menu.panel.pointer(PointerKind.Exit, -1f, -1f, false)
    }
  }

  // ---- Headset ----

  private var activeHand = 1
  private val backSince = LongArray(2)
  private var resumeOnFocus = false
  private var focused = true

  /** Handles one frame of controller input and returns the pointer to draw. */
  /** Where the film is, as last drawn. */
  @Volatile private var placement: app.stormlight.cinema.ScreenPlacement? = null

  /** The bar under a floating screen: 0 hidden, 1 faint (pointing at the screen), 2 bright. */
  var handle = 0
    private set

  private fun screenBar() = placement?.let { CinemaLayout.handle(model.cinema.value, it) }

  /** What a pointer is on: 0 neither, 1 the floating screen, 2 the bar under it. */
  private fun handleAim(ray: Ray?): Int {
    if (ray == null || !screenMoves) return 0
    val place = placement ?: return 0
    val bar = screenBar() ?: return 0
    return CinemaLayout.handleAim(
        bar, place, V3(ray.origin.x, ray.origin.y, ray.origin.z), V3(ray.direction.x, ray.direction.y, ray.direction.z))
  }

  /** The controller holding the screen by its bar, and one whose grip began off the bar. */
  private var holdingHand: HandInput? = null
  private var refusedHand: HandInput? = null
  private val sides = List(2) { SidePush() }

  private val nudgingUp = IntArray(2)
  private val nextNudgeUp = LongArray(2)

  /** How far the viewer is raised in a cinema by nudges up and down, in metres, and where. */
  @Volatile var lift = 0f
    private set

  /** The nudges, and the height the viewer set on the menu. */
  val raised
    get() = lift + model.headHeight.raise.value
  private var headAsked = model.headHeight.asked

  /** Whether the viewer has asked to have their height measured again. */
  fun headAsked(): Boolean {
    if (headAsked == model.headHeight.asked) return false
    headAsked = model.headHeight.asked
    lift = 0f
    return true
  }
  private var liftPlace: Environment? = null

  /**
   * A stick pushed left or right turns the view a little that way, or skips in the film or song while the player
   * bar is open ([SidePush]); up or down looks a little
   * higher or lower: a floating screen tilts, and in a cinema the viewer rises or sinks. Each
   * repeats every so often while held. Up and down scroll a menu that's pointed at instead, and
   * while the main menu is open the sticks do nothing but scroll it.
   */
  private fun nudge(headset: Headset, i: Int, hand: HandInput, now: Long) {
    val cinema = model.cinema.value
    if (liftPlace != cinema.environment) {
      lift = 0f
      headset.tilt = 0f
      liftPlace = cinema.environment
    }
    if (music.menuOpen) {
      sides[i].push(0, barOpen, now / 1_000_000)
      nudgingUp[i] = 0
      return
    }
    val way = if (abs(hand.x) > 0.6f && abs(hand.x) > abs(hand.y)) (if (hand.x > 0) 1 else -1) else 0
    when (sides[i].push(way, barOpen, now / 1_000_000)) {
      SidePush.Does.Turn -> {
        lastActivity = now
        headset.facing += Math.toRadians((way * CinemaLayout.NUDGE).toDouble()).toFloat()
      }
      SidePush.Does.Skip -> skip(way)
      SidePush.Does.Nothing -> Unit
    }
    // The left stick tilts the view and the right one raises or lowers the viewer, unless swapped.
    val up = if (abs(hand.y) > 0.6f && abs(hand.y) > abs(hand.x) && target == null) (if (hand.y > 0) 1 else -1) else 0
    if (up == 0) {
      nudgingUp[i] = 0
    } else if (up != nudgingUp[i] || now >= nextNudgeUp[i]) {
      nextNudgeUp[i] = now + if (up == nudgingUp[i]) 250_000_000L else 450_000_000L
      nudgingUp[i] = up
      lastActivity = now
      if (i == model.pads.value.risingHand) {
        lift = (lift + up * CinemaLayout.NUDGE_LIFT).coerceIn(-CinemaLayout.MAX_LIFT, CinemaLayout.MAX_LIFT)
      } else if (cinema.environment.isFree) {
        // Looking higher: the screen sits lower in view.
        if (screenMoves) onUi { model.setCinema(CinemaLayout.tilted(model.cinema.value, -up * CinemaLayout.NUDGE_TILT)) }
      } else {
        // The whole cinema tilts, as if the viewer leaned back or forward.
        headset.tilt = (headset.tilt + up * Math.toRadians(CinemaLayout.NUDGE_TILT.toDouble()).toFloat())
            .coerceIn(-1.2f, 1.2f)
      }
    }
  }

  fun controllers(headset: Headset, seconds: Float): List<Pair<Ray, Float>> {
    val now = System.nanoTime()
    headset.pads = model.pads.value
    countReps(headset, now / 1_000_000)
    var scroll = 0f
    bars.move.heed(model.panelSizes)
    // A trigger or grip that starts on the bar under the menu or the player bar moves and resizes that, and
    // so does a grip that starts anywhere on them.
    bars.hands(headset.input, seconds, gripped = ::panelUnder)
    bars.hand?.let {
      activeHand = headset.input.indexOf(it)
      lastActivity = now
    }
    // Only a grip that starts on the bar under the screen takes hold of the screen.
    val gripping = headset.input.find { it.grip && it.ray != null && snacks.holding(headset.input.indexOf(it)) == null }
    if (gripping == null || !screenMoves) {
      holdingHand = null
      refusedHand = null
    } else if (holdingHand?.grip != true && refusedHand !== gripping) {
      if (handleAim(gripping.ray) == 2) holdingHand = gripping else refusedHand = gripping
    }
    if (refusedHand?.grip == false) refusedHand = null
    val holding = holdingHand?.takeIf { it.grip && it.ray != null }
    val moving = moveScreen(holding?.ray?.direction, -(holding?.y ?: 0f) * seconds * 0.8f)
    headset.input.forEachIndexed { i, hand ->
      if (hand.selectPressed) activeHand = i
      if (hand.backChanged) {
        if (hand.back) backSince[i] = now else if (backSince[i] != 0L) back()
      }
      if (hand.back && backSince[i] != 0L && now - backSince[i] > HOLD) {
        backSince[i] = 0L // Held, so releasing it does nothing more.
        headset.recentre()
        resetPanels()
      }
      if (moving && hand === holding) return@forEachIndexed // Its stick resizes the screen.
      if (hand.mainPressed) wake()
      if (hand.pressed and PadAction.PlayPause.bit != 0) togglePlaying()
      if (hand.pressed and PadAction.SkipBack.bit != 0) seek(-10_000)
      if (hand.pressed and PadAction.SkipAhead.bit != 0) seek(30_000)
      if (hand.pressed and PadAction.Recentre.bit != 0) {
        headset.recentre()
        resetPanels()
      }
      nudge(headset, i, hand, now)
      if ((target != null || music.menuOpen) && abs(hand.y) > 0.25f && abs(hand.y) > abs(hand.x)) scroll -= hand.y * seconds * 14
    }
    val preferred = headset.input[activeHand]
    val hand = if (preferred.ray != null) preferred else headset.input[1 - activeHand]
    bars.hovered = hand.ray?.let { bars.at(it)?.first }
    handle = if (moving) 2 else if (bars.hand != null) 0 else handleAim(hand.ray)
    val ray = hand.ray ?: return emptyList()
    val spraying = !music.menuOpen && snacks.holding(if (preferred.ray != null) activeHand else 1 - activeHand) == Snack.CreamCan
    val distance = point(ray, hand.select && !spraying, scroll, wakes = false)
    if (target == null && bars.hand == null && music.menuOpen) scrollMenu(scroll)
    // The beam always shows, so the viewer can see what they point at. On a bar it ends there.
    val onBar = if (target != null) null else bars.line(hand) ?: if (handle == 2) screenBar()?.let { bars.line(ray, it) } else null
    return listOf(onBar ?: (ray to (distance ?: 5f)))
  }

  /**
   * The headset is gone: the next one starts afresh, rather than resuming a film because the last
   * one lost focus on its way out (the viewer may have paused it on purpose since).
   */
  fun headsetGone() {
    focused = true
    onUi { resumeOnFocus = false }
  }

  /** Whether the viewer sees anything of the app: not with the window minimised, or the headset off. */
  fun seen(yes: Boolean) {
    web.seen = yes
  }

  /** Pauses while the SteamVR menu is open or the headset is off. */
  fun updateFocus(state: Int) {
    val focused = state == XR_SESSION_STATE_FOCUSED
    if (focused == this.focused) return
    this.focused = focused
    onUi {
      // A song stops too, and stays stopped until the viewer starts it again.
      if (!focused) music.pause()
      if (!focused && model.playing.value?.playing == true) {
        resumeOnFocus = true
        model.setPlaying(false)
      } else if (focused && resumeOnFocus) {
        resumeOnFocus = false
        model.setPlaying(true)
      }
    }
  }

  companion object {

    private const val HOLD = 800_000_000L
    private const val MOUSE = 0
    private const val HOLD_AWAY = 0.45f
    private const val SPOT_SIZE = 0.16f

    /** Which of [boards] is the song on the big screen. */
    private const val MUSIC = 3

    /** Which of [boards] is StormAmp's page of visualisers, in the same place. */
    private const val WEB = 4

    /** How much of the window's height the label beside a bar takes. */
    private const val TIP_TALL = 0.034f

    // How far a panel slides on a monitor, in its own widths and heights: never right out of reach.
    private const val SLIDE_ACROSS = 1.5f
    private const val SLIDE_DOWN = 1f
    private const val SLIDE_UP = 4f
  }
}
