package app.stormlight.files

import java.io.Closeable
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext

/** How a folder's contents are laid out. */
enum class FileView(val label: String) {
  List("List"),
  Medium("Medium"),
  Large("Large"),
}

/** A small picture of a file, in whatever form the platform draws. */
interface Thumb

/** Makes small pictures of videos and photos, one at a time and off the main thread. Provided by each platform. */
interface ThumbMaker : Closeable {
  /** One of the video or [photo] at [address], a path on this device or a web address; null when it can't be made. */
  fun make(address: String, photo: Boolean): Thumb?

  /** Lets go of what making them needs, until the next one is asked for. */
  override fun close() {}

  companion object {
    /** The most a picture measures: enough for the biggest a menu shows. */
    const val WIDTH = 480
    const val HEIGHT = 270
  }
}

/**
 * The small pictures of the viewer's files. They are kept in memory only, so that nothing of what someone has is
 * left on the device. [quiet] waits for a time when the work wouldn't disturb a film.
 */
internal class Thumbs(
    private val maker: ThumbMaker,
    private val io: CoroutineDispatcher,
    private val source: (server: String?) -> FileSource,
    private val quiet: suspend () -> Unit,
) {
  private class Kept(val thumb: Thumb?)

  private val gate = FileGate()
  private val turn = Mutex()
  private var age = 0
  private val kept =
      object : LinkedHashMap<String, Kept>(64, 0.75f, true) {
        override fun removeEldestEntry(eldest: Map.Entry<String, Kept>) = size > MOST
      }

  // (a file that was changed is another picture)
  private fun key(server: String?, entry: Entry) = "${server ?: "here"}/${entry.path} ${entry.modified} ${entry.size}"

  fun cached(server: String?, entry: Entry): Thumb? = synchronized(kept) { kept[key(server, entry)]?.thumb }

  /** Waits its turn, and gives up its place when nobody waits for it any more (it was scrolled past). */
  suspend fun get(server: String?, entry: Entry): Thumb? =
      turn.withLock {
        val key = key(server, entry)
        val asked = synchronized(kept) { kept[key]?.let { return it.thumb }; age }
        quiet()
        val thumb =
            withContext(io) {
              try {
                val address = entry.url ?: if (server == null) entry.path else gate.offer(source(server), entry.path, entry.name)
                maker.make(address, FileNames.isImage(entry.name))
              } catch (_: Exception) {
                null // It keeps its icon.
              } finally {
                gate.clear()
              }
            }
        synchronized(kept) { if (asked == age) kept[key] = Kept(thumb) }
        thumb
      }

  /** The ones that couldn't be made are tried again. */
  fun retry() = synchronized(kept) { kept.values.removeAll { it.thumb == null } }

  fun forget() = synchronized(kept) {
    age++
    kept.clear()
  }

  suspend fun rest() = turn.withLock { withContext(io) { maker.close() } }

  fun close() {
    gate.close()
    maker.close()
  }

  private companion object {
    const val MOST = 120
  }
}
