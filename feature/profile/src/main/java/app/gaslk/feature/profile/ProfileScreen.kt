package app.gaslk.feature.profile

import androidx.compose.foundation.layout.*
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
import app.gaslk.core.designsystem.LabelValueRow
import app.gaslk.core.designsystem.SectionCard

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ProfileScreen(onBack: () -> Unit, onSessionEnded: () -> Unit, vm: ProfileViewModel = hiltViewModel()) {
    val state by vm.state.collectAsStateWithLifecycle()
    var revealAccount by rememberSaveable { mutableStateOf(false) }
    LaunchedEffect(vm) { vm.effects.collect { if (it is ProfileEffect.SessionExpired) onSessionEnded() } }
    Scaffold(topBar = { TopAppBar(title = { Text("Профиль и объект") }, navigationIcon = { IconButton(onClick = onBack) { Icon(Icons.Outlined.ArrowBack, "Назад") } }) }) { padding ->
        when (val s = state) {
            ProfileUiState.Loading -> Box(Modifier.fillMaxSize().padding(padding), contentAlignment = Alignment.Center) { CircularProgressIndicator() }
            is ProfileUiState.Error -> Box(Modifier.fillMaxSize().padding(padding), contentAlignment = Alignment.Center) { Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(12.dp)) { Text(s.message); Button(onClick = vm::retry) { Text("Повторить") } } }
            is ProfileUiState.Content -> {
                val p = s.snapshot.profile
                androidx.compose.foundation.lazy.LazyColumn(
                    Modifier.fillMaxSize().padding(padding), contentPadding = PaddingValues(18.dp), verticalArrangement = Arrangement.spacedBy(14.dp),
                ) {
                    if (s.syncing) item {
                        AssistChip(
                            onClick = {},
                            leadingIcon = { CircularProgressIndicator(Modifier.size(16.dp), strokeWidth = 2.dp) },
                            label = { Text("Обновляем данные из личного кабинета…") },
                        )
                    } else if (s.offline) item {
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
                        p.totalAreaM2?.let { LabelValueRow("Общая площадь", "${it.toString().replace('.', ',')} м²") }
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
private fun mask(v:String)=if(v.length<=4)v else "••••••••${v.takeLast(4)}"
