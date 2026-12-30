package app.stormlight.quest

import android.Manifest
import android.content.pm.PackageManager
import android.os.Bundle
import android.os.SystemClock
import android.view.InputDevice
import android.view.MotionEvent
import android.view.View
import android.view.ViewGroup
import androidx.annotation.OptIn
import androidx.compose.foundation.layout.Box
import androidx.compose.runtime.Composable
import androidx.compose.runtime.SideEffect
import androidx.compose.ui.Modifier
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.ComposeView
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.viewinterop.AndroidView
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.media3.common.util.UnstableApi
import androidx.media3.ui.SubtitleView
import app.stormlight.AppModel
import app.stormlight.TestBuild
import app.stormlight.BuildConfig
import app.stormlight.R
import app.stormlight.cinema.CinemaLayout
import app.stormlight.cinema.CinemaSettings
import app.stormlight.cinema.Environment
import app.stormlight.cinema.FingerHold
import app.stormlight.cinema.LockPose
import app.stormlight.cinema.FistShape
import app.stormlight.cinema.LetGo
import app.stormlight.cinema.Hand
import app.stormlight.cinema.HandPose
import app.stormlight.cinema.PadAction
import app.stormlight.cinema.PinkyTap
import app.stormlight.cinema.PullRound
import app.stormlight.cinema.SeatPick
import app.stormlight.cinema.SidePush
import app.stormlight.cinema.ThumbMenu
import app.stormlight.cinema.PadMap
import app.stormlight.cinema.ChosenFinale
import app.stormlight.cinema.RepCounter
import app.stormlight.cinema.GestureShow
import app.stormlight.cinema.BarHands
import app.stormlight.cinema.PanelMove
import app.stormlight.cinema.Snack
import app.stormlight.cinema.Snacks
import app.stormlight.cinema.Venue
import app.stormlight.party.HandState
import app.stormlight.party.Head
import app.stormlight.party.Together
import app.stormlight.cinema.V3
import app.stormlight.ui.BrowsePanel
import app.stormlight.ui.ControlsPanel
import app.stormlight.ui.MusicScreen
import com.meta.spatial.compose.ComposeFeature
import com.meta.spatial.compose.ComposeViewPanelRegistration
import com.meta.spatial.core.Entity
import com.meta.spatial.core.PerformanceLevel
import com.meta.spatial.core.Quaternion
import com.meta.spatial.core.Query
import com.meta.spatial.core.SpatialFeature
import com.meta.spatial.core.SystemBase
import com.meta.spatial.core.Vector3
import com.meta.spatial.runtime.ButtonBits
import com.meta.spatial.runtime.ReferenceSpace
import com.meta.spatial.runtime.SessionState
import com.meta.spatial.toolkit.AppSystemActivity
import com.meta.spatial.toolkit.AvatarBody
import com.meta.spatial.toolkit.AvatarSystem
import com.meta.spatial.toolkit.Controller
import com.meta.spatial.toolkit.ControllerType
import com.meta.spatial.toolkit.DpPerMeterDisplayOptions
import com.meta.spatial.toolkit.Microgestures
import com.meta.spatial.toolkit.PanelRegistration
import com.meta.spatial.toolkit.PanelStyleOptions
import com.meta.spatial.toolkit.QuadShapeOptions
import com.meta.spatial.toolkit.Transform
import com.meta.spatial.toolkit.UIPanelSettings
import com.meta.spatial.runtime.MicrogestureBits
import com.meta.spatial.vr.HandMicrogestureLocomotionSystem
import com.meta.spatial.vr.LocomotionSystem
import com.meta.spatial.vr.VRFeature
import kotlin.math.atan2
import kotlin.math.exp
import kotlin.math.ln
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.launch
import app.stormlight.stormamp.Music
import app.stormlight.stormamp.StormAmpLink
import app.stormlight.android.AppInstaller
import app.stormlight.stepBack
import app.stormlight.update.UpdateKind
import app.stormlight.update.Updates

@kotlin.OptIn(com.meta.spatial.core.SpatialSDKExperimentalAPI::class)
class ImmersiveActivity : AppSystemActivity() {
  init {
    TestBuild.on = BuildConfig.TEST_BUILD // Before anything below asks.
  }

  private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
  private val player by lazy { QuestPlayer(applicationContext) }
  private val model: AppModel by lazy { createModel(applicationContext, scope, player) }
  private val together by lazy {
    Together(model, scope, PreferenceStore(applicationContext), model.http.client)
  }
  // A microphone that stops by itself shows as off in the menu too.
  private val voice by lazy { VoiceIo(together) { runOnUiThread { together.setMic(false) } } }
  private val stormAmp by lazy {
    StormAmpLink(
        scope,
        PreferenceStore(applicationContext),
        model::plexAccountToken,
        model::accountName,
        { model.serverId },
        "StormLight on Quest",
    )
  }
  // StormAmp's music: made once, on the main thread (onSceneReady), after the model and the link.
  private val music by lazy { Music(scope, model, stormAmp) }
  // The viewer's own files, in the menu.
  private val files by lazy {
    app.stormlight.files.Files(scope, model, PreferenceStore(applicationContext), DeviceFiles(this, "This headset"))
  }
  // What plays, on the Discord of a PC in the house.
  private val house by lazy { app.stormlight.discord.HouseSender(PreferenceStore(applicationContext), android.os.Build.MODEL) }
  private val discord by lazy { app.stormlight.discord.DiscordStatus(scope, model, music, house) }
  private val discordSettings by lazy { app.stormlight.ui.houseDiscord(model, discord, house) }
  private val updates by lazy {
    Updates(
        scope, PreferenceStore(applicationContext), BuildConfig.VERSION_NAME, UpdateKind.Quest, AppInstaller(this),
        busy = { model.playing.value != null || together.active || music.state.value.now?.playing == true },
    )
  }
  private var stage: CinemaStage? = null

  private var lastActivity = 0L
  private var resumeOnFocus = false

  override fun registerFeatures(): List<SpatialFeature> = listOf(VRFeature(this), ComposeFeature())

  override fun onCreate(savedInstanceState: Bundle?) {
    super.onCreate(savedInstanceState)
    // The viewer stays in their seat, and the thumbsticks only scroll and resize.
    systemManager.unregisterSystem<LocomotionSystem>()
    // Thumb swipes on a bare hand are the app's own too (see onThumb), not the SDK's walking.
    runCatching { systemManager.unregisterSystem<HandMicrogestureLocomotionSystem>() }
    systemManager.registerSystem(
        RemoteSystem(
            { model.pads.value }, ::onActions,
            ::onButtons, ::onGrip, ::onStick, ::onAim, ::onPinch, ::handGrabs, { snacks.holding(it) != null }, { snacks.holding(it) == Snack.CreamCan && !music.menuOpen }, ::onPointers, ::onSpread, ::onPull,
            ::onThumb, { model.handsLocked.value }, ::onMiddle, ::movesPanel,
            // Locked bare hands press nothing on the menus either; only snacks are theirs.
            // (Nor does a fist that exercises: the headset may take it for a pinch.)
            { bare -> stage?.lockPresses(bare && (model.handsLocked.value || exercising())) },
            { hand -> HandReader.middle(scene, hand) }, ::countReps, ::countController, reps::moves, { lockHold = it }, ::pinchesScreen, ::onPinky) {
              hands = it
            })
  }

  override fun onSceneReady() {
    super.onSceneReady()
    scene.setReferenceSpace(ReferenceSpace.LOCAL_FLOOR)
    // Three refreshes for every frame of a 24 fps film, and more time to draw each one.
    scene.requestExactDisplayRate(72f)
    spatial.setPerformanceLevel(PerformanceLevel.SUSTAINED_HIGH)
    scene.setViewOrigin(0f, 0f, 0f, 0f)
    scene.setLightingEnvironment(
        ambientColor = Vector3(1f),
        sunColor = Vector3(0f),
        sunDirection = Vector3(0f, 1f, 0f),
    )
    val store = PreferenceStore(applicationContext)
    val stage =
        CinemaStage(this, player, PanelMove(store::get, store::set), { model.pads.value }, model.headHeight, model.recline) { yaw, pitch ->
              model.cinema.value.let { if (it.environment.isFree) model.setCinema(it.copy(yaw = yaw, pitch = pitch)) }
            }
            .also { this.stage = it }
    model.recline.roomsLean = false
    model.headHeight.offered.value = true
    model.panelSizes.offered.value = true
    model.reps.offered.value = true
    model.reps.sees.value = true
    scope.launch {
      // Position changes twice a second, but the scene only cares about the rest.
      combine(model.playing, model.cinema) { playing, cinema ->
            playing?.copy(positionMs = 0, durationMs = 0, buffering = false) to cinema
          }
          .distinctUntilChanged()
          .collect { (playing, cinema) ->
            val started = playing != null && !stage.controlsVisible && !wasPlaying
            wasPlaying = playing != null
            stage.update(playing, grip?.settings ?: cinema)
            if (started) showControls()
          }
    }
    scope.launch { player.cues.collect { stage.setHasCues(it.isNotEmpty()) } }
    val music = music
    scope.launch {
      // A song is on the big screen while one is loaded and no film plays, with the player bar as a film has.
      combine(music.state.map { it.now != null }, model.playing.map { it != null }) { song, film -> song && !film }
          .distinctUntilChanged()
          .collect {
            stage.showMusic(it)
            if (it && music.barMode) showControls()
          }
    }
    scope.launch {
      // Menu, on the player bar: the menu over the film or the song, until it is put away for the bar again.
      model.menuOver.collect { over ->
        stage.showMenuOver(over)
        if (!over && music.mediaOn) showControls()
      }
    }
    scope.launch { model.menuClosed.collect(stage::closeMenu) }
    scope.launch {
      // The lights go down for a song as for a film.
      music.state.map { it.now?.let { now -> now.playing && now.error == null } == true }
          .distinctUntilChanged()
          .collect { stage.songPlaying = it }
    }
    snacks.onThrow = together::threw
    scope.launch {
      // An invitation during a film brings up the player bar, where it shows.
      together.state.map { it.invite }.distinctUntilChanged().collect { invite ->
        if (invite != null && model.playing.value != null) showControls()
        else if (invite != null) music.openMenu()
      }
    }
    scope.launch {
      together.state.collect { updateVoice() }
    }
    // Signing out of Plex leaves nothing of that person's behind: StormAmp sign-ins and the room.
    model.onSignOut {
      stormAmp.personLeaves()
      together.leave()
    }
    // StormAmp goes on as whoever is picked.
    model.onPersonChange { stormAmp.follow(model.linked) }
    model.start()
    discord.start()
    updates.start()
  }

