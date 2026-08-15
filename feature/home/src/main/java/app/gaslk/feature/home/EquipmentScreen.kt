package app.gaslk.feature.home

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.ViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewModelScope
import app.gaslk.core.data.DashboardRepository
import app.gaslk.core.data.DashboardSource
import app.gaslk.core.designsystem.SectionCard
import app.gaslk.core.model.*
import app.gaslk.core.network.AuthGateway
import app.gaslk.core.network.SessionExpiredException
import app.gaslk.core.network.UserFacingErrorMapper
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.flow.*
import kotlinx.coroutines.launch
import java.time.LocalDate
import java.time.format.DateTimeFormatter
import javax.inject.Inject

sealed interface EquipmentUiState {
    data object Loading : EquipmentUiState
    data class Content(val items: List<GasEquipment>, val offline: Boolean) : EquipmentUiState
    data class Error(val message: String) : EquipmentUiState
}

sealed interface EquipmentEffect { data object SessionExpired : EquipmentEffect }

@HiltViewModel
class EquipmentViewModel @Inject constructor(
    private val repository: DashboardRepository,
    private val authGateway: AuthGateway,
) : ViewModel() {
    private val _state = MutableStateFlow<EquipmentUiState>(EquipmentUiState.Loading)
    val state = _state.asStateFlow()
    private val _effects = Channel<EquipmentEffect>(Channel.BUFFERED)
    val effects = _effects.receiveAsFlow()

    init { load() }
    fun refresh() = load(forceNetwork = true)

    private fun load(forceNetwork: Boolean = false) {
        viewModelScope.launch {
            _state.value = EquipmentUiState.Loading
            try {
                val loaded = if (forceNetwork) repository.refreshNetwork() else repository.load()
                _state.value = EquipmentUiState.Content(
                    items = loaded.snapshot.equipment,
                    offline = loaded.source is DashboardSource.Cache,
                )
            } catch (error: Throwable) {
                if (error is kotlinx.coroutines.CancellationException) throw error
                if (error is SessionExpiredException) {
                    authGateway.clearLocalSession()
                    _effects.send(EquipmentEffect.SessionExpired)
                } else {
                    _state.value = EquipmentUiState.Error(
                        UserFacingErrorMapper.message(
                            error = error,
                            fallback = "Не удалось загрузить сведения об оборудовании.",
                            networkFallback = "Нет подключения к сервису и нет сохранённых сведений об оборудовании.",
                            compatibilityFallback = "Формат сведений об оборудовании изменился. Требуется обновление приложения.",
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

    LaunchedEffect(vm) {
        vm.effects.collectLatest { if (it == EquipmentEffect.SessionExpired) onSessionEnded() }
    }

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text("Оборудование") },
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
            EquipmentUiState.Loading -> Box(
                Modifier.fillMaxSize().padding(padding),
                contentAlignment = Alignment.Center,
            ) { CircularProgressIndicator() }

            is EquipmentUiState.Error -> EquipmentError(current.message, vm::refresh, Modifier.padding(padding))
            is EquipmentUiState.Content -> EquipmentContent(current, Modifier.padding(padding))
        }
    }
}

@Composable
private fun EquipmentContent(state: EquipmentUiState.Content, modifier: Modifier = Modifier) {
    val formatter = remember { DateTimeFormatter.ofPattern("dd.MM.yyyy") }
    val today = remember { LocalDate.now() }
    val summary = remember(state.items, today) { EquipmentVerificationCalculator.summarize(state.items, today) }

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
                    Surface(color = MaterialTheme.colorScheme.secondaryContainer, shape = MaterialTheme.shapes.large) {
                        Row(Modifier.fillMaxWidth().padding(14.dp), verticalAlignment = Alignment.CenterVertically) {
                            Icon(Icons.Outlined.CloudOff, contentDescription = null)
                            Spacer(Modifier.width(10.dp))
                            Text("Показаны сохранённые сведения об оборудовании.", style = MaterialTheme.typography.bodySmall)
                        }
                    }
                }
            }

            item { EquipmentSummary(summary, formatter, wide) }

            if (state.items.isEmpty()) {
                item { SectionCard { Text("Сервис пока не вернул сведения об установленном оборудовании.") } }
            } else {
                items(state.items, key = { "${it.name}-${it.type}-${it.verificationDate}" }) { item ->
                    EquipmentCard(item, formatter, today)
                }
            }

            item {
                Text(
                    "Статус поверки рассчитывается только по дате, которую вернул личный кабинет. Если дата отсутствует, приложение не пытается её угадывать.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(horizontal = 4.dp, vertical = 6.dp),
                )
            }
        }
    }
}

