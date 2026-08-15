package app.gaslk.feature.home

import android.content.Intent
import android.net.Uri
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import app.gaslk.core.designsystem.LabelValueRow
import app.gaslk.core.designsystem.SectionCard
import app.gaslk.core.model.*
import java.text.NumberFormat
import java.time.LocalDate
import java.time.format.DateTimeFormatter
import java.util.Locale

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun DashboardScreen(
    onSessionEnded: () -> Unit,
    onLoggedOut: () -> Unit = onSessionEnded,
    onOpenReadings: () -> Unit = {},
    onOpenReceipts: () -> Unit = {},
    onOpenPayments: () -> Unit = {},
    onOpenAccounts: () -> Unit = {},
    onOpenAnalytics: () -> Unit = {},
    vm: HomeViewModel = hiltViewModel(),
) {
    val state by vm.state.collectAsStateWithLifecycle()
    var accountMenu by remember { mutableStateOf(false) }
    LaunchedEffect(vm) {
        vm.effects.collect { effect ->
            when (effect) {
                HomeEffect.SessionExpired -> onSessionEnded()
                HomeEffect.LoggedOut -> onLoggedOut()
            }
        }
    }

    Scaffold(
        containerColor = MaterialTheme.colorScheme.background,
        topBar = {
            TopAppBar(
                title = { Text("Газ · Личный кабинет", fontWeight = FontWeight.SemiBold) },
                actions = {
                    IconButton(onClick = vm::refresh) { Icon(Icons.Outlined.Refresh, "Обновить") }
                    IconButton(onClick = vm::logout) { Icon(Icons.Outlined.Logout, "Выйти") }
                },
            )
        },
    ) { padding ->
        when (val current = state) {
            HomeUiState.Loading -> Box(Modifier.fillMaxSize().padding(padding), contentAlignment = Alignment.Center) { CircularProgressIndicator() }
            is HomeUiState.Error -> ErrorPane(current.message, vm::refresh, Modifier.padding(padding))
            is HomeUiState.Content -> BoxWithConstraints(Modifier.fillMaxSize().padding(padding)) {
                val wide = maxWidth >= 760.dp
                LazyColumn(
                    modifier = Modifier
                        .fillMaxHeight()
                        .fillMaxWidth(if (wide) 0.9f else 1f)
                        .align(Alignment.TopCenter),
                    contentPadding = PaddingValues(18.dp),
                    verticalArrangement = Arrangement.spacedBy(14.dp),
                ) {
                    if (current.offline) item { OfflineBanner(current.data.fetchedAtEpochMillis) }
                    item {
                        AccountSelector(
                            current.data,
                            accountMenu,
                            { accountMenu = it },
                            { selector ->
                                accountMenu = false
                                vm.selectAccount(selector)
                            },
                            onOpenAccounts,
                        )
                    }
                    item { BalanceHero(current.data.balance, onOpenPayments) }
                    item { QuickActions(onOpenReadings, onOpenReceipts, onOpenAccounts, onOpenAnalytics, wide) }
                    current.data.meters.firstOrNull()?.let { meter ->
                        item { MeterCard(meter, current.data.readings.firstOrNull(), onOpenReadings) }
                    }
                    val insights = ConsumptionInsightsCalculator.calculate(current.data.readings.sortedByDescending { it.date })
                    if (insights != null) item { ConsumptionPreview(insights, onOpenAnalytics) }
                    if (current.data.receipts.isNotEmpty()) item { ReceiptCard(current.data.receipts.first(), onOpenReceipts) }
                    if (current.data.equipment.isNotEmpty()) item { EquipmentCard(current.data.equipment) }
                    current.data.serviceCenter?.let { item { ServiceCard(it) } }
                    item { ObjectCard(current.data.profile) }
                    if (current.refreshing) item { LinearProgressIndicator(Modifier.fillMaxWidth()) }
                }
            }
        }
    }
}

