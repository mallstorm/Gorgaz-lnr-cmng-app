package app.gaslk.feature.auth

import android.content.Intent
import android.graphics.BitmapFactory
import android.net.Uri
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.Image
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.FilterQuality
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import app.gaslk.core.network.*

@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun GuestReadingsScreen(
    onBack: () -> Unit,
    vm: GuestReadingsViewModel = hiltViewModel(),
) {
    val context = LocalContext.current
    val state by vm.state.collectAsStateWithLifecycle()

    fun leave() { vm.close(); onBack() }
    fun officialSite() = runCatching {
        context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(GuestReadingsConfig.officialUrl)))
    }.let { Unit }
    fun back() {
        if (state.verification != null && !state.finalAttemptUncertain) vm.cancelVerification() else leave()
    }

    BackHandler(onBack = ::back)
    Scaffold(
        topBar = {
            TopAppBar(
                title = { Column { Text("Передать показания"); Text("Без входа", style = MaterialTheme.typography.labelMedium) } },
                navigationIcon = { IconButton(onClick = ::back) { Icon(Icons.Outlined.ArrowBack, "Назад") } },
            )
        },
    ) { inset ->
        Box(Modifier.fillMaxSize().padding(inset)) {
            when {
                state.loading || state.bootstrap == null && state.error == null -> GuestLoading()
                state.successMessage != null -> GuestSuccess(state.successMessage!!, vm::startAnother, ::leave)
                state.verification != null -> GuestConfirmation(state, vm::submitVerified, vm::cancelVerification, ::leave, ::officialSite)
                state.bootstrap != null -> GuestForm(state, vm, ::officialSite)
                else -> GuestFatal(state.error ?: "Не удалось загрузить форму", vm::reload, ::officialSite)
            }
        }
    }
}

@Composable
private fun GuestForm(state: GuestReadingsUiState, vm: GuestReadingsViewModel, officialSite: () -> Unit) {
    Column(
        Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(20.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp),
    ) {
        Card(colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.secondaryContainer)) {
            Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                Text("Нативная передача показаний", fontWeight = FontWeight.SemiBold)
                Text("Данные проверяются сервером ЧМНГ до отдельного финального подтверждения.", style = MaterialTheme.typography.bodySmall)
            }
        }
        Choice("Филиал", state.selectedBranch?.label ?: "Выберите филиал", state.bootstrap!!.branches, { it.label }, vm::selectBranch)
        Choice("Управление / участок", state.selectedManagement?.label ?: "Выберите управление", state.managementOptions, { it.label }, vm::selectManagement)
        OutlinedTextField(
            state.accountNumber, vm::setAccount, Modifier.fillMaxWidth(),
            label = { Text("Лицевой счёт") }, supportingText = { Text("12 цифр") }, singleLine = true,
            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
        )
        OutlinedTextField(
            state.reading, vm::setReading, Modifier.fillMaxWidth(),
            label = { Text("Текущее показание") }, singleLine = true,
            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
        )
        OutlinedButton(
            vm::loadMeters,
            enabled = !state.loadingMeters,
            modifier = Modifier.fillMaxWidth().height(52.dp),
        ) {
            if (state.loadingMeters) CircularProgressIndicator(Modifier.size(20.dp), strokeWidth = 2.dp)
            else { Icon(Icons.Outlined.Search, null); Spacer(Modifier.width(8.dp)); Text(if (state.meters.isEmpty()) "Найти счётчик" else "Обновить счётчики") }
        }
        if (state.meters.isNotEmpty()) {
            Choice("Счётчик", state.selectedMeter?.displayName ?: "Выберите счётчик", state.meters, { it.displayName }, vm::selectMeter)
            GuestCaptcha(state, vm)
            Row(verticalAlignment = Alignment.Top) {
                Checkbox(state.consent, vm::setConsent)
                Text(
                    "Даю согласие на обработку персональных данных для передачи показаний.",
                    Modifier.padding(top = 10.dp).clickable { vm.setConsent(!state.consent) },
                    style = MaterialTheme.typography.bodySmall,
                )
            }
            Button(
                vm::verify,
                enabled = !state.verifying,
                modifier = Modifier.fillMaxWidth().height(54.dp),
                shape = RoundedCornerShape(18.dp),
            ) {
                if (state.verifying) CircularProgressIndicator(Modifier.size(20.dp), strokeWidth = 2.dp)
                else { Icon(Icons.Outlined.Verified, null); Spacer(Modifier.width(8.dp)); Text("Проверить данные") }
            }
        }
        GuestError(state.error, officialSite)
        Spacer(Modifier.height(12.dp))
    }
}

