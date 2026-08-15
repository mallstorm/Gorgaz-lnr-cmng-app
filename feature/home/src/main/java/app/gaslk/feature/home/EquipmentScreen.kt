package app.gaslk.feature.home

import androidx.compose.foundation.Image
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
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.ViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewModelScope
import app.gaslk.core.data.DashboardRepository
import app.gaslk.core.data.DashboardSource
import app.gaslk.core.designsystem.SectionCard
import app.gaslk.core.model.GasMeter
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
    data class Content(
        val items: List<GasMeter>,
        val accountNumber: String?,
        val address: String?,
        val offline: Boolean,
    ) : EquipmentUiState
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
                val snapshot = loaded.snapshot
                _state.value = EquipmentUiState.Content(
                    items = MeterPresentationResolver.resolve(
                        meters = snapshot.meters,
                        equipment = snapshot.equipment,
                        readings = snapshot.readings,
                    ),
                    accountNumber = snapshot.profile.accountNumber,
                    address = snapshot.profile.address,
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

    LaunchedEffect(vm) {
        vm.effects.collectLatest { if (it == EquipmentEffect.SessionExpired) onSessionEnded() }
    }

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text("Приборы учёта") },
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
                    Surface(color = MaterialTheme.colorScheme.secondaryContainer, shape = MaterialTheme.shapes.large) {
                        Row(Modifier.fillMaxWidth().padding(14.dp), verticalAlignment = Alignment.CenterVertically) {
                            Icon(Icons.Outlined.CloudOff, contentDescription = null)
                            Spacer(Modifier.width(10.dp))
                            Text("Показаны сохранённые сведения о приборах текущего объекта.", style = MaterialTheme.typography.bodySmall)
                        }
                    }
                }
            }

            item {
                SectionCard {
                    Text("Текущий объект", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold)
                    state.address?.takeIf { it.isNotBlank() }?.let { Text(it) }
                    state.accountNumber?.let { Text(maskAccount(it), color = MaterialTheme.colorScheme.onSurfaceVariant) }
                    HorizontalDivider()
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                        SummaryChip("Всего", state.items.size, MaterialTheme.colorScheme.secondaryContainer, Modifier.weight(1f))
                        SummaryChip("Просрочено", overdue, MaterialTheme.colorScheme.errorContainer, Modifier.weight(1f))
                        SummaryChip("До 90 дней", dueSoon, MaterialTheme.colorScheme.tertiaryContainer, Modifier.weight(1f))
                    }
                }
            }

            if (state.items.isEmpty()) {
                item { SectionCard { Text("Для текущего объекта приборы учёта не найдены.") } }
            } else {
                items(state.items, key = { it.operationKey }) { meter ->
                    MeterDetailsCard(meter, formatter, today)
                }
            }

            item {
                Text(
                    "Здесь отображаются только приборы выбранного объекта. Смена объекта в верхнем переключателе главной страницы меняет и этот список.",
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
    Surface(modifier = modifier, shape = MaterialTheme.shapes.medium, color = color) {
        Column(Modifier.padding(10.dp)) {
            Text(value.toString(), style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold)
            Text(label, style = MaterialTheme.typography.labelSmall)
        }
    }
}

@Composable
private fun MeterDetailsCard(meter: GasMeter, formatter: DateTimeFormatter, today: LocalDate) = SectionCard {
    val date = meter.nextVerificationDate
    val overdue = date?.isBefore(today) == true
    val dueSoon = date != null && !overdue && !date.isAfter(today.plusDays(90))
    val drawable = when (MeterVisualCatalog.resolve(meter.name)) {
        MeterVisualKind.VIZAR -> R.drawable.ic_meter_vizar
        MeterVisualKind.GENERIC -> R.drawable.ic_meter_generic
    }

    Row(verticalAlignment = Alignment.CenterVertically) {
        Surface(
            modifier = Modifier.size(84.dp),
            shape = RoundedCornerShape(18.dp),
            color = MaterialTheme.colorScheme.surfaceContainerLow,
        ) {
            Image(
                painter = painterResource(drawable),
                contentDescription = "Прибор учёта ${meter.name}",
                modifier = Modifier.padding(8.dp),
            )
        }
        Spacer(Modifier.width(14.dp))
        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(4.dp)) {
            Text(meter.name, style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.SemiBold)
            Text("Счётчик газа", color = MaterialTheme.colorScheme.onSurfaceVariant)
            meter.serialNumber?.takeIf { it.isNotBlank() }?.let { Text("№ $it", style = MaterialTheme.typography.bodySmall) }
        }
        VerificationBadge(overdue, dueSoon)
    }

    HorizontalDivider()
    meter.lastReading?.let { Text("Последние показания: ${formatReading(it)}") }
    when {
        date == null -> Text("Дата следующей поверки не указана", color = MaterialTheme.colorScheme.onSurfaceVariant)
        overdue -> Text("Поверка просрочена с ${date.format(formatter)}", color = MaterialTheme.colorScheme.error, fontWeight = FontWeight.SemiBold)
        dueSoon -> Text("Поверка требуется до ${date.format(formatter)}", color = MaterialTheme.colorScheme.tertiary, fontWeight = FontWeight.SemiBold)
        else -> Text("Следующая поверка: ${date.format(formatter)}")
    }
}

@Composable
private fun VerificationBadge(overdue: Boolean, dueSoon: Boolean) {
    val label: String
    val container: Color
    val content: Color
    when {
        overdue -> {
            label = "Просрочено"
            container = MaterialTheme.colorScheme.errorContainer
            content = MaterialTheme.colorScheme.onErrorContainer
        }
        dueSoon -> {
            label = "Скоро"
            container = MaterialTheme.colorScheme.tertiaryContainer
            content = MaterialTheme.colorScheme.onTertiaryContainer
        }
        else -> {
            label = "В норме"
            container = MaterialTheme.colorScheme.secondaryContainer
            content = MaterialTheme.colorScheme.onSecondaryContainer
        }
    }
    Surface(shape = MaterialTheme.shapes.extraLarge, color = container) {
        Text(label, modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp), style = MaterialTheme.typography.labelMedium, color = content)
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
        Icon(Icons.Outlined.GasMeter, contentDescription = null, modifier = Modifier.size(48.dp), tint = MaterialTheme.colorScheme.primary)
        Text(message)
        Button(onClick = retry) { Text("Повторить") }
    }
}

private fun maskAccount(value: String): String = if (value.length <= 4) value else "••••••••${value.takeLast(4)}"
private fun formatReading(value: Double): String = if (value % 1.0 == 0.0) "${value.toLong()} м³" else "${value.toString().replace('.', ',')} м³"
