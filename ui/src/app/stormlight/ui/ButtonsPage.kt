package app.stormlight.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Bolt
import androidx.compose.material.icons.filled.Celebration
import androidx.compose.material.icons.filled.FitnessCenter
import androidx.compose.material.icons.filled.Flare
import androidx.compose.material.icons.filled.Gesture
import androidx.compose.material.icons.filled.PanTool
import androidx.compose.material.icons.filled.Tune
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.unit.dp
import app.stormlight.AppModel
import app.stormlight.SidePage
import app.stormlight.cinema.Finales
import app.stormlight.cinema.Gesture
import app.stormlight.cinema.HeadHeight
import app.stormlight.cinema.RepSettings
import app.stormlight.cinema.PadAction
import app.stormlight.cinema.PadButton
import app.stormlight.cinema.PadMap
import kotlin.math.abs
import kotlin.math.roundToInt

@Composable
private fun Page(title: String, onBack: () -> Unit, content: @Composable ColumnScope.() -> Unit) =
    BackPage(title, onBack) {
      Column(Modifier.widthIn(max = 680.dp), verticalArrangement = Arrangement.spacedBy(10.dp), content = content)
    }

/** When the player bar puts itself away. */
@Composable
internal fun PlayerBarPage(model: AppModel, onBack: () -> Unit) =
    Page("Player bar", onBack) {
      Label("During a film, the player bar and any settings open on it go away once you leave them alone for a while. The bar stays while the film is paused.",
          size = 15, color = Palette.Muted, lines = 3)
      BarHideChoices(model)
    }

/** How big the menu and the player bar are. [mouse]: this is the PC, where a mouse can do it as well. */
@Composable
internal fun PanelSizesPage(model: AppModel, mouse: Boolean, onBack: () -> Unit) =
    Page("Menu and player bar size", onBack) {
      val sizes = model.panelSizes
      val asked by sizes.asked.collectAsState()
      if (mouse) Label("Mouse: hold the bar under the menu or the player bar and turn the wheel, up for smaller and down for bigger.",
          size = 15, color = Palette.Muted, lines = 3)
      Label("Controllers: hold that bar with the trigger or grip and push the stick up for smaller, down for bigger.", size = 15, color = Palette.Muted, lines = 3)
      Label(if (mouse) "Two controllers: hold the bar with one, press the other's trigger too, and move them apart or together."
          else "Bare hands: pinch the bar, pinch with your other hand too, and move your hands apart or together. Two controllers' triggers do the same.",
          size = 15, color = Palette.Muted, lines = 3)
      for ((index, name) in listOf("Menu", "Player bar").withIndex()) {
        val now = asked[index]
        Choices("$name: ${(now * 100).roundToInt()}%", SIZES, SIZES.find { abs(it - now) < 0.005f },
            { if (it == 1f) "Usual" else "${(it * 100).roundToInt()}%" }) { sizes.pick(index, it) }
      }
      Label("Each stops where it would no longer fit in view, or be too small to read.", size = 15, color = Palette.Muted, lines = 2)
      Pill("Put both back, place and size") { sizes.pickUsual() }
    }

private val SIZES = listOf(0.8f, 1f, 1.2f, 1.4f)

/** What the viewer can do with their hands or controllers that something comes of. Another one is another row here. */
@Composable
internal fun EmotesPage(model: AppModel, bareHands: Boolean, onBack: () -> Unit, onOpen: (SidePage) -> Unit) =
    Page("Motion emotes", onBack) {
      val off by model.gestures.off.collectAsState()
      val hidden by model.reps.hidden.collectAsState()
      val offered by model.reps.offered.collectAsState()
      Label("Move a certain way in the headset, and something happens. Friends in a room see it too. One that is off here is off for you, whoever does it.",
          size = 15, color = Palette.Muted, lines = 4)
      for (gesture in Gesture.entries) if (!gesture.adult || !hidden) {
        val on = gesture !in off
        val how = if (!bareHands) gesture.pads else if (gesture.hands == gesture.pads) gesture.hands else "Hands: ${gesture.hands}\nControllers: ${gesture.pads}"
        SettingRow(gesture.title, how, icon(gesture), state = if (on) "On" else "Off") { model.gestures.set(gesture, !on) }
      }
      if (!hidden) {
        val counts by model.reps.on.collectAsState()
        SettingRow("Rep counter", "Pump up and down, then stop for the finale", Icons.Default.FitnessCenter, state = if (counts) "On" else "Off") { model.reps.set(!counts) }
        if (offered && counts) SettingRow("Rep counter finale", "Choose how it ends, and when", Icons.Default.Tune) { onOpen(SidePage.Reps) }
      }
      if (hidden) Label("Hide NSFW in Settings keeps the ruder ones out of this list.", size = 15, color = Palette.Muted, lines = 2)
    }