  private var wasPlaying = false

  /** False while the app isn't in front (the system menu is open, or the headset is coming off). */
  private var focused = true

  /** Whether the app shows, though maybe behind the system menu; and [seen], whether anyone is there to see it. */
  private var inView = true
  private var seen by mutableStateOf(true)

  /** False from the headset coming off until it is back on. */
  private var worn = true

  /** True once the microphone has been asked for, until it is switched off: one question each time. */
  private var micAsked = false

  private fun micAllowed() =
      checkSelfPermission(Manifest.permission.RECORD_AUDIO) == PackageManager.PERMISSION_GRANTED

  /**
   * Voices and the microphone follow the room, and both stop while the headset is off or the app
   * isn't in front, so nothing is sent from a headset lying on a table.
   */
  private fun updateVoice() {
    val present = focused && worn
    val talk = together.state.value.mic && together.active
    if (!talk) {
      micAsked = false
    } else if (present && !micAllowed() && !micAsked) {
      // Asking again while the question is still up is answered at once with nothing, so ask once.
      micAsked = true
      requestPermissions(arrayOf(Manifest.permission.RECORD_AUDIO), MIC_REQUEST)
    }
    voice.set(listening = present && together.active, talking = present && talk && micAllowed())
  }

  /** The headset went on or off, or the app came to the front or left it. */
  private fun presenceChanged() {
    seen = inView && worn
    // Before the scene is ready there is no room or music yet; the room's state sets the voices then.
    if (stage == null) return
    updateVoice()
    // StormAmp's song pauses with the film, and waits to be started again.
    if (!(focused && worn)) music.pause()
  }

  override fun onRequestPermissionsResult(code: Int, permissions: Array<out String>, results: IntArray) {
    super.onRequestPermissionsResult(code, permissions, results)
    // No results means the question was interrupted, not answered.
    if (code != MIC_REQUEST || results.isEmpty()) return
    if (micAllowed()) updateVoice() else together.setMic(false)
  }

  // ---- A hidden extra: a fist or a controller that goes up and down counts reps (see RepCounter) ----

  private val reps by lazy { RepCounter(model.reps) }
  private val fists = List(2) { FistShape() }
  /** Hands whose pinches mean nothing until they are let go: they exercise, or just did. */
  private val muted = BooleanArray(2)

  private fun exercising() = SystemClock.uptimeMillis().let { reps.owns(0, it) || reps.owns(1, it) }

  /**
   * Follows the fist of the left (0) or right (1) [hand], locked or not, since counting controls nothing. It is null
   * while it isn't seen as a bare one. [pinching]: with the index or middle finger; [closed]: that or a fist. [busy]: it turns
   * the view or stretches the screen. Returns whether what the hand seems to press is to be dropped.
   */
  private fun countReps(side: Int, hand: Entity?, pinching: Boolean, closed: Boolean, busy: Boolean): Boolean {
    val now = SystemClock.uptimeMillis()
    thumbs.pinch(side, now, hand != null && (pinching || closed))
    val head = HandReader.head
    sideIds[side] = hand?.id?.toInt()
    if (hand != null) sides[hand.id.toInt()] = hand
    if (hand == null || head[3] == 0f) {
      if (hand == null) muted[side] = false
      reps.hand(side, now, null, false, 0f, 0f, 0f, 0f, 0f, 0f)
      return muted[side]
    }
    val joints = HandReader.joints[side]
    val fist = fists[side].update(joints, pinching, now)
    // (Fists that look like pinches seem to stretch the screen or turn the view.)
    val holds = (busy && !fist) || barHands.owns(hand) || grip?.hand == hand || snacks.gripping(hand.id.toInt()) ||
        snacks.waits(hand.id.toInt())
    reps.hand(side, now, fist, pinching, holds, joints, head[0], head[1], head[2])
    muted[side] = reps.owns(side, now) || model.motions.owns(side, now) || (muted[side] && closed)
    return muted[side]
  }

  /** The same for a [hand] that has a controller, whose buttons go on doing what they do. [busy]: it moves a menu. */
  private fun countController(side: Int, hand: Entity, busy: Boolean) {
    val at = hand.tryGetComponent<Transform>()?.transform?.t ?: return
    val head = scene.getViewerPose().t
    val id = hand.id.toInt()
    sides[id] = hand
    val holds = busy || grip?.hand == hand || snacks.holding(id) != null || snacks.waits(id)
    reps.controller(side, SystemClock.uptimeMillis(), holds, at.x, at.y, at.z, head.x, head.y, head.z)
  }

  private fun showReps(stage: CinemaStage) {
    val now = SystemClock.uptimeMillis()
    reps.step(now)
    together.showReps(reps.shown)
    stage.showReps(reps.shown, reps.label(now), reps.pop(now), reps.strength(now))
  }

  private var lockShown = false
  private var lockHold: Float? = null
  private var wasFailed = false

  override fun onSceneTick() {
    super.onSceneTick()
    val stage = stage ?: return
    // A padlock in the corner for a moment, however the hands were locked or unlocked.
    val locked = model.handsLocked.value
    if (locked != lockShown) {
      lockShown = locked
      stage.showPadlock(locked)
    }
    // And while a hold that will change it counts, as it is now, with a ring filling round it.
    stage.showHold(locked, lockHold)
    showReps(stage)
    stage.tick()
    throwSnacks(stage)
    val playing = model.playing.value
    // A photo that can't be shown says so on the bar, which may have put itself away.
    if (playing?.isPhoto == true && playing.error != null && !wasFailed) showControls(true)
    wasFailed = playing?.error != null
    val idle = model.barHide.value.due(SystemClock.uptimeMillis() - lastActivity)
    val invited = together.state.value.invite != null
    if (stage.controlsVisible && idle && !invited && playing?.playing == true && playing.error == null) {
      showControls(false)
    }
    // A song's bar too, unless its visualiser menu is open above it.
    if (stage.controlsVisible && idle && !invited && playing == null && stage.songPlaying && !music.state.value.vizMenuOpen) {
      showControls(false)
    }
  }

  // ---- Tomatoes and popcorn ----

  private val snacks = Snacks()
  private var hands = emptyList<Hand>()
  /** The hand that points, which what is picked from the Items menu goes to. */
  private var pointing: Int? = null
  /** The bare hand whose thumb tapped on the main menu, and until when what is picked goes to it instead. */
  private var tapper: Int? = null
  private var tapperUntil = 0L
  /** The left and the right bare hand's own number among [hands]. */
  private val sideIds = arrayOfNulls<Int>(2)
  /** Every hand or controller there has been, by its number. */
  private val sides = HashMap<Int, Entity>()
  private var lastTick = 0L

  /**
   * Whether a bare hand at [at] that pinches now takes hold of a snack, rather than pointing: it
   * is in reach of one, or already holding on.
   */
  private fun handGrabs(hand: Entity, at: V3, aiming: Boolean): Boolean {
    val id = hand.id.toInt()
    return snacks.gripping(id) ||
        // (What the Items menu put in it is held wherever it points, but on a panel it presses that.)
        (snacks.waits(id) && (model.handsLocked.value || !onMenu(hand))) ||
        // With a seat lit up, the pinch of the hand that points at it is for that seat, however
        // near the snacks that hand is.
        (!(aiming && seats.marked != null) && snacks.canGrab(at, bare = true))
  }

