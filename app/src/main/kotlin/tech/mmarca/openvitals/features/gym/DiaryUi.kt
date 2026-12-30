package tech.mmarca.openvitals.features.gym

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.FilterChip
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.material.icons.filled.ExpandLess
import androidx.compose.material.icons.filled.ExpandMore
import androidx.compose.foundation.border
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.luminance
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.unit.sp
import tech.mmarca.openvitals.ui.components.OpenVitalsCard

/**
 * Diario Palestra: the section title that splits each tab into clear parts, with the
 * section's own actions on the right ("+ New", a period switch).
 */
@Composable
internal fun DiarySectionHeader(
    title: String,
    modifier: Modifier = Modifier,
    action: (@Composable RowScope.() -> Unit)? = null,
) {
    Row(
        modifier = modifier.fillMaxWidth().heightIn(min = 44.dp).padding(top = 16.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(6.dp),
    ) {
        Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(6.dp)) {
            Text(
                text = title.uppercase(),
                style = DiaryType.label,
                color = MaterialTheme.colorScheme.primary,
            )
            Box(
                modifier = Modifier
                    .size(width = 44.dp, height = 3.dp)
                    .clip(CircleShape)
                    .background(MaterialTheme.colorScheme.primary),
            )
        }
        action?.invoke(this)
    }
}

/** The reference's type: monospaced, spaced capitals for labels; heavy, tight figures. */
internal object DiaryType {
    val label = TextStyle(
        fontFamily = FontFamily.Monospace,
        fontWeight = FontWeight.Medium,
        fontSize = 12.sp,
        letterSpacing = 2.5.sp,
    )
    val smallLabel = TextStyle(
        fontFamily = FontFamily.Monospace,
        fontWeight = FontWeight.Medium,
        fontSize = 10.sp,
        letterSpacing = 1.2.sp,
    )
    val figure = TextStyle(fontWeight = FontWeight.ExtraBold, fontSize = 26.sp, letterSpacing = (-0.5).sp)
    val figureSmall = TextStyle(fontWeight = FontWeight.ExtraBold, fontSize = 21.sp, letterSpacing = (-0.5).sp)
    val title = TextStyle(fontWeight = FontWeight.ExtraBold, fontSize = 24.sp, letterSpacing = (-0.6).sp)

}

/** A few headline figures side by side in one card. */
@Composable
internal fun DiaryStatsCard(stats: List<Pair<String, String>>) {
    OpenVitalsCard(modifier = Modifier.fillMaxWidth()) {
        Row(modifier = Modifier.padding(vertical = 16.dp, horizontal = 8.dp)) {
            stats.forEach { (value, label) ->
                Column(modifier = Modifier.weight(1f), horizontalAlignment = Alignment.CenterHorizontally) {
                    Text(value, style = DiaryType.figure)
                    Text(
                        text = label.uppercase(),
                        style = DiaryType.smallLabel,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        textAlign = TextAlign.Center,
                    )
                }
            }
        }
    }
}

/** Two- or three-way switch shown in a section header. */
@Composable
internal fun <T> DiaryChoice(options: List<Pair<T, String>>, selected: T, onSelect: (T) -> Unit) {
    options.forEach { (value, label) ->
        FilterChip(selected = value == selected, onClick = { onSelect(value) }, label = { Text(label) })
    }
}

/** A short muted line, for empty states. */
@Composable
internal fun DiaryNote(text: String, modifier: Modifier = Modifier) {
    OpenVitalsCard(modifier = modifier.fillMaxWidth()) {
        Text(
            text = text,
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.padding(16.dp),
        )
    }
}

/**
 * The lead card of a tab, royal blue with white text, as in the reference: a title, a
 * line under it, up to four headline figures and the tab's main action as an orange pill.
 */
@Composable
internal fun DiaryHeroCard(
    title: String,
    subtitle: String? = null,
    stats: List<Pair<String, String>> = emptyList(),
    action: (@Composable () -> Unit)? = null,
) {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .clip(MaterialTheme.shapes.large)
            .background(
                LocalDiaryAccent.current.let { a ->
                    if (a == DiaryAccent.BLUE.color) {
                        Brush.linearGradient(listOf(DiaryColors.heroStart, DiaryColors.heroEnd))
                    } else {
                        Brush.linearGradient(listOf(a, androidx.compose.ui.graphics.lerp(a, Color.White, 0.18f)))
                    }
                },
            )
            .padding(20.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp),
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Column(modifier = Modifier.weight(1f)) {
                Text(title, style = DiaryType.title, color = DiaryColors.onHero)
                subtitle?.let {
                    Text(it, style = MaterialTheme.typography.bodySmall, color = DiaryColors.onHeroMuted)
                }
            }
            action?.invoke()
        }
        if (stats.isNotEmpty()) {
            Row {
                stats.forEach { (value, label) ->
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = value,
                            style = if (stats.size >= 3) DiaryType.figureSmall else DiaryType.figure,
                            color = DiaryColors.onHero,
                            maxLines = 1,
                            softWrap = false,
                        )
                        Text(label.uppercase(), style = DiaryType.smallLabel, color = DiaryColors.onHeroMuted)
                    }
                }
            }
        }
    }
}

/** The tab's main action: a white pill on the blue lead card. */
@Composable
internal fun DiaryPill(text: String, icon: ImageVector? = null, onClick: () -> Unit) {
    Button(
        onClick = onClick,
        shape = CircleShape,
        colors = ButtonDefaults.buttonColors(containerColor = DiaryColors.pill, contentColor = LocalDiaryAccent.current),
        contentPadding = ButtonDefaults.ContentPadding,
    ) {
        if (icon != null) {
            Icon(icon, contentDescription = null, modifier = Modifier.size(18.dp))
            Spacer(Modifier.width(6.dp))
        }
        Text(text, fontWeight = FontWeight.SemiBold)
    }
}

/**
 * A section header that opens and closes its section, like a drop-down; the choice is kept
 * between visits under [key].
 */
@Composable
internal fun rememberSectionOpen(key: String): androidx.compose.runtime.MutableState<Boolean> {
    val context = androidx.compose.ui.platform.LocalContext.current
    val prefs = remember { context.getSharedPreferences("diario_palestra_prefs", android.content.Context.MODE_PRIVATE) }
    val state = remember { androidx.compose.runtime.mutableStateOf(prefs.getBoolean("open_$key", false)) }
    androidx.compose.runtime.LaunchedEffect(state.value) { prefs.edit().putBoolean("open_$key", state.value).apply() }
    return state
}

@Composable
internal fun DiaryCollapsibleHeader(title: String, open: Boolean, onToggle: () -> Unit) {
    DiarySectionHeader(
        title = title,
        modifier = Modifier.clickable(onClick = onToggle),
        action = {
            androidx.compose.material3.Icon(
                imageVector = if (open) {
                    androidx.compose.material.icons.Icons.Filled.ExpandLess
                } else {
                    androidx.compose.material.icons.Icons.Filled.ExpandMore
                },
                contentDescription = androidx.compose.ui.res.stringResource(
                    if (open) tech.mmarca.openvitals.R.string.section_close else tech.mmarca.openvitals.R.string.section_open,
                ),
                tint = MaterialTheme.colorScheme.primary,
            )
        },
    )
}
