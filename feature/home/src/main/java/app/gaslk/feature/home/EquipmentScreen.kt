package app.gaslk.feature.home

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.ArrowBack
import androidx.compose.material.icons.outlined.Build
import androidx.compose.material.icons.outlined.CloudOff
import androidx.compose.material.icons.outlined.EventAvailable
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import app.gaslk.core.data.DashboardRepository
import app.gaslk.core.data.DashboardSource
import app.gaslk.core.designsystem.SectionCard
import app.gaslk.core.model.GasEquipment
import app.gaslk.core.network.SessionExpiredException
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
            } catch (t: Throwable) {
                if (t is kotlinx.coroutines.CancellationException) throw t
                if (t is SessionExpiredException) {
                    _effects.send(EquipmentEffect.SessionExpired)
                } else {
                    _state.value = EquipmentUiState.Error(
                        "Не удалось загрузить сведения об оборудовании. Проверьте подключение и повторите попытку.",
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
            )
        },
    ) { padding ->
        when (val s = state) {
            EquipmentUiState.Loading -> Box(
                Modifier.fillMaxSize().padding(padding),
                contentAlignment = Alignment.Center,
            ) { CircularProgressIndicator() }

            is EquipmentUiState.Error -> Box(
                Modifier.fillMaxSize().padding(padding).padding(28.dp),
                contentAlignment = Alignment.Center,
            ) {
                Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    Icon(Icons.Outlined.Build, contentDescription = null, modifier = Modifier.size(48.dp), tint = MaterialTheme.colorScheme.primary)
                    Text(s.message)
                    Button(onClick = vm::refresh) { Text("Повторить") }
                }
            }

            is EquipmentUiState.Content -> EquipmentContent(s)
        }
    }
}

@Composable
private fun EquipmentContent(state: EquipmentUiState.Content) {
    val formatter = remember { DateTimeFormatter.ofPattern("dd.MM.yyyy") }
    val today = LocalDate.now()
    val upcoming = state.items.mapNotNull { it.verificationDate }.filter { !it.isBefore(today) }.minOrNull()

    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(18.dp),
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

        item {
            SectionCard {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Icon(Icons.Outlined.Build, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
                    Spacer(Modifier.width(10.dp))
                    Column(Modifier.weight(1f)) {
                        Text("Установлено", style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        Text("${state.items.size} ед.", style = MaterialTheme.typography.headlineSmall, fontWeight = FontWeight.Bold)
                    }
                    upcoming?.let {
                        Column(horizontalAlignment = Alignment.End) {
                            Text("Ближайшая поверка", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                            Text(it.format(formatter), fontWeight = FontWeight.SemiBold)
                        }
                    }
                }
            }
        }

        if (state.items.isEmpty()) {
            item { SectionCard { Text("Сервис пока не вернул сведения об установленном оборудовании.") } }
        } else {
            items(state.items, key = { "${it.name}-${it.type}-${it.verificationDate}" }) { item ->
                EquipmentCard(item, formatter, today)
            }
        }
    }
}

@Composable
private fun EquipmentCard(item: GasEquipment, formatter: DateTimeFormatter, today: LocalDate) = SectionCard {
    Row(verticalAlignment = Alignment.Top) {
        Icon(Icons.Outlined.EventAvailable, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
        Spacer(Modifier.width(12.dp))
        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(4.dp)) {
            Text(item.name, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold)
            item.type?.takeIf { it.isNotBlank() }?.let {
                Text(it, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
            val verification = item.verificationDate
            when {
                verification == null -> Text("Поверка не указана", style = MaterialTheme.typography.bodySmall)
                verification.isBefore(today) -> Text(
                    "Срок поверки: ${verification.format(formatter)}",
                    color = MaterialTheme.colorScheme.error,
                    fontWeight = FontWeight.Medium,
                )
                else -> Text("Следующая поверка: ${verification.format(formatter)}", style = MaterialTheme.typography.bodySmall)
            }
        }
    }
}