@Composable
private fun EquipmentSummary(
    summary: EquipmentVerificationSummary,
    formatter: DateTimeFormatter,
    wide: Boolean,
) = SectionCard {
    Row(verticalAlignment = Alignment.CenterVertically) {
        Icon(Icons.Outlined.Build, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
        Spacer(Modifier.width(10.dp))
        Column(Modifier.weight(1f)) {
            Text("Состояние оборудования", style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.SemiBold)
            Text("Установлено: ${summary.total}", color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
        summary.nextVerification?.let {
            Column(horizontalAlignment = Alignment.End) {
                Text("Ближайшая поверка", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                Text(it.format(formatter), fontWeight = FontWeight.SemiBold)
            }
        }
    }

    HorizontalDivider()

    if (wide) {
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            StatusStat("Просрочено", summary.overdue, VerificationStatus.OVERDUE, Modifier.weight(1f))
            StatusStat("До 90 дней", summary.dueSoon, VerificationStatus.DUE_SOON, Modifier.weight(1f))
            StatusStat("В норме", summary.valid, VerificationStatus.VALID, Modifier.weight(1f))
            StatusStat("Без даты", summary.unknown, VerificationStatus.UNKNOWN, Modifier.weight(1f))
        }
    } else {
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            StatusStat("Просрочено", summary.overdue, VerificationStatus.OVERDUE, Modifier.weight(1f))
            StatusStat("До 90 дней", summary.dueSoon, VerificationStatus.DUE_SOON, Modifier.weight(1f))
        }
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            StatusStat("В норме", summary.valid, VerificationStatus.VALID, Modifier.weight(1f))
            StatusStat("Без даты", summary.unknown, VerificationStatus.UNKNOWN, Modifier.weight(1f))
        }
    }
}

@Composable
private fun StatusStat(label: String, value: Int, status: VerificationStatus, modifier: Modifier = Modifier) {
    val container = when (status) {
        VerificationStatus.OVERDUE -> MaterialTheme.colorScheme.errorContainer
        VerificationStatus.DUE_SOON -> MaterialTheme.colorScheme.tertiaryContainer
        VerificationStatus.VALID -> MaterialTheme.colorScheme.secondaryContainer
        VerificationStatus.UNKNOWN -> MaterialTheme.colorScheme.surfaceContainerHighest
    }
    val content = when (status) {
        VerificationStatus.OVERDUE -> MaterialTheme.colorScheme.onErrorContainer
        VerificationStatus.DUE_SOON -> MaterialTheme.colorScheme.onTertiaryContainer
        VerificationStatus.VALID -> MaterialTheme.colorScheme.onSecondaryContainer
        VerificationStatus.UNKNOWN -> MaterialTheme.colorScheme.onSurfaceVariant
    }
    Surface(modifier = modifier, shape = MaterialTheme.shapes.medium, color = container) {
        Column(Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(2.dp)) {
            Text(value.toString(), style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold, color = content)
            Text(label, style = MaterialTheme.typography.labelSmall, color = content)
        }
    }
}

@Composable
private fun EquipmentCard(item: GasEquipment, formatter: DateTimeFormatter, today: LocalDate) = SectionCard {
    val status = EquipmentVerificationCalculator.status(item.verificationDate, today)
    Row(verticalAlignment = Alignment.Top) {
        Icon(Icons.Outlined.GasMeter, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
        Spacer(Modifier.width(12.dp))
        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(4.dp)) {
            Text(item.name, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold)
            item.type?.takeIf { it.isNotBlank() }?.let {
                Text(it, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
        }
        VerificationBadge(status)
    }

    HorizontalDivider()
    when (status) {
        VerificationStatus.UNKNOWN -> Text("Дата поверки не указана", style = MaterialTheme.typography.bodyMedium)
        VerificationStatus.OVERDUE -> Text(
            "Срок поверки: ${item.verificationDate?.format(formatter)}",
            color = MaterialTheme.colorScheme.error,
            fontWeight = FontWeight.SemiBold,
        )
        VerificationStatus.DUE_SOON -> Text(
            "Поверка требуется до ${item.verificationDate?.format(formatter)}",
            color = MaterialTheme.colorScheme.tertiary,
            fontWeight = FontWeight.Medium,
        )
        VerificationStatus.VALID -> Text("Следующая поверка: ${item.verificationDate?.format(formatter)}")
    }
}

@Composable
private fun VerificationBadge(status: VerificationStatus) {
    val label = when (status) {
        VerificationStatus.UNKNOWN -> "Без даты"
        VerificationStatus.OVERDUE -> "Просрочено"
        VerificationStatus.DUE_SOON -> "Скоро"
        VerificationStatus.VALID -> "В норме"
    }
    val container = when (status) {
        VerificationStatus.OVERDUE -> MaterialTheme.colorScheme.errorContainer
        VerificationStatus.DUE_SOON -> MaterialTheme.colorScheme.tertiaryContainer
        VerificationStatus.VALID -> MaterialTheme.colorScheme.secondaryContainer
        VerificationStatus.UNKNOWN -> MaterialTheme.colorScheme.surfaceContainerHighest
    }
    Surface(shape = MaterialTheme.shapes.extraLarge, color = container) {
        Text(label, modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp), style = MaterialTheme.typography.labelMedium)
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
        Icon(Icons.Outlined.BuildCircle, contentDescription = null, modifier = Modifier.size(48.dp), tint = MaterialTheme.colorScheme.primary)
        Text(message)
        Button(onClick = retry) { Text("Повторить") }
    }
}
