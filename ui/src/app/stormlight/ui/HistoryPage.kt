package app.stormlight.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Visibility
import androidx.compose.material.icons.filled.VisibilityOff
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import app.stormlight.AppModel

/** Incognito and history for the viewer's own files. */
@Composable
internal fun HistoryPage(model: AppModel) {
  val incognito by model.incognito.collectAsState()
  var cleared by remember { mutableStateOf(false) }
  Column(
      Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(32.dp, 28.dp),
      verticalArrangement = Arrangement.spacedBy(12.dp),
  ) {
    Label("File history and incognito", size = 30, weight = FontWeight.Bold)
    SettingRow(
        "Incognito for your own files",
        if (incognito) "On: the files you play aren't remembered" else "Off: your place in each file is remembered",
        if (incognito) Icons.Default.VisibilityOff else Icons.Default.Visibility,
        state = if (incognito) "On" else "Off",
    ) {
      model.setIncognito(!incognito)
    }
    Label(
        "This is for what you open under Files: this device, network shares and media servers. While it's on, StormLight " +
            "keeps no place in them. It stays on until you switch it off, and a file opened with it on stays private until " +
            "you close it. A share or media server may keep its own record.\n" +
            "Plex and StormAmp aren't covered: they keep your history as usual.",
        Modifier.widthIn(max = 620.dp).padding(bottom = 8.dp), size = 15, color = Palette.Muted, lines = 8)
    Clearing(
        "History of your own files",
        "Forgets your place in them and which are marked as watched, on this device. The files themselves, your " +
            "saved servers, and all of Plex and StormAmp stay as they are.",
        "Clear file history",
        done = "Cleared.".takeIf { cleared },
    ) {
      model.clearHistory()
      cleared = true
    }
  }
}

/** Said once to someone who had incognito on when it still covered Plex and StormAmp, along the bottom of the menu. */
@Composable
internal fun IncognitoNotice(model: AppModel) {
  val changed by model.incognitoChanged.collectAsState()
  if (!changed) return
  Column(
      Modifier.fillMaxWidth().padding(12.dp, 8.dp).clip(CardShape).background(Palette.Raised)
          .border(1.dp, Palette.Bulb, CardShape).padding(16.dp, 10.dp),
      verticalArrangement = Arrangement.spacedBy(8.dp),
  ) {
    Label("Incognito now covers only your own files", size = 17, weight = FontWeight.SemiBold)
    Label(
        "It's still on for what you open under Files. Plex and StormAmp are told what you play again, and keep it in your history.",
        size = 14, color = Palette.Muted, lines = 4)
    Pill("OK", selected = true) { model.incognitoUnderstood() }
  }
}

/** Something that can't be undone, so it is asked twice. */
@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun Clearing(title: String, about: String, button: String, done: String?, onClear: () -> Unit) {
  var asking by remember { mutableStateOf(false) }
  Column(
      Modifier.widthIn(max = 620.dp).fillMaxWidth().clip(CardShape).background(Palette.Raised).padding(16.dp),
      verticalArrangement = Arrangement.spacedBy(10.dp),
  ) {
    Label(title, size = 18, weight = FontWeight.Medium)
    Label(about, size = 14, color = Palette.Muted, lines = 5)
    if (done != null) Label(done, size = 16, color = Palette.Bulb)
    else if (!asking) Pill(button) { asking = true }
    else {
      Label("This can't be undone.", size = 15)
      FlowRow(horizontalArrangement = Arrangement.spacedBy(10.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Pill("Yes, clear it", selected = true) {
          asking = false
          onClear()
        }
        Pill("Keep it") { asking = false }
      }
    }
  }
}