private fun icon(gesture: Gesture) =
    when (gesture) {
      Gesture.FingerGuns -> Icons.Default.Bolt
      Gesture.Clap -> Icons.Default.Celebration
      Gesture.EnergyBall -> Icons.Default.Flare
      Gesture.Whip -> Icons.Default.Gesture
      Gesture.MiddleFinger -> Icons.Default.PanTool
    }

/** How the hidden rep counter ends. [bareHands]: this version of the app sees them too. */
@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun RepsPage(model: AppModel, bareHands: Boolean, onBack: () -> Unit) =
    Page("Rep counter", onBack) {
      val reps = model.reps
      val finale by reps.finale.collectAsState()
      val seconds by reps.seconds.collectAsState()
      Label("Controllers: pump one up and down, or both together, and it counts. No button is needed. When you stop, the finale comes.",
          size = 15, color = Palette.Muted, lines = 3)
      if (bareHands) Label("Bare hands: pump a closed fist, or lift something like a ball between both hands.", size = 15, color = Palette.Muted, lines = 3)
      Choices("Finale", Finales.all, finale, { it.name }) { reps.choose(it) }
      FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Label("Comes after: $seconds seconds", Modifier.align(Alignment.CenterVertically).widthIn(min = 200.dp), color = Palette.Muted)
        Pill("Sooner") { reps.wait(seconds - 1) }
        Pill("Later") { reps.wait(seconds + 1) }
        if (seconds != RepSettings.USUAL) Pill("Reset") { reps.wait(RepSettings.USUAL) }
      }
      Label("Counted from your last rep, from ${RepSettings.LEAST} to ${RepSettings.MOST} seconds.", size = 15, color = Palette.Muted, lines = 2)
      Label("In a room, friends who have Hide NSFW off see your count" +
          (if (finale.make == null) "." else if (finale.shared) " and this finale." else ", but not this finale: only you do."),
          size = 15, color = Palette.Muted, lines = 2)
    }

/** How high the viewer's head is. */
@Composable
internal fun HeadHeightPage(model: AppModel, onBack: () -> Unit) =
    Page("Head height", onBack) {
      Label("If you sit too low or too high, get comfortable the way you'll watch, look ahead and press Measure me again. " +
          "Then go up or down until it feels right. It's kept for every place.",
          size = 15, color = Palette.Muted, lines = 4)
      HeadHeightChoice(model)
    }

/** Raises or lowers the viewer's head, or measures it again. Also beside the film, on the player bar. */
@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun HeadHeightChoice(model: AppModel) {
  val height = model.headHeight
  val offered by height.offered.collectAsState()
  if (!offered) return
  val raise by height.raise.collectAsState()
  FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
    Label("Head height: ${headHeight(raise)}", Modifier.align(Alignment.CenterVertically).widthIn(min = 200.dp), color = Palette.Muted)
    Pill("Lower") { height.set(raise - HeadHeight.STEP) }
    Pill("Higher") { height.set(raise + HeadHeight.STEP) }
    if (raise != 0f) Pill("Reset") { height.set(0f) }
    Pill("Measure me again") { height.measureAgain() }
  }
  LyingDownChoice(model)
}

/** Brings the screen to where someone who lies down looks. */
@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun LyingDownChoice(model: AppModel) {
  val recline = model.recline
  val lying by recline.lying.collectAsState()
  val seconds by recline.seconds.collectAsState()
  FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
    Label("Lying down: ${lyingDown(lying, seconds)}", Modifier.align(Alignment.CenterVertically).widthIn(min = 200.dp), color = Palette.Muted)
    Pill(if (lying) "Sit up" else "Lie down") { recline.set(!lying) }
    if (lying) Pill("Aim again") { recline.aim() }
  }
  Label(if (seconds > 0) "Lie back and look where you want the screen..."
      else if (recline.roomsLean) "Lie back and look where you want the screen, even at the ceiling. After 3 seconds the whole place leans to it."
      else "Lie back and look where you want the screen. After 3 seconds a floating screen goes there. Cinema rooms stay level in this version, " +
          "so pick a place like Black void or Passthrough.",
      size = 15, color = Palette.Muted, lines = 3)
}

