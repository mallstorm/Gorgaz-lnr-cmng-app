package app.gaslk.feature.profile

import androidx.compose.foundation.layout.*
import app.gaslk.core.designsystem.GasTopBarTitle
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import app.gaslk.core.designsystem.GasPullToRefresh
import app.gaslk.core.designsystem.LabelValueRow
import app.gaslk.core.designsystem.OnScreenVisible
import app.gaslk.core.designsystem.SectionCard

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ProfileScreen(onBack: () -> Unit, onSessionEnded: () -> Unit, vm: ProfileViewModel = hiltViewModel()) {
    val state by vm.state.collectAsStateWithLifecycle()
    var revealAccount by rememberSaveable { mutableStateOf(false) }
    val snackbar = remember { SnackbarHostState() }
    OnScreenVisible(vm::onVisible)
    LaunchedEffect(vm) {
        vm.effects.collect { effect ->
            when (effect) {
                ProfileEffect.SessionExpired -> onSessionEnded()
                is ProfileEffect.Message -> snackbar.showSnackbar(effect.text)
            }
        }
    }
    Scaffold(
        snackbarHost = { SnackbarHost(snackbar) },
        topBar = {
            TopAppBar(
                title = { GasTopBarTitle("Профиль и объект") },
                navigationIcon = { IconButton(onClick = onBack) { Icon(Icons.Outlined.ArrowBack, "Назад") } },
                actions = { IconButton(onClick = vm::retry) { Icon(Icons.Outlined.Refresh, "Обновить") } },
            )
        },
    ) { padding ->
        when (val s = state) {
            ProfileUiState.Loading -> Box(Modifier.fillMaxSize().padding(padding), contentAlignment = Alignment.Center) { CircularProgressIndicator() }
            is ProfileUiState.Error -> Box(Modifier.fillMaxSize().padding(padding), contentAlignment = Alignment.Center) { Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(12.dp)) { Text(s.message); Button(onClick = vm::retry) { Text("Повторить") } } }
            is ProfileUiState.Content -> {
                val p = s.snapshot.profile
                GasPullToRefresh(refreshing = s.syncing, onRefresh = vm::retry, modifier = Modifier.fillMaxSize().padding(padding)) {
                androidx.compose.foundation.lazy.LazyColumn(
                    Modifier.fillMaxSize(), contentPadding = PaddingValues(horizontal = 14.dp, vertical = 12.dp), verticalArrangement = Arrangement.spacedBy(12.dp),
                ) {
                    if (s.offline && !s.syncing) item {
                        AssistChip(onClick = {}, leadingIcon = { Icon(Icons.Outlined.CloudOff, null) }, label = { Text("Показана сохранённая копия") })
                    }
                    item { SectionCard {
                        Row(verticalAlignment = Alignment.CenterVertically) { Icon(Icons.Outlined.Person, null, tint = MaterialTheme.colorScheme.primary); Spacer(Modifier.width(10.dp)); Text("Абонент", style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.SemiBold) }
                        p.fullName?.let { Text(it, style = MaterialTheme.typography.headlineSmall) }
                        p.email?.let { LabelValueRow("E-mail", it) }
                    } }
                    item { SectionCard {
                        Text("Объект газоснабжения", style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.SemiBold)
                        p.accountNumber?.let { number ->
                            LabelValueRow("Лицевой счёт", if (revealAccount) number else mask(number))
                            TextButton(onClick = { revealAccount = !revealAccount }) { Icon(if (revealAccount) Icons.Outlined.VisibilityOff else Icons.Outlined.Visibility, null); Spacer(Modifier.width(6.dp)); Text(if (revealAccount) "Скрыть номер" else "Показать полный номер") }
                        }
                        p.address?.let { LabelValueRow("Адрес", it) }
                        p.totalAreaM2?.let { LabelValueRow("Общая площадь", "${java.text.NumberFormat.getNumberInstance(java.util.Locale("ru", "RU")).apply { maximumFractionDigits = 2 }.format(it)} м²") }
                        p.residentsCount?.let { LabelValueRow("Проживающих", it.toString()) }
                    } }
                    item { SectionCard {
                        Icon(Icons.Outlined.PrivacyTip, null, tint = MaterialTheme.colorScheme.primary)
                        Text("Защита данных", fontWeight = FontWeight.SemiBold)
                        Text("Полный номер лицевого счёта скрыт по умолчанию. Сессионные cookies и локальный кэш защищаются Android Keystore.", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    } }
                }
                }
            }
        }
    }
}
private fun mask(v:String)=if(v.length<=4)v else "••••••••${v.takeLast(4)}"
