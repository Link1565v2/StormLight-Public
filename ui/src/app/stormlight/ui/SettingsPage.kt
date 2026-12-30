package app.stormlight.ui

import androidx.compose.foundation.ScrollState
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.Logout
import androidx.compose.material.icons.filled.Dns
import androidx.compose.material.icons.filled.Devices
import androidx.compose.material.icons.filled.EmojiPeople
import androidx.compose.material.icons.filled.Face
import androidx.compose.material.icons.filled.Folder
import androidx.compose.material.icons.filled.Fullscreen
import androidx.compose.material.icons.filled.FullscreenExit
import androidx.compose.material.icons.filled.Headphones
import androidx.compose.material.icons.filled.Height
import androidx.compose.material.icons.filled.Hotel
import androidx.compose.material.icons.filled.History
import androidx.compose.material.icons.filled.AspectRatio
import androidx.compose.material.icons.filled.Palette
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.SportsEsports
import androidx.compose.material.icons.filled.SwitchAccount
import androidx.compose.material.icons.filled.Timer
import androidx.compose.material.icons.filled.VideoLibrary
import androidx.compose.material.icons.filled.Visibility
import androidx.compose.material.icons.filled.VisibilityOff
import androidx.compose.material3.Icon
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import app.stormlight.AppModel
import app.stormlight.BrowseState
import app.stormlight.SidePage
import app.stormlight.update.Updates

/**
 * Settings that depend on what this runs on: [switches], how the Steam row is put, [discord], and on a PC [devices],
 * which connects a headset or phone to the Discord there.
 */
class PcSettings(
    val switches: List<PcSwitch> = emptyList(),
    val steamTitle: String = "Add to Steam again",
    val discord: PcRow? = null,
    val devices: (() -> Unit)? = null,
    /** Whether the PC's firewall lets others reach it. */
    val firewall: PcRow? = null,
)

/** An on/off row that changes by itself as well: [about] says how things stand. */
class PcRow(val title: String, val icon: ImageVector, val about: @Composable () -> String, val on: @Composable () -> Boolean, val flip: () -> Unit)

/** An on/off row: [about] says what on and off mean. */
class PcSwitch(val title: String, val about: (Boolean) -> String, val icon: ImageVector, private val read: () -> Boolean, private val write: (Boolean) -> Unit) {
  /** As it was last read or set here. */
  internal var on by mutableStateOf(read())
    private set

  internal fun flip() {
    write(!on)
    on = read()
  }
}

/**
 * The app's own settings, kept off the front of the menu so that stays about what there is to watch: sound,
 * the menu's colour, which libraries show, and the Plex server and sign-in.
 */