@Composable
private fun OfflineBanner(fetchedAt: Long) {
    val stamp = remember(fetchedAt) {
        java.time.Instant.ofEpochMilli(fetchedAt)
            .atZone(java.time.ZoneId.systemDefault())
            .format(java.time.format.DateTimeFormatter.ofPattern("dd.MM.yyyy HH:mm"))
    }
    Surface(shape = RoundedCornerShape(18.dp), color = MaterialTheme.colorScheme.secondaryContainer) {
        Row(Modifier.fillMaxWidth().padding(14.dp), verticalAlignment = Alignment.CenterVertically) {
            Icon(Icons.Outlined.CloudOff, null)
            Spacer(Modifier.width(10.dp))
            Column {
                Text("Офлайн-данные", fontWeight = FontWeight.SemiBold)
                Text("Показана сохранённая копия от $stamp. Операции отправки требуют интернет.", style = MaterialTheme.typography.bodySmall)
            }
        }
    }
}

@Composable
private fun QuickActions(
    readings: () -> Unit,
    receipts: () -> Unit,
    accounts: () -> Unit,
    analytics: () -> Unit,
    wide: Boolean,
) {
    if (wide) {
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            ActionTile("Показания", Icons.Outlined.Speed, readings, Modifier.weight(1f))
            ActionTile("Квитанции", Icons.Outlined.ReceiptLong, receipts, Modifier.weight(1f))
            ActionTile("Объекты", Icons.Outlined.HomeWork, accounts, Modifier.weight(1f))
            ActionTile("Расход", Icons.Outlined.History, analytics, Modifier.weight(1f))
        }
    } else {
        Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                ActionTile("Показания", Icons.Outlined.Speed, readings, Modifier.weight(1f))
                ActionTile("Квитанции", Icons.Outlined.ReceiptLong, receipts, Modifier.weight(1f))
            }
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                ActionTile("Объекты", Icons.Outlined.HomeWork, accounts, Modifier.weight(1f))
                ActionTile("Расход", Icons.Outlined.History, analytics, Modifier.weight(1f))
            }
        }
    }
}

@Composable
private fun ActionTile(title: String, icon: androidx.compose.ui.graphics.vector.ImageVector, onClick: () -> Unit, modifier: Modifier) {
    Surface(onClick = onClick, modifier = modifier, shape = RoundedCornerShape(20.dp), color = MaterialTheme.colorScheme.surfaceContainer) {
        Column(Modifier.padding(horizontal = 10.dp, vertical = 14.dp), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(6.dp)) {
            Icon(icon, null, tint = MaterialTheme.colorScheme.primary)
            Text(title, style = MaterialTheme.typography.labelLarge)
        }
    }
}

@Composable
private fun AccountSelector(
    data: DashboardSnapshot,
    expanded: Boolean,
    setExpanded: (Boolean) -> Unit,
    select: (String) -> Unit,
    manage: () -> Unit,
) {
    val current = data.accounts.firstOrNull { it.isCurrent } ?: data.accounts.firstOrNull { it.number == data.profile.accountNumber }
    Box {
        Surface(onClick = { if (data.accounts.isNotEmpty()) setExpanded(true) }, shape = RoundedCornerShape(20.dp), color = MaterialTheme.colorScheme.surfaceContainer, modifier = Modifier.fillMaxWidth()) {
            Row(Modifier.padding(16.dp), verticalAlignment = Alignment.CenterVertically) {
                Icon(Icons.Outlined.Home, null, tint = MaterialTheme.colorScheme.primary)
                Spacer(Modifier.width(12.dp))
                Column(Modifier.weight(1f)) {
                    Text(current?.label ?: "Текущий объект", fontWeight = FontWeight.SemiBold)
                    Text(maskAccount(current?.number ?: data.profile.accountNumber), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
                if (data.accounts.isNotEmpty()) Icon(Icons.Outlined.ExpandMore, null)
            }
        }
        DropdownMenu(expanded = expanded, onDismissRequest = { setExpanded(false) }) {
            data.accounts.forEach { account ->
                DropdownMenuItem(
                    text = { Column { Text(account.label ?: "Лицевой счёт"); Text(maskAccount(account.number), style = MaterialTheme.typography.bodySmall) } },
                    onClick = { select(account.selector) },
                    leadingIcon = { if (account.isCurrent) Icon(Icons.Outlined.CheckCircle, null) },
                )
            }
            if (data.accounts.isNotEmpty()) {
                HorizontalDivider()
                DropdownMenuItem(
                    text = { Text("Управление объектами") },
                    onClick = { setExpanded(false); manage() },
                    leadingIcon = { Icon(Icons.Outlined.Settings, null) },
                )
            }
        }
    }
}

@Composable
private fun BalanceHero(balance: Balance, onPay: () -> Unit) {
    val amount = balance.headline?.rubles ?: 0.0
    val title = when (balance.headlineKind) {
        BalanceKind.DEBT -> "Задолженность"
        BalanceKind.OVERPAYMENT -> "Переплата"
        else -> "Баланс"
    }
    Box(Modifier.fillMaxWidth().background(Brush.linearGradient(listOf(MaterialTheme.colorScheme.primary, MaterialTheme.colorScheme.tertiary)), RoundedCornerShape(28.dp)).padding(22.dp)) {
        Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
            Text(title, color = MaterialTheme.colorScheme.onPrimary.copy(alpha = .86f))
            Text(formatRub(amount), style = MaterialTheme.typography.displaySmall, color = MaterialTheme.colorScheme.onPrimary, fontWeight = FontWeight.Bold)
            Row(horizontalArrangement = Arrangement.spacedBy(20.dp)) {
                balance.accrued?.let { MiniStat("Начислено", formatRub(it.rubles)) }
                balance.paid?.let { MiniStat("Оплачено", formatRub(it.rubles)) }
            }
            Button(
                onClick = onPay,
                colors = ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.onPrimary, contentColor = MaterialTheme.colorScheme.primary),
            ) { Icon(Icons.Outlined.Payment, null); Spacer(Modifier.width(8.dp)); Text("Оплатить") }
        }
    }
}

