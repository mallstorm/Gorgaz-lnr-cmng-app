@file:OptIn(androidx.compose.foundation.layout.ExperimentalLayoutApi::class)

package app.gaslk.feature.readings

import androidx.compose.foundation.Canvas
import app.gaslk.core.designsystem.GasTopBarTitle
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import app.gaslk.core.designsystem.GasPullToRefresh
import app.gaslk.core.designsystem.OnScreenVisible
import app.gaslk.core.designsystem.SectionCard
import app.gaslk.core.model.*
import kotlinx.coroutines.flow.collectLatest
import java.time.format.DateTimeFormatter
import java.util.Locale

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ReadingsScreen(
    onSessionEnded: () -> Unit,
    vm: ReadingsViewModel = hiltViewModel(),
) {
    val state by vm.state.collectAsStateWithLifecycle()
    val tariffs by vm.tariffs.collectAsStateWithLifecycle()
    val snackbar = remember { SnackbarHostState() }
    var tab by rememberSaveable { mutableIntStateOf(0) }

    OnScreenVisible(vm::onVisible)

    LaunchedEffect(vm) {
        vm.effects.collectLatest {
            when (it) {
                is ReadingsEffect.Message -> snackbar.showSnackbar(it.text)
                ReadingsEffect.SessionExpired -> onSessionEnded()
            }
        }
    }

    Scaffold(
        snackbarHost = { SnackbarHost(snackbar) },
        topBar = {
            TopAppBar(
                title = { GasTopBarTitle("Показания") },
                actions = {
                    IconButton(onClick = vm::retry) {
                        Icon(Icons.Outlined.Refresh, contentDescription = "Обновить показания")
                    }
                },
            )
        },
    ) { padding ->
        Column(Modifier.fillMaxSize().padding(padding)) {
            PrimaryTabRow(selectedTabIndex = tab) {
                Tab(selected = tab == 0, onClick = { tab = 0 }, text = { Text("Передать", maxLines = 1) }, icon = { Icon(Icons.Outlined.Speed, null) })
                Tab(selected = tab == 1, onClick = { tab = 1 }, text = { Text("История", maxLines = 1) }, icon = { Icon(Icons.Outlined.History, null) })
            }
            when (val s = state) {
                ReadingsUiState.Loading -> Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                    CircularProgressIndicator(
                        Modifier.semantics { contentDescription = "Загрузка показаний" },
                    )
                }
                is ReadingsUiState.Error -> ErrorPane(s.message, vm::retry)
                is ReadingsUiState.Content -> Column(Modifier.fillMaxSize()) {
                    if (s.syncing) {
                        Surface(color = MaterialTheme.colorScheme.secondaryContainer) {
                            Row(Modifier.fillMaxWidth().padding(12.dp), verticalAlignment = Alignment.CenterVertically) {
                                CircularProgressIndicator(Modifier.size(18.dp), strokeWidth = 2.dp)
                                Spacer(Modifier.width(10.dp))
                                Text("Получаем актуальные показания из личного кабинета…", style = MaterialTheme.typography.bodySmall)
                            }
                        }
                    } else if (s.offline) {
                        Surface(color = MaterialTheme.colorScheme.secondaryContainer) {
                            Row(Modifier.fillMaxWidth().padding(12.dp), verticalAlignment = Alignment.CenterVertically) {
                                Icon(Icons.Outlined.CloudOff, contentDescription = null)
                                Spacer(Modifier.width(8.dp))
                                Text("Показаны сохранённые данные. Передача показаний доступна после обновления из сети — потяните вниз.", style = MaterialTheme.typography.bodySmall)
                            }
                        }
                    }
                    if (s.requiresRefreshBeforeSubmit) {
                        Surface(color = MaterialTheme.colorScheme.errorContainer) {
                            Row(Modifier.fillMaxWidth().padding(12.dp), verticalAlignment = Alignment.CenterVertically) {
                                Icon(Icons.Outlined.WarningAmber, contentDescription = null, tint = MaterialTheme.colorScheme.onErrorContainer)
                                Spacer(Modifier.width(8.dp))
                                Column(Modifier.weight(1f)) {
                                    Text("Результат прошлой отправки нужно проверить", fontWeight = FontWeight.SemiBold, color = MaterialTheme.colorScheme.onErrorContainer)
                                    Text("Повторная передача заблокирована до обновления истории, чтобы не отправить одно значение дважды.", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onErrorContainer)
                                }
                                TextButton(onClick = vm::retry) { Text("Обновить") }
                            }
                        }
                    }
                    AccountScopeStrip(s.dashboard)
                    GasPullToRefresh(
                        refreshing = s.syncing,
                        onRefresh = vm::retry,
                        modifier = Modifier.weight(1f),
                    ) { if (tab == 0) SubmitPane(s, vm, tariffs) else HistoryPane(s.dashboard, tariffs) }
                }
            }
        }
    }

    val content = state as? ReadingsUiState.Content
    content?.pendingConfirmation?.let { request ->
        AlertDialog(
            onDismissRequest = vm::dismissConfirmation,
            icon = { Icon(Icons.Outlined.FactCheck, contentDescription = null) },
            title = { Text("Подтвердите показания") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    request.previousValue?.let { Text("Предыдущие: ${formatReading(it)}") }
                    Text("Новые: ${formatReading(request.newValue)}", fontWeight = FontWeight.SemiBold)
                    request.previousValue?.let { previous ->
                        val volume = ReadingInput.difference(request.newValue, previous)
                        Text("Расход: ${formatReading(volume)}")
                        costText(tariffs, volume, java.time.LocalDate.now())?.let { Text(it, fontWeight = FontWeight.SemiBold) }
                    }
                    Text("После подтверждения данные будут отправлены в личный кабинет.", style = MaterialTheme.typography.bodySmall)
                }
            },
            confirmButton = { Button(onClick = vm::confirmSubmit) { Text("Передать") } },
            dismissButton = { TextButton(onClick = vm::dismissConfirmation) { Text("Отмена") } },
        )
    }
}

