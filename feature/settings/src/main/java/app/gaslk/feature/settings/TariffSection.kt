package app.gaslk.feature.settings

import android.app.DatePickerDialog
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.CalendarMonth
import androidx.compose.material.icons.outlined.CurrencyRuble
import androidx.compose.material.icons.outlined.DeleteOutline
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.ViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import app.gaslk.core.designsystem.SectionCard
import app.gaslk.core.model.TariffCalculator
import app.gaslk.core.model.TariffPeriod
import app.gaslk.core.reminders.TariffStore
import dagger.hilt.android.lifecycle.HiltViewModel
import java.time.LocalDate
import java.time.format.DateTimeFormatter
import javax.inject.Inject

@HiltViewModel
class TariffViewModel @Inject constructor(private val store: TariffStore) : ViewModel() {
    val periods = store.periods

    /** Returns an error text, or null when saved. */
    fun save(priceText: String, from: LocalDate): String? {
        val kopecks = TariffCalculator.parseRubles(priceText) ?: return "Укажите цену в рублях, например 7,90"
        store.put(TariffPeriod(from, kopecks))
        return null
    }

    fun remove(from: LocalDate) = store.remove(from)
}

private val DATE: DateTimeFormatter = DateTimeFormatter.ofPattern("dd.MM.yyyy")

/** Settings card «Цена за кубический метр»: manual price with its start date and history. */
@Composable
fun TariffSection(vm: TariffViewModel = hiltViewModel()) {
    val periods by vm.periods.collectAsStateWithLifecycle()
    val context = LocalContext.current
    val today = remember { LocalDate.now() }
    val current = remember(periods) { TariffCalculator.priceOn(periods, today) }
    var price by rememberSaveable { mutableStateOf("") }
    var fromText by rememberSaveable { mutableStateOf(today.toString()) }
    val from = remember(fromText) { runCatching { LocalDate.parse(fromText) }.getOrDefault(today) }
    var error by remember { mutableStateOf<String?>(null) }

    SectionCard {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Icon(Icons.Outlined.CurrencyRuble, null, tint = MaterialTheme.colorScheme.primary)
            Spacer(Modifier.width(12.dp))
            Column(Modifier.weight(1f)) {
                Text("Цена за кубический метр", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold)
                Text(
                    current?.let { "Сейчас: ${TariffCalculator.formatPrice(it)} с ${it.effectiveFrom.format(DATE)}" }
                        ?: "Не указана — стоимость расхода не считается",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }
        OutlinedTextField(
            value = price,
            onValueChange = { value -> price = value.filter { it.isDigit() || it == ',' || it == '.' }.take(9); error = null },
            modifier = Modifier.fillMaxWidth(),
            singleLine = true,
            label = { Text("Новая цена") },
            placeholder = { Text("Например, 7,90") },
            suffix = { Text("₽ за м³") },
            isError = error != null,
            supportingText = error?.let { { Text(it) } },
            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal, imeAction = ImeAction.Done),
        )
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            OutlinedButton(
                onClick = {
                    DatePickerDialog(context, { _, y, m, d -> fromText = LocalDate.of(y, m + 1, d).toString() },
                        from.year, from.monthValue - 1, from.dayOfMonth).show()
                },
                modifier = Modifier.weight(1f),
            ) {
                Icon(Icons.Outlined.CalendarMonth, null, Modifier.size(18.dp))
                Spacer(Modifier.width(6.dp))
                Text("С ${from.format(DATE)}", maxLines = 1)
            }
            Button(onClick = {
                error = vm.save(price, from)
                if (error == null) price = ""
            }) { Text("Сохранить") }
        }
        if (periods.isNotEmpty()) {
            HorizontalDivider()
            Text("История цен", style = MaterialTheme.typography.labelLarge)
            periods.forEach { period ->
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Column(Modifier.weight(1f)) {
                        Text(TariffCalculator.formatPrice(period), fontWeight = FontWeight.SemiBold)
                        Text("с ${period.effectiveFrom.format(DATE)}", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                    IconButton(onClick = { vm.remove(period.effectiveFrom) }) {
                        Icon(Icons.Outlined.DeleteOutline, "Удалить цену с ${period.effectiveFrom.format(DATE)}")
                    }
                }
            }
        }
        Text(
            "Цена нужна, чтобы при передаче показаний сразу видеть стоимость расхода: 10 м³ × 7,90 ₽ = 79,00 ₽. Старые показания считаются по цене, действовавшей на их дату. Это ваша оценка, а не начисление ЧМНГ.",
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
    }
}
