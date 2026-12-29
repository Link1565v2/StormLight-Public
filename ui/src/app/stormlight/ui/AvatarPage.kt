package app.stormlight.ui

import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.Undo
import androidx.compose.material.icons.filled.Casino
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import app.stormlight.AppModel
import app.stormlight.cinema.Avatar
import app.stormlight.cinema.AvatarColours
import app.stormlight.cinema.AvatarGroup
import app.stormlight.cinema.AvatarModel
import app.stormlight.cinema.AvatarPart
import app.stormlight.cinema.AvatarPicture
import app.stormlight.cinema.Surface
import app.stormlight.party.Together
import kotlin.math.max
import kotlin.math.sin
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import kotlinx.coroutines.withContext

/** Makes a picture of pixels, each 0xAARRGGBB. Each platform has its own way. */
val LocalPixels = staticCompositionLocalOf<(pixels: IntArray, width: Int, height: Int) -> ImageBitmap> { error("No LocalPixels") }

/** Pictures are drawn by the processor: two at a time, so that a headset keeps its frame rate. */
private val drawing = Dispatchers.Default.limitedParallelism(2)

/** Makes what the viewer looks like to others in a room. Every choice is kept at once. */
@Composable
internal fun AvatarPage(model: AppModel, together: Together?, onBack: () -> Unit) {
  val saved by model.avatar.saved.collectAsState()
  // Until they make one it begins as the one the room gave them.
  val given = remember { together?.state?.value?.people?.firstOrNull { it.me }?.avatar ?: Avatar.usual }
  val avatar = saved ?: given
  val before = remember { mutableStateListOf<Avatar>() }
  fun change(to: Avatar) {
    if (to == avatar) return
    if (before.size >= 50) before.removeAt(0)
    before += avatar
    model.avatar.save(to)
  }
  var group by remember { mutableStateOf(AvatarGroup.Face) }
  val narrow = LocalNarrow.current
  val compact = LocalCompact.current
  Column(Modifier.fillMaxSize()) {
    BackHeader("Your avatar", onBack)
    val actions: @Composable () -> Unit = {
      Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        Pill("Random", icon = Icons.Default.Casino) { change(Avatar.random()) }
        Pill("Undo", icon = Icons.AutoMirrored.Filled.Undo, enabled = before.isNotEmpty()) { model.avatar.save(before.removeAt(before.lastIndex)) }
      }
    }
    val choices: @Composable (Modifier) -> Unit = { modifier -> Choices(avatar, group, { group = it }, ::change, modifier) }
    if (narrow) {
      Row(Modifier.fillMaxWidth().padding(horizontal = 12.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
        Preview(avatar, group == AvatarGroup.Body, Modifier.width(150.dp).height(200.dp))
        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
          Pill("Random", icon = Icons.Default.Casino) { change(Avatar.random()) }
          Pill("Undo", icon = Icons.AutoMirrored.Filled.Undo, enabled = before.isNotEmpty()) { model.avatar.save(before.removeAt(before.lastIndex)) }
          Label("Drag the picture to turn it", size = 14, color = Palette.Muted, lines = 2)
        }
      }
      choices(Modifier.weight(1f).fillMaxWidth().padding(horizontal = 12.dp))
    } else {
      Row(Modifier.weight(1f).fillMaxWidth().padding(start = 24.dp, end = 24.dp), horizontalArrangement = Arrangement.spacedBy(24.dp)) {
        Column(
            Modifier.width(if (compact) 230.dp else 300.dp).fillMaxHeight().padding(bottom = if (compact) 8.dp else 24.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
          Preview(avatar, group == AvatarGroup.Body, Modifier.weight(1f).fillMaxWidth())
          actions()
          if (!compact) Label("Saved as you go. Friends in a room see each change.", size = 14, color = Palette.Muted, lines = 2)
        }
        choices(Modifier.weight(1f).fillMaxHeight())
      }
    }
  }
}