@Composable
private fun AccountScopeStrip(data: DashboardSnapshot) {
    Surface(color = MaterialTheme.colorScheme.surfaceContainerLow) {
        Column(
            Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 12.dp),
            verticalArrangement = Arrangement.spacedBy(7.dp),
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(
                    Icons.Outlined.HomeWork,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.primary,
                )
                Spacer(Modifier.width(10.dp))
                Column(Modifier.weight(1f)) {
                    Text(
                        data.profile.fullName ?: "Абонент",
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.SemiBold,
                    )
                    Text(
                        data.profile.address ?: "Адрес объекта не указан",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }
            FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                SuggestionChip(
                    onClick = {},
                    enabled = false,
                    label = { Text(maskAccount(data.profile.accountNumber)) },
                    icon = { Icon(Icons.Outlined.Badge, contentDescription = null, Modifier.size(16.dp)) },
                )
                SuggestionChip(
                    onClick = {},
                    enabled = false,
                    label = { Text("Приборов: ${data.meters.size}") },
                    icon = { Icon(Icons.Outlined.GasMeter, contentDescription = null, Modifier.size(16.dp)) },
                )
            }
        }
    }
}

@Composable
private fun SubmitPane(state: ReadingsUiState.Content, vm: ReadingsViewModel, tariffs: List<TariffPeriod>) {
    val meter = state.dashboard.meters.firstOrNull { it.operationKey == state.selectedMeterKey }
    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(horizontal = 14.dp, vertical = 12.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        if (state.dashboard.meters.size > 1) {
            item {
                SectionCard {
                    Text(
                        "Приборы учёта · ${state.dashboard.meters.size}",
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.SemiBold,
                    )
                    Text(
                        "Выберите прибор для передачи показаний. Каждый счётчик относится только к текущему объекту.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    state.dashboard.meters.forEach { item ->
                        MeterChoice(
                            meter = item,
                            selected = item.operationKey == state.selectedMeterKey,
                            onClick = { vm.selectMeter(item.operationKey) },
                        )
                    }
                }
            }
        }
        if (meter == null) {
            item { SectionCard { Text("Счётчик не найден в данных личного кабинета.") } }
        } else {
            item { MeterSummary(meter) }
            item {
                SectionCard {
                    Text("Новые показания", style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.SemiBold)
                    OutlinedTextField(
                        value = state.draft,
                        onValueChange = vm::updateDraft,
                        modifier = Modifier.fillMaxWidth(),
                        label = { Text("Показание счётчика") },
                        suffix = { Text("м³") },
                        singleLine = true,
                        isError = state.validationError != null,
                        supportingText = state.validationError?.let { message -> { Text(message) } },
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                    )
                    val typed = ReadingInput.parse(state.draft)
                    val lastReading = meter.lastReading
                    if (typed != null && lastReading != null && typed >= lastReading) {
                        val volume = ReadingInput.difference(typed, lastReading)
                        Text("Расход: ${formatReading(volume)}", color = MaterialTheme.colorScheme.primary, fontWeight = FontWeight.Medium)
                        costText(tariffs, volume, java.time.LocalDate.now())?.let {
                            Text(it, color = MaterialTheme.colorScheme.primary, fontWeight = FontWeight.SemiBold)
                        }
                    }
                    if (tariffs.isEmpty()) {
                        Text(
                            "Чтобы видеть стоимость расхода, укажите цену за м³: Ещё → Настройки.",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                    Button(
                        onClick = vm::requestSubmit,
                        enabled = !state.submitting && !state.offline && !state.syncing && !state.requiresRefreshBeforeSubmit,
                        modifier = Modifier.fillMaxWidth().heightIn(min = 52.dp),
                    ) {
                        if (state.submitting) {
                            CircularProgressIndicator(
                                Modifier.size(20.dp).semantics { contentDescription = "Передача показаний" },
                                strokeWidth = 2.dp,
                            )
                        } else {
                            Icon(Icons.Outlined.Send, contentDescription = null)
                            Spacer(Modifier.width(8.dp))
                            Text(if (state.requiresRefreshBeforeSubmit) "Сначала обновите данные" else "Передать показания", maxLines = 1, overflow = androidx.compose.ui.text.style.TextOverflow.Ellipsis)
                        }
                    }
                }
            }
            item {
                Surface(shape = RoundedCornerShape(22.dp), color = MaterialTheme.colorScheme.secondaryContainer.copy(alpha = .55f)) {
                    Row(Modifier.padding(16.dp), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                        Icon(Icons.Outlined.CalendarMonth, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
                        Column {
                            Text("Период передачи", fontWeight = FontWeight.SemiBold)
                            Text("Сервис рекомендует передавать показания с 15-го по 25-е число месяца.", style = MaterialTheme.typography.bodySmall)
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun MeterChoice(
    meter: GasMeter,
    selected: Boolean,
    onClick: () -> Unit,
) {
    Surface(
        onClick = onClick,
        shape = MaterialTheme.shapes.large,
        color = if (selected) {
            MaterialTheme.colorScheme.secondaryContainer
        } else {
            MaterialTheme.colorScheme.surfaceContainer
        },
        border = if (selected) {
            androidx.compose.foundation.BorderStroke(1.dp, MaterialTheme.colorScheme.primary)
        } else {
            null
        },
    ) {
        Row(
            Modifier.fillMaxWidth().padding(13.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(11.dp),
        ) {
            Icon(
                Icons.Outlined.GasMeter,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.primary,
            )
            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                Text(meter.name, fontWeight = FontWeight.SemiBold)
                Text(
                    listOfNotNull(
                        meter.serialNumber?.let { "№ $it" },
                        meter.lastReading?.let { "Последние: ${formatReading(it)}" },
                    ).joinToString(" · ").ifBlank { "Данные прибора уточняются" },
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
            if (selected) {
                Icon(
                    Icons.Outlined.CheckCircle,
                    contentDescription = "Выбранный прибор",
                    tint = MaterialTheme.colorScheme.primary,
                )
            }
        }
    }
}

@Composable
private fun MeterSummary(meter: GasMeter) = SectionCard {
    Row(verticalAlignment = Alignment.CenterVertically) {
        Icon(Icons.Outlined.Speed, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
        Spacer(Modifier.width(10.dp))
        Column {
            Text(meter.name, style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.SemiBold, maxLines = 2, overflow = androidx.compose.ui.text.style.TextOverflow.Ellipsis)
            meter.serialNumber?.let { Text("№ $it", color = MaterialTheme.colorScheme.onSurfaceVariant) }
        }
    }
    HorizontalDivider()
    Text("Последние показания", style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.onSurfaceVariant)
    Text(meter.lastReading?.let(::formatReading) ?: "—", style = MaterialTheme.typography.headlineMedium, fontWeight = FontWeight.Bold, maxLines = 1)
    meter.nextVerificationDate?.let { Text("Следующая поверка: ${it.format(DateTimeFormatter.ofPattern("dd.MM.yyyy"))}") }
}

@Composable
private fun HistoryPane(data: DashboardSnapshot, tariffs: List<TariffPeriod>) {
    var range by rememberSaveable { mutableStateOf("12") }
    val ordered = data.readings.sortedByDescending { it.date }
    val filtered = when (range) { "6" -> ordered.take(6); "12" -> ordered.take(12); else -> ordered }
    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(horizontal = 14.dp, vertical = 12.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        item {
            SectionCard {
                Text("Период", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold)
                FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    listOf("6" to "6 мес.", "12" to "12 мес.", "all" to "Всё").forEach { (key,label) ->
                        FilterChip(selected = range == key, onClick = { range = key }, label = { Text(label) })
                    }
                }
            }
        }
        if (filtered.any { it.consumption != null }) item { ConsumptionChart(filtered) }
        if (filtered.isEmpty()) item { SectionCard { Text("История показаний пока отсутствует.") } }
        // Index-qualified keys: the cabinet may print two identical rows (same meter, date, value),
        // and duplicate LazyColumn keys crash the screen.
        else itemsIndexed(filtered, key = { index, it -> "$index-${it.meterName}-${it.date}-${it.value}" }) { _, reading -> ReadingCard(reading, tariffs) }
    }
}

@Composable
private fun ConsumptionChart(readings: List<MeterReading>) = SectionCard {
    Text("Расход газа", style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.SemiBold)
    val values = readings.mapNotNull { it.consumption?.takeIf { v -> v >= 0 } }.take(12).reversed()
    if (values.isEmpty()) {
        Text("Недостаточно данных для графика")
    } else {
        val bar = MaterialTheme.colorScheme.primary
        val guide = MaterialTheme.colorScheme.outlineVariant
        val description = remember(values) {
            values.joinToString(prefix = "График расхода газа. ", separator = "; ") { formatReading(it) }
        }
        Canvas(
            Modifier
                .fillMaxWidth()
                .height(160.dp)
                .padding(top = 8.dp)
                .semantics { contentDescription = description },
        ) {
            val max = values.maxOrNull()?.coerceAtLeast(1.0) ?: 1.0
            val gap = size.width * 0.03f
            val slot = (size.width - gap * (values.size - 1)) / values.size
            drawLine(guide, Offset(0f, size.height), Offset(size.width, size.height), strokeWidth = 2f, cap = StrokeCap.Round)
            values.forEachIndexed { index, value ->
                val h = (value / max * (size.height * .9f)).toFloat()
                val x = index * (slot + gap)
                drawRoundRect(bar, Offset(x, size.height - h), Size(slot, h), cornerRadius = androidx.compose.ui.geometry.CornerRadius(8f, 8f))
            }
        }
        Text("Последние ${values.size} периодов", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
    }
}

@Composable
private fun ReadingCard(reading: MeterReading, tariffs: List<TariffPeriod>) = SectionCard {
    Row(verticalAlignment = Alignment.CenterVertically) {
        Column(Modifier.weight(1f)) {
            Text(reading.date?.format(DateTimeFormatter.ofPattern("d MMMM yyyy", RU)) ?: "Дата не указана", fontWeight = FontWeight.SemiBold)
            Text(reading.meterName, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
        reading.status?.takeIf { it.isNotBlank() }?.let { status ->
            Surface(shape = MaterialTheme.shapes.extraLarge, color = MaterialTheme.colorScheme.secondaryContainer) {
                Text(status.take(22), modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp), style = MaterialTheme.typography.labelMedium, maxLines = 1, overflow = androidx.compose.ui.text.style.TextOverflow.Ellipsis)
            }
        }
    }
    Text(reading.value?.let(::formatReading) ?: "—", style = MaterialTheme.typography.headlineSmall, fontWeight = FontWeight.Bold)
    reading.consumption?.let { volume ->
        val cost = reading.date?.let { date -> costText(tariffs, volume, date) }
        Text(
            "Расход +${formatReading(volume)}" + (cost?.let { " · $it" } ?: ""),
            color = MaterialTheme.colorScheme.primary,
        )
    }
    reading.source?.takeIf { it.isNotBlank() }?.let { Text("Источник: $it", style = MaterialTheme.typography.bodySmall) }
}

@Composable
private fun ErrorPane(message: String, retry: () -> Unit) = Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
    Column(Modifier.padding(28.dp), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(12.dp)) {
        Icon(Icons.Outlined.CloudOff, contentDescription = null, modifier = Modifier.size(44.dp), tint = MaterialTheme.colorScheme.primary)
        Text(message)
        Button(onClick = retry) { Text("Повторить") }
    }
}

private fun maskAccount(value: String?): String = value?.let {
    if (it.length <= 4) it else "••••••••${it.takeLast(4)}"
} ?: "ЛС не определён"

private val RU = Locale("ru", "RU")

private fun formatReading(value: Double): String = "${ReadingInput.format(value)} м³"

/** "79,00 ₽ (7,90 ₽/м³)" for the price valid on [date], or null without a price. */
private fun costText(tariffs: List<TariffPeriod>, volume: Double, date: java.time.LocalDate): String? {
    if (volume < 0) return null
    val tariff = TariffCalculator.priceOn(tariffs, date) ?: return null
    return "≈ ${TariffCalculator.formatRubles(TariffCalculator.cost(volume, tariff))} (${TariffCalculator.formatPrice(tariff)})"
}
