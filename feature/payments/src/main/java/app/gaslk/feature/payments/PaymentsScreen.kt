package app.gaslk.feature.payments

import android.content.Intent
import androidx.compose.ui.unit.sp
import androidx.compose.foundation.text.TextAutoSize
import androidx.compose.foundation.text.BasicText
import app.gaslk.core.designsystem.GasTopBarTitle
import android.net.Uri
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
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
import app.gaslk.core.designsystem.OnScreenVisible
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
    var confirmAbandon by remember { mutableStateOf(false) }
    var webPaymentUrl by rememberSaveable { mutableStateOf<String?>(null) }

    OnScreenVisible(vm::onVisible)

    LaunchedEffect(vm) {
        vm.effects.collect { effect ->
            when (effect) {
                is PaymentsEffect.OpenPayment -> {
                    val uri = Uri.parse(effect.url)
                    if (uri.scheme.equals("https", true)) {
                        // In-app page: trusts the Mintsifry CA for Russian zones, so no
                        // "install a certificate / use Yandex Browser" prompt.
                        webPaymentUrl = effect.url
                    } else {
                        val opened = runCatching {
                            context.startActivity(Intent(Intent.ACTION_VIEW, uri).addCategory(Intent.CATEGORY_BROWSABLE))
                        }.isSuccess
                        if (!opened) vm.onPaymentLaunchFailed()
                    }
                }
                is PaymentsEffect.Message -> snackbar.showSnackbar(effect.text)
                PaymentsEffect.SessionExpired -> onSessionEnded()
            }
        }
    }

    // Registered once per lifecycle owner. Re-registering on every state change replayed a
    // synthetic ON_RESUME immediately after the payment link was created, so the balance was
    // "verified" before the bank page had even opened.
    val currentState by rememberUpdatedState(state)
    val inAppPaymentOpen by rememberUpdatedState(webPaymentUrl != null)
    DisposableEffect(lifecycleOwner) {
        // After an activity recreation while the bank app was open, the first ON_RESUME is the return.
        var pausedSinceLaunch = (currentState as? PaymentsUiState.Content)?.paymentLaunched == true
        val observer = LifecycleEventObserver { _, event ->
            // While the in-app page is open, leaving for a bank app and coming back is part of the
            // payment itself; verification starts when the page is closed.
            val launched = (currentState as? PaymentsUiState.Content)?.paymentLaunched == true && !inAppPaymentOpen
            when (event) {
                Lifecycle.Event.ON_PAUSE -> if (launched) pausedSinceLaunch = true
                Lifecycle.Event.ON_RESUME -> if (launched && pausedSinceLaunch) {
                    pausedSinceLaunch = false
                    vm.onReturnedFromPayment()
                }
                else -> Unit
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
    }

    Scaffold(
        snackbarHost = { SnackbarHost(snackbar) },
        topBar = {
            TopAppBar(
                title = { GasTopBarTitle("Оплата") },
                navigationIcon = { IconButton(onClick = onBack) { Icon(Icons.Outlined.ArrowBack, "Назад") } },
            )
        },
    ) { padding ->
        when (val s = state) {
            PaymentsUiState.Loading -> Box(Modifier.fillMaxSize().padding(padding), contentAlignment = Alignment.Center) { CircularProgressIndicator() }
            is PaymentsUiState.Error -> ErrorPane(s.message, vm::retry, Modifier.padding(padding))
            is PaymentsUiState.Content -> LazyColumn(
                modifier = Modifier.fillMaxSize().padding(padding),
                contentPadding = PaddingValues(horizontal = 14.dp, vertical = 12.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                item {
                    SectionCard {
                        Text("Текущий баланс", style = MaterialTheme.typography.titleMedium)
                        val amount = s.balance.headline?.rubles ?: 0.0
                        val label = when (s.balance.headlineKind) {
                            BalanceKind.DEBT -> "Задолженность"
                            BalanceKind.OVERPAYMENT -> "Переплата"
                            else -> "Баланс"
                        }
                        Text(label, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        BasicText(
                            text = formatRub(amount),
                            style = MaterialTheme.typography.displaySmall.copy(
                                fontWeight = FontWeight.Bold,
                                color = MaterialTheme.colorScheme.onSurface,
                            ),
                            maxLines = 1,
                            softWrap = false,
                            autoSize = TextAutoSize.StepBased(minFontSize = 20.sp, maxFontSize = 36.sp, stepSize = 1.sp),
                        )
                        s.accountNumber?.let { Text("ЛС ••••••••${it.takeLast(4)}", style = MaterialTheme.typography.bodySmall) }
                    }
                }
                item {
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
                        PaymentChoice(
                            "СБП / QR",
                            "Страница оплаты откроется внутри приложения, банк можно выбрать из списка",
                            Icons.Outlined.QrCode2,
                            s.method == PaymentMethod.QR,
                        ) { vm.selectMethod(PaymentMethod.QR) }
                        PaymentChoice(
                            "Банковская карта",
                            "Реквизиты карты вводятся на защищённой странице банка внутри приложения",
                            Icons.Outlined.CreditCard,
                            s.method == PaymentMethod.CARD,
                        ) { vm.selectMethod(PaymentMethod.CARD) }
                        Button(
                            onClick = vm::createPayment,
                            enabled = !s.creating && !s.verificationInProgress && !s.hasUnresolvedAttempt,
                            modifier = Modifier.fillMaxWidth().heightIn(min = 52.dp),
                        ) {
                            if (s.creating) CircularProgressIndicator(Modifier.size(20.dp), strokeWidth = 2.dp)
                            else {
                                Icon(Icons.Outlined.OpenInNew, contentDescription = null)
                                Spacer(Modifier.width(8.dp))
                                Text(
                                    if (s.hasUnresolvedAttempt) "Сначала проверьте прошлую оплату" else "Перейти к оплате",
                                    textAlign = androidx.compose.ui.text.style.TextAlign.Center,
                                )
                            }
                        }
                        PaymentVerificationCard(
                            status = s.verificationStatus,
                            verificationInProgress = s.verificationInProgress,
                            verifyAgain = vm::verifyAgain,
                            abandon = { confirmAbandon = true },
                        )
                        Text(
                            "Приложение не получает и не хранит реквизиты банковской карты. После возврата баланс перепроверяется на сервере. Изменение баланса не заменяет банковский чек.",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                }
            }
        }
    }

    webPaymentUrl?.let { url ->
        PaymentWebViewDialog(url = url) {
            if (webPaymentUrl != null) {
                webPaymentUrl = null
                vm.onReturnedFromPayment()
            }
        }
    }

    if (confirmAbandon) {
        AlertDialog(
            onDismissRequest = { confirmAbandon = false },
            icon = { Icon(Icons.Outlined.WarningAmber, contentDescription = null) },
            title = { Text("Закрыть проверку прошлой оплаты?") },
            text = {
                Text(
                    "Делайте это только если вы самостоятельно убедились, что предыдущий платёж не будет завершён. Иначе создание нового платежа может привести к повторной оплате.",
                )
            },
            confirmButton = {
                Button(onClick = {
                    confirmAbandon = false
                    vm.abandonUnresolvedAttempt()
                }) { Text("Закрыть проверку") }
            },
            dismissButton = { TextButton(onClick = { confirmAbandon = false }) { Text("Отмена") } },
        )
    }
}

@Composable
private fun PaymentVerificationCard(
    status: PaymentVerificationStatus,
    verificationInProgress: Boolean,
    verifyAgain: () -> Unit,
    abandon: () -> Unit,
) {
    if (status == PaymentVerificationStatus.NONE) return
    val title: String
    val text: String
    val icon: androidx.compose.ui.graphics.vector.ImageVector
    when (status) {
        PaymentVerificationStatus.AWAITING_RETURN -> {
            title = "Ожидаем возврат"
            text = "После завершения внешнего платежа приложение автоматически перепроверит баланс. Новая оплата пока заблокирована."
            icon = Icons.Outlined.Schedule
        }
        PaymentVerificationStatus.BALANCE_CHANGED -> {
            title = "Баланс обновился"
            text = "Сервер вернул изменённый баланс. Это подтверждает обновление данных личного кабинета, но не является банковской квитанцией."
            icon = Icons.Outlined.Verified
        }
        PaymentVerificationStatus.NOT_CONFIRMED -> {
            title = "Платёж пока не подтверждён балансом"
            text = "Платёжный сервис вернул вас в приложение, но личный кабинет ещё не показал изменение баланса. Новая оплата заблокирована от случайного дубля."
            icon = Icons.Outlined.HourglassTop
        }
        PaymentVerificationStatus.CHECK_FAILED -> {
            title = "Не удалось проверить"
            text = "Статус предыдущей оплаты неизвестен. Новая оплата заблокирована, пока вы не проверите баланс или явно не закроете эту попытку."
            icon = Icons.Outlined.ErrorOutline
        }
        PaymentVerificationStatus.NONE -> return
    }
    Surface(shape = MaterialTheme.shapes.large, color = MaterialTheme.colorScheme.secondaryContainer) {
        Column(Modifier.fillMaxWidth().padding(14.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(icon, contentDescription = null)
                Spacer(Modifier.width(8.dp))
                Text(title, fontWeight = FontWeight.SemiBold)
            }
            Text(text, style = MaterialTheme.typography.bodySmall)
            if (verificationInProgress) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    CircularProgressIndicator(Modifier.size(18.dp), strokeWidth = 2.dp)
                    Spacer(Modifier.width(8.dp))
                    Text("Проверяем баланс…", style = MaterialTheme.typography.bodySmall)
                }
            } else if (status == PaymentVerificationStatus.NOT_CONFIRMED || status == PaymentVerificationStatus.CHECK_FAILED) {
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    TextButton(onClick = verifyAgain) {
                        Icon(Icons.Outlined.Refresh, contentDescription = null)
                        Spacer(Modifier.width(6.dp))
                        Text("Проверить ещё раз")
                    }
                    TextButton(onClick = abandon) { Text("Закрыть попытку") }
                }
            }
        }
    }
}

@Composable
private fun PaymentChoice(
    title: String,
    subtitle: String,
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    selected: Boolean,
    onClick: () -> Unit,
) {
    Surface(
        onClick = onClick,
        shape = MaterialTheme.shapes.large,
        color = if (selected) MaterialTheme.colorScheme.primaryContainer else MaterialTheme.colorScheme.surfaceContainer,
    ) {
        Row(Modifier.fillMaxWidth().padding(14.dp), verticalAlignment = Alignment.CenterVertically) {
            Icon(icon, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
            Spacer(Modifier.width(12.dp))
            Column(Modifier.weight(1f)) {
                Text(title, fontWeight = FontWeight.SemiBold)
                Text(subtitle, style = MaterialTheme.typography.bodySmall)
            }
            RadioButton(selected = selected, onClick = onClick)
        }
    }
}

@Composable
private fun ErrorPane(message: String, retry: () -> Unit, modifier: Modifier = Modifier) = Box(modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
    Column(Modifier.padding(28.dp), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(12.dp)) {
        Icon(Icons.Outlined.CloudOff, contentDescription = null, modifier = Modifier.size(44.dp), tint = MaterialTheme.colorScheme.primary)
        Text(message)
        Button(onClick = retry) { Text("Повторить") }
    }
}

private fun formatRub(v: Double): String = NumberFormat.getCurrencyInstance(Locale("ru", "RU")).format(v)
