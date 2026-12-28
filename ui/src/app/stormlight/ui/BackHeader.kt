package app.stormlight.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp

/** The one back button: goes up a level, to the page this one was opened from. */
@Composable internal fun BackButton(onBack: () -> Unit) = Pill("Back", icon = Icons.AutoMirrored.Filled.ArrowBack, onClick = onBack)

/** The top of every page opened from another: the way back, and where this is. It stays there while the page scrolls. */
@Composable
internal fun BackHeader(title: String, onBack: () -> Unit, beside: @Composable RowScope.() -> Unit = {}) {
  val narrow = LocalNarrow.current
  Row(
      Modifier.fillMaxWidth().padding(if (narrow) 12.dp else 24.dp, if (LocalCompact.current) 8.dp else 16.dp),
      verticalAlignment = Alignment.CenterVertically,
      horizontalArrangement = Arrangement.spacedBy(if (narrow) 12.dp else 16.dp),
  ) {
    BackButton(onBack)
    Label(title, Modifier.weight(1f), size = if (narrow) 20 else 28, weight = FontWeight.Bold, lines = if (narrow) 2 else 1)
    beside()
  }
}

/** A page with a [BackHeader], whose [content] scrolls under it. */
@Composable
internal fun BackPage(
    title: String,
    onBack: () -> Unit,
    spacing: Dp = 8.dp,
    edge: Dp = 32.dp,
    scroll: androidx.compose.foundation.ScrollState = rememberScrollState(),
    beside: @Composable RowScope.() -> Unit = {},
    content: @Composable ColumnScope.() -> Unit,
) {
  Column(Modifier.fillMaxSize()) {
    BackHeader(title, onBack, beside)
    Column(
        Modifier.weight(1f).fillMaxWidth().verticalScroll(scroll).padding(start = edge, top = 4.dp, end = edge, bottom = 28.dp),
        verticalArrangement = Arrangement.spacedBy(spacing),
        content = content,
    )
  }
}
