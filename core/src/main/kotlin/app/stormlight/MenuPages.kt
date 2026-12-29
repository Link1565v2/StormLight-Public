package app.stormlight

import app.stormlight.files.Files
import app.stormlight.stormamp.Music
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update

/** Pages of the app's own, which open over the Plex pages. */
enum class SidePage {
  Settings, Sound, Colours, Libraries, StormAmp, StormAmpConnection, PlayerBar, HeadHeight, Buttons, Cinema, Files, History, PanelSizes, Emotes, Reps, Items, Avatar
}

/**
 * Which of the app's own pages are open, each over the one it was opened from, so that every page's back button and
 * every device's own Back go up one level in the same way.
 */
class MenuPages {
  /** [open]: the last one shows. [aside]: those a choice of user or server was opened from, to go back to. */
  data class State(val open: List<SidePage> = emptyList(), val aside: List<SidePage> = emptyList()) {
    val page
      get() = open.lastOrNull()

    /** Settings is open, or something is that goes back to it. */
    val inSettings
      get() = SidePage.Settings in open || SidePage.Settings in aside
  }

  private val _state = MutableStateFlow(State())
  val state: StateFlow<State> = _state.asStateFlow()

  /**
   * [page] is pressed in the menu's own list. It takes the place of whatever was open, or closes if it is what shows.
   * The places (Cinema) go over the open page instead, and closing them goes back to it.
   */
  fun choose(page: SidePage) = _state.update {
    it.copy(
        open =
            when {
              page == SidePage.Cinema -> if (it.page == page) it.open.dropLast(1) else it.open + page
              it.page == page -> emptyList()
              else -> listOf(page)
            })
  }

  /** Opens [page] from the page that shows. */
  fun enter(page: SidePage) = _state.update { if (it.page == page) it else it.copy(open = it.open + page) }

  /** Up one level: to the page this one was opened from. False when none of these pages is open. */
  fun back(): Boolean {
    if (_state.value.page == null) return false
    _state.update { it.copy(open = it.open.dropLast(1)) }
    return true
  }

  /** Goes back from [page], if it is still the one that shows. */
  fun close(page: SidePage) {
    if (_state.value.page == page) back()
  }

  /** Closes them all: the viewer goes elsewhere in the menu. */
  fun leave() = _state.update { it.copy(open = emptyList()) }

  /** Makes way for the choice of a user or server, which [resume] comes back from. */
  internal fun setAside() = _state.update { State(aside = it.open) }

  internal fun resume() = _state.update { State(open = it.aside) }

  /** The choice was made, so there is no going back from it. */
  internal fun forget() = _state.update { it.copy(aside = emptyList()) }
}

/** One step back in the menu, the same in every version. False on its first page, where there is nothing to go back to. */
fun AppModel.stepBack(files: Files, music: Music? = null): Boolean =
    when (pages.state.value.page) {
      SidePage.Files -> files.back() || pages.back()
      SidePage.StormAmp -> music?.back() == true || pages.back()
      null -> canGoBack.also { if (it) back() }
      else -> pages.back()
    }
