@file:OptIn(androidx.compose.foundation.layout.ExperimentalLayoutApi::class)

package app.gaslk.feature.home

import androidx.compose.foundation.Canvas
import androidx.compose.ui.unit.sp
import androidx.compose.foundation.text.TextAutoSize
import androidx.compose.foundation.text.BasicText
import app.gaslk.core.designsystem.GasTopBarTitle
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.ArrowBack
import androidx.compose.material.icons.outlined.CloudOff
import androidx.compose.material.icons.outlined.History
import androidx.compose.material.icons.outlined.HomeWork
import androidx.compose.material.icons.outlined.Refresh
import androidx.compose.material.icons.outlined.Speed
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.ViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewModelScope
import app.gaslk.core.data.DashboardRepository
import app.gaslk.core.data.DashboardSource
import app.gaslk.core.designsystem.GasPullToRefresh
import app.gaslk.core.designsystem.OnScreenVisible
import app.gaslk.core.designsystem.LabelValueRow
import app.gaslk.core.designsystem.SectionCard
import app.gaslk.core.model.ConsumptionInsights
import app.gaslk.core.model.ConsumptionInsightsCalculator
import app.gaslk.core.model.DashboardSnapshot
import app.gaslk.core.model.MeterReading
import app.gaslk.core.network.ProfileSection
import app.gaslk.core.network.SessionExpiredException
import app.gaslk.core.network.UserFacingErrorMapper
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.flow.*
import kotlinx.coroutines.Job
import kotlinx.coroutines.launch
import java.time.format.DateTimeFormatter
import java.util.Locale
import javax.inject.Inject

sealed interface AnalyticsUiState {
    data object Loading : AnalyticsUiState
    data class Content(
        val snapshot: DashboardSnapshot,
        val offline: Boolean,
        val refreshing: Boolean = false,
    ) : AnalyticsUiState
    data class Error(val message: String) : AnalyticsUiState
}

sealed interface AnalyticsEffect { data object SessionExpired : AnalyticsEffect }

