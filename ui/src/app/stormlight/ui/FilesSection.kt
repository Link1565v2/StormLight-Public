package app.stormlight.ui

import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.GridItemSpan
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material.icons.automirrored.filled.ViewList
import androidx.compose.material.icons.filled.ArrowDownward
import androidx.compose.material.icons.filled.ArrowUpward
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Dns
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.Folder
import androidx.compose.material.icons.filled.GridView
import androidx.compose.material.icons.filled.Home
import androidx.compose.material.icons.filled.Image
import androidx.compose.material.icons.filled.Movie
import androidx.compose.material.icons.filled.PermMedia
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Replay
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Storage
import androidx.compose.material.icons.filled.Usb
import androidx.compose.material.icons.filled.ViewModule
import androidx.compose.material.icons.filled.Visibility
import androidx.compose.material.icons.filled.VisibilityOff
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.LocalTextStyle
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import app.stormlight.AppModel
import app.stormlight.files.Access
import app.stormlight.files.Crumb
import app.stormlight.files.Crumbs
import app.stormlight.files.Entry
import app.stormlight.files.FileKind
import app.stormlight.files.FileNames
import app.stormlight.files.FileRow
import app.stormlight.files.FileServer
import app.stormlight.files.FileSort
import app.stormlight.files.FileView
import app.stormlight.files.Files
import app.stormlight.files.FilesPage
import app.stormlight.files.FilesState
import app.stormlight.files.ServerField
import app.stormlight.files.ServerForm
import app.stormlight.files.ServerKind
import app.stormlight.files.Thumb
import java.text.DateFormat
import java.util.Date
import kotlinx.coroutines.delay

/** The viewer's own files: where they are, folders of them, and the servers they are on. */
@Composable
internal fun FilesSection(files: Files, model: AppModel, onBack: () -> Unit, inRoom: Boolean) {
  val state by files.state.collectAsState()
  val form = state.form
  when (val page = state.page) {
    is FilesPage.Folder -> FolderPage(page, state, files, model)
    is FilesPage.Form -> if (form != null) FormPage(form, files)
    is FilesPage.Start -> StartPage(state, files, model, inRoom, onBack)
  }
}

/** Whether the files played from here are remembered, and the switch for it. */
@Composable
private fun Incognito(model: AppModel) {
  val on by model.incognito.collectAsState()
  Pill(
      if (on) "Incognito is on" else "Incognito",
      icon = if (on) Icons.Default.VisibilityOff else Icons.Default.Visibility,
      selected = on,
  ) {
    model.setIncognito(!on)
  }
}

private val Wide = Modifier.widthIn(max = 720.dp)

@Composable private fun edge() = if (LocalNarrow.current) 16.dp else 32.dp