  /** Whether [hand] points at the menu or the player bar, and not at the see-through part above that. */
  private fun onMenu(hand: Entity): Boolean {
    val stage = stage ?: return false
    val pose = hand.tryGetComponent<Transform>()?.transform ?: return false
    val hit = scene.lineSegmentIntersect(pose.t, pose.t + pose.forward() * BEAM_REACH)?.entity
    return stage.isPanel(hit) && !(stage.isBar(hit) && stage.onBar(pose.t, pose.forward()) == false)
  }

  /** What was picked from the Items menu goes from the hand, unless a menu is open over it. True if there was anything. */
  private fun putAway(): Boolean {
    if (music.menuOpen || barOpen || !model.items.busy) return false
    model.items.putAway()
    return true
  }

  /** Moves the snacks on by a frame, with the controllers' grip buttons, or pinches, as hands. */
  private fun throwSnacks(stage: CinemaStage) {
    val now = SystemClock.uptimeMillis()
    val seconds = if (lastTick == 0L) 0f else (now - lastTick) / 1000f
    lastTick = now
    val cinema = model.cinema.value
    snacks.arrange(cinema, stage.showsPlace, stage.collider, stage.screenPlacement)
    snacks.look = scene.getViewerPose().forward().let { V3(it.x, it.y, it.z) }
    snacks.launch(together.takeThrown())
    model.items.follow(snacks, hands, tapper.takeIf { SystemClock.uptimeMillis() < tapperUntil } ?: pointing, stage.showsPlace, seconds)
    snacks.step(hands, seconds)
    stage.showFigures("snacks", snacks.figures())
    showFinale(stage, cinema, seconds)
    showGestures(stage, cinema, now, seconds)
    showPeople(stage, cinema, seconds)
  }

  /** Moves of the head and hands that set something off (see [app.stormlight.cinema.Gesture]). */
  private fun showGestures(stage: CinemaStage, cinema: CinemaSettings, now: Long, seconds: Float) {
    val pose = scene.getViewerPose()
    val look = pose.forward()
    val collider = stage.collider.takeIf { Venue.of(cinema.environment) != null }
    // (Hands that touch, or are high up, often have no pointer any more, but their fingers are still seen.)
    val known = hands.filter { !it.tracked || it.pose?.let { pose -> HandReader.seen[if (pose.right) 1 else 0] } == true }
    val hidden = (0..1).filter { side -> known.none { it.pose?.right == (side == 1) } }.mapNotNull { side ->
      val eyes = HandPose.Eyes(V3(pose.t.x, pose.t.y, pose.t.z), V3(look.x, look.y, look.z), (pose.q * Vector3(0f, 1f, 0f)).let { V3(it.x, it.y, it.z) })
      HandReader.look(scene, side, eyes)?.let { Hand(-1 - side, it.at, false, bare = true, tracked = true, pose = it) }
    }
    // (Only StormLight Test, in the headset's own log: numbers of the hands that say why a move is missed.)
    if (TestBuild.on && model.motions.trace == null) model.motions.trace = { android.util.Log.i("StormLightMoves", it) }
    model.motions.update(
        now, seconds, stage.showsPlace, cinema.environment, V3(pose.t.x, pose.t.y, pose.t.z), V3(look.x, look.y, look.z), known + hidden, aims = { pointsAtMenu(it.id) },
        busy = { hand -> hand.pose?.let { reps.owns(if (it.right) 1 else 0, now) } == true || grip?.hand?.id?.toInt() == hand.id },
        snacks, GestureShow.Around(collider, stage.screenPlacement, together.heads), together::showGesture)
    stage.showFigures("gestures", model.motions.figures())
  }

  private fun pointsAtMenu(id: Int) = sides[id]?.let(::onMenu) == true

  private val finale by lazy { ChosenFinale(model.reps) }
  private var finaleIn: Environment? = null

  /** When the reps stop, the finale chosen in Settings comes (see [ChosenFinale]). Not in a film that is all round the viewer. */
  private fun showFinale(stage: CinemaStage, cinema: CinemaSettings, seconds: Float) {
    val ran = finale.running
    if (!stage.showsPlace || finaleIn != cinema.environment) finale.clear()
    finaleIn = cinema.environment
    val collider = stage.collider.takeIf { Venue.of(cinema.environment) != null }
    if (reps.takeFinale() && stage.showsPlace) {
      val pose = scene.getViewerPose()
      val look = pose.forward()
      finale.start(V3(pose.t.x, pose.t.y, pose.t.z), V3(look.x, look.y, look.z), snacks.tray?.second, collider)
      if (finale.running) together.showFinale(model.reps.finale.value)
    }
    finale.step(seconds, collider)
    if (ran || finale.running) stage.showFigures("finale", finale.figures())
  }

  // ---- Watching together ----

  /** Sends where the viewer's head and hands are, and draws everyone else. */
  private fun showPeople(stage: CinemaStage, cinema: CinemaSettings, seconds: Float) {
    if (!together.active) {
      stage.showFigures("people", emptyList())
      return
    }
    val pose = scene.getViewerPose()
    val forward = pose.forward()
    val up = pose.q * Vector3(0f, 1f, 0f)
    together.update(
        cinema,
        Head(V3(pose.t.x, pose.t.y, pose.t.z), V3(forward.x, forward.y, forward.z), V3(up.x, up.y, up.z)),
        hands.map { HandState(it.at, snacks.holding(it.id), it.pose) },
    )
    stage.showFigures("people", if (stage.showsPlace) together.figures(cinema, seconds, stage.collider.takeIf { Venue.of(cinema.environment) != null }, stage.screenPlacement) else emptyList())
  }

  // ---- Input ----

  /** Buttons set to something the usual ones don't do, as [PadAction.bit]s. */
  private fun onActions(pressed: Int) {
    if (pressed and PadAction.Recentre.bit != 0) {
      stage?.recenter()
      stage?.resetPanels()
    }
    if (model.playing.value == null) return
    if (pressed and PadAction.PlayPause.bit != 0) model.togglePlaying()
    if (pressed and PadAction.SkipBack.bit != 0) model.seekBy(-10_000)
    if (pressed and PadAction.SkipAhead.bit != 0) model.seekBy(30_000)
  }

  /** Up one page in the menu, as its own back buttons do; from its first page it closes. Opens it when it is closed. */
  private fun backInMenu() {
    if (!music.menuOpen) music.openMenu()
    else if (!model.stepBack(files, music)) music.closeMenu()
  }

  /** [pressed] are buttons that went down this frame. [held] are all buttons down now. */
  private fun onButtons(pressed: Int, held: Int, bare: Boolean) {
    val stage = stage ?: return
    if (bare && held != 0) handBeamUntil = SystemClock.uptimeMillis() + HAND_BEAM_MS
    // B or Y puts the jump line away first, if it shows; the next press goes on to the rest.
    // (Not for bare hands: their middle-finger pinch does that, see onMiddle.)
    if (!bare && pressed and BACK != 0 && (hideAim() || putAway())) return
    if (!music.barMode) {
      if (!bare && pressed and BACK != 0) backInMenu()
      // A or X brings back a menu that was closed with nothing on.
      else if (!bare && pressed and SHOW != 0 && !music.menuOpen) music.openMenu()
      return
    }
    if (held != 0) lastActivity = SystemClock.uptimeMillis()
    when {
      // A or X brings the player bar up; B or Y puts it away. The trigger leaves it be.
      pressed and SHOW != 0 -> if (!stage.controlsVisible) showControls()
      !bare && pressed and HIDE != 0 -> if (stage.controlsVisible) showControls(false)
    }
  }

  /** A hand that is moving the screen, with the screen's place so far. */
  private class Grip(
      val hand: Entity,
      var from: Quaternion,
      var start: V3,
      var settings: CinemaSettings,
  ) {
    var direction = start
    var time = SystemClock.uptimeMillis()
    /** Two hands stretch the screen, which stays where it is meanwhile. */
    var stretched = false
  }

  private var grip: Grip? = null

  /** Whether a bare [hand] that begins to pinch does so at the bar under the screen, with no menu in between. */
  private fun pinchesScreen(hand: Entity): Boolean {
    val stage = stage ?: return false
    val pose = hand.tryGetComponent<Transform>()?.transform ?: return false
    return stage.screenMoves && stage.handleAim(pose.t, pose.forward()) == 2 &&
        stage.menuAt(pose.t, pose.forward()) == null && stage.onBar(pose.t, pose.forward()) != true
  }

