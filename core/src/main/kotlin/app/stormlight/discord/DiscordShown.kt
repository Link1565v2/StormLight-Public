package app.stormlight.discord

import app.stormlight.AppModel
import app.stormlight.PlayingState
import app.stormlight.stormamp.Music
import app.stormlight.stormamp.NowPlaying
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.launch
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.put
import kotlinx.serialization.json.putJsonObject

/** The picture's name among that application's Rich Presence art assets. */
private const val DISCORD_IMAGE = "stormlight"

/**
 * What Discord is given to show, and all it is given. [startedAt] is when it would have begun to be where it is now, on
 * the clock.
 */
data class DiscordShown(
    /** Tells it from whatever else plays. Never sent. */
    val key: String,
    /** "Listening to" rather than "Watching". */
    val listening: Boolean,
    val title: String,
    val under: String = "",
    /** Said when the picture is pointed at. */
    val album: String = "",
    val startedAt: Long = 0,
    val durationMs: Long = 0,
    val playing: Boolean = true,
    /** Still being fetched: where it is up to can't be told yet. */
    val loading: Boolean = false,
) {
  companion object {
    /**
     * What there is to show of what plays at the time [at]. Only films and episodes of Plex's and songs, books and music
     * videos of StormAmp's are ever told: each is known by its key, and anything else is nothing at all. So the viewer's own files
     * can't be, nor photos and home videos in a Plex photo library ("clip").
     */
    fun of(film: PlayingState?, song: NowPlaying?, at: Long): DiscordShown? =
        if (film != null) of(film, at) else song?.let { of(it, at) }

    private fun of(film: PlayingState, at: Long): DiscordShown? {
      val item = film.item
      if (film.error != null || film.isOwnFile || film.isPhoto || item.title.isBlank()) return null
      val video = item.ratingKey.startsWith(Music.VIDEO)
      if (!video && (item.ratingKey.isEmpty() || film.isOutside || item.type != "movie" && item.type != "episode")) return null
      val show = item.grandparentTitle.orEmpty()
      val episode = item.type == "episode" && show.isNotBlank()
      return DiscordShown(
          key = item.ratingKey,
          listening = false,
          title = if (episode) show else item.title,
          under =
              when {
                episode -> listOfNotNull(item.episodeCode, item.title).joinToString(" · ")
                video -> show
                else -> item.year?.toString().orEmpty()
              },
          startedAt = at - film.positionMs,
          durationMs = film.durationMs.takeIf { it > 0 } ?: item.duration,
          playing = film.playing,
          loading = film.buffering)
    }

    private fun of(song: NowPlaying, at: Long): DiscordShown? {
      val track = song.track
      val book = song.book
      val title = book?.title?.takeIf { it.isNotBlank() } ?: track.title
      if (song.error != null || title.isBlank()) return null
      return DiscordShown(
          key = AppModel.OUTSIDE + track.ratingKey,
          listening = true,
          title = title,
          under = track.artist,
          album = if (book == null) track.album else "",
          startedAt = at - song.positionMs,
          durationMs = song.durationMs,
          playing = song.playing,
          loading = song.buffering)
    }
  }

  /** As Discord wants it. */
  fun activity(): JsonObject = buildJsonObject {
    put("type", if (listening) 2 else 3)
    put("details", fit(title))
    if (under.isNotBlank()) put("state", fit(under))
    putJsonObject("assets") {
      put("large_image", DISCORD_IMAGE)
      put("large_text", fit(album.ifBlank { "StormLight" }))
    }
    if (durationMs > 1000) {
      putJsonObject("timestamps") {
        put("start", startedAt)
        put("end", startedAt + durationMs)
      }
    }
  }

  /** Discord takes from 2 to 128 characters. */
  private fun fit(text: String): String {
    val line = text.trim()
    if (line.length == 1) return "$line "
    if (line.length <= 128) return line
    val cut = if (line[126].isHighSurrogate()) 126 else 127 // (not half an emoji)
    return line.take(cut).trimEnd() + "…"
  }
}

/** Where a status goes: the Discord app beside this one, or StormLight on a PC in the house. */
interface DiscordSink {
  /** [shown] is what plays, or null for nothing. Not [allowed]: whatever shows comes off now. */
  fun show(allowed: Boolean, shown: DiscordShown?)
}

/** "Show on Discord": the switch, which each person of a Plex Home has for themselves, and what follows from it. */
class DiscordStatus(private val scope: CoroutineScope, private val model: AppModel, private val music: Music?, private val link: DiscordSink) {
  private val _on = MutableStateFlow(read())
  val on: StateFlow<Boolean> = _on.asStateFlow()

  private fun read() = model.mine.get(KEY) == "true"

  init {
    model.onPersonChange { _on.value = read() }
  }

  fun start() {
    val songs = music?.state?.map { it.now } ?: flowOf(null) // (a phone has no StormAmp)
    scope.launch {
      combine(_on, model.incognito, model.playing, songs) { on, incognito, film, song ->
            // Incognito hides what plays and nothing else: a headset still connects to the PC meanwhile.
            on to (if (on && !incognito) DiscordShown.of(film, song, System.currentTimeMillis()) else null)
          }
          .collect { (allowed, shown) -> link.show(allowed, shown) }
    }
  }

  fun set(on: Boolean) {
    model.mine.set(KEY, if (on) "true" else null)
    _on.value = on
  }

  private companion object {
    const val KEY = "discord"
  }
}
