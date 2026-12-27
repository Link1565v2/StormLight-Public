package app.stormlight.cinema

import java.io.IOException
import java.util.concurrent.ConcurrentHashMap
import java.util.zip.ZipInputStream

/**
 * Light and shadow worked out ahead of time. Following all the rays takes a PC seconds and a headset far longer, so
 * the results come with the app, in a zip file for each place, and only have to be read.
 *
 * After changing a place or its lamps, make them again (BakedTest says how, and fails while they are out of date).
 * Until then a place whose shape changed works its light out itself, which is slow but right.
 */
internal object Baked {
  private val stored = ConcurrentHashMap<Environment, Map<String, ByteArray>>()

  /** While the files are being made: what has been worked out so far, by file and name. */
  private var made: MutableMap<String, ByteArray>? = null

  /** [size] bytes for a part of [place], from its file if they are there, or else from [work]. */
  fun of(place: Environment, name: String, size: Int, work: () -> ByteArray): ByteArray {
    made?.let { made ->
      return work().also { made["$place/$name"] = it }
    }
    return stored.getOrPut(place) { read(place) }[name]?.takeIf { it.size == size } ?: work()
  }

  private fun read(place: Environment): Map<String, ByteArray> {
    val file = Baked::class.java.getResourceAsStream("/baked/$place.zip") ?: return emptyMap()
    return try {
      ZipInputStream(file).use { zip ->
        generateSequence { zip.nextEntry }.associate { it.name to undone(zip.readBytes()) }
      }
    } catch (_: IOException) {
      emptyMap() // Damaged. Working it out takes longer, but the place still opens.
    }
  }

  /** Neighbours are much alike, so they are stored as their differences, which pack smaller. */
  private fun undone(bytes: ByteArray): ByteArray {
    for (i in CHANNELS until bytes.size) bytes[i] = (bytes[i] + bytes[i - CHANNELS]).toByte()
    return bytes
  }

  private const val CHANNELS = 4

  /** Only every so many corners are worked out: 1 for all of them, more for a quick look at whether they changed. */
  internal var every = 1
    private set

  /**
   * Works everything out anew, or only the place called [only]. Only for a fresh class loader: places remember what
   * they have built.
   */
  @JvmStatic
  fun everything(every: Int, only: String?): Map<String, ByteArray> {
    this.every = every
    val all = java.util.TreeMap<String, ByteArray>()
    made = all
    for (environment in Environment.entries) if (environment.look.shadows && (only == null || only == environment.name)) Venue.of(environment)?.bake()
    made = null
    this.every = 1
    return all
  }
}