  /** Moves the screen along with a [hand] that holds its grip button, or lets go of it. */
  private fun onGrip(hand: Entity?, buttons: Int) {
    val stage = stage ?: return
    val turned = hand?.tryGetComponent<Transform>()?.transform?.q
    val place = model.cinema.value.environment
    val left = grip?.let { it.settings.environment != place } ?: false
    if (hand == null || turned == null || !stage.screenMoves || left) {
      if (hand == null) refused = null
      grip?.takeIf { it.settings.environment == place }?.let { model.setCinema(it.settings) }
      grip = null
      return
    }
    if (grip == null) {
      // Only a grip that starts on the bar under the screen takes hold of the screen.
      if (refused == hand) return
      val pose = hand.tryGetComponent<Transform>()?.transform
      if (pose == null || stage.handleAim(pose.t, pose.forward()) != 2) {
        refused = hand
        return
      }
    }
    lastGripAt = SystemClock.uptimeMillis()
    val grip =
        grip?.takeIf { it.hand == hand }
            ?: (grip?.settings ?: model.cinema.value)
                .let { Grip(hand, turned, CinemaLayout.direction(it), it) }
                .also { grip = it }
    val now = SystemClock.uptimeMillis()
    val seconds = (now - grip.time).coerceAtMost(100) / 1000f
    grip.time = now
    if (grip.stretched) {
      grip.from = turned
      grip.start = grip.direction
    }
    // The screen turns as much as the hand did, gently enough to hide a tremble.
    val start = Vector3(grip.start.x, grip.start.y, grip.start.z)
    val goal = (turned * grip.from.inverse()) * start
    val ease = 1 - exp(-seconds * 18)
    val next = grip.direction + (V3(goal.x, goal.y, goal.z) - grip.direction) * ease
    grip.direction = next * (1 / next.length().coerceAtLeast(0.001f))
    val aimed = CinemaLayout.aimed(grip.settings, grip.direction)
    grip.settings = CinemaLayout.resized(aimed, growth(buttons, seconds))
    stage.update(model.playing.value, grip.settings)
  }

  /** The hand that holds the bar under the menu or the player bar, to move it, and one that helps to resize it. */
  private val barHands = BarHands<Entity>()
  private var barTime = 0L
  private var sizeTime = 0L

  /** True while the stick or a second hand resizes the panel that is held. */
  private var panelResizing = false

  /**
   * Moves the menu or the player bar with a [hand] whose trigger, pinch or grip began on the bar
   * under it, until it is let go. Its stick resizes the panel meanwhile, and so does the other hand,
   * by pressing as well and moving apart or together. True for a hand that does either, when nothing
   * else it presses counts.
   */
  private fun movesPanel(hand: Entity, closed: Boolean, buttons: Int, allowed: Boolean, bare: Boolean): Boolean {
    val stage = stage ?: return false
    val pose = hand.tryGetComponent<Transform>()?.transform
    val now = SystemClock.uptimeMillis()
    val owned =
        barHands.follow(
            hand, closed, allowed,
            take = { (pose != null && stage.takePanel(pose.t, pose.forward())).also { if (it) barTime = now } },
            release = ::releaseBar, bare = bare, now = now)
    if (!owned) return false
    lastActivity = now
    lastGripAt = now
    if (hand != barHands.holder) return true
    val seconds = (now - barTime).coerceAtMost(100) / 1000f
    barTime = now
    // (A pinch out of sight for a moment, or one that ends, leaves the panel where it is.)
    if (pose != null && !barHands.slipping) {
      val grow = growth(buttons, seconds)
      val apart = barHands.stretcher(now)?.tryGetComponent<Transform>()?.transform?.t?.let { (it - pose.t).length() }
      panelResizing = grow != 0f || apart != null
      stage.dragPanel(pose.t, pose.forward(), grow, apart, seconds)
    }
    return true
  }

  private fun releaseBar() {
    panelResizing = false
    stage?.releasePanel()
  }

  /** The screen's size while two pinching hands stretch it, until they let go. */
  private var spreading: CinemaSettings? = null

  /**
   * Two bare hands that both pinch resize the screen: apart for bigger, together for smaller.
   * [amount] is how much they moved since the last frame, or null once either lets go.
   */
  private fun onSpread(amount: Float?) {
    val stage = stage ?: return
    // One of them holds the screen's bar: it is moved and resized at once, by onGrip.
    grip?.let {
      spreading = null
      it.stretched = amount != null
      if (amount != null) it.settings = CinemaLayout.resized(it.settings, amount)
      return
    }
    if (amount == null || !stage.screenMoves) {
      spreading?.let { model.setCinema(it) }
      spreading = null
      return
    }
    val next = CinemaLayout.resized(spreading ?: model.cinema.value, amount)
    spreading = next
    lastActivity = SystemClock.uptimeMillis()
    stage.update(model.playing.value, next)
  }

  private var barToggledAt = 0L

  /** One pinch can be seen as a thumb tap as well, or twice, which would undo itself. */
  private fun toggleBarByHand() {
    val stage = stage ?: return
    val now = SystemClock.uptimeMillis()
    if (now - barToggledAt < 400) return
    barToggledAt = now
    showControls(!stage.controlsVisible)
  }

  /** When a hand last held the screen's bar: a middle-finger pinch that did is no tap. */
  private var lastGripAt = 0L

  /**
   * A bare hand's middle-finger pinch (see [HandReader]). A short one brings the player bar up or
   * puts it away, or goes back in the menus. [held] for a few seconds, it locks the hands, so that no gesture does
   * anything until it is held again, and nothing on a menu is pressed; only picking up and throwing
   * snacks still works meanwhile.
   */
  private fun onMiddle(held: Boolean) {
    val now = SystemClock.uptimeMillis()
    if (now - lastGripAt < 300) return
    val playing = music.barMode
    if (held) {
      val lock = !model.handsLocked.value
      model.setHandsLocked(lock)
      // The bar going away, or coming up, shows that it took.
      if (lock) {
        handBeamUntil = 0
        hideAim()
        if (playing) showControls(false)
      } else {
        handBeamUntil = now + HAND_BEAM_MS
        if (playing) showControls()
      }
    } else if (!model.handsLocked.value) {
      handBeamUntil = now + HAND_BEAM_MS
      when {
        putAway() -> barToggledAt = now // (The same pinch may be seen as a thumb tap as well.)
        playing -> toggleBarByHand()
        else -> backInMenu()
      }
    }
  }

  private val pinkyTaps = List(2) { PinkyTap() }

  /**
   * Follows the thumb and little finger of the left (0) or right (1) [hand], null while it isn't seen as a bare one: a tap
   * brings back what was thrown last (see [PinkyTap]). Returns whether the hand is at that, and so doing nothing else.
   */
  private fun onPinky(side: Int, hand: Entity?, busy: Boolean): Boolean {
    val now = SystemClock.uptimeMillis()
    val head = HandReader.head
    val id = hand?.id?.toInt()
    val joints = HandReader.joints[side].takeIf { id != null && head[3] != 0f }
    val other = busy || model.handsLocked.value || HandReader.calls[side] || muted[side] || reps.moves(side, now) ||
        id?.let(snacks::gripping) == true || hand?.let(barHands::owns) == true || (hand != null && grip?.hand == hand)
    if (pinkyTaps[side].update(joints, head, head.copyOfRange(4, 7), other, now) && id != null) {
      model.items.reload(id)
      barToggledAt = now // (The same tap may be seen as a thumb's too.)
    }
    return pinkyTaps[side].owns(now)
  }

  private var pullHand: Entity? = null
  private var pull: PullRound? = null
  /** How far this pull has turned the view so far, in degrees to the right. */
  private var pullTurned = 0f
  private var pullWait = 0L

  /**
   * A bare [hand] that pinches: pulled sideways it turns the view, unless the pinch began on a menu.
   * True when the view turned.
   */
  private fun onPull(hand: Entity?): Boolean {
    val stage = stage
    val pose = hand?.tryGetComponent<Transform>()?.transform
    // (Not while the main menu is open: a pinch just off it would move the view.)
    if (stage == null || pose == null || music.menuOpen) {
      pullHand = null
      pull = null
      return false
    }
    val head = scene.getViewerPose().t
    val bearing = atan2(pose.t.x - head.x, pose.t.z - head.z)
    if (hand != pullHand) {
      pullHand = hand
      pullTurned = 0f
      pull = if (onMenu(hand)) null else PullRound(bearing)
      return false
    }
    val now = SystemClock.uptimeMillis()
    // Hands are in the turned view only a frame or two after it turns.
    if (now < pullWait) return false
    val way = pull?.moved(bearing - Math.toRadians(pullTurned.toDouble()).toFloat()) ?: 0
    if (way == 0) return false
    stage.nudge(way * CinemaLayout.NUDGE)
    pullTurned += way * CinemaLayout.NUDGE
    pullWait = now + 100
    lastActivity = now
    return true
  }

