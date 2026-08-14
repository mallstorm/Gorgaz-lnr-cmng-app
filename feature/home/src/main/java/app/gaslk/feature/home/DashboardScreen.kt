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
        when (val s = state) {
            HomeUiState.Loading -> Box(Modifier.fillMaxSize().padding(padding), contentAlignment = Alignment.Center) { CircularProgressIndicator() }
            is HomeUiState.Error -> ErrorPane(s.message, vm::refresh, Modifier.padding(padding))
            is HomeUiState.Content -> LazyColumn(
                modifier = Modifier.fillMaxSize().padding(padding),
                contentPadding = PaddingValues(18.dp),
                verticalArrangement = Arrangement.spacedBy(14.dp),
            ) {
                if (s.offline) item {
                    OfflineBanner(s.data.fetchedAtEpochMillis)
                }
                item {
                    AccountSelector(s.data, accountMenu, { accountMenu = it }, { selector ->
                        accountMenu = false
                        vm.selectAccount(selector)
                    }, onOpenAccounts)
                }
                item { BalanceHero(s.data.balance, onOpenPayments) }
                item { QuickActions(onOpenReadings, onOpenReceipts, onOpenAccounts) }
                s.data.meters.firstOrNull()?.let { meter -> item { MeterCard(meter, s.data.readings.firstOrNull(), onOpenReadings) } }
                if (s.data.receipts.isNotEmpty()) item { ReceiptCard(s.data.receipts.first(), onOpenReceipts) }
                if (s.data.equipment.isNotEmpty()) item { EquipmentCard(s.data.equipment) }
                s.data.serviceCenter?.let { item { ServiceCard(it) } }
                item { ObjectCard(s.data.profile) }
                if (s.refreshing) item { LinearProgressIndicator(Modifier.fillMaxWidth()) }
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
private fun QuickActions(readings: () -> Unit, receipts: () -> Unit, accounts: () -> Unit) {
    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
        ActionTile("Показания", Icons.Outlined.Speed, readings, Modifier.weight(1f))
        ActionTile("Квитанции", Icons.Outlined.ReceiptLong, receipts, Modifier.weight(1f))
        ActionTile("Объекты", Icons.Outlined.HomeWork, accounts, Modifier.weight(1f))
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

@Composable private fun MiniStat(label: String, value: String) { Column { Text(label, style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onPrimary.copy(alpha = .7f)); Text(value, color = MaterialTheme.colorScheme.onPrimary, fontWeight = FontWeight.SemiBold) } }

@Composable
private fun MeterCard(meter: GasMeter, latest: MeterReading?, onOpen: () -> Unit) = SectionCard {
    Row(verticalAlignment = Alignment.CenterVertically) { Icon(Icons.Outlined.Speed, null, tint = MaterialTheme.colorScheme.primary); Spacer(Modifier.width(10.dp)); Text("Счётчик", style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.SemiBold) }
    Text(meter.name, style = MaterialTheme.typography.headlineSmall)
    meter.serialNumber?.let { Text("№ $it", color = MaterialTheme.colorScheme.onSurfaceVariant) }
    HorizontalDivider()
    LabelValueRow("Последние показания", meter.lastReading?.let(::formatReading) ?: "—")
    meter.nextVerificationDate?.let { LabelValueRow("Следующая поверка", it.format(DateTimeFormatter.ofPattern("dd.MM.yyyy"))) }
    latest?.consumption?.let { LabelValueRow("Последний расход", formatReading(it)) }
    Button(onClick = onOpen, modifier = Modifier.fillMaxWidth()) { Icon(Icons.Outlined.Send, null); Spacer(Modifier.width(8.dp)); Text("Передать показания") }
}

@Composable
private fun ReceiptCard(r: Receipt, onOpen: () -> Unit) = SectionCard {
    Row(verticalAlignment = Alignment.CenterVertically) { Icon(Icons.Outlined.ReceiptLong, null, tint = MaterialTheme.colorScheme.primary); Spacer(Modifier.width(10.dp)); Column { Text("Последняя квитанция", style = MaterialTheme.typography.titleMedium); Text(r.monthLabel, style = MaterialTheme.typography.headlineSmall, fontWeight = FontWeight.SemiBold) } }
    Text("PDF-квитанция доступна", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
    TextButton(onClick = onOpen) { Icon(Icons.Outlined.Visibility, null); Spacer(Modifier.width(8.dp)); Text("Открыть квитанции") }
}

@Composable
private fun EquipmentCard(items: List<GasEquipment>) = SectionCard {
    Text("Оборудование", style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.SemiBold)
    items.take(4).forEach { e ->
        Column {
            Text(e.name, fontWeight = FontWeight.Medium)
            Text(
                listOfNotNull(e.type, e.verificationDate?.let { "поверка ${it.format(DateTimeFormatter.ofPattern("dd.MM.yyyy"))}" }).joinToString(" · ").ifBlank { "Данные без срока поверки" },
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
    }
}

@Composable
private fun ServiceCard(s: ServiceCenter) {
    val context = LocalContext.current
    SectionCard {
        Row(verticalAlignment = Alignment.CenterVertically) { Icon(Icons.Outlined.SupportAgent, null, tint = MaterialTheme.colorScheme.primary); Spacer(Modifier.width(10.dp)); Text("Центр обслуживания", style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.SemiBold) }
        Text(s.name)
        if (s.phones.isNotEmpty()) {
            Text(s.phones.joinToString(" · "), color = MaterialTheme.colorScheme.primary)
            TextButton(onClick = {
                val normalized = s.phones.first().replace(Regex("[^+\\d]"), "")
                context.startActivity(Intent(Intent.ACTION_DIAL, Uri.parse("tel:$normalized")))
            }) { Icon(Icons.Outlined.Call, null); Spacer(Modifier.width(8.dp)); Text("Позвонить") }
        }
    }
}

@Composable
private fun ObjectCard(p: UserProfile) = SectionCard {
    Text("Информация об объекте", style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.SemiBold)
    p.accountNumber?.let { LabelValueRow("Лицевой счёт", maskAccount(it)) }
    p.totalAreaM2?.let { LabelValueRow("Площадь", "${it.toString().replace('.', ',')} м²") }
    p.residentsCount?.let { LabelValueRow("Проживающих", "$it") }
    p.address?.let { Text(it, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant) }
}

@Composable
private fun ErrorPane(message: String, retry: () -> Unit, modifier: Modifier = Modifier) = Box(modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
    Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(14.dp), modifier = Modifier.padding(28.dp)) {
        Icon(Icons.Outlined.CloudOff, null, Modifier.size(44.dp), tint = MaterialTheme.colorScheme.primary)
        Text(message, style = MaterialTheme.typography.titleMedium)
        Button(onClick = retry) { Text("Повторить") }
    }
}

private fun maskAccount(v: String?): String = v?.let { if (it.length <= 4) it else "••••••••${it.takeLast(4)}" } ?: "ЛС не определён"
private fun formatRub(v: Double): String = NumberFormat.getCurrencyInstance(Locale("ru", "RU")).format(v)
private fun formatReading(v: Double): String = if (v % 1.0 == 0.0) "${v.toLong()} м³" else "${v.toString().replace('.', ',')} м³"
