package app.gaslk.feature.home

import androidx.compose.foundation.Image
import app.gaslk.core.designsystem.GasTopBarTitle
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.ViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewModelScope
import app.gaslk.core.data.DashboardRepository
import app.gaslk.core.data.DashboardSource
import app.gaslk.core.designsystem.GasPullToRefresh
import app.gaslk.core.designsystem.OnScreenVisible
import app.gaslk.core.designsystem.SectionCard
import app.gaslk.core.model.GasMeter
import app.gaslk.core.network.SessionExpiredException
import app.gaslk.core.network.UserFacingErrorMapper
import app.gaslk.core.reminders.VerificationPreferencesStore
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.flow.*
import kotlinx.coroutines.Job
import kotlinx.coroutines.launch
import java.time.LocalDate
import java.time.format.DateTimeFormatter
import javax.inject.Inject

sealed interface EquipmentUiState {
    data object Loading : EquipmentUiState
    data class Content(
        val items: List<GasMeter>,
        val accountNumber: String?,
        val address: String?,
        val offline: Boolean,
        val refreshing: Boolean = false,
        val fetchedAtEpochMillis: Long = 0L,
    ) : EquipmentUiState
    data class Error(val message: String) : EquipmentUiState
}

sealed interface EquipmentEffect { data object SessionExpired : EquipmentEffect }