  /**
   * Thumb gestures of a bare hand, the thumb sliding along the side of the index finger like a
   * small joystick: forward and back resize the panel or floating screen whose bar the other hand holds, or
   * raise and lower the viewer in the modelled places; left and right turn the view, or skip while the player bar is open; and a tap brings the player bar
   * up or puts it away. On the main menu they scroll and press instead ([ThumbMenu]). [made] holds [MicrogestureBits].
   */
  private fun onThumb(made: Int) {
    val body = Query.where { has(AvatarBody.id) }.eval().map { it.getComponent<AvatarBody>() }.firstOrNull { it.isPlayerControlled }
    val stage = stage ?: return
    // (Nor is what the thumb of a fist that exercises seems to do.)
    val time = SystemClock.uptimeMillis()
    // (Or that of a hand that holds something to throw.)
    fun counts(side: Int) = !reps.owns(side, time) && !pinkyTaps[side].owns(time) && sideIds[side]?.let(snacks::gripping) != true
    val swiped = made and (if (counts(0)) -1 else LEFT_THUMB.inv()) and (if (counts(1)) -1 else RIGHT_THUMB.inv())
    if (swiped == 0) return
    if (model.handsLocked.value) return
    // While one hand holds a bar, the other's thumb resizes what hangs from it, and does nothing else. (A thumb
    // that slides over a pinching finger isn't a swipe.)
    val holder = barHands.holder ?: grip?.hand
    if (holder != null) {
      if (barHands.stretcher(time) != null) return
      val way = (if (holder != body?.leftHand) swiped and LEFT_THUMB else 0) or (if (holder != body?.rightHand) swiped and RIGHT_THUMB else 0)
      val size =
          if (way and (MicrogestureBits.LeftMicrogestureSwipeForward or MicrogestureBits.RightMicrogestureSwipeForward) != 0) -1
          else if (way and (MicrogestureBits.LeftMicrogestureSwipeBack or MicrogestureBits.RightMicrogestureSwipeBack) != 0) 1
          else return
      if (barHands.holder != null) stage.swipePanel(size)
      else grip?.let { it.settings = CinemaLayout.resized(it.settings, size * PanelMove.SWIPE) }
      return
    }
    lastActivity = SystemClock.uptimeMillis()
    handBeamUntil = lastActivity + HAND_BEAM_MS
    val forward = MicrogestureBits.LeftMicrogestureSwipeForward or MicrogestureBits.RightMicrogestureSwipeForward
    val back = MicrogestureBits.LeftMicrogestureSwipeBack or MicrogestureBits.RightMicrogestureSwipeBack
    val left = MicrogestureBits.LeftMicrogestureSwipeLeft or MicrogestureBits.RightMicrogestureSwipeLeft
    val right = MicrogestureBits.LeftMicrogestureSwipeRight or MicrogestureBits.RightMicrogestureSwipeRight
    val tap = MicrogestureBits.LeftMicrogestureTapThumb or MicrogestureBits.RightMicrogestureTapThumb
    val grow = (if (swiped and forward != 0) 1 else 0) - (if (swiped and back != 0) 1 else 0)
    // The main menu keeps the viewer where they are, as it does with the sticks.
    if (music.menuOpen) {
      if (grow != 0) thumbs.swipe(grow, time)
      if (swiped and tap != 0) {
        val hands = listOf(body?.leftHand to MicrogestureBits.LeftMicrogestureTapThumb, body?.rightHand to MicrogestureBits.RightMicrogestureTapThumb)
        hands.forEachIndexed { i, (hand, bit) ->
          val pose = if (swiped and bit != 0) hand?.tryGetComponent<Transform>()?.transform else null
          if (pose != null) {
            tapper = hand?.id?.toInt()
            tapperUntil = time + TAPPER
          }
          if (pose != null) thumbs.tap(i, time, stage.menuAt(pose.t, pose.forward())?.let { (u, v) -> ThumbMenu.Press(u, v) })
        }
      }
      return
    }
    if (grow != 0 && !stage.screenMoves) stage.nudgeUp(grow)
    val across = (if (swiped and right != 0) 1 else 0) - (if (swiped and left != 0) 1 else 0)
    if (across != 0) { if (barOpen) skip(across) else stage.nudge(across * CinemaLayout.NUDGE) }
    if (swiped and tap != 0 && music.barMode) toggleBarByHand()
  }

  /** How much the stick resizes what is held: up pushes it away (smaller), down brings it in (bigger). */
  private fun growth(buttons: Int, seconds: Float): Float {
    var growth = 0f
    if (buttons and STICK_UP != 0) growth -= seconds * 0.8f
    if (buttons and STICK_DOWN != 0) growth += seconds * 0.8f
    return growth
  }

  /** A hand whose grip began off the bar, so it doesn't take hold of the screen until let go. */
  private var refused: Entity? = null

  private val side = SidePush()
  private var nudgingUp = 0
  private var nextNudgeUp = 0L

  /** True while a controller points at the menu or the player bar, where the stick scrolls. */
  private var onPanel = false

  /** The player bar shows: left and right then skip rather than turn the view. */
  private val barOpen
    get() = music.barMode && stage?.controlsVisible == true

  /** Ten seconds back (-1) or ahead (1), which keeps the player bar up. */
  private fun skip(way: Int) {
    lastActivity = SystemClock.uptimeMillis()
    music.nudge(way)
  }

  /**
   * Either stick pushed left or right turns the view a little that way, or skips in the film or song while
   * the player bar is open ([SidePush]). The left stick up or down
   * tilts a floating screen, as if looking higher or lower; the right stick up or down raises or
   * lowers the viewer. Each repeats every so often while held. (While the screen's bar is held,
   * up and down resize it instead.) While the main menu is open they do nothing but scroll it.
   */
  private fun onStick(buttons: Int) {
    val now = SystemClock.uptimeMillis()
    // Neither stick turns, tilts or scrolls anything while a panel is being resized.
    if (panelResizing) {
      side.push(0, barOpen, now)
      nudgingUp = 0
      return
    }
    if (music.menuOpen) {
      side.push(0, barOpen, now)
      nudgingUp = 0
      scrollMenu(buttons, now)
      return
    }
    val across = (if (buttons and STICK_RIGHT != 0) 1 else 0) - (if (buttons and STICK_LEFT != 0) 1 else 0)
    when (side.push(across, barOpen, now)) {
      SidePush.Does.Turn -> {
        lastActivity = now
        stage?.nudge(across * CinemaLayout.NUDGE)
      }
      SidePush.Does.Skip -> skip(across)
      SidePush.Does.Nothing -> Unit
    }
    val tilt = (if (buttons and ButtonBits.ButtonThumbLU != 0) 1 else 0) - (if (buttons and ButtonBits.ButtonThumbLD != 0) 1 else 0)
    val rise = (if (buttons and ButtonBits.ButtonThumbRU != 0) 1 else 0) - (if (buttons and ButtonBits.ButtonThumbRD != 0) 1 else 0)
    // Tilting is +-2, rising +-1, so a change from one to the other counts as a new push.
    val up = if (tilt != 0) tilt * 2 else rise
    if (up == 0 || onPanel || across != 0) {
      nudgingUp = 0
    } else if (up != nudgingUp || now >= nextNudgeUp) {
      nextNudgeUp = now + if (up == nudgingUp) NUDGE_REPEAT_MS else NUDGE_HOLD_MS
      nudgingUp = up
      lastActivity = now
      val cinema = model.cinema.value
      if (tilt == 0) {
        stage?.nudgeUp(rise)
      } else if (cinema.environment.isFree && stage?.screenMoves == true) {
        // Looking higher: the screen sits lower in view. (The Quest can't tilt a whole cinema.)
        model.setCinema(CinemaLayout.tilted(cinema, -tilt * CinemaLayout.NUDGE_TILT))
      }
    }
  }

  /** The menu's own view, which [scrollMenu] sends the stick to. */
  private var menuView: View? = null
  private var menuScrolledAt = 0L

  /** Scrolls the main menu though no controller points at it. (The headset itself scrolls one that is pointed at.) */
  private fun scrollMenu(buttons: Int, now: Long) {
    val seconds = (now - menuScrolledAt).coerceIn(0L, 50L) / 1000f
    menuScrolledAt = now
    val up = (if (buttons and STICK_UP != 0) 1 else 0) - (if (buttons and STICK_DOWN != 0) 1 else 0)
    if (up == 0 || onPanel || buttons and (STICK_LEFT or STICK_RIGHT) != 0) return
    wheelMenu(up * seconds * MENU_SCROLL)
  }

  private val thumbs = ThumbMenu()

  /** Every frame: glides the main menu after a thumb's swipe, and presses what its tap was at. */
  private fun thumbMenu(now: Long, seconds: Float) {
    if (barHands.holder != null || grip != null) return thumbs.resizing(now)
    if (!music.menuOpen || model.handsLocked.value) return thumbs.stop()
    val notches = thumbs.scroll(seconds)
    if (notches != 0f) wheelMenu(notches)
    val press = thumbs.due(now) ?: return
    val view = menuView ?: return
    for (action in intArrayOf(MotionEvent.ACTION_DOWN, MotionEvent.ACTION_UP)) {
      val event = MotionEvent.obtain(now, now, action, press.u * view.width, press.v * view.height, 0)
      event.source = InputDevice.SOURCE_TOUCHSCREEN
      view.dispatchTouchEvent(event)
      event.recycle()
    }
  }

  /** Turns a mouse wheel over the main menu, up the page above 0. */
  private fun wheelMenu(notches: Float) {
    val view = menuView ?: return
    val now = SystemClock.uptimeMillis()
    val properties = MotionEvent.PointerProperties().apply { toolType = MotionEvent.TOOL_TYPE_MOUSE }
    val coords = MotionEvent.PointerCoords().apply {
      x = view.width * 0.5f
      y = view.height * 0.6f
      setAxisValue(MotionEvent.AXIS_VSCROLL, notches)
    }
    val event =
        MotionEvent.obtain(now, now, MotionEvent.ACTION_SCROLL, 1, arrayOf(properties), arrayOf(coords),
            0, 0, 1f, 1f, 0, 0, InputDevice.SOURCE_MOUSE, 0)
    view.dispatchGenericMotionEvent(event)
    event.recycle()
  }