@Composable
private fun MiniStat(label: String, value: String) {
    Column {
        Text(label, style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onPrimary.copy(alpha = .7f))
        Text(value, color = MaterialTheme.colorScheme.onPrimary, fontWeight = FontWeight.SemiBold)
    }
}

@Composable
private fun MeterCard(meter: GasMeter, latest: MeterReading?, onOpen: () -> Unit) = SectionCard {
    Row(verticalAlignment = Alignment.CenterVertically) {
        Icon(Icons.Outlined.Speed, null, tint = MaterialTheme.colorScheme.primary)
        Spacer(Modifier.width(10.dp))
        Text("Счётчик", style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.SemiBold)
    }
    Text(meter.name, style = MaterialTheme.typography.headlineSmall)
    meter.serialNumber?.let { Text("№ $it", color = MaterialTheme.colorScheme.onSurfaceVariant) }
    HorizontalDivider()
    LabelValueRow("Последние показания", meter.lastReading?.let(::formatReading) ?: "—")
    meter.nextVerificationDate?.let { LabelValueRow("Следующая поверка", it.format(DateTimeFormatter.ofPattern("dd.MM.yyyy"))) }
    latest?.consumption?.let { LabelValueRow("Последний расход", formatReading(it)) }
    Button(onClick = onOpen, modifier = Modifier.fillMaxWidth()) {
        Icon(Icons.Outlined.Send, null)
        Spacer(Modifier.width(8.dp))
        Text("Передать показания")
    }
}