@HiltViewModel
class AnalyticsViewModel @Inject constructor(
    private val repository: DashboardRepository,
    tariffStore: app.gaslk.core.reminders.TariffStore,
) : ViewModel() {
    private val _state = MutableStateFlow<AnalyticsUiState>(AnalyticsUiState.Loading)
    val state = _state.asStateFlow()
    private val _effects = Channel<AnalyticsEffect>(Channel.BUFFERED)
    val effects = _effects.receiveAsFlow()

    private var loadJob: Job? = null
    val tariffs = tariffStore.periods

    init { load() }
    fun refresh() = load(forceNetwork = true)

    fun onVisible() {
        val current = _state.value as? AnalyticsUiState.Content ?: return
        if (loadJob?.isActive == true) return
        if (current.offline || repository.needsRefresh(current.snapshot.fetchedAtEpochMillis)) load(forceNetwork = true)
    }

    private fun load(forceNetwork: Boolean = false) {
        loadJob?.cancel()
        loadJob = viewModelScope.launch { loadNow(forceNetwork) }
    }

    private suspend fun loadNow(forceNetwork: Boolean) {
        val shown = _state.value as? AnalyticsUiState.Content
        _state.value = shown?.copy(refreshing = true) ?: AnalyticsUiState.Loading
        try {
            // DashboardRepository automatically pins this section to the runtime-selected account.
            val loaded = if (forceNetwork) repository.refreshNetwork(section = ProfileSection.READINGS)
            else repository.load(section = ProfileSection.READINGS)
            _state.value = AnalyticsUiState.Content(loaded.snapshot, loaded.source is DashboardSource.Cache)
        } catch (error: Throwable) {
            if (error is kotlinx.coroutines.CancellationException) throw error
            if (error is SessionExpiredException) {
                _effects.send(AnalyticsEffect.SessionExpired)
            } else if (shown != null) {
                _state.value = shown.copy(refreshing = false, offline = true)
            } else {
                _state.value = AnalyticsUiState.Error(
                    UserFacingErrorMapper.message(
                        error = error,
                        fallback = "Не удалось загрузить аналитику расхода.",
                        networkFallback = "Нет подключения к сервису и нет сохранённой истории для аналитики.",
                        compatibilityFallback = "Формат истории показаний изменился. Требуется обновление приложения.",
                    ),
                )
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun AnalyticsScreen(
    onBack: () -> Unit,
    onSessionEnded: () -> Unit,
    vm: AnalyticsViewModel = hiltViewModel(),
) {
    val state by vm.state.collectAsStateWithLifecycle()
    val tariffs by vm.tariffs.collectAsStateWithLifecycle()
    var range by rememberSaveable { mutableStateOf("12") }
    OnScreenVisible(vm::onVisible)

    LaunchedEffect(vm) {
        vm.effects.collectLatest { if (it == AnalyticsEffect.SessionExpired) onSessionEnded() }
    }

    Scaffold(
        topBar = {
            TopAppBar(
                title = { GasTopBarTitle("Расход газа") },
                navigationIcon = {
                    IconButton(onClick = onBack) { Icon(Icons.Outlined.ArrowBack, contentDescription = "Назад") }
                },
                actions = {
                    IconButton(onClick = vm::refresh) { Icon(Icons.Outlined.Refresh, contentDescription = "Обновить") }
                },
            )
        },
    ) { padding ->
        when (val current = state) {
            AnalyticsUiState.Loading -> Box(
                Modifier.fillMaxSize().padding(padding),
                contentAlignment = Alignment.Center,
            ) {
                CircularProgressIndicator(
                    Modifier.semantics { contentDescription = "Загрузка аналитики расхода" },
                )
            }

            is AnalyticsUiState.Error -> AnalyticsError(current.message, vm::refresh, Modifier.padding(padding))
            is AnalyticsUiState.Content -> GasPullToRefresh(
                refreshing = current.refreshing,
                onRefresh = vm::refresh,
                modifier = Modifier.fillMaxSize().padding(padding),
            ) { AnalyticsContent(current, range, { range = it }, tariffs) }
        }
    }
}

@Composable
private fun AnalyticsContent(
    state: AnalyticsUiState.Content,
    range: String,
    onRange: (String) -> Unit,
    tariffs: List<app.gaslk.core.model.TariffPeriod>,
    modifier: Modifier = Modifier,
) {
    val ordered = remember(state.snapshot.readings) {
        state.snapshot.readings.sortedWith(compareByDescending<MeterReading> { it.date }.thenBy { it.meterName })
    }
    val filtered = remember(ordered, range) {
        when (range) {
            "6" -> ordered.take(6)
            "12" -> ordered.take(12)
            else -> ordered
        }
    }
    val insights = remember(filtered) { ConsumptionInsightsCalculator.calculate(filtered) }

    BoxWithConstraints(modifier.fillMaxSize()) {
        val wide = maxWidth >= 760.dp
        LazyColumn(
            modifier = Modifier
                .fillMaxHeight()
                .fillMaxWidth(if (wide) 0.88f else 1f)
                .align(Alignment.TopCenter),
            contentPadding = PaddingValues(horizontal = 14.dp, vertical = 12.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            if (state.offline) {
                item {
                    Surface(shape = MaterialTheme.shapes.large, color = MaterialTheme.colorScheme.secondaryContainer) {
                        Row(Modifier.fillMaxWidth().padding(14.dp), verticalAlignment = Alignment.CenterVertically) {
                            Icon(Icons.Outlined.CloudOff, contentDescription = null)
                            Spacer(Modifier.width(10.dp))
                            Text("Аналитика построена по последней сохранённой истории.", style = MaterialTheme.typography.bodySmall)
                        }
                    }
                }
            }

            item { AccountScopeCard(state.snapshot) }
            item { RangeSelector(range, onRange) }

            if (insights == null) {
                item {
                    SectionCard {
                        Icon(Icons.Outlined.History, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
                        Text("Недостаточно данных", style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.SemiBold)
                        Text("В истории пока нет периодов с рассчитанным расходом газа.")
                    }
                }
            } else {
                item { SummaryGrid(insights, wide) }
                item { CostCard(filtered, tariffs) }
                item { ConsumptionBars(filtered) }
                item { TrendCard(insights) }
            }

            item {
                SectionCard {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(Icons.Outlined.Speed, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
                        Spacer(Modifier.width(10.dp))
                        Text("Как считается", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold)
                    }
                    Text(
                        "Статистика строится только по полю расхода, уже полученному из истории личного кабинета. Отрицательные значения исключаются. Тариф, стоимость и будущий расход приложение не прогнозирует.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }
        }
    }
}

@Composable
private fun AccountScopeCard(snapshot: DashboardSnapshot) = SectionCard {
    Row(verticalAlignment = Alignment.CenterVertically) {
        Icon(Icons.Outlined.HomeWork, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
        Spacer(Modifier.width(10.dp))
        Column(Modifier.weight(1f)) {
            Text("Объект анализа", style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
            Text(snapshot.profile.address ?: "Текущий объект", fontWeight = FontWeight.SemiBold)
            Text(maskAccount(snapshot.profile.accountNumber), style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
    }
}

@Composable
private fun RangeSelector(range: String, onRange: (String) -> Unit) = SectionCard {
    Text("Период анализа", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold)
    FlowRow(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        listOf("6" to "6 мес.", "12" to "12 мес.", "all" to "Всё").forEach { (key, label) ->
            FilterChip(
                selected = range == key,
                onClick = { onRange(key) },
                label = { Text(label) },
            )
        }
    }
}

@Composable
private fun SummaryGrid(insights: ConsumptionInsights, wide: Boolean) {
    if (wide) {
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            MetricCard("Средний", formatVolume(insights.average), Modifier.weight(1f))
            MetricCard("Последний", insights.latest?.let(::formatVolume) ?: "—", Modifier.weight(1f))
            MetricCard("Максимум", formatVolume(insights.peak), Modifier.weight(1f))
            MetricCard("Всего", formatVolume(insights.total), Modifier.weight(1f))
        }
    } else {
        Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                MetricCard("Средний", formatVolume(insights.average), Modifier.weight(1f))
                MetricCard("Последний", insights.latest?.let(::formatVolume) ?: "—", Modifier.weight(1f))
            }
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                MetricCard("Максимум", formatVolume(insights.peak), Modifier.weight(1f))
                MetricCard("Всего", formatVolume(insights.total), Modifier.weight(1f))
            }
        }
    }
}

@Composable
private fun MetricCard(label: String, value: String, modifier: Modifier = Modifier) {
    Surface(
        modifier = modifier.semantics { contentDescription = "$label: $value" },
        shape = MaterialTheme.shapes.large,
        color = MaterialTheme.colorScheme.surfaceContainer,
    ) {
        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
            Text(label, style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
            BasicText(
                text = value,
                style = MaterialTheme.typography.titleLarge.copy(
                    fontWeight = FontWeight.Bold,
                    color = MaterialTheme.colorScheme.onSurface,
                ),
                maxLines = 1,
                softWrap = false,
                autoSize = TextAutoSize.StepBased(minFontSize = 13.sp, maxFontSize = 22.sp, stepSize = 0.5.sp),
            )
        }
    }
}

@Composable
private fun ConsumptionBars(readings: List<MeterReading>) = SectionCard {
    Text("Динамика по периодам", style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.SemiBold)
    val points = readings.mapNotNull { reading ->
        reading.consumption?.takeIf { it >= 0.0 }?.let { reading to it }
    }.take(12).reversed()
    if (points.isEmpty()) {
        Text("Нет данных для графика")
        return@SectionCard
    }

    val formatter = remember { DateTimeFormatter.ofPattern("MMM yy", Locale("ru", "RU")) }
    val chartDescription = remember(points) {
        points.joinToString(prefix = "График расхода. ", separator = "; ") { (reading, value) ->
            val date = reading.date?.format(formatter) ?: "период без даты"
            "$date — ${formatVolume(value)}"
        }
    }
    val barColor = MaterialTheme.colorScheme.primary
    val guideColor = MaterialTheme.colorScheme.outlineVariant
    Canvas(
        Modifier
            .fillMaxWidth()
            .height(190.dp)
            .padding(top = 8.dp)
            .semantics { contentDescription = chartDescription },
    ) {
        val max = points.maxOf { it.second }.coerceAtLeast(1.0)
        val gap = size.width * 0.025f
        val slot = (size.width - gap * (points.size - 1)) / points.size
        drawLine(
            color = guideColor,
            start = Offset(0f, size.height),
            end = Offset(size.width, size.height),
            strokeWidth = 2f,
            cap = StrokeCap.Round,
        )
        points.forEachIndexed { index, point ->
            val height = (point.second / max * (size.height * .9f)).toFloat().coerceAtLeast(3f)
            val x = index * (slot + gap)
            drawRoundRect(
                color = barColor,
                topLeft = Offset(x, size.height - height),
                size = Size(slot, height),
                cornerRadius = CornerRadius(8f, 8f),
            )
        }
    }

    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
        Text(points.first().first.date?.format(formatter) ?: "Ранее", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        Text("${points.size} периодов", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        Text(points.last().first.date?.format(formatter) ?: "Последнее", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
    }
}

@Composable
private fun TrendCard(insights: ConsumptionInsights) = SectionCard {
    Text("Изменение последнего периода", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold)
    val change = insights.changePercent
    if (change == null) {
        Text("Для сравнения нужны как минимум два ненулевых периода.")
    } else {
        val prefix = when {
            change > 0.05 -> "↑"
            change < -0.05 -> "↓"
            else -> "→"
        }
        Text(
            "$prefix ${formatPercent(change)}",
            modifier = Modifier.semantics {
                contentDescription = "Изменение расхода: ${formatPercent(change)}"
            },
            style = MaterialTheme.typography.headlineMedium,
            fontWeight = FontWeight.Bold,
            color = MaterialTheme.colorScheme.primary,
        )
        insights.previous?.let { previous ->
            Text(
                "Предыдущий период: ${formatVolume(previous)} · последний: ${insights.latest?.let(::formatVolume) ?: "—"}",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
    }
    Text("Периодов в расчёте: ${insights.samples}", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
}

@Composable
private fun AnalyticsError(message: String, retry: () -> Unit, modifier: Modifier = Modifier) = Box(
    modifier.fillMaxSize(),
    contentAlignment = Alignment.Center,
) {
    Column(
        Modifier.padding(28.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Icon(Icons.Outlined.History, contentDescription = null, modifier = Modifier.size(48.dp), tint = MaterialTheme.colorScheme.primary)
        Text(message)
        Button(onClick = retry) { Text("Повторить") }
    }
}

private fun maskAccount(value: String?): String = value?.let {
    if (it.length <= 4) it else "••••••••${it.takeLast(4)}"
} ?: "ЛС не определён"

private fun formatVolume(value: Double): String = String.format(Locale("ru", "RU"), "%.1f м³", value)
private fun formatPercent(value: Double): String = String.format(Locale("ru", "RU"), "%+.1f%%", value)

/** Estimated cost of the selected periods with the user's prices valid on each reading date. */
@Composable
private fun CostCard(readings: List<MeterReading>, tariffs: List<app.gaslk.core.model.TariffPeriod>) = SectionCard {
    Text("Стоимость расхода", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold)
    if (tariffs.isEmpty()) {
        Text(
            "Укажите цену за м³ в Настройках, чтобы видеть стоимость расхода по периодам.",
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        return@SectionCard
    }
    val priced = readings.mapNotNull { r ->
        val volume = r.consumption?.takeIf { it >= 0 } ?: return@mapNotNull null
        val date = r.date ?: return@mapNotNull null
        app.gaslk.core.model.TariffCalculator.cost(tariffs, volume, date)?.let { date to it }
    }
    if (priced.isEmpty()) {
        Text("Нет периодов, для которых задана цена.", style = MaterialTheme.typography.bodySmall)
        return@SectionCard
    }
    val total = priced.fold(java.math.BigDecimal.ZERO) { acc, (_, cost) -> acc + cost }
    val latest = priced.maxByOrNull { it.first }!!
    LabelValueRow("Последний период", app.gaslk.core.model.TariffCalculator.formatRubles(latest.second))
    LabelValueRow("За выбранный срок", app.gaslk.core.model.TariffCalculator.formatRubles(total))
    Text(
        "Оценка по вашей цене за м³, без учёта льгот и перерасчётов ЧМНГ.",
        style = MaterialTheme.typography.bodySmall,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
    )
}