  /** Until when bare hands show a pointer line: a while after a pinch or a thumb gesture. */
  private var handBeamUntil = 0L

  /**
   * Draws a beam from each controller to what it points at. Bare hands get one too for a while
   * after they did something, except on a panel, where the system draws its own.
   */
  private fun onPointers(active: List<Entity>) {
    val stage = stage ?: return
    // A hand that stays out of sight lets go.
    barHands.keep(active, ::releaseBar, SystemClock.uptimeMillis())
    barHands.nextFrame()
    val overGrab = HashSet<Int>()
    val now = SystemClock.uptimeMillis()
    val seconds = (now - sizeTime).coerceIn(0L, 100L) / 1000f
    stage.sizePanels(model.panelSizes, seconds)
    thumbMenu(now, seconds)
    sizeTime = now
    val handBeams = now < handBeamUntil || seats.showing(now)
    var panel = false
    val overBar = ArrayList<Boolean?>()
    var pressing = false
    val pointers =
        active.mapNotNull { entity ->
          val controller = entity.getComponent<Controller>()
          val pose = entity.tryGetComponent<Transform>()?.transform ?: return@mapNotNull null
          val onBar = stage.onBar(pose.t, pose.forward())
          overBar += onBar
          val grab = stage.grabBarAt(pose.t, pose.forward())
          grab?.let { overGrab += it.first }
          pressing = pressing || controller.buttonState and ButtonBits.AllButtonClickMask != 0
          val bare = controller.type == ControllerType.HAND
          if (bare && !handBeams) return@mapNotNull null
          // A line to a bar that is held ends on it, though the bar only follows gently, or stays put while it resizes.
          if (barHands.holder == entity) return@mapNotNull stage.heldPanel?.let { stage.lineToBar(it, pose.t, pose.forward()) }
          if (barHands.stretcher(now) == entity) return@mapNotNull null
          if (grip?.hand == entity) return@mapNotNull stage.lineToBar(null, pose.t, pose.forward())
          val hit =
              scene.lineSegmentIntersect(pose.t, pose.t + pose.forward() * BEAM_REACH)
                  ?.takeUnless { onBar == false && stage.isBar(it.entity) }
          if (grab != null && grab.second < (hit?.distance ?: Float.MAX_VALUE))
              return@mapNotNull stage.lineToBar(grab.first, pose.t, pose.forward())
          if (!stage.isPanel(hit?.entity) && stage.handleAim(pose.t, pose.forward()) == 2)
              return@mapNotNull stage.lineToBar(null, pose.t, pose.forward())
          if (bare) {
            if (stage.isPanel(hit?.entity)) return@mapNotNull null
          } else if (stage.isPanel(hit?.entity)) panel = true
          Triple(pose.t, pose.q, hit?.distance ?: BEAM_MISS)
        }
    // Not while a button is down: a slider being dragged keeps its hold wherever the hand goes.
    if (!pressing) stage.passPointers(overBar)
    onPanel = panel
    stage.showBeams(pointers)
    stage.showGrabBars(overGrab)
  }

  /**
   * Marks the chair a [hand] points at while the controllers show, and sits the viewer there when
   * its trigger is [pulled]. Returns true for a jump.
   */
  /** Until when seats can be aimed at: a few seconds after a trigger pull or a new seat marked. */
  private val seats = SeatPick()

  /** Puts the jump line and halo away until the next trigger pull. True if they showed. */
  private fun hideAim(): Boolean {
    val showed = seats.hide(SystemClock.uptimeMillis())
    stage?.pointAt(null)
    return showed
  }

  /** A bare hand began to pinch. [same]: it is the hand that was pointing already. */
  private fun onPinch(same: Boolean) {
    tapperUntil = 0L
    seats.press(SystemClock.uptimeMillis(), same)
  }

  private fun onAim(hand: Entity?, pulled: Boolean): Boolean {
    val stage = stage ?: return false
    val now = SystemClock.uptimeMillis()
    pointing = hand?.id?.toInt()
    val aimPose = hand?.tryGetComponent<Transform>()?.transform
    // On the bar under a panel, or holding it, nothing behind that counts.
    val onGrabBar = barHands.holder != null || aimPose?.let { stage.grabBarAt(it.t, it.forward()) } != null
    stage.showHandle(if (grip != null) 2 else if (onGrabBar) 0 else aimPose?.let { stage.handleAim(it.t, it.forward()) } ?: 0)
    // Not while the main menu is open, where a trigger just off it would move the viewer.
    if (music.menuOpen) {
      seats.shut()
      stage.pointAt(null)
      return false
    }
    // Seats can be picked with the player bar closed too: the halo shows only on a seat aimed at.
    val pose = hand?.tryGetComponent<Transform>()?.transform
    var chair: Int? = null
    if (pose != null && grip == null && !onGrabBar) {
      val way = pose.forward()
      chair = stage.chairAt(pose.t, way)?.takeIf { found ->
        // Someone else sits there.
        if (together.taken(found)) return@takeIf false
        // A panel in front of the chair gets the pointer instead.
        val away =
            CinemaLayout.chairDistance(
                model.cinema.value, found, V3(pose.t.x, pose.t.y, pose.t.z), V3(way.x, way.y, way.z))
        val panel =
            scene.lineSegmentIntersect(pose.t, pose.t + way * 60f)
                // (Not the see-through part above the player bar.)
                ?.takeUnless { stage.isBar(it.entity) && stage.onBar(pose.t, way) == false }
        away != null && (panel == null || panel.distance > away)
      }
    }
    val picked = seats.aim(chair, pulled, now)
    stage.pointAt(seats.marked, pose?.t, pose?.forward())
    if (picked == null) return false
    lastActivity = SystemClock.uptimeMillis()
    model.setCinema(CinemaLayout.jumped(model.cinema.value, picked))
    return true
  }

  private fun showControls(visible: Boolean = true) {
    lastActivity = SystemClock.uptimeMillis()
    stage?.setControlsVisible(visible)
    // The controllers always show, with their beams, so the viewer can see what they point at.
    systemManager.findSystem<AvatarSystem>().apply {
      setShowControllers(true)
      setShowHands(true)
    }
  }

  // ---- Lifecycle ----

  override fun onSessionStateChanged(state: SessionState) {
    super.onSessionStateChanged(state)
    when (state) {
      // The system menu is open, or the headset is coming off.
      SessionState.VISIBLE -> {
        if (model.playing.value?.playing == true) {
          resumeOnFocus = true
          model.setPlaying(false)
        }
      }
      SessionState.FOCUSED -> {
        if (resumeOnFocus) model.setPlaying(true)
        resumeOnFocus = false
      }
      else -> Unit
    }
    focused = state == SessionState.FOCUSED
    inView = focused || state == SessionState.VISIBLE
    // The app only comes to the front on someone's head, whether or not the headset said it was put on.
    if (focused) worn = true
    presenceChanged()
  }

  override fun onHMDMounted() {
    super.onHMDMounted()
    worn = true
    presenceChanged()
  }

  override fun onHMDUnmounted() {
    super.onHMDUnmounted()
    resumeOnFocus = false
    model.setPlaying(false)
    worn = false
    presenceChanged()
  }

  override fun onRecenter(isUserInitiated: Boolean) {
    super.onRecenter(isUserInitiated)
    stage?.recenter()
    if (isUserInitiated) stage?.resetPanels()
  }

  override fun onSpatialShutdown() {
    voice.set(listening = false, talking = false)
    together.leave()
    model.closePlayer()
    files.close()
    house.close()
    player.release()
    super.onSpatialShutdown()
  }

  override fun onDestroy() {
    super.onDestroy()
    scope.cancel()
  }

  // ---- Panels ----

  override fun registerPanels(): List<PanelRegistration> =
      listOf(
          panel(R.id.browse_panel, CinemaStage.MENU_WIDTH, CinemaStage.MENU_HEIGHT, 656f) {
            val view = LocalView.current
            SideEffect { menuView = view }
            Box { BrowsePanel(model, together = together, keyboard = true, stormAmp = stormAmp, music = music, files = files, pc = discordSettings, updates = updates, onClose = music::closeMenu)
            }
          },
          // 16:10, the song that plays; only looked at, and scaled to the screen's size (CinemaStage).
          panel(R.id.stormamp_panel, CinemaStage.MUSIC_WIDTH, 1.0f, 800f) { MusicScreen(music) { VizPage(music, seen) } },
          panel(R.id.controls_panel, CinemaStage.BAR_WIDTH, CinemaStage.BAR_HEIGHT, 1320f) {
            val activity =
                Modifier.pointerInput(Unit) {
                  awaitPointerEventScope {
                    while (true) {
                      awaitPointerEvent(PointerEventPass.Initial)
                      lastActivity = SystemClock.uptimeMillis()
                    }
                  }
                }
            Box(activity) { ControlsPanel(model, together = together, onFilled = { stage?.barFilled = it }, music = music) { showControls(false) } }
          },
          panel(R.id.subtitle_panel, 3.2f, 1.8f, 400f) { Subtitles() },
      )