@HiltViewModel
class EquipmentViewModel @Inject constructor(
    private val repository: DashboardRepository,
    private val verificationStore: VerificationPreferencesStore,
) : ViewModel() {
    private val _state = MutableStateFlow<EquipmentUiState>(EquipmentUiState.Loading)
    val state = _state.asStateFlow()
    private val _effects = Channel<EquipmentEffect>(Channel.BUFFERED)
    val effects = _effects.receiveAsFlow()

    private var loadJob: Job? = null

    init { load() }
    fun refresh() = load(forceNetwork = true)

    fun onVisible() {
        val current = _state.value as? EquipmentUiState.Content ?: return
        if (loadJob?.isActive == true) return
        if (current.offline || repository.needsRefresh(current.fetchedAtEpochMillis)) load(forceNetwork = true)
    }

    private fun load(forceNetwork: Boolean = false) {
        loadJob?.cancel()
        loadJob = viewModelScope.launch {
            val shown = _state.value as? EquipmentUiState.Content
            _state.value = shown?.copy(refreshing = true) ?: EquipmentUiState.Loading
            try {
                val loaded = if (forceNetwork) repository.refreshNetwork() else repository.load()
                val snapshot = loaded.snapshot
                val resolvedEquipment = verificationStore.resolvedEquipment(
                    snapshot.profile.accountNumber,
                    snapshot.equipment,
                )
                _state.value = EquipmentUiState.Content(
                    items = MeterPresentationResolver.resolve(
                        meters = snapshot.meters,
                        equipment = resolvedEquipment,
                        readings = snapshot.readings,
                    ),
                    accountNumber = snapshot.profile.accountNumber,
                    address = snapshot.profile.address,
                    offline = loaded.source is DashboardSource.Cache,
                    fetchedAtEpochMillis = snapshot.fetchedAtEpochMillis,
                )
            } catch (error: Throwable) {
                if (error is kotlinx.coroutines.CancellationException) throw error
                if (error is SessionExpiredException) {
                    _effects.send(EquipmentEffect.SessionExpired)
                } else if (shown != null) {
                    _state.value = shown.copy(refreshing = false, offline = true)
                } else {
                    _state.value = EquipmentUiState.Error(
                        UserFacingErrorMapper.message(
                            error = error,
                            fallback = "Не удалось загрузить приборы учёта.",
                            networkFallback = "Нет подключения к сервису и нет сохранённых сведений о приборах учёта.",
                            compatibilityFallback = "Формат сведений о приборах учёта изменился. Требуется обновление приложения.",
                        ),
                    )
                }
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun EquipmentScreen(
    onBack: () -> Unit,
    onSessionEnded: () -> Unit,
    vm: EquipmentViewModel = hiltViewModel(),
) {
    val state by vm.state.collectAsStateWithLifecycle()
    OnScreenVisible(vm::onVisible)

    LaunchedEffect(vm) {
        vm.effects.collectLatest { if (it == EquipmentEffect.SessionExpired) onSessionEnded() }
    }

    Scaffold(
        topBar = {
            TopAppBar(
                title = { GasTopBarTitle("Приборы учёта") },
                navigationIcon = {
                    IconButton(onClick = onBack) {
                        Icon(Icons.Outlined.ArrowBack, contentDescription = "Назад")
                    }
                },
                actions = {
                    IconButton(onClick = vm::refresh) {
                        Icon(Icons.Outlined.Refresh, contentDescription = "Обновить")
                    }
                },
            )
        },
    ) { padding ->
        when (val current = state) {
            EquipmentUiState.Loading -> Box(
                Modifier.fillMaxSize().padding(padding),
                contentAlignment = Alignment.Center,
            ) { CircularProgressIndicator() }

            is EquipmentUiState.Error -> EquipmentError(current.message, vm::refresh, Modifier.padding(padding))
            is EquipmentUiState.Content -> GasPullToRefresh(
                refreshing = current.refreshing,
                onRefresh = vm::refresh,
                modifier = Modifier.fillMaxSize().padding(padding),
            ) { EquipmentContent(current) }
        }
    }
}

@Composable
private fun EquipmentContent(state: EquipmentUiState.Content, modifier: Modifier = Modifier) {
    val formatter = remember { DateTimeFormatter.ofPattern("dd.MM.yyyy") }
    val today = remember { LocalDate.now() }
    val overdue = remember(state.items, today) {
        state.items.count { it.nextVerificationDate?.isBefore(today) == true }
    }
    val dueSoon = remember(state.items, today) {
        state.items.count {
            val date = it.nextVerificationDate
            date != null && !date.isBefore(today) && !date.isAfter(today.plusDays(90))
        }
    }

    BoxWithConstraints(modifier.fillMaxSize()) {
        val wide = maxWidth >= 760.dp
        LazyColumn(
            modifier = Modifier
                .fillMaxHeight()
                .fillMaxWidth(if (wide) 0.88f else 1f)
                .align(Alignment.TopCenter),
            contentPadding = PaddingValues(horizontal = 18.dp, vertical = 16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            if (state.offline) {
                item {
                    Surface(
                        color = MaterialTheme.colorScheme.secondaryContainer,
                        shape = MaterialTheme.shapes.large,
                    ) {
                        Row(
                            Modifier.fillMaxWidth().padding(14.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Icon(Icons.Outlined.CloudOff, contentDescription = null)
                            Spacer(Modifier.width(10.dp))
                            Text(
                                "Показаны сохранённые сведения о приборах текущего объекта.",
                                style = MaterialTheme.typography.bodySmall,
                            )
                        }
                    }
                }
            }

            item {
                SectionCard {
                    Text("Текущий объект", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold)
                    state.address?.takeIf { it.isNotBlank() }?.let {
                        Text(HomePresentationRules.compactAddress(it))
                    }
                    state.accountNumber?.let {
                        Text(
                            HomePresentationRules.maskAccount(it),
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                    HorizontalDivider()
                    Row(Modifier.fillMaxWidth().height(IntrinsicSize.Min), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        SummaryChip("Всего", state.items.size, MaterialTheme.colorScheme.secondaryContainer, Modifier.weight(1f))
                        SummaryChip("Просрочено", overdue, MaterialTheme.colorScheme.errorContainer, Modifier.weight(1f))
                        SummaryChip("До 90 дней", dueSoon, MaterialTheme.colorScheme.tertiaryContainer, Modifier.weight(1f))
                    }
                }
            }

            if (state.items.isEmpty()) {
                item { SectionCard { Text("Для текущего объекта приборы учёта не найдены.") } }
            } else {
                items(
                    items = state.items,
                    key = { meter -> meter.operationKey + "|" + (meter.serialNumber ?: meter.name) },
                ) { meter ->
                    MeterDetailsCard(meter, formatter, today)
                }
            }

            item {
                Text(
                    "Отображаются только приборы выбранного объекта. При смене объекта список, номера счётчиков и сроки поверки загружаются заново для выбранного лицевого счёта.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(horizontal = 4.dp, vertical = 6.dp),
                )
            }
        }
    }
}

@Composable
private fun SummaryChip(label: String, value: Int, color: Color, modifier: Modifier = Modifier) {
    Surface(modifier = modifier.fillMaxHeight(), shape = MaterialTheme.shapes.medium, color = color) {
        Column(Modifier.padding(10.dp)) {
            Text(value.toString(), style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold, maxLines = 1)
            Text(label, style = MaterialTheme.typography.labelSmall, maxLines = 2, overflow = TextOverflow.Ellipsis)
        }
    }
}

@Composable
private fun MeterDetailsCard(
    meter: GasMeter,
    formatter: DateTimeFormatter,
    today: LocalDate,
) = SectionCard {
    val date = meter.nextVerificationDate
    val verificationEnabled = meter.verificationTrackingEnabled
    val overdue = verificationEnabled && date?.isBefore(today) == true
    val dueSoon = verificationEnabled && date != null && !overdue && !date.isAfter(today.plusDays(90))
    val drawable = when (MeterVisualCatalog.resolve(meter.name)) {
        MeterVisualKind.VIZAR -> R.drawable.ic_meter_vizar
        MeterVisualKind.GENERIC -> R.drawable.ic_meter_generic
    }

    Row(verticalAlignment = Alignment.Top) {
        Surface(
            modifier = Modifier.size(64.dp),
            shape = RoundedCornerShape(16.dp),
            color = MaterialTheme.colorScheme.surfaceContainerLow,
        ) {
            Image(
                painter = painterResource(drawable),
                contentDescription = "Прибор учёта ${meter.name}",
                modifier = Modifier.padding(8.dp),
            )
        }
        Spacer(Modifier.width(14.dp))
        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(3.dp)) {
            Text(
                meter.name,
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.SemiBold,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
            )
            Text(
                "№ счётчика",
                style = MaterialTheme.typography.labelMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            Text(
                meter.serialNumber?.takeIf { it.isNotBlank() } ?: "Не указан",
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.SemiBold,
                color = if (meter.serialNumber.isNullOrBlank()) {
                    MaterialTheme.colorScheme.onSurfaceVariant
                } else {
                    MaterialTheme.colorScheme.onSurface
                },
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            // Badge under the text: a third column squeezed the name on narrow screens.
            VerificationBadge(verificationEnabled, overdue, dueSoon, date != null)
        }
    }

    HorizontalDivider()
    meter.lastReading?.let {
        Text("Последние показания: ${formatReading(it)}")
    }
    when {
        !verificationEnabled -> Text(
            "Поверка отключена вручную. Серверная дата не используется для статуса и напоминаний.",
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        date == null -> Text(
            "Дата следующей поверки не указана",
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        overdue -> Text(
            "Поверка просрочена с ${date.format(formatter)}",
            color = MaterialTheme.colorScheme.error,
            fontWeight = FontWeight.SemiBold,
        )
        dueSoon -> Text(
            "Следующая поверка: ${date.format(formatter)}",
            color = MaterialTheme.colorScheme.tertiary,
            fontWeight = FontWeight.SemiBold,
        )
        else -> Text("Следующая поверка: ${date.format(formatter)}")
    }
}

@Composable
private fun VerificationBadge(enabled: Boolean, overdue: Boolean, dueSoon: Boolean, hasDate: Boolean) {
    val label: String
    val container: Color
    val content: Color
    val icon: androidx.compose.ui.graphics.vector.ImageVector
    when {
        !enabled -> {
            label = "Отключена"
            container = MaterialTheme.colorScheme.surfaceContainerHigh
            content = MaterialTheme.colorScheme.onSurfaceVariant
            icon = Icons.Outlined.NotificationsOff
        }
        overdue -> {
            label = "Просрочено"
            container = MaterialTheme.colorScheme.errorContainer
            content = MaterialTheme.colorScheme.onErrorContainer
            icon = Icons.Outlined.ErrorOutline
        }
        dueSoon -> {
            label = "Скоро"
            container = MaterialTheme.colorScheme.tertiaryContainer
            content = MaterialTheme.colorScheme.onTertiaryContainer
            icon = Icons.Outlined.Schedule
        }
        hasDate -> {
            label = "Поверка пройдена"
            container = MaterialTheme.colorScheme.secondaryContainer
            content = MaterialTheme.colorScheme.onSecondaryContainer
            icon = Icons.Outlined.CheckCircle
        }
        else -> {
            label = "Нет даты"
            container = MaterialTheme.colorScheme.surfaceContainerHigh
            content = MaterialTheme.colorScheme.onSurfaceVariant
            icon = Icons.Outlined.HelpOutline
        }
    }
    Surface(shape = MaterialTheme.shapes.extraLarge, color = container) {
        Row(
            modifier = Modifier.padding(horizontal = 9.dp, vertical = 6.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(4.dp),
        ) {
            Icon(icon, contentDescription = null, modifier = Modifier.size(15.dp), tint = content)
            Text(label, style = MaterialTheme.typography.labelSmall, color = content, maxLines = 1)
        }
    }
}

@Composable
private fun EquipmentError(message: String, retry: () -> Unit, modifier: Modifier = Modifier) = Box(
    modifier.fillMaxSize(),
    contentAlignment = Alignment.Center,
) {
    Column(
        Modifier.padding(28.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Icon(
            Icons.Outlined.GasMeter,
            contentDescription = null,
            modifier = Modifier.size(48.dp),
            tint = MaterialTheme.colorScheme.primary,
        )
        Text(message)
        Button(onClick = retry) { Text("Повторить") }
    }
}

private fun formatReading(value: Double): String = java.math.BigDecimal.valueOf(value)
    .setScale(3, java.math.RoundingMode.HALF_UP)
    .stripTrailingZeros()
    .let { if (it.scale() < 0) it.setScale(0) else it }
    .toPlainString()
    .replace('.', ',') + " м³"