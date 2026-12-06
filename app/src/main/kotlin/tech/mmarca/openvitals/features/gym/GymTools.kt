package tech.mmarca.openvitals.features.gym

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Calculate
import androidx.compose.material.icons.outlined.FitnessCenter
import androidx.compose.material.icons.outlined.Whatshot
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import kotlin.math.floor
import kotlin.math.roundToInt
import tech.mmarca.openvitals.R
import tech.mmarca.openvitals.ui.components.OpenVitalsCard

/** One warm-up set: [kg] on the bar for [reps]. */
data class WarmupSet(val kg: Double, val reps: Int)

/** Diario Palestra: the three gym-floor calculators. Pure, so the tests can check them. */
object GymTools {

    /** Plates in a usual gym, heaviest first (kg). */
    val PLATES = listOf(25.0, 20.0, 15.0, 10.0, 5.0, 2.5, 1.25)

    /** Epley, the same formula as the progress curve: kg × (1 + reps / 30). One rep is the weight itself. */
    fun oneRepMax(kg: Double, reps: Int): Double = if (reps <= 1) kg else kg * (1 + reps / 30.0)

    /** What a share of the one-rep max weighs, and about how many reps it allows. */
    val PERCENTAGES = listOf(95 to 2, 90 to 4, 85 to 6, 80 to 8, 75 to 10, 70 to 12, 65 to 15, 60 to 18)

    /** Plates for each side of the bar to reach [target]; what is left over cannot be loaded. */
    fun platesPerSide(target: Double, bar: Double = 20.0): Pair<List<Double>, Double> {
        var side = ((target - bar) / 2).coerceAtLeast(0.0)
        val plates = mutableListOf<Double>()
        PLATES.forEach { plate ->
            while (side >= plate - 1e-9) {
                plates += plate
                side -= plate
            }
        }
        return plates to (side * 2).let { if (it < 1e-9) 0.0 else it }
    }

    /** Down to the nearest 2.5 kg, never below the empty bar. */
    fun roundToLoad(kg: Double, bar: Double = 20.0): Double = maxOf(bar, floor(kg / 2.5) * 2.5)

    /** Empty bar for 10, then 40 %, 60 % and 80 % of the working weight for 8, 5 and 3. */
    fun warmup(working: Double, bar: Double = 20.0): List<WarmupSet> {
        if (working <= bar) return listOf(WarmupSet(bar, 10))
        return (listOf(WarmupSet(bar, 10)) + listOf(0.4 to 8, 0.6 to 5, 0.8 to 3).map { (share, reps) ->
            WarmupSet(roundToLoad(working * share, bar), reps)
        }).distinctBy { it.kg }.filter { it.kg < working }
    }
}

private enum class GymTool { ONE_REP_MAX, PLATES, WARMUP }

/** The card with the three calculators; each opens in a dialog. */
@Composable
internal fun GymToolsCard() {
    var open by rememberSaveable { mutableStateOf<GymTool?>(null) }
    OpenVitalsCard(modifier = Modifier.fillMaxWidth()) {
        Row(modifier = Modifier.padding(12.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            listOf(
                Triple(GymTool.ONE_REP_MAX, Icons.Outlined.Calculate, R.string.gym_tool_1rm),
                Triple(GymTool.PLATES, Icons.Outlined.FitnessCenter, R.string.gym_tool_plates),
                Triple(GymTool.WARMUP, Icons.Outlined.Whatshot, R.string.gym_tool_warmup),
            ).forEach { (tool, icon, label) ->
                OutlinedButton(onClick = { open = tool }, modifier = Modifier.weight(1f)) {
                    Column(horizontalAlignment = Alignment.CenterHorizontally) {
                        Icon(icon, contentDescription = null)
                        Text(stringResource(label), style = MaterialTheme.typography.labelMedium, maxLines = 1)
                    }
                }
            }
        }
    }
    when (open) {
        GymTool.ONE_REP_MAX -> OneRepMaxDialog { open = null }
        GymTool.PLATES -> PlatesDialog { open = null }
        GymTool.WARMUP -> WarmupDialog { open = null }
        null -> Unit
    }
}

private fun String.toKg(): Double? = replace(',', '.').toDoubleOrNull()?.takeIf { it > 0 }

@Composable
private fun NumberField(value: String, onValue: (String) -> Unit, label: Int, modifier: Modifier = Modifier) {
    OutlinedTextField(
        value = value,
        onValueChange = { v -> onValue(v.filter { it.isDigit() || it == ',' || it == '.' }) },
        label = { Text(stringResource(label)) },
        singleLine = true,
        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
        modifier = modifier,
    )
}

@Composable
private fun ToolDialog(title: Int, onDismiss: () -> Unit, content: @Composable () -> Unit) {
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(stringResource(title)) },
        text = { Column(verticalArrangement = Arrangement.spacedBy(10.dp)) { content() } },
        confirmButton = { TextButton(onClick = onDismiss) { Text(stringResource(R.string.backup_close)) } },
    )
}