// ---- Where to look ----

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun StartPage(state: FilesState, files: Files, model: AppModel, inRoom: Boolean, onBack: () -> Unit) {
  val narrow = LocalNarrow.current
  BackPage("Files", onBack, edge = edge(), beside = { if (!narrow) Incognito(model) }) {
    if (narrow) Incognito(model)
    if (inRoom) {
      Label(
          "You're in a room. These files play only for you: the others see that nothing is on, and aren't told what it is.",
          Wide.padding(bottom = 6.dp), color = Palette.Bulb, lines = 3)
    }
    state.error?.let { Label(it, Wide, color = Palette.Alert, lines = 4) }

    Heading(files.deviceLabel)
    if (state.access != Access.Full) AskAccess(state.access, files)
    if (state.access != Access.None) {
      // Side by side: a PC can have a dozen drives, and the network is to be seen under them.
      FlowRow(horizontalArrangement = Arrangement.spacedBy(10.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
        state.roots.forEach { root ->
          Pill(root.name, icon = if (root.removable) Icons.Default.Usb else Icons.Default.Storage) { files.openRoot(root) }
        }
      }
    }

    Heading("On your network")
    state.servers.forEach { server ->
      key(server.id) {
        PlaceRow(server.title, about(server), Icons.Default.Dns, "Edit", { files.edit(server) }) { files.openServer(server) }
      }
    }
    state.found?.forEach { found ->
      PlaceRow(found.name, "Found: ${found.kind.label}, ${host(found.address)}", Icons.Default.Search, "Add", { files.add(found) }) { files.add(found) }
    }
    if (state.found?.isEmpty() == true) {
      Label(
          if (state.servers.isEmpty()) "Nothing was found. Check that the device is switched on and sharing, or add it by its address."
          else "Nothing new was found. You can still add a server by its address.",
          Wide, color = Palette.Muted, lines = 3)
    }
    Row(
        Modifier.padding(top = 4.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp),
    ) {
      if (state.finding) {
        CircularProgressIndicator(Modifier.size(28.dp), strokeWidth = 3.dp)
        Label("Looking for shares and media servers…", color = Palette.Muted)
      } else {
        Pill("Find on my network", icon = Icons.Default.Search, selected = state.servers.isEmpty()) { files.find() }
      }
    }
    Label("Or add one by its address:", Modifier.padding(top = 10.dp), color = Palette.Muted)
    FlowRow(horizontalArrangement = Arrangement.spacedBy(10.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
      ServerKind.entries.forEach { kind -> Pill(kind.label) { files.add(kind) } }
    }
  }
}

@Composable
private fun Heading(text: String) = Label(text, Modifier.padding(start = 4.dp, top = 12.dp), size = 14, color = Palette.Muted)

/** Why Android has to be asked, before it asks. */
@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun AskAccess(access: Access, files: Files) {
  // The answer is given on a page of Android's, which doesn't say when it is done.
  LaunchedEffect(Unit) {
    while (true) {
      delay(1_000)
      files.checkAccess()
    }
  }
  Column(
      Wide.fillMaxWidth().clip(CardShape).background(Palette.Raised).padding(16.dp),
      verticalArrangement = Arrangement.spacedBy(10.dp),
  ) {
    Label(
        if (access == Access.None) "StormLight needs your permission to see the videos and photos stored here"
        else "Only videos and photos can be seen now",
        size = 18, weight = FontWeight.Medium, lines = 2)
    Label(
        (if (access == Access.None) "Android offers two kinds. " else "") +
            "“All files” lets StormLight find subtitles beside a video and open USB drives. Android opens a settings " +
            "page for it: switch StormLight on there, then come back. " +
            (if (access == Access.None) "“Only videos and photos” leaves out subtitle files. " else "") +
            "Either way StormLight only reads: it never changes or deletes a file, and sends none anywhere.",
        color = Palette.Muted, lines = 16)
    FlowRow(horizontalArrangement = Arrangement.spacedBy(10.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
      Pill("Allow all files", selected = true) { files.askAccess(videosOnly = false) }
      if (access == Access.None) Pill("Only videos and photos") { files.askAccess(videosOnly = true) }
    }
  }
}

@Composable
private fun PlaceRow(
    title: String,
    about: String?,
    icon: ImageVector,
    button: String? = null,
    onButton: () -> Unit = {},
    onClick: () -> Unit,
) {
  Row(
      Wide.fillMaxWidth()
          .clip(CardShape)
          .background(Palette.Raised)
          .clickable(onClick = onClick)
          .heightIn(min = 60.dp)
          .padding(horizontal = 16.dp, vertical = 6.dp),
      verticalAlignment = Alignment.CenterVertically,
      horizontalArrangement = Arrangement.spacedBy(16.dp),
  ) {
    Icon(icon, null, Modifier.size(26.dp), tint = Palette.Bulb)
    Column(Modifier.weight(1f)) {
      Label(title, size = 18, weight = FontWeight.Medium)
      if (about != null) Label(about, size = 14, color = Palette.Muted)
    }
    if (button != null) Pill(button, onClick = onButton)
  }
}

private fun about(server: FileServer) =
    listOf(server.kind.label, host(server.address).takeIf { it != server.title }, if (server.kind.signsIn && server.user.isBlank()) "guest" else null)
        .filterNotNull().joinToString(", ")

/** An address without the parts only a program needs. */
private fun host(address: String) = address.substringAfter("://").trimStart('\\', '/').substringBefore('/').substringBefore('\\')

// ---- A folder ----

@Composable
private fun FolderPage(page: FilesPage.Folder, state: FilesState, files: Files, model: AppModel) {
  val narrow = LocalNarrow.current
  val crumbs = remember(page, state.roots, state.servers) { Crumbs.of(page, state.roots, state.servers) }
  val place = remember(crumbs, state.servers) { Crumbs.place(crumbs, state.servers) }
  Column(Modifier.fillMaxSize()) {
    Row(
        Modifier.fillMaxWidth().padding(if (narrow) 8.dp else 20.dp, 14.dp, if (narrow) 8.dp else 28.dp, 8.dp),
        verticalAlignment = Alignment.Top,
        horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
      // (a phone held upright has no room for the word as well)
      if (narrow) RoundButton(Icons.AutoMirrored.Filled.ArrowBack, "Back", size = 48.dp) { files.back() }
      else BackButton { files.back() }
      Pill("Home", icon = Icons.Default.Home) { files.home() }
      if (narrow) Label(place, Modifier.weight(1f).align(Alignment.CenterVertically), size = 14, color = Palette.Muted)
      else AddressBar(crumbs, files, Modifier.weight(1f))
      if (!narrow) Incognito(model)
      RoundButton(Icons.Default.Refresh, "Read the folder again", size = 48.dp) { files.refresh() }
    }
    if (narrow) {
      AddressBar(crumbs, files, Modifier.fillMaxWidth().padding(8.dp, 0.dp, 8.dp, 8.dp))
      Choices(8.dp) { Kinds(state, files) }
      Choices(8.dp) { Sorts(state, files) }
      Choices(8.dp) {
        Incognito(model)
        Views(state, files)
      }
    } else if (LocalCompact.current) {
      // A phone on its side has the width, but no height to spare for a second row.
      Choices(20.dp) {
        Kinds(state, files)
        Divider()
        Sorts(state, files)
        Divider()
        Views(state, files)
        Label(place, Modifier.widthIn(max = 260.dp), size = 14, color = Palette.Muted)
      }
    } else {
      Row(
          Modifier.fillMaxWidth().padding(28.dp, 0.dp, 28.dp, 8.dp),
          verticalAlignment = Alignment.CenterVertically,
          horizontalArrangement = Arrangement.spacedBy(8.dp),
      ) {
        Kinds(state, files)
        Label(place, Modifier.weight(1f).padding(horizontal = 12.dp), size = 14, color = Palette.Muted)
        Views(state, files)
      }
      Choices(28.dp) { Sorts(state, files) }
    }
    val error = state.error
    if (error != null) {
      Column(Modifier.padding(edge(), 12.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
        Label(error, Wide, size = 18, color = Palette.Alert, lines = 5)
        Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
          Pill("Try again", selected = true) { files.refresh() }
          state.servers.find { it.id == page.server }?.let { server -> Pill("Edit", icon = Icons.Default.Edit) { files.edit(server) } }
        }
      }
    }
    when {
      state.rows.isNotEmpty() ->
          // A new list for each folder and order, so one opened or sorted after a long one starts at its top.
          key(page, state.rowsOrder) {
            val space = PaddingValues(if (narrow) 8.dp else 24.dp, 4.dp, if (narrow) 8.dp else 24.dp, 24.dp)
            if (state.view != FileView.List) {
              val large = state.view == FileView.Large
              LazyVerticalGrid(
                  GridCells.Adaptive(if (narrow) (if (large) 150.dp else 105.dp) else if (large) 270.dp else 170.dp),
                  Modifier.fillMaxSize(),
                  contentPadding = space,
                  horizontalArrangement = Arrangement.spacedBy(8.dp),
                  verticalArrangement = Arrangement.spacedBy(8.dp),
              ) {
                items(state.rows.size, key = { state.rows[it].entry.path }) { EntryTile(state.rows[it], large, files) }
                if (state.noFiles) item(span = { GridItemSpan(maxLineSpan) }) { NoneOfThisKind(state, files) }
              }
            } else LazyColumn(Modifier.fillMaxSize(), contentPadding = space) {
              items(state.rows, key = { it.entry.path }) { row -> EntryRow(row, files) }
              if (state.noFiles) item { NoneOfThisKind(state, files) }
            }
          }
      state.loading ->
          Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) { CircularProgressIndicator() }
      error == null ->
          Box(Modifier.fillMaxSize().padding(40.dp), contentAlignment = Alignment.Center) {
            if (state.leftOut > 0) NoneOfThisKind(state, files)
            else Label("There are no videos, photos or folders in here.", size = 18, color = Palette.Muted, lines = 2)
          }
    }
  }
}

/**
 * The folders down to this one, each a button that opens it. When they don't all fit, the middle ones fold into a
 * "…" that lists them under the bar (in the page itself: the headsets' menus have nowhere to float a menu over).
 */
@Composable
private fun AddressBar(crumbs: List<Crumb>, files: Files, modifier: Modifier) {
  var open by remember(crumbs) { mutableStateOf(false) }
  val measurer = rememberTextMeasurer()
  val density = LocalDensity.current
  val style = LocalTextStyle.current.merge(TextStyle(fontSize = 17.sp, fontWeight = FontWeight.SemiBold))
  val widest = if (LocalNarrow.current) 120.dp else 240.dp
  BoxWithConstraints(modifier.clip(CardShape).background(Palette.Raised)) {
    val room = constraints.maxWidth
    val hidden =
        remember(crumbs, room, density, style, widest) {
          with(density) {
            val widths =
                crumbs.mapIndexed { i, crumb ->
                  val text = measurer.measure(crumb.title, style, maxLines = 1).size.width.toDp() + CrumbEdge * 2 + 1.dp
                  // (the last has the room the others leave, but isn't worth folding them for all of a long name)
                  (text.coerceIn(48.dp, widest) + if (i < crumbs.lastIndex) Chevron else 0.dp).roundToPx()
                }
            Crumbs.fold(widths, room, (48.dp + Chevron).roundToPx())
          }
        }
    Column {
      Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
        crumbs.forEachIndexed { i, crumb ->
          if (i in hidden) {
            if (i == hidden.first) {
              Box(
                  Modifier.size(48.dp).clip(CardShape).background(if (open) Palette.Raised2 else Color.Transparent)
                      .clickable(onClickLabel = "Show the folders between") { open = !open },
                  contentAlignment = Alignment.Center,
              ) {
                Label("…", size = 20, weight = FontWeight.Bold)
              }
              Next()
            }
          } else if (i < crumbs.lastIndex) {
            CrumbText(crumb.title, Modifier.widthIn(48.dp, widest).clip(CardShape).clickable { files.jump(crumb) })
            Next()
          } else CrumbText(crumb.title, Modifier.weight(1f), here = true)
        }
      }
      if (open && !hidden.isEmpty()) {
        Column(Modifier.fillMaxWidth().background(Palette.Raised2).heightIn(max = 260.dp).verticalScroll(rememberScrollState())) {
          hidden.forEach { i ->
            Row(
                Modifier.fillMaxWidth().clickable { files.jump(crumbs[i]) }.heightIn(min = 48.dp).padding(horizontal = 16.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(12.dp),
            ) {
              Icon(Icons.Default.Folder, null, Modifier.size(22.dp), tint = Palette.Bulb)
              Label(crumbs[i].title, Modifier.weight(1f), size = 17)
            }
          }
        }
      }
    }
  }
}

private val CrumbEdge = 12.dp
private val Chevron = 20.dp

@Composable
private fun CrumbText(text: String, modifier: Modifier, here: Boolean = false) =
    Box(modifier.heightIn(min = 48.dp).padding(horizontal = CrumbEdge), contentAlignment = Alignment.CenterStart) {
      Label(text, size = 17, weight = if (here) FontWeight.SemiBold else FontWeight.Medium, color = if (here) Palette.Bulb else Palette.Text)
    }

@Composable
private fun Next() = Icon(Icons.AutoMirrored.Filled.KeyboardArrowRight, null, Modifier.size(Chevron), tint = Palette.Muted)

/** A row of buttons under the address, which slides sideways where it doesn't fit. */
@Composable
private fun Choices(edge: Dp, content: @Composable RowScope.() -> Unit) =
    Row(
        Modifier.horizontalScroll(rememberScrollState()).padding(edge, 0.dp, edge, 8.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        content = content,
    )

@Composable
private fun Divider() = Box(Modifier.size(1.dp, 28.dp).background(Palette.Raised2))

/** Videos and photos together, or only one of them. */
@Composable
private fun Kinds(state: FilesState, files: Files) =
    FileKind.entries.forEach { kind ->
      val icon =
          when (kind) {
            FileKind.All -> Icons.Default.PermMedia
            FileKind.Videos -> Icons.Default.Movie
            FileKind.Photos -> Icons.Default.Image
          }
      Pill(kind.label, icon = icon.takeIf { !LocalNarrow.current }, selected = state.order.kind == kind) { files.setKind(kind) }
    }

/** What the folder is sorted by. The one it is says which way, and turns it round when pressed again. */
@Composable
private fun Sorts(state: FilesState, files: Files) {
  val order = state.order
  Label("Sort by", Modifier.padding(horizontal = 4.dp), size = 14, color = Palette.Muted)
  FileSort.entries.forEach { sort ->
    if (sort != order.sort) Pill(sort.label) { files.setSort(sort) }
    else {
      Pill(
          "${sort.label}: ${if (order.down) sort.down else sort.up}",
          icon = if (order.down) Icons.Default.ArrowDownward else Icons.Default.ArrowUpward,
          selected = true,
      ) {
        files.setSort(sort)
      }
    }
  }
}

/** True when the folder has only folders to show, because its files are all of the kind that wasn't chosen, or it has none. */
private val FilesState.noFiles
  get() = !loading && error == null && rowsOrder.kind != FileKind.All && rows.none { !it.entry.folder }

/** Says that a folder has nothing of the chosen kind, and what it does have. */
@Composable
private fun NoneOfThisKind(state: FilesState, files: Files) {
  val videos = state.rowsOrder.kind == FileKind.Videos
  val count = state.leftOut
  val other = if (videos) "photo" else "video"
  Column(
      Modifier.fillMaxWidth().padding(14.dp, 20.dp),
      horizontalAlignment = Alignment.CenterHorizontally,
      verticalArrangement = Arrangement.spacedBy(14.dp),
  ) {
    Label(
        "There are no ${if (videos) "videos" else "photos"} in this folder" +
            (if (count > 0) ", but there ${if (count == 1) "is 1 $other" else "are $count ${other}s"}." else ".") +
            if (state.rows.isNotEmpty()) " Look in the folders above." else "",
        size = 18, color = Palette.Muted, lines = 4)
    if (count > 0) Pill("Show all") { files.setKind(FileKind.All) }
  }
}

/** How the folder is laid out, as in a file manager. */
@Composable
private fun Views(state: FilesState, files: Files) {
  FileView.entries.forEach { view ->
    val icon =
        when (view) {
          FileView.List -> Icons.AutoMirrored.Filled.ViewList
          FileView.Medium -> Icons.Default.ViewModule
          FileView.Large -> Icons.Default.GridView
        }
    Pill(view.label, icon = icon, selected = state.view == view) { files.setView(view) }
  }
}

/** A small picture of a file, as every platform makes them. */
class PictureThumb(val bitmap: ImageBitmap) : Thumb

private fun icon(entry: Entry) =
    if (entry.folder) Icons.Default.Folder else if (FileNames.isImage(entry.name)) Icons.Default.Image else Icons.Default.Movie

/** A folder or file with its picture over its name. */
@Composable
private fun EntryTile(row: FileRow, large: Boolean, files: Files) {
  val entry = row.entry
  var thumb by remember(entry) { mutableStateOf(if (entry.folder) null else files.cachedThumb(entry)) }
  if (!entry.folder) LaunchedEffect(entry) { if (thumb == null) thumb = files.thumb(entry) }
  Column(
      Modifier.fillMaxWidth()
          .clip(CardShape)
          .clickable { if (entry.folder) files.openFolder(entry) else files.play(entry) }
          .padding(6.dp),
      verticalArrangement = Arrangement.spacedBy(6.dp),
  ) {
    Box(Modifier.fillMaxWidth().aspectRatio(16f / 9).clip(CardShape).background(Palette.Raised), contentAlignment = Alignment.Center) {
      val picture = (thumb as? PictureThumb)?.bitmap
      if (picture != null) Image(picture, null, Modifier.fillMaxSize(), contentScale = ContentScale.Fit)
      else Icon(icon(entry), null, Modifier.fillMaxHeight(if (entry.folder) 0.62f else 0.4f).aspectRatio(1f), tint = if (entry.folder) Palette.Bulb else Palette.Muted)
      if (row.watched) {
        Icon(
            Icons.Default.Check, "Watched",
            Modifier.align(Alignment.TopStart).padding(6.dp).size(26.dp).clip(CircleShape).background(Palette.Background).padding(3.dp), tint = Palette.Bulb)
      }
      if (row.positionMs > 0) {
        Box(Modifier.align(Alignment.TopEnd).padding(4.dp).clip(CircleShape).background(Palette.Background.copy(alpha = 0.8f))) {
          RoundButton(Icons.Default.Replay, "Start over", size = 48.dp) { files.play(entry, fromStart = true) }
        }
      }
      if (row.progress > 0f) {
        Box(Modifier.align(Alignment.BottomStart).fillMaxWidth().height(5.dp).background(Palette.Raised2)) {
          Box(Modifier.fillMaxWidth(row.progress).fillMaxHeight().background(Palette.Bulb))
        }
      }
    }
    Column(Modifier.padding(horizontal = 4.dp)) {
      Label(entry.name, size = if (large && !LocalNarrow.current) 17 else 15, weight = FontWeight.Medium, lines = 2)
      if (!entry.folder && large) {
        val facts =
            listOfNotNull(
                if (row.positionMs > 0) "Resume at ${clock(row.positionMs)}" else null,
                if (row.durationMs > 0) runtime(row.durationMs) else null,
                if (row.positionMs == 0L && entry.size > 0) size(entry.size) else null)
        Label(facts.joinToString("   "), size = 13, color = Palette.Muted)
      }
    }
  }
}

@Composable
private fun EntryRow(row: FileRow, files: Files) {
  val entry = row.entry
  Row(
      Modifier.fillMaxWidth()
          .clip(CardShape)
          .clickable { if (entry.folder) files.openFolder(entry) else files.play(entry) }
          .heightIn(min = 60.dp)
          .padding(horizontal = 14.dp, vertical = 6.dp),
      verticalAlignment = Alignment.CenterVertically,
      horizontalArrangement = Arrangement.spacedBy(16.dp),
  ) {
    Icon(
        icon(entry), null, Modifier.size(28.dp),
        tint = if (entry.folder) Palette.Bulb else Palette.Muted)
    Column(Modifier.weight(1f)) {
      Label(entry.name, size = 18, weight = FontWeight.Medium, lines = 2)
      if (!entry.folder) {
        val facts =
            listOfNotNull(
                if (row.positionMs > 0) "Resume at ${clock(row.positionMs)}" else null,
                if (row.durationMs > 0) runtime(row.durationMs) else null,
                if (entry.size > 0) size(entry.size) else null,
                if (entry.modified > 0) DateFormat.getDateInstance(DateFormat.MEDIUM).format(Date(entry.modified)) else null,
            )
        Label(facts.joinToString("   "), size = 14, color = Palette.Muted)
        if (row.progress > 0f) {
          Box(Modifier.padding(top = 4.dp).widthIn(max = 260.dp).fillMaxWidth().height(4.dp).background(Palette.Raised2)) {
            Box(Modifier.fillMaxWidth(row.progress).fillMaxHeight().background(Palette.Bulb))
          }
        }
      }
    }
    if (row.watched) Icon(Icons.Default.Check, "Watched", Modifier.size(24.dp), tint = Palette.Bulb)
    if (row.positionMs > 0) {
      if (LocalNarrow.current) RoundButton(Icons.Default.Replay, "Start over", size = 48.dp) { files.play(entry, fromStart = true) }
      else Pill("Start over", icon = Icons.Default.Replay) { files.play(entry, fromStart = true) }
    }
  }
}

private fun size(bytes: Long) =
    when {
      bytes >= 1_000_000_000 -> "${bytes / 100_000_000 / 10.0} GB"
      bytes >= 1_000_000 -> "${bytes / 1_000_000} MB"
      else -> "${(bytes / 1_000).coerceAtLeast(1)} KB"
    }

// ---- Adding and changing a server ----

@Composable
private fun FormPage(form: ServerForm, files: Files) {
  val server = form.server
  BackPage(if (form.fresh) "Add: ${server.kind.label}" else server.title, { files.back() }, edge = edge()) {
    Label(server.kind.about, size = 14, color = Palette.Muted)
    form.fields.forEach { field -> FormField(field, form, files) }
    val open = if (server.kind == ServerKind.Dav) !server.address.trim().startsWith("https://", ignoreCase = true) else server.kind == ServerKind.Ftp
    if (open && server.user.isNotBlank()) {
      Label(
          if (server.kind == ServerKind.Ftp) "FTP sends your password unprotected. Use it on your own network only."
          else "Without https:// your password is sent unprotected. Use it on your own network only.",
          Wide, size = 15, color = Palette.Muted, lines = 2)
    }
    form.error?.let { Label(it, Wide, color = Palette.Alert, lines = 4) }
    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
      if (form.busy) {
        CircularProgressIndicator(Modifier.size(28.dp), strokeWidth = 3.dp)
        Label("Connecting…", color = Palette.Muted)
      } else {
        Pill(if (form.fresh) "Connect" else "Save", selected = true) { files.saveForm() }
        // For one that is only switched off now.
        if (form.error != null && server.address.isNotBlank()) Pill("Save anyway") { files.saveForm(anyway = true) }
        if (server.kind.signsIn) {
          Pill(if (form.showPassword) "Hide password" else "Show password") { files.showPassword(!form.showPassword) }
        }
        if (!form.fresh) {
          var sure by remember { mutableStateOf(false) }
          Pill(if (sure) "Press again to remove" else "Remove") { if (sure) files.remove(server) else sure = true }
        }
      }
    }
  }
}

@Composable
private fun FormField(field: ServerField, form: ServerForm, files: Files) {
  val value = form.value(field)
  val hidden = field == ServerField.Password && !form.showPassword
  val hint =
      when (field) {
        ServerField.Address -> form.server.kind.hint
        ServerField.Folder -> if (form.server.kind == ServerKind.Smb) "Leave empty to see them all" else "Leave empty to start at the top"
        else -> ""
      }
  if (!LocalPointerKeyboard.current) {
    OutlinedTextField(
        value = value,
        onValueChange = { files.set(field, it) },
        modifier = Wide.fillMaxWidth().onFocusChanged { if (it.isFocused) files.pick(field) },
        label = { Text(field.label) },
        placeholder = { Text(hint) },
        textStyle = TextStyle(fontSize = 18.sp, color = Palette.Text),
        visualTransformation = if (hidden) PasswordVisualTransformation() else VisualTransformation.None,
        // (so that a phone's keyboard doesn't learn a password, or put a capital in an address)
        keyboardOptions = KeyboardOptions(
            keyboardType = if (field == ServerField.Password) KeyboardType.Password else if (field == ServerField.Address) KeyboardType.Uri else KeyboardType.Text,
            autoCorrectEnabled = false),
        singleLine = true,
    )
    return
  }
  // Typed on the menu's own keys (or a PC's keyboard), so the box only shows what is typed and which one it goes in.
  val chosen = form.field == field
  Row(
      Wide.fillMaxWidth()
          .clip(CardShape)
          .background(Palette.Raised)
          .border(2.dp, if (chosen) Palette.Bulb else Color.Transparent, CardShape)
          .clickable { files.pick(field) }
          .heightIn(min = 48.dp)
          .padding(horizontal = 14.dp),
      verticalAlignment = Alignment.CenterVertically,
      horizontalArrangement = Arrangement.spacedBy(12.dp),
  ) {
    Label(field.label, Modifier.width(250.dp), color = Palette.Muted)
    val shown = if (hidden) "•".repeat(value.length) else value
    // The end is what matters while typing, so a long one loses its start.
    val tail = if (chosen && shown.length > 36) "…" + shown.takeLast(36) else shown
    Label(
        if (chosen) "$tail|" else tail.ifEmpty { hint }, Modifier.weight(1f), size = 18,
        color = if (value.isEmpty() && !chosen) Palette.Muted else Palette.Text)
    if (chosen && value.isEmpty() && hint.isNotEmpty()) Label("e.g. $hint".takeIf { field == ServerField.Address } ?: hint, size = 14, color = Palette.Muted)
  }
}