  private fun panel(
      id: Int,
      width: Float,
      height: Float,
      dpPerMeter: Float,
      content: @Composable () -> Unit,
  ) =
      ComposeViewPanelRegistration(
          id,
          composeViewCreator = { _, context ->
            ComposeView(context).apply { setContent { QuestUi(model, content) } }
          },
          settingsCreator = {
            UIPanelSettings(
                shape = QuadShapeOptions(width = width, height = height),
                display = DpPerMeterDisplayOptions(dpPerMeter = dpPerMeter),
                style = PanelStyleOptions(themeResourceId = R.style.PanelTheme),
            )
          },
      )

  @OptIn(UnstableApi::class)
  @Composable
  private fun Subtitles() {
    val cues by player.cues.collectAsState()
    val cinema by model.cinema.collectAsState()
    AndroidView(
        factory = {
          SubtitleView(it).apply {
            layoutParams =
                ViewGroup.LayoutParams(
                    ViewGroup.LayoutParams.MATCH_PARENT,
                    ViewGroup.LayoutParams.MATCH_PARENT,
                )
          }
        },
        update = {
          it.setFractionalTextSize(SubtitleView.DEFAULT_TEXT_SIZE_FRACTION * cinema.subtitleScale)
          it.setCues(cues)
        },
    )
  }

  companion object {

    private val LEFT_THUMB =
        MicrogestureBits.LeftMicrogestureSwipeForward or MicrogestureBits.LeftMicrogestureSwipeBack or
            MicrogestureBits.LeftMicrogestureSwipeLeft or MicrogestureBits.LeftMicrogestureSwipeRight or
            MicrogestureBits.LeftMicrogestureTapThumb
    private val RIGHT_THUMB =
        MicrogestureBits.RightMicrogestureSwipeForward or MicrogestureBits.RightMicrogestureSwipeBack or
            MicrogestureBits.RightMicrogestureSwipeLeft or MicrogestureBits.RightMicrogestureSwipeRight or
            MicrogestureBits.RightMicrogestureTapThumb
    /** How fast a stick scrolls the menu, in notches of a mouse wheel a second. */
    private const val MENU_SCROLL = 4.7f
    private const val HAND_BEAM_MS = 8_000L
    private const val MIC_REQUEST = 7
    private val SHOW = ButtonBits.ButtonA or ButtonBits.ButtonX
    private val HIDE = ButtonBits.ButtonB or ButtonBits.ButtonY
    private val BACK = ButtonBits.ButtonB or ButtonBits.ButtonY
    private val STICK_UP = ButtonBits.ButtonThumbLU or ButtonBits.ButtonThumbRU
    private val STICK_DOWN = ButtonBits.ButtonThumbLD or ButtonBits.ButtonThumbRD
    private val STICK_LEFT = ButtonBits.ButtonThumbLL or ButtonBits.ButtonThumbRL
    private val STICK_RIGHT = ButtonBits.ButtonThumbLR or ButtonBits.ButtonThumbRR
    private const val NUDGE_HOLD_MS = 450L
    /** How long, in milliseconds, a thumb's tap on the menu counts as the choosing hand. */
    private const val TAPPER = 800L
    private const val BEAM_REACH = 40f
    private const val BEAM_MISS = 5f
    private const val NUDGE_REPEAT_MS = 250L
  }
}