@Composable
internal fun SettingsPage(
    state: BrowseState,
    model: AppModel,
    sound: Boolean,
    steam: (() -> Boolean)?,
    pc: PcSettings,
    plain: Boolean,
    /** No Plex server is open: nothing of Plex's to set. */
    signedOut: Boolean,
    files: Boolean,
    updates: Updates?,
    scroll: ScrollState,
    onBack: () -> Unit,
    onOpen: (SidePage) -> Unit,
) {
  BackPage("Settings", onBack, scroll = scroll) {
    val home by model.home.collectAsState()
    // At the top, where it's seen: only a Plex Home with more than one person has it.
    if (home.shared && !signedOut) {
      SettingRow(
          "Switch user",
          home.watching?.let { "${it.name} is watching. Choose someone else in your Plex Home" } ?: "Choose who in your Plex Home is watching",
          Icons.Default.SwitchAccount,
      ) {
        model.whoIsWatching()
      }
    }
    if (plain) {
      // Only where there is a monitor to fill (the PC): the same switch as F and the player bar's button.
      val on by model.plainFilm.collectAsState()
      SettingRow(
          "Just the film: full screen with no cinema",
          if (on) "On: films fill the monitor. Press F during a film to switch"
          else "Off: films play in the cinema. Press F during a film to switch",
          if (on) Icons.Default.FullscreenExit else Icons.Default.Fullscreen,
          state = if (on) "On" else "Off",
      ) {
        model.setPlainFilm(!on)
      }
    }
    if (sound) {
      SettingRow("Sound", "Speaker and microphone", Icons.Default.Headphones) { onOpen(SidePage.Sound) }
    }
    SettingRow("Menu colour", "The colour of these menus", Icons.Default.Palette) { onOpen(SidePage.Colours) }
    if (files) {
      SettingRow("Files", "Play from this device, network shares and media servers", Icons.Default.Folder) { onOpen(SidePage.Files) }
    }
    if (!signedOut) SettingRow("Your avatar", "What you look like to friends when you watch together", Icons.Default.Face) { onOpen(SidePage.Avatar) }
    if (!signedOut) SettingRow("Libraries", "Choose which libraries show in the menu", Icons.Default.VideoLibrary) {
      onOpen(SidePage.Libraries)
    }
    val incognito by model.incognito.collectAsState()
    SettingRow(
        "File history and incognito",
        if (incognito) "Incognito is on for your own files, not Plex or StormAmp" else "What StormLight remembers of your own files",
        if (incognito) Icons.Default.VisibilityOff else Icons.Default.History) {
          onOpen(SidePage.History)
        }
    pc.discord?.let { SettingRow(it.title, it.about(), it.icon, state = if (it.on()) "On" else "Off", lines = 2, onClick = it.flip) }
    pc.devices?.let { SettingRow("Connect a headset or phone", "To pass friends on to its rooms, and to show what it plays on Discord", Icons.Default.Devices, onClick = it) }
    pc.firewall?.let { SettingRow(it.title, it.about(), it.icon, state = if (it.on()) "On" else "Off", lines = 2, onClick = it.flip) }
    SettingRow("Player bar", "When it puts itself away during a film", Icons.Default.Timer) { onOpen(SidePage.PlayerBar) }
    val sized by model.panelSizes.offered.collectAsState()
    if (sized) {
      SettingRow("Menu and player bar size", "Make either one bigger or smaller, or put them back", Icons.Default.AspectRatio) {
        onOpen(SidePage.PanelSizes)
      }
    }
    // Only with a headset on is there a head to place.
    val heights by model.headHeight.offered.collectAsState()
    if (heights) {
      val raise by model.headHeight.raise.collectAsState()
      SettingRow("Head height", "Sit higher or lower, or measure your height again", Icons.Default.Height, state = headHeight(raise)) {
        onOpen(SidePage.HeadHeight)
      }
      val lying by model.recline.lying.collectAsState()
      val seconds by model.recline.seconds.collectAsState()
      SettingRow("Lying down", "Lie back and look where you want the screen: it goes there after 3 seconds", Icons.Default.Hotel,
          state = lyingDown(lying, seconds)) { model.recline.set(!lying) }
    }
    // Only where there is something to hide: the ruder motion emotes, the viewer's own in a headset or those of friends in a room.
    val counts by model.reps.offered.collectAsState()
    val sees by model.reps.sees.collectAsState()
    val hidden by model.reps.hidden.collectAsState()
    if (counts || sees) {
      SettingRow(
          "Hide NSFW",
          if (hidden) "The rep counter, underwear and adult humour are hidden, friends' too" else "The rep counter, underwear and adult humour can show, friends' too",
          if (hidden) Icons.Default.VisibilityOff else Icons.Default.Visibility,
          state = if (hidden) "On" else "Off",
      ) {
        model.reps.hide(!hidden)
      }
    }
    if (counts || sees) {
      SettingRow("Motion emotes", "Moves you make that set something off", Icons.Default.EmojiPeople) { onOpen(SidePage.Emotes) }
    }
    // A phone or tablet has no controllers.
    if (!LocalCompact.current) {
      SettingRow("Controller buttons", "Choose what each button does", Icons.Default.SportsEsports) { onOpen(SidePage.Buttons) }
    }
    for (switch in pc.switches) {
      SettingRow(switch.title, switch.about(switch.on), switch.icon, state = if (switch.on) "On" else "Off") { switch.flip() }
    }
    if (steam != null) {
      // Null until pressed, then whether the PC could start it.
      var asked by remember { mutableStateOf<Boolean?>(null) }
      Label("Steam", Modifier.padding(start = 4.dp, top = 16.dp), size = 14, color = Palette.Muted)
      SettingRow(
          pc.steamTitle,
          when (asked) {
            null -> "Puts StormLight and its artwork back in your Steam library"
            true -> "Started: a message on your desktop says how it went"
            false -> "That couldn't be started. Run the setup again to add it"
          },
          Icons.Default.Refresh,
      ) {
        asked = steam()
      }
    }
    if (updates != null) UpdateSettings(updates)
    if (signedOut) return@BackPage
    Label("Plex", Modifier.padding(start = 4.dp, top = 16.dp), size = 14, color = Palette.Muted)
    if (home.shared) {
      Column(
          Modifier.widthIn(max = 620.dp).fillMaxWidth().clip(CardShape).background(Palette.Raised).padding(16.dp),
          verticalArrangement = Arrangement.spacedBy(12.dp),
      ) {
        Label("When StormLight opens", size = 18, weight = FontWeight.Medium)
        AskChoice(home.askAtStart) { model.setAskAtStart(it) }
        Label(
            if (home.askAtStart) "It asks who's watching each time" else "It opens as ${home.watching?.name ?: "whoever watched last"}, without asking",
            size = 14, color = Palette.Muted, lines = 2)
      }
    }
    SettingRow("Change server", "Now on ${state.serverName}", Icons.Default.Dns) { model.pickServer() }
    SettingRow("Sign out", "Unlink this device from your Plex account", Icons.AutoMirrored.Filled.Logout) {
      model.signOut()
    }
  }
}

@Composable
internal fun SettingRow(title: String, about: String, icon: ImageVector, state: String? = null, lines: Int = 1, onClick: () -> Unit) {
  Row(
      Modifier.widthIn(max = 620.dp)
          .fillMaxWidth()
          .clip(CardShape)
          .background(Palette.Raised)
          .clickable(onClick = onClick)
          .heightIn(min = 64.dp)
          .padding(horizontal = 16.dp),
      verticalAlignment = Alignment.CenterVertically,
      horizontalArrangement = Arrangement.spacedBy(16.dp),
  ) {
    Icon(icon, null, Modifier.size(26.dp), tint = Palette.Bulb)
    Column(Modifier.weight(1f)) {
      Label(title, size = 18, weight = FontWeight.Medium)
      Label(about, size = 14, color = Palette.Muted, lines = lines)
    }
    // A switch says which way it is.
    if (state != null) Label(state, size = 18, weight = FontWeight.Bold, color = if (state == "On") Palette.Bulb else Palette.Muted)
  }
}