/** The avatar turning gently, or as far as it is dragged. [whole]: down to its shoes. */
@Composable
private fun Preview(avatar: Avatar, whole: Boolean, modifier: Modifier) {
  val pixels = LocalPixels.current
  var picture by remember { mutableStateOf<ImageBitmap?>(null) }
  var dragged by remember { mutableStateOf<Float?>(null) }
  val wanted by rememberUpdatedState(avatar)
  val hold by rememberUpdatedState(dragged)
  val frame by rememberUpdatedState(if (whole) AvatarPicture.Frame.Whole else AvatarPicture.Frame.Half)
  LaunchedEffect(Unit) {
    withContext(drawing) {
      val began = System.nanoTime()
      var model: AvatarModel? = null
      while (isActive) {
        val start = System.nanoTime()
        val now = wanted
        val made = model?.takeIf { it.avatar == now } ?: AvatarModel(now).also { model = it }
        val time = (start - began) / 1e9f
        val blink = time % 4.3f > 4.15f
        val figures = AvatarPicture.figures(made, if (blink) AvatarModel.Look.Blink else AvatarModel.Look.Calm, AvatarPicture.hands(time))
        val drawn = AvatarPicture.draw(figures, WIDE, HIGH, frame, hold ?: (32f * sin(time * 0.7f)))
        picture = pixels(drawn, WIDE, HIGH)
        // At least as long at rest as at work.
        val took = (System.nanoTime() - start) / 1_000_000
        delay(max(took, 40 - took))
      }
    }
  }
  Box(
      modifier.clip(CardShape).background(Palette.Raised).semantics { contentDescription = "Your avatar. Drag to turn it" }
          .pointerInput(Unit) {
            detectHorizontalDragGestures(onDragStart = { if (dragged == null) dragged = 0f }) { change, amount ->
              change.consume()
              dragged = (dragged ?: 0f) - amount / size.width * 240f
            }
          },
      contentAlignment = Alignment.Center,
  ) {
    picture?.let { Image(it, null, Modifier.fillMaxSize(), contentScale = ContentScale.Fit) }
    if (!LocalNarrow.current) Label(if (dragged == null) "Drag to turn" else "", Modifier.align(Alignment.BottomCenter).padding(bottom = 6.dp), size = 13, color = Palette.Muted)
  }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun Choices(avatar: Avatar, group: AvatarGroup, onGroup: (AvatarGroup) -> Unit, onChange: (Avatar) -> Unit, modifier: Modifier) {
  Column(modifier, verticalArrangement = Arrangement.spacedBy(12.dp)) {
    FlowRow(Modifier.padding(top = 8.dp), horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
      for (each in AvatarGroup.entries) Pill(each.title, selected = each == group) { onGroup(each) }
    }
    val scroll = remember(group) { androidx.compose.foundation.ScrollState(0) }
    Column(Modifier.weight(1f).fillMaxWidth().verticalScroll(scroll).padding(bottom = 24.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
      // (Facial hair comes last, whatever its place in what is sent.)
      for (part in AvatarPart.all.sortedBy { it == AvatarPart.Beard }) {
        if (part.group != group || !part.matters(avatar)) continue
        Label("${part.title}: ${part.options[avatar[part]]}", Modifier.padding(top = 4.dp), size = 17, weight = FontWeight.Medium)
        FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
          val colours = part.colours
          for (choice in part.options.indices) {
            val chosen = choice == avatar[part]
            if (colours != null) Swatch(colours[choice], part.options[choice], chosen) { onChange(avatar.with(part, choice)) }
            else Tile(avatar, part, choice, chosen) { onChange(avatar.with(part, choice)) }
          }
        }
      }
    }
  }
}

/** Whether choosing this part of [avatar] would change anything. */
private fun AvatarPart.matters(avatar: Avatar) =
    when (this) {
      AvatarPart.GlassesColour -> avatar[AvatarPart.Glasses] in 1..4
      AvatarPart.HatColour -> avatar[AvatarPart.Hat] != 0
      else -> true
    }

@Composable
private fun Swatch(colour: Surface, name: String, chosen: Boolean, onClick: () -> Unit) =
    Box(
        Modifier.size(48.dp).clip(CircleShape).border(if (chosen) 4.dp else 0.dp, if (chosen) Palette.Bulb else Color.Transparent, CircleShape)
            .clickable(onClick = onClick).semantics { contentDescription = name }.padding(if (chosen) 7.dp else 4.dp)
            .clip(CircleShape).background(Color(AvatarColours.argb(colour))).border(1.dp, Color.White.copy(alpha = 0.25f), CircleShape))

/** The avatar as it would be with [choice] for [part]. */
@Composable
private fun Tile(avatar: Avatar, part: AvatarPart, choice: Int, chosen: Boolean, onClick: () -> Unit) =
    Column(
        Modifier.width(104.dp).clip(CardShape).background(if (chosen) Palette.Bulb else Palette.Raised).clickable(onClick = onClick).padding(4.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
      // Nothing worn hides what is being chosen.
      var shown = avatar.with(part, choice)
      if (part == AvatarPart.Hair) shown = shown.with(AvatarPart.Hat, 0)
      if (part.group == AvatarGroup.Eyes) shown = shown.with(AvatarPart.Glasses, 0)
      val (frame, yaw) =
          when (part) {
            AvatarPart.Nose -> AvatarPicture.Frame.Face to -34f
            AvatarPart.Eyes, AvatarPart.EyeGap, AvatarPart.Brows, AvatarPart.Mouth, AvatarPart.Cheeks -> AvatarPicture.Frame.Face to 0f
            AvatarPart.Hair -> AvatarPicture.Frame.Portrait to 38f
            AvatarPart.Top -> AvatarPicture.Frame.Half to 12f
            AvatarPart.Height, AvatarPart.Build -> AvatarPicture.Frame.Whole to 0f
            else -> AvatarPicture.Frame.Portrait to 14f
          }
      AvatarImage(shown, Modifier.fillMaxWidth().aspectRatio(1f).clip(CardShape).background(Palette.Raised2), frame, yaw)
      Label(part.options[choice], Modifier.padding(vertical = 3.dp), size = 14, color = if (chosen) Palette.OnBulb else Palette.Text)
    }

/** A still picture of [avatar]. The last one stays until a new one is drawn. */
@Composable
internal fun AvatarImage(avatar: Avatar, modifier: Modifier, frame: AvatarPicture.Frame = AvatarPicture.Frame.Portrait, yaw: Float = 14f) {
  val pixels = LocalPixels.current
  var picture by remember { mutableStateOf<ImageBitmap?>(null) }
  LaunchedEffect(avatar, frame, yaw) {
    picture = withContext(drawing) { pixels(AvatarPicture.draw(AvatarPicture.figures(AvatarModel(avatar)), SMALL, SMALL, frame, yaw), SMALL, SMALL) }
  }
  Box(modifier) { picture?.let { Image(it, null, Modifier.fillMaxSize(), contentScale = ContentScale.Fit) } }
}

private const val WIDE = 300
private const val HIGH = 380
private const val SMALL = 144