/** Turns the controllers into a remote control. */
private class RemoteSystem(
    private val pads: () -> PadMap,
    private val onActions: (pressed: Int) -> Unit,
    private val onButtons: (pressed: Int, held: Int, bare: Boolean) -> Unit,
    private val onGrip: (hand: Entity?, buttons: Int) -> Unit,
    private val onStick: (buttons: Int) -> Unit,
    private val onAim: (hand: Entity?, pulled: Boolean) -> Boolean,
    private val onPinch: (same: Boolean) -> Unit,
    private val grabs: (hand: Entity, at: V3, aiming: Boolean) -> Boolean,
    /** Whether a controller's grip is for something in its hand, rather than for the screen's bar. */
    private val holds: (id: Int) -> Boolean,
    private val canSpray: (id: Int) -> Boolean,
    private val onPointers: (List<Entity>) -> Unit,
    private val onSpread: (amount: Float?) -> Unit,
    private val onPull: (hand: Entity?) -> Boolean,
    private val onThumb: (swiped: Int) -> Unit,
    private val locked: () -> Boolean,
    private val onMiddle: (held: Boolean) -> Unit,
    private val movesPanel: (hand: Entity, closed: Boolean, buttons: Int, allowed: Boolean, bare: Boolean) -> Boolean,
    private val onKind: (bare: Boolean) -> Unit,
    /** Whether the middle finger of the left (0) or right (1) hand pinches, or null while that hand isn't seen. */
    private val middleOf: (hand: Int) -> Boolean?,
    /** Follows a hand for the rep counter, and says whether what it seems to press is to be dropped. */
    private val exercises: (side: Int, hand: Entity?, pinching: Boolean, closed: Boolean, busy: Boolean) -> Boolean,
    /** Follows a controller for the rep counter. */
    private val waves: (side: Int, hand: Entity, busy: Boolean) -> Unit,
    /** Whether a hand moves up and down like one that exercises, so that it isn't held to lock the hands. */
    private val pumps: (side: Int, now: Long) -> Boolean,
    /** How much of a hold that locks or unlocks the hands is done, from 0 to 1, or null without one. */
    private val onHold: (done: Float?) -> Unit,
    /** Whether a bare hand that begins to pinch takes hold of the screen's bar. */
    private val pinchesScreen: (hand: Entity) -> Boolean,
    private val pinkies: (side: Int, hand: Entity?, busy: Boolean) -> Boolean,
    private val onHands: (List<Hand>) -> Unit,
) : SystemBase() {
  /** [hands] with how each is held, for friends in a room to see. */
  private fun posed(hands: List<Hand>, body: AvatarBody?): List<Hand> {
    val viewer = getScene().getViewerPose()
    fun v(at: Vector3) = V3(at.x, at.y, at.z)
    val eyes = HandPose.Eyes(v(viewer.t), v(viewer.forward()), v(viewer.q * Vector3(0f, 1f, 0f)))
    return hands.map { hand ->
      val side = if (hand.id == body?.leftHand?.id?.toInt()) 0 else if (hand.id == body?.rightHand?.id?.toInt()) 1 else return@map hand
      val entity = if (side == 0) body!!.leftHand else body!!.rightHand
      if (hand.tracked) return@map hand.posed(HandReader.pose(side, eyes))
      val at = entity.tryGetComponent<Transform>()?.transform ?: return@map hand
      val buttons = entity.tryGetComponent<Controller>()?.buttonState ?: 0
      hand.posed(HandPose.controller(side == 1, v(at.t), v(at.forward()), v(at.q * Vector3(0f, 1f, 0f)), buttons and TRIGGER != 0, buttons and GRIP != 0, holds(hand.id)))
    }
  }

  /** How far apart two pinching bare hands were last frame, while they stretch the screen. */
  private var spread: Float? = null
  /** Bare hands that are pinching, each with its trigger bit, or 0 once the pinch is spoken for. */
  private val pinches = HashMap<Entity, Int>()
  /** The left and the right hand's middle-finger pinch. */
  private val middles = List(2) { FingerHold { FingerHold.lockMs(locked()) } }
  /** Whether the left and the right hand begin to let go of what they hold. */
  private val letGo = List(2) { LetGo() }
  /** The bare hand whose pinch turns the view, once it has. */
  private var pulling: Entity? = null
  private var gripping: Entity? = null
  /** The bare hand whose pinch holds the screen's bar. */
  private var screenPinch: Entity? = null
  /** The controller that last pressed a button, which picks chairs. */
  private var aiming: Entity? = null

  override fun execute() {
    var pressed = 0
    var actions = 0
    var held = 0
    var sticks = 0
    val grips = HashMap<Entity, Int>()
    val active = ArrayList<Entity>()
    var pulled = false
    val hands = ArrayList<Hand>()
    val pinching = ArrayList<V3>()
    var pincher: Entity? = null
    val body = Query.where { has(AvatarBody.id) }.eval().map { it.getComponent<AvatarBody>() }.firstOrNull { it.isPlayerControlled }
    val bareHands = BooleanArray(2)
    for (entity in Query.where { has(Controller.id) }.eval().filter { it.isLocal() }) {
      val controller = entity.getComponent<Controller>()
      if (!controller.isActive) continue
      active += entity
      var buttons = controller.buttonState
      var down = controller.changedButtons and buttons
      val at = entity.tryGetComponent<Transform>()?.transform?.t?.let { V3(it.x, it.y, it.z) }
      if (controller.type == ControllerType.HAND) {
        // The headset reports a finger-and-thumb pinch as A (right hand) or X (left), never as a
        // trigger. Here it stands for the trigger: it aims at seats, jumps and picks up snacks.
        // (A ring-finger pinch arrives as B or Y, which is for nothing here, and one with the little finger,
        // or a fist, as the grip. The middle finger's doesn't arrive at all: see HandReader.)
        buttons = pinchAsTrigger(buttons)
        down = pinchAsTrigger(down)
        val side = if (entity == body?.leftHand) 0 else if (entity == body?.rightHand) 1 else null
        val middle = side?.let(middleOf)
        if (side != null) bareHands[side] = true
        // (A tap of the little finger that brings something to throw isn't a fist.)
        if (side != null && pinkies(side, entity.takeIf { middle != null }, spread != null || pulling == entity || entity in pinches)) {
          buttons = buttons and GRIP.inv()
          down = down and GRIP.inv()
        }
        // A bare hand has no grip button: a pinch, or a fist, near a snack picks it up instead
        // of pointing, and opening the hand throws it.
        val closed = buttons and (TRIGGER or GRIP) != 0
        val pinched = buttons and TRIGGER != 0 || middle == true
        if (side != null && exercises(side, entity.takeIf { middle != null }, pinched, closed || pinched, spread != null || pulling == entity)) {
          if (at != null) hands += Hand(entity.id.toInt(), at, false, bare = true, tracked = true)
          movesPanel(entity, false, 0, false, true)
          pinches.remove(entity)
          follow(side, middle, taps = false, spent = true)
          continue
        }
        val pumping = side != null && pumps(side, SystemClock.uptimeMillis())
        if (side != null && pumping) middles[side].spend()
        // One that began on the bar under the menu or the player bar moves that, and nothing else.
        if (movesPanel(entity, closed, 0, !locked(), true)) {
          if (at != null) hands += Hand(entity.id.toInt(), at, false, bare = true, tracked = true)
          pinches.remove(entity)
          follow(side, middle, taps = false, spent = true)
          aiming = entity
          continue
        }
        val grabbing = closed && at != null && grabs(entity, at, aiming == entity)
        val loosens = side != null && middle != null && letGo[side].update(HandReader.joints[side], grabbing)
        if (at != null) hands += Hand(entity.id.toInt(), at, grabbing, bare = true, tracked = true, loosens = loosens)
        if (grabbing) {
          buttons = buttons and (TRIGGER or GRIP).inv()
          down = down and (TRIGGER or GRIP).inv()
          pinches[entity] = 0
        }
        if (locked()) {
          // Locked hands still pick up and throw snacks. Beyond that they only unlock, by the
          // middle finger held.
          pinches.remove(entity)
          follow(side, middle, taps = false, spent = grabbing)
          continue
        }
        if (!grabbing && !pumping && at != null && buttons and TRIGGER != 0) {
          pinching += at
          pincher = entity
        }
        follow(side, middle, taps = true, spent = grabbing)
        // A pinch counts as a trigger pull only once it is let go, and only if the other hand
        // didn't pinch too meanwhile: the first pinch of a two-hand stretch must not also bring
        // up the player bar or the jump line.
        if (down and TRIGGER != 0) {
          pinches[entity] = down and TRIGGER
          // It points from now on, so what lights up is what letting go will pick.
          onPinch(aiming == entity)
          aiming = entity
          if (!grabbing && gripping == null && pinchesScreen(entity)) screenPinch = entity
        }
        // It then holds the screen as a fist does, and is no click.
        if (screenPinch == entity) {
          if (buttons and TRIGGER != 0 && !grabbing) {
            grips[entity] = buttons
            pinches[entity] = 0
          } else screenPinch = null
        }
        down = down and TRIGGER.inv()
        // With the middle finger pinching too, the index finger only came along.
        if ((buttons and GRIP != 0 || middle == true) && entity in pinches) pinches[entity] = 0
        if (buttons and TRIGGER == 0) pinches.remove(entity)?.let { down = down or it }
      } else {
        actions = actions or PadButtons.actions(pads(), down)
        buttons = PadButtons.usual(pads(), buttons)
        down = PadButtons.usual(pads(), down)
        val spray = buttons and TRIGGER != 0 && canSpray(entity.id.toInt())
        if (spray) {
          down = down and TRIGGER.inv()
          buttons = buttons and TRIGGER.inv()
        }
        val moves = movesPanel(entity, buttons and (TRIGGER or GRIP) != 0, buttons, true, false)
        val side = if (entity == body?.leftHand) 0 else if (entity == body?.rightHand) 1 else null
        if (side != null) waves(side, entity, moves)
        if (moves) {
          if (at != null) hands += Hand(entity.id.toInt(), at, false)
          aiming = entity
          continue
        }
        if (at != null) hands += Hand(entity.id.toInt(), at, buttons and GRIP != 0, spray = spray)
      }
      if (down != 0) aiming = entity
      if (down and TRIGGER != 0) pulled = true
      pressed = pressed or down
      sticks = sticks or buttons
      held = held or (buttons and ButtonBits.AllButtonClickMask)
      if (buttons and GRIP != 0 && !holds(entity.id.toInt())) grips[entity] = buttons
    }
    // A hand that went out of sight mid-pinch pulls nothing when it comes back.
    pinches.keys.retainAll(active.toSet())
    if (screenPinch !in active) screenPinch = null
    // (A hand out of sight may only be hidden for a moment, so what it held isn't over yet.)
    for (i in 0..1) if (!bareHands[i]) {
      follow(i, null, taps = false)
      // (One with a controller has just been counted, which this leaves alone.)
      exercises(i, null, false, false, false)
      pinkies(i, null, false)
    }
    onHold(middles.mapNotNull { it.progress }.maxOrNull())
    // The first hand keeps the screen until it lets go.
    val hand = gripping?.takeIf { it in grips } ?: grips.keys.firstOrNull()
    if (hand != null || gripping != null) onGrip(hand, grips[hand] ?: 0)
    gripping = hand
    // While a hand holds the screen, only that hand's stick resizes it.
    if (hand == null) onStick(sticks)
    onHands(posed(hands, body))
    onPointers(active)
    // Both bare hands pinching stretch the screen between them, and do nothing else meanwhile.
    if (pinching.size == 2) {
      val apart = (pinching[0] - pinching[1]).length().coerceAtLeast(0.03f)
      spread?.let { onSpread(ln(apart / it)) }
      spread = apart
      pinches.keys.forEach { pinches[it] = 0 }
      pulled = false
      pressed = pressed and TRIGGER.inv()
    } else if (spread != null) {
      spread = null
      onSpread(null)
    }
    // One bare hand that pinches at nothing and pulls sideways turns the view, and is no click then.
    val puller = pincher?.takeIf { pinching.size == 1 && gripping == null && (it == pulling || pinches[it] != 0) }
    if (onPull(puller)) {
      pulling = puller
      puller?.let { pinches[it] = 0 }
    } else if (puller == null) pulling = null
    var swiped = 0
    for (entity in Query.where { has(Microgestures.id) }.eval()) {
      val thumb = entity.getComponent<Microgestures>()
      swiped = swiped or (thumb.changedMicrogestures and thumb.microgestureState)
    }
    if (swiped != 0) onThumb(swiped)
    if (aiming !in active) aiming = active.lastOrNull()
    // A trigger that sits the viewer somewhere else does nothing more.
    if (onAim(aiming, pulled)) pressed = pressed and TRIGGER.inv()
    val bare = active.any { it.getComponent<Controller>().type == ControllerType.HAND }
    onKind(bare)
    if (pressed != 0 || held != 0) onButtons(pressed, held, bare)
    if (actions != 0) onActions(actions)
  }

  /**
   * Follows the left (0) or right (1) hand's middle-finger pinch, null while it isn't seen: a short one [taps]
   * and one that is held locks, both only in view and still (see [LockPose]). [spent]: the hand is busy with something else.
   */
  private fun follow(side: Int?, pinched: Boolean?, taps: Boolean, spent: Boolean = false) {
    val hold = middles[side ?: return]
    val now = SystemClock.uptimeMillis()
    val means = pinched != null && HandReader.meansLock(side, now)
    val result = hold.update(pinched.takeIf { !HandReader.guessed[side] }, now, means)
    if (spent) return hold.spend()
    if (result == FingerHold.Result.Held) {
      // Both hands held together are one hold, not a lock and an unlock.
      middles.forEach { it.spend() }
      onMiddle(true)
    } else if (result == FingerHold.Result.Tap && taps) onMiddle(false)
  }

  companion object {
    private val GRIP = ButtonBits.ButtonSqueezeL or ButtonBits.ButtonSqueezeR
    private val TRIGGER = ButtonBits.ButtonTriggerL or ButtonBits.ButtonTriggerR

    /** A bare hand's [buttons] with its pinch (A or X) turned into that hand's trigger, and the ring finger's (B or Y) left out. */
    private fun pinchAsTrigger(buttons: Int): Int {
      var out = buttons and (ButtonBits.ButtonA or ButtonBits.ButtonX or ButtonBits.ButtonB or ButtonBits.ButtonY).inv()
      if (buttons and ButtonBits.ButtonA != 0) out = out or ButtonBits.ButtonTriggerR
      if (buttons and ButtonBits.ButtonX != 0) out = out or ButtonBits.ButtonTriggerL
      return out
    }
  }
}
