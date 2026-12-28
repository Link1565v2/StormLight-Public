package app.stormlight.files

/** Which of the viewer's files a folder shows. The folders in it always show: what they hold isn't known until they are opened. */
enum class FileKind(val label: String) {
  All("All"),
  Videos("Videos"),
  Photos("Photos");

  fun has(name: String) =
      when (this) {
        All -> true
        Videos -> FileNames.isVideo(name)
        Photos -> FileNames.isImage(name)
      }
}

/** What a folder is sorted by, what each direction is called, and whether the first press sorts it [downFirst]. */
enum class FileSort(val label: String, val up: String, val down: String, val downFirst: Boolean = false) {
  Name("Name", "A to Z", "Z to A"),
  Date("Date", "oldest", "newest", downFirst = true),
  Type("Type", "A to Z", "Z to A"),
  Size("Size", "smallest", "largest", downFirst = true),
}

/** Which files of a folder show, and in what order. */
data class FileOrder(val kind: FileKind = FileKind.All, val sort: FileSort = FileSort.Name, val down: Boolean = sort.downFirst) {
  /** After a press on [sort]: sorted by it, or the other way round if it was already. */
  fun pressed(sort: FileSort) = copy(sort = sort, down = if (sort == this.sort) !down else sort.downFirst)

  /**
   * Folders first, then files. What doesn't say its date or size (some media and FTP servers' files) goes last in
   * both directions, and whatever is alike goes by name, so that the order is the same every time.
   */
  val comparator: Comparator<Entry>
    get() {
      val byName = compareBy(FileNames.natural) { e: Entry -> e.name }
      val order =
          when (sort) {
            FileSort.Name -> way(byName)
            FileSort.Date -> compareBy<Entry> { it.modified <= 0 }.then(way(compareBy { it.modified.coerceAtLeast(0) }))
            // (a folder has no ending, and what it gives as its size isn't that of its files)
            FileSort.Type -> way(compareBy { if (it.folder) "" else FileNames.extension(it.name) })
            FileSort.Size -> compareBy<Entry> { it.folder || it.size <= 0 }.then(way(compareBy { if (it.folder) 0 else it.size.coerceAtLeast(0) }))
          }
      return compareByDescending<Entry> { it.folder }.then(order).then(byName).thenBy { it.path }
    }

  private fun way(order: Comparator<Entry>) = if (down) order.reversed() else order

  /** The sort as it is saved. */
  fun saved() = "${sort.name} ${if (down) "down" else "up"}"

  companion object {
    fun read(kind: String?, sort: String?): FileOrder {
      val shown = FileKind.entries.find { it.name == kind } ?: FileKind.All
      // Up to 0.4.0 there were only "Name" and "Newest".
      if (sort == "Newest") return FileOrder(shown, FileSort.Date, down = true)
      val by = FileSort.entries.find { it.name == sort?.substringBefore(' ') } ?: FileSort.Name
      val down =
          when (sort?.substringAfter(' ', "")) {
            "down" -> true
            "up" -> false
            else -> by.downFirst
          }
      return FileOrder(shown, by, down)
    }
  }
}