@Composable
private fun ConsumptionPreview(insights: ConsumptionInsights, onOpen: () -> Unit) = SectionCard {
    Row(verticalAlignment = Alignment.CenterVertically) {
        Icon(Icons.Outlined.History, null, tint = MaterialTheme.colorScheme.primary)
        Spacer(Modifier.width(10.dp))
        Column(Modifier.weight(1f)) {
            Text("Расход газа", style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.SemiBold)
            Text("По ${insights.samples} периодам истории", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
    }
    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(16.dp)) {
        Column(Modifier.weight(1f)) {
            Text("Последний", style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
            Text(insights.latest?.let(::formatReading) ?: "—", style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold)
        }
        Column(Modifier.weight(1f)) {
            Text("Средний", style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
            Text(formatReading(insights.average), style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold)
        }
    }
    insights.changePercent?.let { change ->
        val direction = when {
            change > 0.05 -> "↑"
            change < -0.05 -> "↓"
            else -> "→"
        }
        Text("$direction ${String.format(Locale("ru", "RU"), "%+.1f%%", change)} к предыдущему периоду", color = MaterialTheme.colorScheme.primary)
    }
    TextButton(onClick = onOpen) { Text("Открыть аналитику") }
}

@Composable
private fun ReceiptCard(receipt: Receipt, onOpen: () -> Unit) = SectionCard {
    Row(verticalAlignment = Alignment.CenterVertically) {
        Icon(Icons.Outlined.ReceiptLong, null, tint = MaterialTheme.colorScheme.primary)
        Spacer(Modifier.width(10.dp))
        Column {
            Text("Последняя квитанция", style = MaterialTheme.typography.titleMedium)
            Text(receipt.monthLabel, style = MaterialTheme.typography.headlineSmall, fontWeight = FontWeight.SemiBold)
        }
    }
    Text("PDF-квитанция доступна", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
    TextButton(onClick = onOpen) {
        Icon(Icons.Outlined.Visibility, null)
        Spacer(Modifier.width(8.dp))
        Text("Открыть квитанции")
    }
}

@Composable
private fun EquipmentCard(items: List<GasEquipment>) = SectionCard {
    val today = remember { LocalDate.now() }
    val summary = remember(items, today) { EquipmentVerificationCalculator.summarize(items, today) }
    Text("Оборудование", style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.SemiBold)
    Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
        Text("Всего ${summary.total}", style = MaterialTheme.typography.bodySmall)
        if (summary.overdue > 0) Text("Просрочено ${summary.overdue}", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.error)
        if (summary.dueSoon > 0) Text("Скоро ${summary.dueSoon}", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.tertiary)
    }
    items.take(3).forEach { equipment ->
        Column {
            Text(equipment.name, fontWeight = FontWeight.Medium)
            Text(
                listOfNotNull(equipment.type, equipment.verificationDate?.let { "поверка ${it.format(DateTimeFormatter.ofPattern("dd.MM.yyyy"))}" }).joinToString(" · ").ifBlank { "Данные без срока поверки" },
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
    }
}

@Composable
private fun ServiceCard(service: ServiceCenter) {
    val context = LocalContext.current
    SectionCard {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Icon(Icons.Outlined.SupportAgent, null, tint = MaterialTheme.colorScheme.primary)
            Spacer(Modifier.width(10.dp))
            Text("Центр обслуживания", style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.SemiBold)
        }
        Text(service.name)
        if (service.phones.isNotEmpty()) {
            Text(service.phones.joinToString(" · "), color = MaterialTheme.colorScheme.primary)
            TextButton(onClick = {
                val normalized = service.phones.first().replace(Regex("[^+\\d]"), "")
                context.startActivity(Intent(Intent.ACTION_DIAL, Uri.parse("tel:$normalized")))
            }) {
                Icon(Icons.Outlined.Call, null)
                Spacer(Modifier.width(8.dp))
                Text("Позвонить")
            }
        }
    }
}

@Composable
private fun ObjectCard(profile: UserProfile) = SectionCard {
    Text("Информация об объекте", style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.SemiBold)
    profile.accountNumber?.let { LabelValueRow("Лицевой счёт", maskAccount(it)) }
    profile.totalAreaM2?.let { LabelValueRow("Площадь", "${it.toString().replace('.', ',')} м²") }
    profile.residentsCount?.let { LabelValueRow("Проживающих", "$it") }
    profile.address?.let { Text(it, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant) }
}

@Composable
private fun ErrorPane(message: String, retry: () -> Unit, modifier: Modifier = Modifier) = Box(modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
    Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(14.dp), modifier = Modifier.padding(28.dp)) {
        Icon(Icons.Outlined.CloudOff, null, Modifier.size(44.dp), tint = MaterialTheme.colorScheme.primary)
        Text(message, style = MaterialTheme.typography.titleMedium)
        Button(onClick = retry) { Text("Повторить") }
    }
}

private fun maskAccount(value: String?): String = value?.let { if (it.length <= 4) it else "••••••••${it.takeLast(4)}" } ?: "ЛС не определён"
private fun formatRub(value: Double): String = NumberFormat.getCurrencyInstance(Locale("ru", "RU")).format(value)
private fun formatReading(value: Double): String = if (value % 1.0 == 0.0) "${value.toLong()} м³" else "${value.toString().replace('.', ',')} м³"
