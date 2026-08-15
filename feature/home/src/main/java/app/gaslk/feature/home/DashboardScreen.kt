package app.gaslk.feature.home

import android.content.Intent
import android.net.Uri
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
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
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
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
@Suppress("UNUSED_PARAMETER")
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
                title = { Text("ЧМНГ · Кабинет абонента", fontWeight = FontWeight.SemiBold) },
                actions = {
                    IconButton(onClick = vm::refresh) { Icon(Icons.Outlined.Refresh, "Обновить") }
                    IconButton(onClick = vm::logout) { Icon(Icons.Outlined.Logout, "Выйти") }
                },
            )
        },
    ) { padding ->
        when (val current = state) {
            HomeUiState.Loading -> Box(
                Modifier.fillMaxSize().padding(padding),
                contentAlignment = Alignment.Center,
            ) { CircularProgressIndicator() }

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
                            data = current.data,
                            expanded = accountMenu,
                            setExpanded = { accountMenu = it },
                            select = { selector ->
                                accountMenu = false
                                vm.selectAccount(selector)
                            },
                            manage = onOpenAccounts,
                        )
                    }

                    item { SubscriberBalanceHero(current.data, onOpenPayments) }
                    item { MeteringDevicesCard(current.data.meters) }
                    item { ObjectCard(current.data.profile) }

                    if (current.data.receipts.isNotEmpty()) {
                        item { ReceiptCard(current.data.receipts.first(), onOpenReceipts) }
                    }
                    current.data.serviceCenter?.let { service -> item { ServiceCard(service) } }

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
                Text(
                    "Показана сохранённая копия от $stamp. Операции отправки требуют интернет.",
                    style = MaterialTheme.typography.bodySmall,
                )
            }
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
    val current = data.accounts.firstOrNull { it.isCurrent }
        ?: data.accounts.firstOrNull { it.number == data.profile.accountNumber }

    Box {
        Surface(
            onClick = { if (data.accounts.isNotEmpty()) setExpanded(true) },
            shape = RoundedCornerShape(20.dp),
            color = MaterialTheme.colorScheme.surfaceContainer,
            modifier = Modifier.fillMaxWidth(),
        ) {
            Row(Modifier.padding(horizontal = 16.dp, vertical = 14.dp), verticalAlignment = Alignment.CenterVertically) {
                Icon(Icons.Outlined.Home, null, tint = MaterialTheme.colorScheme.primary)
                Spacer(Modifier.width(12.dp))
                Column(Modifier.weight(1f)) {
                    Text("Текущий объект", fontWeight = FontWeight.SemiBold)
                    Text(
                        maskAccount(current?.number ?: data.profile.accountNumber),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
                if (data.accounts.isNotEmpty()) Icon(Icons.Outlined.ExpandMore, null)
            }
        }

        DropdownMenu(expanded = expanded, onDismissRequest = { setExpanded(false) }) {
            data.accounts.forEach { account ->
                DropdownMenuItem(
                    text = {
                        Column {
                            Text(account.label ?: "Лицевой счёт")
                            Text(maskAccount(account.number), style = MaterialTheme.typography.bodySmall)
                        }
                    },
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
private fun SubscriberBalanceHero(data: DashboardSnapshot, onPay: () -> Unit) {
    val shape = RoundedCornerShape(28.dp)
    val gradient = Brush.linearGradient(
        colors = listOf(MaterialTheme.colorScheme.primary, MaterialTheme.colorScheme.tertiary),
    )

    BoxWithConstraints(
        Modifier
            .fillMaxWidth()
            .clip(shape)
            .background(gradient),
    ) {
        FlameWatermark(
            Modifier
                .align(Alignment.CenterEnd)
                .fillMaxHeight()
                .width(180.dp)
                .padding(12.dp),
        )

        if (maxWidth < 350.dp) {
            Column(Modifier.fillMaxWidth().padding(20.dp), verticalArrangement = Arrangement.spacedBy(16.dp)) {
                FinancePane(data.balance, onPay, Modifier.fillMaxWidth())
                HorizontalDivider(color = Color.White.copy(alpha = .22f))
                SubscriberPane(data.profile, Modifier.fillMaxWidth())
            }
        } else {
            Row(
                Modifier.fillMaxWidth().height(IntrinsicSize.Min).padding(20.dp),
                horizontalArrangement = Arrangement.spacedBy(18.dp),
            ) {
                FinancePane(data.balance, onPay, Modifier.weight(.47f))
                VerticalDivider(
                    modifier = Modifier.fillMaxHeight().width(1.dp),
                    color = Color.White.copy(alpha = .24f),
                )
                SubscriberPane(data.profile, Modifier.weight(.53f))
            }
        }
    }
}

@Composable
private fun FinancePane(balance: Balance, onPay: () -> Unit, modifier: Modifier = Modifier) {
    val amount = balance.headline?.rubles ?: 0.0
    val title = when (balance.headlineKind) {
        BalanceKind.DEBT -> "Задолженность"
        BalanceKind.OVERPAYMENT -> "Переплата"
        else -> "Баланс"
    }

    Column(modifier, verticalArrangement = Arrangement.spacedBy(12.dp)) {
        Text(title, color = Color.White.copy(alpha = .86f), style = MaterialTheme.typography.titleMedium)
        Text(
            formatRub(amount),
            style = MaterialTheme.typography.displaySmall,
            color = Color.White,
            fontWeight = FontWeight.Bold,
        )
        Row(horizontalArrangement = Arrangement.spacedBy(18.dp)) {
            balance.accrued?.let { MiniStat("Начислено", formatRub(it.rubles)) }
            balance.paid?.let { MiniStat("Оплачено", formatRub(it.rubles)) }
        }
        Button(
            onClick = onPay,
            colors = ButtonDefaults.buttonColors(
                containerColor = Color.White,
                contentColor = MaterialTheme.colorScheme.primary,
            ),
        ) {
            Icon(Icons.Outlined.Payment, null)
            Spacer(Modifier.width(8.dp))
            Text("Оплатить")
        }
    }
}

@Composable
private fun SubscriberPane(profile: UserProfile, modifier: Modifier = Modifier) {
    Column(modifier, verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Surface(
            shape = MaterialTheme.shapes.extraLarge,
            color = Color.White.copy(alpha = .13f),
        ) {
            Text(
                "Абонент",
                modifier = Modifier.padding(horizontal = 12.dp, vertical = 5.dp),
                color = Color.White.copy(alpha = .9f),
                style = MaterialTheme.typography.labelLarge,
            )
        }

        Text(
            profile.fullName?.takeIf { it.isNotBlank() } ?: "Данные абонента",
            style = MaterialTheme.typography.titleLarge,
            fontWeight = FontWeight.Bold,
            color = Color.White,
            maxLines = 3,
            overflow = TextOverflow.Ellipsis,
        )

        Text("Лицевой счёт", color = Color.White.copy(alpha = .68f), style = MaterialTheme.typography.bodySmall)
        Text(maskAccount(profile.accountNumber), color = Color.White, fontWeight = FontWeight.Medium)

        profile.address?.takeIf { it.isNotBlank() }?.let { address ->
            Spacer(Modifier.height(2.dp))
            Text("Объект", color = Color.White.copy(alpha = .68f), style = MaterialTheme.typography.bodySmall)
            Text(
                address,
                color = Color.White,
                style = MaterialTheme.typography.bodyMedium,
                maxLines = 3,
                overflow = TextOverflow.Ellipsis,
            )
        }
    }
}

@Composable
private fun FlameWatermark(modifier: Modifier = Modifier) {
    Canvas(modifier) {
        val w = size.width
        val h = size.height
        val path = Path().apply {
            moveTo(w * .53f, h * .92f)
            cubicTo(w * .30f, h * .76f, w * .31f, h * .54f, w * .48f, h * .35f)
            cubicTo(w * .58f, h * .23f, w * .62f, h * .13f, w * .59f, h * .05f)
            cubicTo(w * .87f, h * .24f, w * .95f, h * .48f, w * .82f, h * .65f)
            cubicTo(w * .75f, h * .75f, w * .73f, h * .85f, w * .79f, h * .92f)
        }
        drawPath(path, color = Color.White.copy(alpha = .16f), style = Stroke(width = 1.7.dp.toPx()))

        val inner = Path().apply {
            moveTo(w * .60f, h * .91f)
            cubicTo(w * .48f, h * .80f, w * .50f, h * .67f, w * .60f, h * .56f)
            cubicTo(w * .66f, h * .50f, w * .70f, h * .42f, w * .68f, h * .34f)
            cubicTo(w * .82f, h * .48f, w * .83f, h * .67f, w * .73f, h * .78f)
            cubicTo(w * .68f, h * .84f, w * .66f, h * .88f, w * .69f, h * .92f)
        }
        drawPath(inner, color = Color.White.copy(alpha = .13f), style = Stroke(width = 1.4.dp.toPx()))
    }
}

@Composable
private fun MiniStat(label: String, value: String) {
    Column {
        Text(label, style = MaterialTheme.typography.labelMedium, color = Color.White.copy(alpha = .70f))
        Text(value, color = Color.White, fontWeight = FontWeight.SemiBold)
    }
}

@Composable
private fun MeteringDevicesCard(meters: List<GasMeter>) = SectionCard {
    val today = remember { LocalDate.now() }
    var expanded by remember(meters.map { it.operationKey }) { mutableStateOf(false) }
    val overdue = remember(meters, today) {
        meters.count { meter -> meter.nextVerificationDate?.isBefore(today) == true }
    }

    Text("Приборы учёта", style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.SemiBold)
    Row(horizontalArrangement = Arrangement.spacedBy(16.dp)) {
        Text("Всего ${meters.size}", style = MaterialTheme.typography.bodySmall)
        if (overdue > 0) {
            Text("Просрочено поверок $overdue", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.error)
        }
    }

    if (meters.isEmpty()) {
        Text(
            "Для текущего объекта приборы учёта не найдены.",
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        return@SectionCard
    }

    val visibleMeters = if (expanded) meters else meters.take(1)
    visibleMeters.forEachIndexed { index, meter ->
        HorizontalDivider()
        MeterRow(meter, today)
        if (index < visibleMeters.lastIndex) Spacer(Modifier.height(2.dp))
    }

    if (meters.size > 1) {
        HorizontalDivider()
        TextButton(
            onClick = { expanded = !expanded },
            modifier = Modifier.align(Alignment.CenterHorizontally),
        ) {
            Text(
                if (expanded) "Свернуть список"
                else "Показать все ${meters.size} прибора учёта · текущий объект",
            )
        }
    }
}

@Composable
private fun MeterRow(meter: GasMeter, today: LocalDate) {
    val verificationDate = meter.nextVerificationDate
    val overdue = verificationDate?.isBefore(today) == true
    val dueSoon = verificationDate != null && !overdue && !verificationDate.isAfter(today.plusDays(90))
    val visual = MeterVisualCatalog.resolve(meter.name)
    val drawable = when (visual) {
        MeterVisualKind.VIZAR -> R.drawable.ic_meter_vizar
        MeterVisualKind.GENERIC -> R.drawable.ic_meter_generic
    }

    Row(
        Modifier.fillMaxWidth().padding(vertical = 4.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Surface(
            modifier = Modifier.size(78.dp),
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

        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(3.dp)) {
            Text(meter.name, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold)
            Text("Счётчик газа", style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
            meter.serialNumber?.takeIf { it.isNotBlank() }?.let {
                Text("№ $it", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
        }

        Column(horizontalAlignment = Alignment.End, verticalArrangement = Arrangement.spacedBy(5.dp)) {
            when {
                overdue -> StatusBadge("Просрочена поверка", MaterialTheme.colorScheme.errorContainer, MaterialTheme.colorScheme.onErrorContainer)
                dueSoon -> StatusBadge("Поверка скоро", MaterialTheme.colorScheme.tertiaryContainer, MaterialTheme.colorScheme.onTertiaryContainer)
                verificationDate != null -> StatusBadge("Поверка в норме", MaterialTheme.colorScheme.secondaryContainer, MaterialTheme.colorScheme.onSecondaryContainer)
            }
            verificationDate?.let {
                Text(
                    "Поверка до ${it.format(DateTimeFormatter.ofPattern("dd.MM.yyyy"))}",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }
    }
}

@Composable
private fun StatusBadge(label: String, container: Color, content: Color) {
    Surface(shape = MaterialTheme.shapes.extraLarge, color = container) {
        Row(
            Modifier.padding(horizontal = 10.dp, vertical = 5.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(5.dp),
        ) {
            Icon(Icons.Outlined.Schedule, null, Modifier.size(16.dp), tint = content)
            Text(label, style = MaterialTheme.typography.labelMedium, color = content)
        }
    }
}

@Composable
private fun ObjectCard(profile: UserProfile) = SectionCard {
    Text("Информация об объекте", style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.SemiBold)
    profile.totalAreaM2?.let { LabelValueRow("Площадь", "${it.toString().replace('.', ',')} м²") }
    profile.residentsCount?.let { LabelValueRow("Проживающих", "$it") }
    profile.accountNumber?.let { LabelValueRow("Лицевой счёт", maskAccount(it)) }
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
private fun ErrorPane(message: String, retry: () -> Unit, modifier: Modifier = Modifier) = Box(
    modifier.fillMaxSize(),
    contentAlignment = Alignment.Center,
) {
    Column(
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(14.dp),
        modifier = Modifier.padding(28.dp),
    ) {
        Icon(Icons.Outlined.CloudOff, null, Modifier.size(44.dp), tint = MaterialTheme.colorScheme.primary)
        Text(message, style = MaterialTheme.typography.titleMedium)
        Button(onClick = retry) { Text("Повторить") }
    }
}

private fun maskAccount(value: String?): String = value?.let {
    if (it.length <= 4) it else "••••••••${it.takeLast(4)}"
} ?: "ЛС не определён"

private fun formatRub(value: Double): String = NumberFormat.getCurrencyInstance(Locale("ru", "RU")).format(value)
