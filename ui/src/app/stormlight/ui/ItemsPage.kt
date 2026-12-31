package app.stormlight.ui

import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Canvas
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.FilterQuality
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.Paint
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import app.stormlight.AppModel
import app.stormlight.cinema.Item
import app.stormlight.cinema.ItemArt
import app.stormlight.cinema.Items
import app.stormlight.cinema.Projection
import app.stormlight.cinema.Snack
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.map

/** Runs [onAsk] when a key asks for the Items picker while this panel is the one that shows. */
@Composable
internal fun ItemsAsked(asks: kotlinx.coroutines.flow.Flow<Unit>, onAsk: () -> Unit) {
  val now by androidx.compose.runtime.rememberUpdatedState(onAsk)
  LaunchedEffect(asks) { asks.collect { now() } }
}

/** The Items picker as a page of the main menu. [mouse]: it is thrown with a mouse. [onPicked] closes the menu, to throw it. */
@Composable
internal fun ItemsPage(model: AppModel, mouse: Boolean, onBack: () -> Unit, onPicked: () -> Unit) =
    BackPage("Items", onBack, spacing = 14.dp) {
      val flat by remember(model) { model.playing.map { it.isFlat }.distinctUntilChanged() }.collectAsState(model.playing.value.isFlat)
      if (flat) ItemPicker(model, mouse, tile = 152.dp, about = true, onPicked)
      else Label("Not during a 180 or 360 degree film: the picture is all round you, so there is nothing to throw at.", color = Palette.Muted, lines = 3)
    }

private val app.stormlight.PlayingState?.isFlat
  get() = (this?.format?.projection ?: Projection.Flat) == Projection.Flat

/** Everything there is to throw. Choosing one puts it in the hand that chose it. */
@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun ItemPicker(model: AppModel, mouse: Boolean, tile: Dp, about: Boolean, onPicked: () -> Unit) {
  val items = model.items
  val held by items.held.collectAsState()
  val last by items.last.collectAsState()
  val again by items.again.collectAsState()
  val hidden by model.reps.hidden.collectAsState()
  fun pick(kind: Snack) {
    items.choose(kind)
    onPicked()
  }
  Label(
      if (mouse) "Pick one, then click to throw it where you point. A right click puts it away."
      else "Pick one, then take hold (grip button, pinch or fist), swing and let go. A bare hand can just swing. Look where you want it to land.",
      color = Palette.Muted, lines = 3)
  FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
    val before = Items.of(last)?.takeIf { !it.adult || !hidden }
    if (held != null) Pill("Put it away") { items.putAway() }
    else if (before != null) Pill("Another ${before.name.lowercase()}", selected = true) { pick(before.kind) }
    Pill(if (again) "A new one after each throw: on" else "A new one after each throw: off") { items.setAgain(!again) }
  }
  val (adult, others) = Items.all.partition { it.adult }
  @Composable
  fun tiles(list: List<Item>) =
      FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        for (item in list) Tile(item, tile, about, chosen = item.kind == held) { pick(item.kind) }
      }
  tiles(others)
  if (!hidden) {
    Label("NSFW", Modifier.padding(start = 4.dp, top = 6.dp), size = 18, weight = FontWeight.Medium)
    tiles(adult)
  }
}

@Composable
private fun Tile(item: Item, width: Dp, about: Boolean, chosen: Boolean, onClick: () -> Unit) =
    Column(
        Modifier.size(width, width * if (about) 0.92f else 0.84f)
            .clip(CardShape)
            .background(if (chosen) Palette.Bulb else Palette.Raised)
            .clickable(onClick = onClick)
            .padding(8.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center,
    ) {
      Image(remember(item) { ItemPictures.of(item.kind) }, null, Modifier.size(width * 0.54f), filterQuality = FilterQuality.High)
      val text = if (chosen) Palette.OnBulb else Palette.Text
      Label(item.name, Modifier.padding(top = 4.dp), weight = FontWeight.Medium, color = text)
      if (about) Label(item.about, size = 14, color = if (chosen) text else Palette.Muted)
    }

/** [ItemArt]'s triangles as pictures, made once each. */
private object ItemPictures {
  private const val SIZE = 384
  private val made = HashMap<Snack, ImageBitmap>()

  fun of(kind: Snack): ImageBitmap = synchronized(made) { made.getOrPut(kind) { draw(kind) } }

  private fun draw(kind: Snack): ImageBitmap {
    val picture = ImageBitmap(SIZE, SIZE)
    val canvas = Canvas(picture)
    // Smooth edges would leave hairlines between the triangles; it is drawn large and shown small instead.
    val paint = Paint().apply { isAntiAlias = false }
    val path = Path()
    for (facet in ItemArt.of(kind)) {
      paint.color = Color(facet.colour)
      path.reset()
      path.moveTo(facet.ax * SIZE, facet.ay * SIZE)
      path.lineTo(facet.bx * SIZE, facet.by * SIZE)
      path.lineTo(facet.cx * SIZE, facet.cy * SIZE)
      path.close()
      canvas.drawPath(path, paint)
    }
    return picture
  }
}