@Composable
private fun GuestCaptcha(state: GuestReadingsUiState, vm: GuestReadingsViewModel) {
    val bitmap = remember(state.captchaBytes) { state.captchaBytes?.let { BitmapFactory.decodeByteArray(it, 0, it.size) } }
    var enlarged by remember { mutableStateOf(false) }
    Text("CAPTCHA", fontWeight = FontWeight.SemiBold)
    Surface(Modifier.fillMaxWidth().height(92.dp), shape = RoundedCornerShape(16.dp), color = MaterialTheme.colorScheme.surfaceContainer) {
        Box(contentAlignment = Alignment.Center) {
            when {
                state.refreshingCaptcha -> CircularProgressIndicator(Modifier.size(24.dp), strokeWidth = 2.dp)
                bitmap != null -> Image(
                    bitmap.asImageBitmap(), "CAPTCHA", Modifier.fillMaxSize().padding(8.dp).clickable { enlarged = true },
                    contentScale = ContentScale.Fit, filterQuality = FilterQuality.None,
                )
                else -> Text("CAPTCHA не загружена")
            }
        }
    }
    Row(verticalAlignment = Alignment.CenterVertically) {
        OutlinedTextField(state.captchaWord, vm::setCaptchaWord, Modifier.weight(1f), label = { Text("Код с картинки") }, singleLine = true)
        IconButton(vm::refreshCaptcha, enabled = !state.refreshingCaptcha) { Icon(Icons.Outlined.Refresh, "Обновить CAPTCHA") }
    }
    Text("CAPTCHA не распознаётся автоматически.", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
    if (enlarged && bitmap != null) AlertDialog(
        onDismissRequest = { enlarged = false }, title = { Text("CAPTCHA") },
        text = { Image(bitmap.asImageBitmap(), "Увеличенная CAPTCHA", Modifier.fillMaxWidth().height(160.dp), contentScale = ContentScale.FillWidth, filterQuality = FilterQuality.None) },
        confirmButton = { TextButton({ enlarged = false }) { Text("Закрыть") } },
    )
}

@Composable
private fun GuestConfirmation(
    state: GuestReadingsUiState,
    submit: () -> Unit,
    edit: () -> Unit,
    exit: () -> Unit,
    officialSite: () -> Unit,
) {
    val value = state.verification ?: return
    Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(20.dp), verticalArrangement = Arrangement.spacedBy(14.dp)) {
        Icon(Icons.Outlined.Verified, null, Modifier.size(48.dp), tint = MaterialTheme.colorScheme.primary)
        Text("Проверьте данные", style = MaterialTheme.typography.headlineSmall, fontWeight = FontWeight.SemiBold)
        Text("Финальная отправка ещё не выполнена.", color = MaterialTheme.colorScheme.onSurfaceVariant)
        Card { Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            PairRow("Филиал", value.branchLabel); PairRow("Управление", value.managementLabel); PairRow("Лицевой счёт", value.accountNumber)
            PairRow("Предыдущее", value.beforeValue); PairRow("Новое", value.newValue); PairRow("Дата", value.date)
        } }
        GuestError(state.error, officialSite)
        Button(submit, enabled = !state.submitting && !state.finalAttemptUncertain, modifier = Modifier.fillMaxWidth().height(54.dp)) {
            if (state.submitting) CircularProgressIndicator(Modifier.size(20.dp), strokeWidth = 2.dp)
            else Text(if (state.finalAttemptUncertain) "Повтор заблокирован" else "Отправить")
        }
        OutlinedButton(if (state.finalAttemptUncertain) exit else edit, enabled = !state.submitting, modifier = Modifier.fillMaxWidth()) {
            Text(if (state.finalAttemptUncertain) "Вернуться ко входу" else "Вернуться и исправить")
        }
    }
}

@Composable private fun PairRow(label: String, value: String) = Row(Modifier.fillMaxWidth()) {
    Text(label, Modifier.weight(1f), color = MaterialTheme.colorScheme.onSurfaceVariant); Text(value, Modifier.weight(1f), fontWeight = FontWeight.Medium)
}

@Composable private fun GuestLoading() = Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
    Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(10.dp)) { CircularProgressIndicator(); Text("Загружаем официальный сервис…") }
}

@Composable private fun GuestSuccess(message: String, another: () -> Unit, back: () -> Unit) = Box(Modifier.fillMaxSize().padding(24.dp), contentAlignment = Alignment.Center) {
    Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(12.dp)) {
        Icon(Icons.Outlined.CheckCircle, null, Modifier.size(64.dp), tint = MaterialTheme.colorScheme.primary)
        Text("Показания отправлены", style = MaterialTheme.typography.headlineSmall, fontWeight = FontWeight.SemiBold); Text(message)
        Button(another) { Text("Передать ещё показания") }; TextButton(back) { Text("Вернуться ко входу") }
    }
}

@Composable private fun GuestFatal(message: String, retry: () -> Unit, officialSite: () -> Unit) = Box(Modifier.fillMaxSize().padding(24.dp), contentAlignment = Alignment.Center) {
    Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(12.dp)) {
        Icon(Icons.Outlined.Speed, null, Modifier.size(52.dp), tint = MaterialTheme.colorScheme.error); Text("Форма недоступна", style = MaterialTheme.typography.titleLarge)
        Text(message); Button(retry) { Text("Повторить") }; TextButton(officialSite) { Text("Открыть официальный сайт") }
    }
}

@Composable private fun GuestError(message: String?, officialSite: () -> Unit) {
    if (message == null) return
    Text(message, color = MaterialTheme.colorScheme.error)
    TextButton(officialSite) { Icon(Icons.Outlined.OpenInBrowser, null); Spacer(Modifier.width(6.dp)); Text("Открыть официальный сайт") }
}

@Composable
private fun <T> Choice(label: String, value: String, items: List<T>, itemLabel: (T) -> String, select: (T) -> Unit) {
    var expanded by remember { mutableStateOf(false) }
    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
        Text(label, style = MaterialTheme.typography.labelLarge)
        Box(Modifier.fillMaxWidth()) {
            OutlinedButton({ expanded = true }, enabled = items.isNotEmpty(), modifier = Modifier.fillMaxWidth().height(52.dp)) {
                Text(value, Modifier.weight(1f)); Icon(Icons.Outlined.ArrowDropDown, null)
            }
            DropdownMenu(expanded, { expanded = false }) {
                items.forEach { item -> DropdownMenuItem({ Text(itemLabel(item)) }, { expanded = false; select(item) }) }
            }
        }
    }
}
