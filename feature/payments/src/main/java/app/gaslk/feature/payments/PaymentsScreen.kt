package app.gaslk.feature.payments

import android.content.Intent
import android.net.Uri
import androidx.browser.customtabs.CustomTabsIntent
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import app.gaslk.core.designsystem.SectionCard
import app.gaslk.core.model.BalanceKind
import app.gaslk.core.model.PaymentMethod
import java.text.NumberFormat
import java.util.Locale

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun PaymentsScreen(onSessionEnded: () -> Unit, onBack: () -> Unit = {}, vm: PaymentsViewModel = hiltViewModel()) {
    val state by vm.state.collectAsStateWithLifecycle()
    val snackbar = remember { SnackbarHostState() }
    val context = LocalContext.current
    val lifecycleOwner = LocalLifecycleOwner.current

    LaunchedEffect(vm) {
        vm.effects.collect { effect ->
            when (effect) {
                is PaymentsEffect.OpenPayment -> {
                    val uri = Uri.parse(effect.url)
                    if (uri.scheme.equals("http", true) || uri.scheme.equals("https", true)) {
                        CustomTabsIntent.Builder().setShowTitle(true).build().launchUrl(context, uri)
                    } else context.startActivity(Intent(Intent.ACTION_VIEW, uri))
                }
                is PaymentsEffect.Message -> snackbar.showSnackbar(effect.text)
                PaymentsEffect.SessionExpired -> onSessionEnded()
            }
        }
    }

    DisposableEffect(lifecycleOwner, state) {
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_RESUME && (state as? PaymentsUiState.Content)?.paymentLaunched == true) vm.onReturnedFromPayment()
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
    }

    Scaffold(
        snackbarHost = { SnackbarHost(snackbar) },
        topBar = { TopAppBar(title = { Text("Оплата") }, navigationIcon = { IconButton(onClick = onBack) { Icon(Icons.Outlined.ArrowBack, "Назад") } }) },
    ) { padding ->
        when (val s = state) {
            PaymentsUiState.Loading -> Box(Modifier.fillMaxSize().padding(padding), contentAlignment = Alignment.Center) { CircularProgressIndicator() }
            is PaymentsUiState.Error -> ErrorPane(s.message, vm::retry, Modifier.padding(padding))
            is PaymentsUiState.Content -> Column(
                Modifier.fillMaxSize().padding(padding).padding(18.dp),
                verticalArrangement = Arrangement.spacedBy(14.dp),
            ) {
                SectionCard {
                    Text("Текущий баланс", style = MaterialTheme.typography.titleMedium)
                    val amount = s.balance.headline?.rubles ?: 0.0
                    val label = when (s.balance.headlineKind) {
                        BalanceKind.DEBT -> "Задолженность"
                        BalanceKind.OVERPAYMENT -> "Переплата"
                        else -> "Баланс"
                    }
                    Text(label, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    Text(formatRub(amount), style = MaterialTheme.typography.displaySmall, fontWeight = FontWeight.Bold)
                    s.accountNumber?.let { Text("ЛС ••••••••${it.takeLast(4)}", style = MaterialTheme.typography.bodySmall) }
                }
                SectionCard {
                    Text("Сумма", style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.SemiBold)
                    OutlinedTextField(
                        value = s.amount,
                        onValueChange = vm::updateAmount,
                        modifier = Modifier.fillMaxWidth(),
                        label = { Text("Сумма оплаты") },
                        suffix = { Text("₽") },
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                        singleLine = true,
                        isError = s.validationError != null,
                        supportingText = s.validationError?.let { text -> { Text(text) } },
                    )
                    Text("Способ оплаты", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold)
                    PaymentChoice("СБП / QR", "Открыть подтверждение в платёжном сервисе или банковском приложении", Icons.Outlined.QrCode2, s.method == PaymentMethod.QR) { vm.selectMethod(PaymentMethod.QR) }
                    PaymentChoice("Банковская карта", "Реквизиты карты вводятся только на внешней защищённой платёжной странице", Icons.Outlined.CreditCard, s.method == PaymentMethod.CARD) { vm.selectMethod(PaymentMethod.CARD) }
                    Button(onClick = vm::createPayment, enabled = !s.creating, modifier = Modifier.fillMaxWidth().height(52.dp)) {
                        if (s.creating) CircularProgressIndicator(Modifier.size(20.dp), strokeWidth = 2.dp)
                        else { Icon(Icons.Outlined.OpenInNew, null); Spacer(Modifier.width(8.dp)); Text("Перейти к оплате") }
                    }
                    PaymentVerificationCard(s.verificationStatus, vm::verifyAgain)
                    Text("Приложение не получает и не хранит реквизиты банковской карты. После возврата баланс перепроверяется на сервере.", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
            }
        }
    }
}

@Composable
private fun PaymentVerificationCard(status: PaymentVerificationStatus, verifyAgain: () -> Unit) {
    if (status == PaymentVerificationStatus.NONE) return
    val title: String
    val text: String
    val icon: androidx.compose.ui.graphics.vector.ImageVector
    when (status) {
        PaymentVerificationStatus.AWAITING_RETURN -> {
            title = "Ожидаем возврат"
            text = "После завершения внешнего платежа приложение автоматически перепроверит баланс."
            icon = Icons.Outlined.Schedule
        }
        PaymentVerificationStatus.BALANCE_CHANGED -> {
            title = "Баланс обновился"
            text = "Сервер уже вернул изменённый баланс. Это подтверждает обновление данных личного кабинета, но не является банковской квитанцией."
            icon = Icons.Outlined.Verified
        }
        PaymentVerificationStatus.NOT_CONFIRMED -> {
            title = "Платёж пока не подтверждён балансом"
            text = "Платёжный сервис вернул вас в приложение, но сервер личного кабинета ещё не показал изменение баланса."
            icon = Icons.Outlined.HourglassTop
        }
        PaymentVerificationStatus.CHECK_FAILED -> {
            title = "Не удалось проверить"
            text = "Статус платежа неизвестен. Не повторяйте оплату автоматически — сначала обновите баланс."
            icon = Icons.Outlined.ErrorOutline
        }
        PaymentVerificationStatus.NONE -> return
    }
    Surface(shape = MaterialTheme.shapes.large, color = MaterialTheme.colorScheme.secondaryContainer) {
        Column(Modifier.fillMaxWidth().padding(14.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(icon, null)
                Spacer(Modifier.width(8.dp))
                Text(title, fontWeight = FontWeight.SemiBold)
            }
            Text(text, style = MaterialTheme.typography.bodySmall)
            if (status == PaymentVerificationStatus.NOT_CONFIRMED || status == PaymentVerificationStatus.CHECK_FAILED) {
                TextButton(onClick = verifyAgain) { Icon(Icons.Outlined.Refresh, null); Spacer(Modifier.width(6.dp)); Text("Проверить ещё раз") }
            }
        }
    }
}

@Composable
private fun PaymentChoice(title: String, subtitle: String, icon: androidx.compose.ui.graphics.vector.ImageVector, selected: Boolean, onClick: () -> Unit) {
    Surface(onClick = onClick, shape = MaterialTheme.shapes.large, color = if (selected) MaterialTheme.colorScheme.primaryContainer else MaterialTheme.colorScheme.surfaceContainer) {
        Row(Modifier.fillMaxWidth().padding(14.dp), verticalAlignment = Alignment.CenterVertically) {
            Icon(icon, null, tint = MaterialTheme.colorScheme.primary)
            Spacer(Modifier.width(12.dp))
            Column(Modifier.weight(1f)) { Text(title, fontWeight = FontWeight.SemiBold); Text(subtitle, style = MaterialTheme.typography.bodySmall) }
            RadioButton(selected = selected, onClick = onClick)
        }
    }
}

@Composable
private fun ErrorPane(message: String, retry: () -> Unit, modifier: Modifier = Modifier) = Box(modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
    Column(Modifier.padding(28.dp), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(12.dp)) {
        Icon(Icons.Outlined.CloudOff, null, Modifier.size(44.dp), tint = MaterialTheme.colorScheme.primary)
        Text(message)
        Button(onClick = retry) { Text("Повторить") }
    }
}

private fun formatRub(v: Double): String = NumberFormat.getCurrencyInstance(Locale("ru", "RU")).format(v)
