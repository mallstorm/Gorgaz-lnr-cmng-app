package app.gaslk.feature.service

import android.content.Intent
import app.gaslk.core.designsystem.GasTopBarTitle
import android.net.Uri
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import app.gaslk.core.designsystem.GasPullToRefresh
import app.gaslk.core.designsystem.OnScreenVisible
import app.gaslk.core.designsystem.SectionCard
import app.gaslk.core.model.Appeal
import java.time.format.DateTimeFormatter

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ServiceScreen(onBack: () -> Unit, onSessionEnded: () -> Unit, vm: ServiceViewModel = hiltViewModel()) {
    val state by vm.state.collectAsStateWithLifecycle()
    val snackbar = remember { SnackbarHostState() }
    val context = LocalContext.current

    OnScreenVisible(vm::onVisible)
    LaunchedEffect(vm) {
        vm.effects.collect { effect ->
            when (effect) {
                ServiceEffect.SessionExpired -> onSessionEnded()
                is ServiceEffect.Message -> snackbar.showSnackbar(effect.text)
            }
        }
    }

    Scaffold(
        snackbarHost = { SnackbarHost(snackbar) },
        topBar = {
            TopAppBar(
                title = { GasTopBarTitle("Центр обслуживания") },
                navigationIcon = { IconButton(onClick = onBack) { Icon(Icons.Outlined.ArrowBack, "Назад") } },
                actions = { IconButton(onClick = vm::retry) { Icon(Icons.Outlined.Refresh, "Обновить") } },
            )
        },
    ) { padding ->
        when (val s = state) {
            ServiceUiState.Loading -> Box(Modifier.fillMaxSize().padding(padding), contentAlignment = Alignment.Center) {
                CircularProgressIndicator()
            }
            is ServiceUiState.Error -> Box(Modifier.fillMaxSize().padding(padding), contentAlignment = Alignment.Center) {
                Column(
                    Modifier.padding(28.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(12.dp),
                ) {
                    Icon(Icons.Outlined.CloudOff, null, Modifier.size(44.dp), tint = MaterialTheme.colorScheme.primary)
                    Text(s.message)
                    Button(onClick = vm::retry) { Text("Повторить") }
                }
            }
            is ServiceUiState.Content -> GasPullToRefresh(
                refreshing = s.syncing,
                onRefresh = vm::retry,
                modifier = Modifier.fillMaxSize().padding(padding),
            ) {
                LazyColumn(
                    Modifier.fillMaxSize(),
                    contentPadding = PaddingValues(horizontal = 14.dp, vertical = 12.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp),
                ) {
                    if (s.offline && !s.syncing) item {
                        AssistChip(
                            onClick = vm::retry,
                            leadingIcon = { Icon(Icons.Outlined.CloudOff, null) },
                            label = { Text("Сохранённые данные · обновить") },
                        )
                    }
                    item {
                        SectionCard {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Icon(Icons.Outlined.SupportAgent, null, tint = MaterialTheme.colorScheme.primary)
                                Spacer(Modifier.width(10.dp))
                                Text("Ваше подразделение", style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.SemiBold)
                            }
                            val center = s.data.serviceCenter
                            if (center == null) {
                                Text("Подразделение не найдено в ответе сервиса.")
                            } else {
                                center.department?.takeIf { it.isNotBlank() }?.let {
                                    Text(it, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                }
                                Text(center.name, style = MaterialTheme.typography.titleMedium)
                                center.phones.forEach { phone ->
                                    OutlinedButton(onClick = {
                                        val uri = Uri.parse("tel:" + phone.replace(Regex("[^+\\d]"), ""))
                                        runCatching { context.startActivity(Intent(Intent.ACTION_DIAL, uri)) }
                                    }) {
                                        Icon(Icons.Outlined.Call, contentDescription = null)
                                        Spacer(Modifier.width(8.dp))
                                        Text(phone)
                                    }
                                }
                            }
                        }
                    }
                    item { Text("История обращений", style = MaterialTheme.typography.headlineSmall, fontWeight = FontWeight.SemiBold) }
                    if (s.data.appeals.isEmpty()) {
                        item { SectionCard { Text("В личном кабинете нет записей об обращениях или раздел пока пуст.") } }
                    } else {
                        // Appeals may lack number/date/status; index-qualified keys stay unique.
                        itemsIndexed(s.data.appeals, key = { index, it -> "$index-${it.number}-${it.date}" }) { _, appeal ->
                            AppealCard(appeal)
                        }
                    }
                    item {
                        SectionCard {
                            Icon(Icons.Outlined.Info, null, tint = MaterialTheme.colorScheme.primary)
                            Text("Создание обращения", fontWeight = FontWeight.SemiBold)
                            Text(
                                "Официальный личный кабинет не предоставляет форму отправки обращения, поэтому приложение её не имитирует. Используйте телефон абонентского отдела.",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun AppealCard(appeal: Appeal) = SectionCard {
    Row(verticalAlignment = Alignment.CenterVertically) {
        Column(Modifier.weight(1f)) {
            Text(appeal.date?.format(DATE) ?: "Дата не указана", fontWeight = FontWeight.SemiBold)
            appeal.number?.takeIf { it.isNotBlank() }?.let { Text("Обращение № $it", style = MaterialTheme.typography.bodySmall) }
        }
        appeal.status?.takeIf { it.isNotBlank() }?.let { AssistChip(onClick = {}, label = { Text(it.take(24)) }) }
    }
    appeal.topic?.takeIf { it.isNotBlank() }?.let { Text(it) }
    appeal.accountNumber?.let {
        Text("ЛС ••••${it.takeLast(4)}", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
    }
}

private val DATE: DateTimeFormatter = DateTimeFormatter.ofPattern("dd.MM.yyyy")
