package app.stormlight.desktop

import app.stormlight.AppModel
import app.stormlight.PlayingState
import app.stormlight.stormamp.Music
import app.stormlight.stormamp.NowPlaying
import java.io.IOException
import java.nio.ByteBuffer
import java.nio.ByteOrder
import java.util.UUID
import kotlin.math.abs
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.launch
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonNull
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.put
import kotlinx.serialization.json.putJsonObject

/**
 * StormLight's Application ID in Discord's developer portal (docs/GUIDE.md, "The Discord application"). Discord shows
 * that application's name after "Watching" and "Listening to". It is public, not a secret. Empty: nothing is ever sent.
 */
const val DISCORD_APP_ID = "1586700251434192958"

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
  internal fun activity(): JsonObject = buildJsonObject {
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

/** The way to the Discord app on this computer. Used by one thread. */
interface DiscordPipe : AutoCloseable {
  @Throws(IOException::class) fun write(bytes: ByteArray)

  /** What has come and wasn't read, without waiting: empty when nothing has. Fails once Discord has gone. */
  @Throws(IOException::class) fun read(): ByteArray
}

sealed interface DiscordState {
  data object Off : DiscordState

  /** The Discord app isn't running, or isn't ready. */
  data object Waiting : DiscordState

  data object Connected : DiscordState

  data class Refused(val why: String) : DiscordState
}

/**
 * Tells the Discord app on this computer what plays, over the pipe it listens on for programs beside it. As StormAmp's
 * player does it. Everything happens on a thread of its own, so a Discord that is slow, stuck or missing holds nothing
 * up, and with [show] never asked to there is no thread at all.
 */
class DiscordLink(
    private val appId: String,
    /** The pipes there are to try, each opened as it is come to. */
    private val pipes: () -> Sequence<DiscordPipe>,
    private val pace: Pace = Pace(),
) : AutoCloseable {
  /** In milliseconds. */
  class Pace(
      /** Discord takes five changes in twenty seconds. */
      val gap: Long = 4000,
      /**
       * Discord can't show a stopped clock (without times it counts up by itself), so what is paused comes off. Not at
       * once: one thing ending and the next beginning is a short pause too.
       */
      val pause: Long = 2500,
      /** How often what Discord says is read. */
      val tick: Long = 1000,
      /** Between looks for Discord, at first and at most. */
      val retry: Long = 5000,
      val retryMost: Long = 20_000,
      val refused: Long = 5 * 60_000,
      val answer: Long = 5000,
  )

  private val _state = MutableStateFlow<DiscordState>(DiscordState.Off)
  val state: StateFlow<DiscordState> = _state.asStateFlow()

  // ---- What is wanted, set from any thread ----

  private val lock = Object()
  private var allowed = false
  private var wanted: DiscordShown? = null
  private var changed = false
  private var closed = false
  private var thread: Thread? = null

  /** [shown] is what plays, or null for nothing. Not [allowed]: whatever Discord shows comes off now, and it is let go of. */
  fun show(allowed: Boolean, shown: DiscordShown?) {
    synchronized(lock) {
      if (closed) return
      val on = allowed && appId.isNotEmpty()
      if (on == this.allowed && !on) return
      if (on != this.allowed) nextTry = 0
      this.allowed = on
      wanted = shown.takeIf { on }
      changed = true
      if (thread == null) thread = Thread(::run, "discord").apply { isDaemon = true }.also { it.start() }
      lock.notifyAll()
    }
  }

  /** Takes the status off as the app closes. Waits only a moment for that. */
  override fun close() {
    val running =
        synchronized(lock) {
          closed = true
          lock.notifyAll()
          thread
        }
    running?.join(1000)
  }

  // ---- The thread ----

  private var pipe: DiscordPipe? = null
  private var unread = ByteArray(0)
  @Volatile private var nextTry = 0L
  private var retry = pace.retry
  private var sent: DiscordShown? = null
  private var sentAt = 0L
  private var stoppedAt: Long? = null

  private fun now() = System.nanoTime() / 1_000_000

  private fun run() {
    while (true) {
      val (on, shown) =
          synchronized(lock) {
            if (!changed && !closed) {
              // With nothing to do until something changes, it sleeps until something does.
              if (!allowed && pipe == null) lock.wait() else lock.wait(pace.tick)
            }
            changed = false
            (allowed && !closed) to wanted
          }
      try {
        if (!on) {
          clear()
          _state.value = DiscordState.Off
        } else if (pipe != null || connect()) {
          listen()
          update(shown)
        }
      } catch (_: Exception) { // Discord closed, or is closing.
        drop()
        nextTry = now() + pace.tick
        _state.value = DiscordState.Waiting
      }
      if (synchronized(lock) { closed }) return clear()
    }
  }

  private fun connect(): Boolean {
    if (now() < nextTry) return false
    for (found in pipes()) {
      pipe = found
      try {
        write(HANDSHAKE, buildJsonObject {
          put("v", 1)
          put("client_id", appId)
        })
        val answer = answer()
        if (answer.text("evt") == "READY") {
          _state.value = DiscordState.Connected
          retry = pace.retry
          return true
        }
        drop()
        _state.value = DiscordState.Refused(answer.message() ?: "Discord wouldn't take StormLight's application ID")
        nextTry = now() + pace.refused
        return false
      } catch (_: Exception) {
        drop() // Perhaps another of them.
      }
    }
    _state.value = DiscordState.Waiting
    nextTry = now() + retry
    retry = (retry * 2).coerceAtMost(pace.retryMost)
    return false
  }

  private fun answer(): JsonObject {
    val until = now() + pace.answer
    while (now() < until && !synchronized(lock) { closed || !allowed }) {
      frames { _, said -> return said }
      Thread.sleep(20)
    }
    throw IOException("Discord didn't answer")
  }

  /** Discord repeats every change back, and asks now and then whether anybody is there. */
  private fun listen() = frames { kind, said ->
    if (kind == CLOSE) throw IOException("Discord closed the connection")
    if (said.text("evt") == "ERROR") _state.value = DiscordState.Refused(said.message() ?: "Discord wouldn't show that")
  }

  private inline fun frames(each: (Int, JsonObject) -> Unit) {
    unread += pipe!!.read()
    while (unread.size >= 8) {
      val head = ByteBuffer.wrap(unread).order(ByteOrder.LITTLE_ENDIAN)
      val kind = head.getInt()
      val length = head.getInt()
      if (length !in 0..(1 shl 20)) throw IOException("That isn't Discord")
      if (unread.size < 8 + length) return
      val text = String(unread, 8, length, Charsets.UTF_8)
      unread = unread.copyOfRange(8 + length, unread.size)
      val said = runCatching { Json.parseToJsonElement(text) as? JsonObject }.getOrNull() ?: JsonObject(emptyMap())
      if (kind == PING) write(PONG, said) else each(kind, said)
    }
  }

  private fun update(wanted: DiscordShown?) {
    var next = wanted
    if (next != null && (!next.playing || next.loading)) {
      // Waiting for more of the same: it stays as it is.
      if (next.playing && next.key == sent?.key) return
      val since = stoppedAt ?: now().also { stoppedAt = it }
      if (now() - since < pace.pause) return
      next = null
    } else stoppedAt = null
    val before = sent
    // What moves by itself isn't news: only something else playing, or a jump, is.
    if (next == null && before == null) return
    if (next != null && before != null && next.copy(startedAt = before.startedAt, durationMs = before.durationMs) == before &&
        abs(next.startedAt - before.startedAt) < JUMP_MS && abs(next.durationMs - before.durationMs) < JUMP_MS) return
    if (sentAt != 0L && now() - sentAt < pace.gap) return // The next turn comes back to it.
    if (_state.value is DiscordState.Refused) _state.value = DiscordState.Connected
    write(FRAME, change(next?.activity()))
    sent = next
    sentAt = now()
  }

  /** Straight away, whatever was sent a moment ago; letting go of the pipe takes the status off too. */
  private fun clear() {
    if (pipe != null) runCatching { write(FRAME, change(null)) }
    drop()
  }

  private fun drop() {
    runCatching { pipe?.close() }
    pipe = null
    unread = ByteArray(0)
    sent = null
    stoppedAt = null
  }

  private fun change(activity: JsonObject?) = buildJsonObject {
    put("cmd", "SET_ACTIVITY")
    put("nonce", UUID.randomUUID().toString())
    putJsonObject("args") {
      put("pid", ProcessHandle.current().pid())
      put("activity", activity ?: JsonNull)
    }
  }

  private fun write(kind: Int, said: JsonObject) {
    val text = said.toString().toByteArray()
    pipe!!.write(ByteBuffer.allocate(8 + text.size).order(ByteOrder.LITTLE_ENDIAN).putInt(kind).putInt(text.size).put(text).array())
  }

  private fun JsonObject.text(key: String) = (this[key] as? JsonPrimitive)?.contentOrNull

  private fun JsonObject.message() = text("message") ?: (this["data"] as? JsonObject)?.text("message")

  private companion object {
    const val HANDSHAKE = 0
    const val FRAME = 1
    const val CLOSE = 2
    const val PING = 3
    const val PONG = 4
    const val JUMP_MS = 5000L
  }
}

/** "Show on Discord": the switch, which each person of a Plex Home has for themselves, and what follows from it. */
class DiscordStatus(private val scope: CoroutineScope, private val model: AppModel, private val music: Music, private val link: DiscordLink) {
  private val _on = MutableStateFlow(read())
  val on: StateFlow<Boolean> = _on.asStateFlow()
  val state = link.state

  private fun read() = model.mine.get(KEY) == "true"

  init {
    model.onPersonChange { _on.value = read() }
  }

  fun start() {
    scope.launch {
      combine(_on, model.incognito, model.playing, music.state) { on, incognito, film, state ->
            (on && !incognito) to DiscordShown.of(film, state.now, System.currentTimeMillis())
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