internal fun lyingDown(lying: Boolean, seconds: Int) = if (seconds > 0) "in $seconds" else if (lying) "On" else "Off"

internal fun headHeight(raise: Float): String {
  val cm = (raise * 100).roundToInt()
  return if (cm == 0) "Usual" else if (cm > 0) "$cm cm up" else "${-cm} cm down"
}

/** What each button of the controllers does, for each hand. */
@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun ButtonsPage(model: AppModel, onBack: () -> Unit) =
    Page("Controller buttons", onBack) {
      val pads by model.pads.collectAsState()
      var picking by remember { mutableStateOf<Pair<Int, PadButton>?>(null) }
      Label("Press one to change it. One button always selects.", size = 15, color = Palette.Muted, lines = 2)
      Label("Bare hands: pinch to select, or with the middle finger for the player bar. To turn, pinch at nothing " +
          "and pull sideways, or swipe your thumb left or right along your index finger. Raise a still hand in front of you and hold a middle-finger pinch, index finger clear, " +
          "for 1 second to lock your hands, and for 2 to unlock them. Locked hands press nothing on the menus: they " +
          "only pick up and throw popcorn and tomatoes, and what they hold already.", size = 15, color = Palette.Muted, lines = 6)
      Label("Items, on the menu and the player bar, puts something in your hand to throw. Take hold of it (grip button, pinch or " +
          "fist), swing and let go. Pressing for the player bar, or going back, puts it away. Swing a hand into what is in the air to hit it, " +
          "or take hold to catch it. With a bare hand raised in front of you and still, tap your thumb and little finger together, the other fingers clear, " +
          "to get the last thing you threw again.", size = 15, color = Palette.Muted, lines = 6)
      Label("While the player bar is open, the stick left or right skips back or ahead 10 seconds instead of turning you, and so " +
          "does a thumb swipe.", size = 15, color = Palette.Muted, lines = 3)
      Label("In the main menu with bare hands: swipe your thumb forward or back along your index finger to scroll, and tap it " +
          "there to press what you point at.", size = 15, color = Palette.Muted, lines = 3)
      Label("The bar under the menu and the player bar: hold it to move them. Meanwhile the stick up makes them smaller " +
          "and down bigger. With bare hands, pinch the bar and swipe the other thumb forward (smaller) or back (bigger) along its index finger. Or press with " +
          "the other hand too (a pinch, or the trigger) and move your hands apart or together. A floating screen's bar works the same way with bare hands.",
          size = 15, color = Palette.Muted, lines = 7)
      HandLockChoice(model)
      Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        Box(Modifier.weight(1f))
        for (hand in listOf("Left hand", "Right hand")) Label(hand, Modifier.weight(1f), size = 14, color = Palette.Muted)
      }
      for (button in PadButton.entries) {
        Row(
            Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
          Label(button.label, Modifier.weight(1f), size = 16, lines = 2)
          for (hand in 0..1) {
            val open = picking == hand to button
            Box(
                Modifier.weight(1f)
                    .clip(CardShape)
                    .background(if (open) Palette.Bulb else Palette.Raised2)
                    .clickable { picking = if (open) null else hand to button }
                    .heightIn(min = 48.dp)
                    .padding(horizontal = 14.dp),
                contentAlignment = Alignment.CenterStart,
            ) {
              Label(pads.action(hand, button).label, color = if (open) Palette.OnBulb else Palette.Text)
            }
          }
        }
        val (hand, _) = picking?.takeIf { it.second == button } ?: continue
        if (!pads.canChange(hand, button)) {
          Label("This is the only button that selects. Set another one to Select first.", size = 15, color = Palette.Bulb, lines = 2)
        } else {
          FlowRow(
              Modifier.fillMaxWidth().clip(CardShape).background(Palette.Raised).padding(12.dp),
              horizontalArrangement = Arrangement.spacedBy(8.dp),
              verticalArrangement = Arrangement.spacedBy(8.dp),
          ) {
            for (action in PadAction.entries) {
              Pill(action.label, selected = action == pads.action(hand, button)) {
                model.setPads(pads.with(hand, button, action))
                picking = null
              }
            }
          }
        }
      }
      Choices("Stick up and down", listOf(false, true), pads.swapSticks,
          { if (it) "Left raises, right tilts" else "Left tilts, right raises" }) {
        model.setPads(pads.copy(swapSticks = it))
      }
      if (pads != PadMap()) Pill("Reset buttons") { model.setPads(PadMap()); picking = null }
    }