@Composable
private fun ResultLine(left: String, right: String, strong: Boolean = false) {
    Row(modifier = Modifier.fillMaxWidth()) {
        Text(left, style = MaterialTheme.typography.bodyMedium, modifier = Modifier.weight(1f))
        Text(
            right,
            style = if (strong) MaterialTheme.typography.titleMedium else MaterialTheme.typography.bodyMedium,
            fontWeight = if (strong) figureWeight() else null,
        )
    }
}

private fun Double.load(): String = if (this % 1.0 == 0.0) toInt().toString() else diaryDecimal(if ((this * 10) % 1.0 == 0.0) 1 else 2)

@Composable
private fun OneRepMaxDialog(onDismiss: () -> Unit) {
    var kg by remember { mutableStateOf("") }
    var reps by remember { mutableStateOf("") }
    ToolDialog(R.string.gym_tool_1rm_title, onDismiss) {
        Text(stringResource(R.string.gym_tool_1rm_hint), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            NumberField(kg, { kg = it }, R.string.gym_tool_weight, Modifier.weight(1f))
            NumberField(reps, { reps = it.filter(Char::isDigit) }, R.string.gym_tool_reps, Modifier.weight(1f))
        }
        val w = kg.toKg()
        val r = reps.toIntOrNull()?.takeIf { it in 1..30 }
        if (w != null && r != null) {
            val max = GymTools.oneRepMax(w, r)
            ResultLine(stringResource(R.string.gym_tool_1rm_result), "${max.roundToInt()} kg", strong = true)
            GymTools.PERCENTAGES.forEach { (pct, about) ->
                ResultLine(stringResource(R.string.gym_tool_pct_line, pct, about), "${GymTools.roundToLoad(max * pct / 100.0, 0.0).load()} kg")
            }
        }
    }
}

@Composable
private fun PlatesDialog(onDismiss: () -> Unit) {
    var target by remember { mutableStateOf("") }
    var bar by remember { mutableStateOf("20") }
    ToolDialog(R.string.gym_tool_plates_title, onDismiss) {
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            NumberField(target, { target = it }, R.string.gym_tool_target, Modifier.weight(1f))
            NumberField(bar, { bar = it }, R.string.gym_tool_bar, Modifier.weight(1f))
        }
        val t = target.toKg()
        val b = bar.toKg() ?: 20.0
        if (t != null) {
            if (t < b) {
                Text(stringResource(R.string.gym_tool_plates_below_bar), style = MaterialTheme.typography.bodyMedium)
            } else {
                val (plates, left) = GymTools.platesPerSide(t, b)
                Text(stringResource(R.string.gym_tool_plates_side), style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.onSurfaceVariant)
                if (plates.isEmpty()) {
                    Text(stringResource(R.string.gym_tool_plates_none), style = MaterialTheme.typography.bodyMedium)
                } else {
                    plates.groupBy { it }.forEach { (plate, same) -> ResultLine("${plate.load()} kg", "× ${same.size}") }
                }
                if (left > 0) {
                    Text(stringResource(R.string.gym_tool_plates_left, left.load()), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.error)
                }
            }
        }
    }
}

@Composable
private fun WarmupDialog(onDismiss: () -> Unit) {
    var working by remember { mutableStateOf("") }
    ToolDialog(R.string.gym_tool_warmup_title, onDismiss) {
        Text(stringResource(R.string.gym_tool_warmup_hint), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        NumberField(working, { working = it }, R.string.gym_tool_working, Modifier.fillMaxWidth())
        val w = working.toKg()
        if (w != null) {
            GymTools.warmup(w).forEachIndexed { i, set ->
                ResultLine(stringResource(R.string.gym_tool_warmup_set, i + 1), "${set.kg.load()} kg × ${set.reps}")
            }
            ResultLine(stringResource(R.string.gym_tool_warmup_work), "${w.load()} kg", strong = true)
        }
    }
}
