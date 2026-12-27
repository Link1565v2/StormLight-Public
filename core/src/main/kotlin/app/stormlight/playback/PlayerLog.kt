package app.stormlight.playback

import java.net.URLDecoder

/**
 * The video player's own messages as they may be saved in incognito: what went wrong, but not what was being
 * watched or where it is kept.
 */
object PlayerLog {
  private val ADDRESS = Regex("""[A-Za-z][A-Za-z0-9+.\-]*://[^\s'"]+""")
  private val WINDOWS_PATH = Regex("""(?<![A-Za-z0-9])[A-Za-z]:[\\/][^'"\r\n]*""")

  /** [text] without addresses, paths, or the names in [url] and [title], which are what's playing. */
  fun clean(text: String, url: String? = null, title: String? = null): String {
    val named = url?.substringAfterLast('/')?.substringAfterLast('\\')?.let { if ("://" in url) it.substringBefore('?') else it }.orEmpty()
    val file = runCatching { URLDecoder.decode(named.replace("+", "%2B"), "UTF-8") }.getOrDefault(named)
    // (the longest first, so no ending is left behind; very short ones would only garble other words)
    val names =
        listOfNotNull(named, file, file.substringBeforeLast('.'), title)
            .filter { it.length >= 3 }
            .distinct()
            .sortedByDescending { it.length }
    // A file on this device is opened by its path, which on Linux looks like nothing special.
    val path = url?.takeIf { it.length >= 3 && "://" !in it }
    val pathless = if (path != null) text.replace(path, "(file)") else text
    val placeless = pathless.replace(ADDRESS, "(address)").replace(WINDOWS_PATH, "(file)")
    return names.fold(placeless) { left, name -> left.replace(name, "(name)", ignoreCase = true) }
  }
}
