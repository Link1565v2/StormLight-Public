package app.stormlight.files

/** A folder on the way to another: what its source knows it by, and what the viewer does. */
data class Step(val path: String, val title: String)

/** A piece of the address over a folder's list, and the page it opens. */
data class Crumb(val title: String, val page: FilesPage.Folder)

/** The address over a folder: the folders from the place it is in, which nothing goes above, down to itself. */
object Crumbs {
  fun of(page: FilesPage.Folder, roots: List<LocalRoot>, servers: List<FileServer>): List<Crumb> {
    val server = servers.find { it.id == page.server }
    val way = page.above.ifEmpty { above(page, server, roots) } + Step(page.path, page.title)
    return way.mapIndexed { i, step ->
      // (the server may have been given another name since)
      val title = if (step.path.isEmpty() && server != null) name(server) else step.title
      Crumb(title, FilesPage.Folder(page.server, step.path, title, way.take(i)))
    }
  }

  /** The way to a folder that wasn't reached through the ones above it, as far as its path tells. */
  private fun above(page: FilesPage.Folder, server: FileServer?, roots: List<LocalRoot>): List<Step> {
    if (page.server != null) {
      if (page.path.isEmpty()) return emptyList()
      val top = Step("", server?.title ?: "Server")
      // A media server's folders are numbers of its own, which say nothing about where they are.
      return if (server?.kind == ServerKind.Dlna) listOf(top) else listOf(top) + between("", page.path, '/')
    }
    val mark = if ('\\' in page.path) '\\' else '/'
    val windows = mark == '\\'
    fun bare(path: String) = path.trimEnd('/', '\\')
    val root =
        roots.filter { page.path.startsWith(bare(it.path) + mark, ignoreCase = windows) && bare(it.path).length < bare(page.path).length }
            .maxByOrNull { it.path.length } ?: return emptyList()
    return listOf(Step(root.path, root.name)) + between(bare(root.path) + mark, page.path, mark)
  }

  /** The folders between [top], which ends in a [mark] unless it is empty, and [path]. */
  private fun between(top: String, path: String, mark: Char): List<Step> {
    val names = path.drop(top.length).split(mark).filter { it.isNotEmpty() }
    return names.dropLast(1).mapIndexed { i, name -> Step(top + names.take(i + 1).joinToString("$mark"), name) }
  }

  /** Where the first crumb is, as an address: "smb://nas/Films", or "D:\". Never with a sign-in in it. */
  fun place(crumbs: List<Crumb>, servers: List<FileServer>): String {
    val top = crumbs.first().page
    if (top.server == null) return top.path
    val server = servers.find { it.id == top.server } ?: return ""
    return when (server.kind) {
      ServerKind.Smb -> "smb://" + address(server)
      ServerKind.Ftp -> "ftp://" + address(server)
      ServerKind.Dav -> (if (server.address.trim().startsWith("https://", ignoreCase = true)) "https://" else "http://") + address(server)
      ServerKind.Dlna -> "${server.kind.label}, ${address(server)}"
    }
  }

  private fun name(server: FileServer) = server.name.ifBlank { address(server) }

  /** The host and folder of [server], without what an address can carry of who the viewer is. */
  private fun address(server: FileServer): String {
    val host = server.address.trim().substringAfter("://").trimStart('\\', '/').split('/', '\\', '?', '#').first().substringAfterLast('@')
    if (server.kind == ServerKind.Dlna) return host
    val folders = server.start.let { if (server.kind == ServerKind.Dav) it.substringBefore('?').substringBefore('#') else it }
    // Some web folders are at an address with the viewer's own name in it.
    val shown = folders.split('/').filter { it.isNotEmpty() }.map { if (server.kind == ServerKind.Dav && it.equals(server.user, ignoreCase = true)) "…" else it }
    return (listOf(host) + shown).joinToString("/")
  }

  /**
   * Which crumbs to fold into a "…" that is [more] wide, so that the rest fit in [room]: ones after the first, as
   * few as will do. The last always stays, and is cut if it has to be.
   */
  fun fold(widths: List<Int>, room: Int, more: Int): IntRange {
    if (widths.sum() <= room) return IntRange.EMPTY
    var end = 0
    while (end + 1 < widths.lastIndex) {
      end++
      if (widths.first() + more + widths.drop(end + 1).sum() <= room) break
    }
    return 1..end
  }
}
