@file:OptIn(androidx.compose.foundation.layout.ExperimentalLayoutApi::class)

package app.gaslk.feature.home

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.widget.Toast
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.text.BasicText
import androidx.compose.foundation.text.TextAutoSize
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import app.gaslk.core.designsystem.AppThemeMode
import app.gaslk.core.designsystem.GasPullToRefresh
import app.gaslk.core.designsystem.GasTopBarTitle
import app.gaslk.core.designsystem.textAwareWidth
import app.gaslk.core.designsystem.OnScreenVisible
import app.gaslk.core.designsystem.LabelValueRow
import app.gaslk.core.designsystem.LocalAppThemeDecor
import app.gaslk.core.designsystem.LocalAppThemeMode
import app.gaslk.core.designsystem.SectionCard
import app.gaslk.core.model.*
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import java.text.NumberFormat
import java.time.LocalDate
import java.time.format.DateTimeFormatter
import java.util.Locale
import kotlin.math.absoluteValue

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
    var confirmLogout by remember { mutableStateOf(false) }
    val snackbar = remember { SnackbarHostState() }

    OnScreenVisible(vm::onVisible)

    LaunchedEffect(vm) {
        vm.effects.collect { effect ->
            when (effect) {
                HomeEffect.SessionExpired -> onSessionEnded()
                HomeEffect.LoggedOut -> onLoggedOut()
                is HomeEffect.Message -> snackbar.showSnackbar(effect.text)
            }
        }
    }

    if (confirmLogout) {
        AlertDialog(
            onDismissRequest = { confirmLogout = false },
            icon = { Icon(Icons.Outlined.Logout, contentDescription = null) },
            title = { Text("Выйти из кабинета?") },
            text = { Text("Сохранённый вход, кэш и локальный архив квитанций будут удалены с этого устройства.") },
            confirmButton = {
                Button(onClick = { confirmLogout = false; vm.logout() }) { Text("Выйти") }
            },
            dismissButton = { TextButton(onClick = { confirmLogout = false }) { Text("Отмена") } },
        )
    }

    Scaffold(
        containerColor = MaterialTheme.colorScheme.background,
        snackbarHost = { SnackbarHost(snackbar) },
        topBar = {
            TopAppBar(
                title = { GasTopBarTitle("Кабинет абонента", subtitle = "ЧМНГ · Луганск") },
                actions = {
                    IconButton(onClick = vm::refresh) { Icon(Icons.Outlined.Refresh, "Обновить") }
                    IconButton(onClick = { confirmLogout = true }) { Icon(Icons.Outlined.Logout, "Выйти") }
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

            is HomeUiState.Content -> GasPullToRefresh(
                refreshing = current.refreshing,
                onRefresh = vm::refresh,
                modifier = Modifier.fillMaxSize().padding(padding),
            ) { BoxWithConstraints(Modifier.fillMaxSize()) {
                val wide = maxWidth >= 760.dp
                val displayMeters = remember(current.data) {
                    MeterPresentationResolver.resolve(
                        meters = current.data.meters,
                        equipment = current.data.equipment,
                        readings = current.data.readings,
                    )
                }
                LazyColumn(
                    modifier = Modifier
                        .fillMaxHeight()
                        .fillMaxWidth(if (wide) .90f else 1f)
                        .align(Alignment.TopCenter),
                    contentPadding = PaddingValues(horizontal = 14.dp, vertical = 12.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp),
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
                    if (current.data.billingHistory.isNotEmpty()) {
                        item { BillingHistoryCard(current.data.billingHistory) }
                    }
                    item { EquipmentAndMeteringCard(current.data.equipment, displayMeters) }
                    item { ObjectCard(current.data.profile) }
                    if (current.data.receipts.isNotEmpty()) {
                        item { ReceiptCard(current.data.receipts.first(), onOpenReceipts) }
                    }
                    current.data.serviceCenter?.let { service -> item { ServiceCard(service) } }
                }
            } }
        }
    }
}

@Composable
private fun BillingHistoryCard(rows: List<BillingHistoryEntry>) {
    var expanded by rememberSaveable { mutableStateOf(false) }
    SectionCard {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .clickable(
                    interactionSource = remember { MutableInteractionSource() },
                    indication = null,
                ) { expanded = !expanded }
                .padding(vertical = 2.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Icon(Icons.Outlined.History, null, tint = MaterialTheme.colorScheme.primary)
            Spacer(Modifier.width(10.dp))
            Column(Modifier.weight(1f)) {
                Text("История расчётов", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold)
                Text(
                    if (expanded) "Нажмите, чтобы свернуть" else "Нажмите, чтобы показать ${rows.size} записей",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
            Icon(
                if (expanded) Icons.Outlined.ExpandLess else Icons.Outlined.ExpandMore,
                contentDescription = if (expanded) "Свернуть историю расчётов" else "Развернуть историю расчётов",
                tint = MaterialTheme.colorScheme.primary,
            )
        }
        if (expanded) {
            Spacer(Modifier.height(10.dp))
            rows.take(12).forEachIndexed { index, row ->
                if (index > 0) HorizontalDivider()
                SettlementRow(row)
            }
        }
    }
}

@Composable
private fun SettlementRow(row: BillingHistoryEntry) {
    Column(Modifier.fillMaxWidth().padding(vertical = 8.dp), verticalArrangement = Arrangement.spacedBy(3.dp)) {
        Text(row.period, fontWeight = FontWeight.SemiBold)
        FlowRow(
            Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalArrangement = Arrangement.spacedBy(2.dp),
        ) {
            Text("Начислено ${row.accrued?.rubles?.let(::formatRub) ?: "—"}", style = MaterialTheme.typography.bodySmall)
            Text("Оплачено ${row.paid?.rubles?.let(::formatRub) ?: "—"}", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.primary)
        }
        FlowRow(
            Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalArrangement = Arrangement.spacedBy(2.dp),
        ) {
            val volume = row.volumeM3?.let { NumberFormat.getNumberInstance(Locale("ru", "RU")).format(it) + " м³" } ?: "—"
            Text(volume, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            val close = row.closingBalance?.rubles
            Text("Итог ${close?.let(::formatRub) ?: "—"}", style = MaterialTheme.typography.bodySmall, fontWeight = FontWeight.Medium)
        }
    }
}

@Composable
private fun OfflineBanner(fetchedAt: Long) {
    val stamp = remember(fetchedAt) {
        if (fetchedAt <= 0L) null else java.time.Instant.ofEpochMilli(fetchedAt)
            .atZone(java.time.ZoneId.systemDefault())
            .format(DateTimeFormatter.ofPattern("dd.MM.yyyy HH:mm"))
    }
    Surface(shape = RoundedCornerShape(18.dp), color = MaterialTheme.colorScheme.secondaryContainer) {
        Row(Modifier.fillMaxWidth().padding(14.dp), verticalAlignment = Alignment.CenterVertically) {
            Icon(Icons.Outlined.CloudOff, null)
            Spacer(Modifier.width(10.dp))
            Column {
                Text("Офлайн-данные", fontWeight = FontWeight.SemiBold)
                Text(
                    (stamp?.let { "Показана сохранённая копия от $it." } ?: "Показана сохранённая копия.") +
                        " Потяните вниз, чтобы получить актуальные данные.",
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
    val decor = LocalAppThemeDecor.current
    Box {
        Surface(
            onClick = { if (data.accounts.isNotEmpty()) setExpanded(true) },
            shape = RoundedCornerShape(20.dp),
            color = decor.accountSelectorContainer,
            modifier = Modifier.fillMaxWidth(),
        ) {
            Row(
                Modifier.padding(horizontal = 14.dp, vertical = 10.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Icon(Icons.Outlined.Home, null, tint = MaterialTheme.colorScheme.primary)
                Spacer(Modifier.width(12.dp))
                Column(Modifier.weight(1f)) {
                    Text("Текущий объект", fontWeight = FontWeight.SemiBold, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    Text(
                        HomePresentationRules.maskAccount(current?.number ?: data.profile.accountNumber),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
                if (data.accounts.isNotEmpty()) Icon(Icons.Outlined.ExpandMore, "Выбрать объект")
            }
        }
        DropdownMenu(expanded = expanded, onDismissRequest = { setExpanded(false) }) {
            data.accounts.forEach { account ->
                DropdownMenuItem(
                    text = {
                        Column {
                            Text(account.label ?: "Лицевой счёт")
                            Text(HomePresentationRules.maskAccount(account.number), style = MaterialTheme.typography.bodySmall)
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

private data class FinancialPresentation(
    val title: String,
    val status: String,
    val headline: Double,
    val toPay: Double,
    val contextLine: String? = null,
)

private fun financialPresentation(balance: Balance, history: List<BillingHistoryEntry> = emptyList()): FinancialPresentation {
    val raw = balance.headline?.rubles ?: 0.0
    return when (balance.headlineKind) {
        BalanceKind.DEBT -> FinancialPresentation(
            title = "Задолженность",
            status = "Требуется оплата",
            headline = raw.absoluteValue,
            toPay = raw.absoluteValue,
            contextLine = debtContextLine(balance.debtPeriod, history.firstOrNull()?.period),
        )
        BalanceKind.OVERPAYMENT -> FinancialPresentation("Переплата", "Есть переплата", raw.absoluteValue, 0.0)
        BalanceKind.ZERO -> FinancialPresentation("Оплачено полностью", "Нет задолженности", 0.0, 0.0)
        BalanceKind.UNKNOWN -> FinancialPresentation("Расчёты", "Статус расчётов", raw.absoluteValue, 0.0)
    }
}

/**
 * Which settlement the amount belongs to. The cabinet's ledger names the period explicitly
 * ("Ноябрь 2026"); "прошлый период" was misleading when the debt arose in the current month.
 */
private fun debtContextLine(period: DebtPeriod?, ledgerPeriod: String?): String? {
    ledgerPeriod?.takeIf { it.isNotBlank() }?.let { return "По расчёту за ${it.lowercase()}" }
    if (period == null) return null
    val month = listOf(
        "январь", "февраль", "март", "апрель", "май", "июнь",
        "июль", "август", "сентябрь", "октябрь", "ноябрь", "декабрь",
    ).getOrNull(period.month - 1) ?: return null
    return "Долг на начало: $month ${period.year}"
}

@Composable
private fun SubscriberBalanceHero(data: DashboardSnapshot, onPay: () -> Unit) {
    val decor = LocalAppThemeDecor.current
    val mode = LocalAppThemeMode.current
    val finance = remember(data.balance, data.billingHistory) { financialPresentation(data.balance, data.billingHistory) }
    val shape = RoundedCornerShape(26.dp)
    val gradient = Brush.linearGradient(listOf(decor.heroStart, decor.heroMiddle, decor.heroEnd))

    BoxWithConstraints(
        Modifier.fillMaxWidth().clip(shape).background(gradient),
    ) {
        // Two columns only when there is room for the amount and the subscriber at the active
        // font scale; large fonts or display zoom fall back to the stacked layout.
        val heroWidth = textAwareWidth(maxWidth)
        ColdWatermark(
            color = if (decor.useLightHero) MaterialTheme.colorScheme.primary else Color.White,
            modifier = Modifier.matchParentSize(),
        )

        Column(
            Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            if (heroWidth < 380.dp) {
                Column(verticalArrangement = Arrangement.spacedBy(16.dp)) {
                    FinanceSummary(finance, Modifier.fillMaxWidth())
                    HorizontalDivider(color = decor.heroDivider)
                    SubscriberPane(data.profile, Modifier.fillMaxWidth())
                }
            } else {
                Row(
                    Modifier.fillMaxWidth().height(IntrinsicSize.Min),
                    horizontalArrangement = Arrangement.spacedBy(16.dp),
                ) {
                    FinanceSummary(finance, Modifier.weight(.48f))
                    VerticalDivider(Modifier.fillMaxHeight().width(1.dp), color = decor.heroDivider)
                    SubscriberPane(data.profile, Modifier.weight(.52f))
                }
            }
            HorizontalDivider(color = decor.heroDivider)
            MetricsRow(data.balance, finance.toPay)
            if (mode != AppThemeMode.ICE_GLASS && data.balance.headlineKind != BalanceKind.DEBT) {
                Text(
                    when (data.balance.headlineKind) {
                        BalanceKind.OVERPAYMENT -> "Переплата будет учтена в следующих начислениях."
                        BalanceKind.ZERO -> "Текущая задолженность отсутствует."
                        BalanceKind.UNKNOWN -> "Данные расчётов показаны без предположений о задолженности."
                        BalanceKind.DEBT -> ""
                    },
                    color = decor.heroMuted,
                    style = MaterialTheme.typography.bodySmall,
                )
            }
            PayButton(onPay)
        }
    }
}

@Composable
private fun FinanceSummary(finance: FinancialPresentation, modifier: Modifier = Modifier) {
    val decor = LocalAppThemeDecor.current
    Column(modifier, verticalArrangement = Arrangement.spacedBy(7.dp)) {
        Surface(color = decor.heroStatSurface, shape = RoundedCornerShape(22.dp)) {
            Row(
                Modifier.padding(horizontal = 11.dp, vertical = 5.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                Icon(
                    when (finance.title) {
                        "Задолженность" -> Icons.Outlined.Payment
                        "Оплачено полностью" -> Icons.Outlined.CheckCircle
                        else -> Icons.Outlined.AcUnit
                    },
                    null,
                    tint = decor.heroContent,
                    modifier = Modifier.size(15.dp),
                )
                Text(
                    finance.status,
                    color = decor.heroContent,
                    style = MaterialTheme.typography.labelMedium,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
        }
        BasicText(
            text = finance.title,
            style = MaterialTheme.typography.titleMedium.copy(color = decor.heroMuted),
            maxLines = 1,
            softWrap = false,
            autoSize = TextAutoSize.StepBased(minFontSize = 11.sp, maxFontSize = 16.sp, stepSize = 0.5.sp),
        )
        finance.contextLine?.let {
            Text(
                it,
                color = decor.heroMuted,
                style = MaterialTheme.typography.labelSmall,
                maxLines = 2,
            )
        }
        // Large debts ("123 456,78 ₽") used to be clipped in the narrow half of the hero card.
        BasicText(
            text = formatRub(finance.headline),
            style = TextStyle(
                color = decor.heroContent,
                fontWeight = FontWeight.Bold,
                fontSize = 30.sp,
                lineHeight = 34.sp,
            ),
            maxLines = 1,
            softWrap = false,
            autoSize = TextAutoSize.StepBased(minFontSize = 18.sp, maxFontSize = 30.sp, stepSize = 1.sp),
        )
    }
}

@Composable
private fun MetricsRow(balance: Balance, toPay: Double) {
    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        Metric(Icons.Outlined.ReceiptLong, "Начислено", formatRub(balance.accrued?.rubles ?: 0.0), Modifier.weight(1f))
        Metric(Icons.Outlined.CheckCircle, "Оплачено", formatRub(balance.paid?.rubles ?: 0.0), Modifier.weight(1f))
        Metric(Icons.Outlined.Payment, "К оплате", formatRub(toPay), Modifier.weight(1f))
    }
}

@Composable
private fun Metric(
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    label: String,
    value: String,
    modifier: Modifier,
) {
    val decor = LocalAppThemeDecor.current
    Surface(modifier = modifier, color = decor.heroStatSurface, shape = RoundedCornerShape(16.dp)) {
        Column(
            Modifier.padding(horizontal = 6.dp, vertical = 9.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(4.dp),
        ) {
            Icon(icon, null, tint = decor.heroContent, modifier = Modifier.size(18.dp))
            BasicText(
                text = label,
                style = MaterialTheme.typography.labelSmall.copy(color = decor.heroMuted),
                maxLines = 1,
                softWrap = false,
                autoSize = TextAutoSize.StepBased(minFontSize = 8.sp, maxFontSize = 11.sp, stepSize = 0.5.sp),
            )
            BasicText(
                text = value,
                style = MaterialTheme.typography.bodySmall.copy(color = decor.heroContent, fontWeight = FontWeight.SemiBold),
                maxLines = 1,
                softWrap = false,
                autoSize = TextAutoSize.StepBased(minFontSize = 8.sp, maxFontSize = 12.sp, stepSize = 0.5.sp),
            )
        }
    }
}

@Composable
private fun SubscriberPane(profile: UserProfile, modifier: Modifier = Modifier) {
    val decor = LocalAppThemeDecor.current
    Column(modifier, verticalArrangement = Arrangement.spacedBy(6.dp)) {
        Surface(shape = RoundedCornerShape(22.dp), color = decor.heroStatSurface) {
            Row(
                Modifier.padding(horizontal = 11.dp, vertical = 5.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                Icon(Icons.Outlined.Person, null, tint = decor.heroContent, modifier = Modifier.size(15.dp))
                Text("Абонент", color = decor.heroContent, style = MaterialTheme.typography.labelMedium)
            }
        }
        Text(
            profile.fullName?.takeIf { it.isNotBlank() } ?: "Данные абонента",
            fontSize = 16.sp,
            lineHeight = 20.sp,
            fontWeight = FontWeight.SemiBold,
            color = decor.heroContent,
            maxLines = 3,
            overflow = TextOverflow.Ellipsis,
        )
        Spacer(Modifier.height(2.dp))
        Text("Лицевой счёт", color = decor.heroMuted, style = MaterialTheme.typography.labelSmall)
        CopyableAccountNumber(profile.accountNumber, decor.heroContent)
        profile.address?.takeIf { it.isNotBlank() }?.let { address ->
            Spacer(Modifier.height(2.dp))
            HorizontalDivider(color = decor.heroDivider)
            Text("Объект", color = decor.heroMuted, style = MaterialTheme.typography.labelSmall)
            Text(
                HomePresentationRules.compactAddress(address),
                color = decor.heroContent,
                fontSize = 13.5.sp,
                lineHeight = 17.sp,
                maxLines = 4,
                overflow = TextOverflow.Ellipsis,
            )
        }
    }
}

@Composable
private fun PayButton(onPay: () -> Unit) {
    val decor = LocalAppThemeDecor.current
    Button(
        onClick = onPay,
        modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp),
        shape = RoundedCornerShape(22.dp),
        colors = ButtonDefaults.buttonColors(
            containerColor = decor.heroPayContainer,
            contentColor = decor.heroPayContent,
        ),
    ) {
        Icon(Icons.Outlined.Payment, null)
        Spacer(Modifier.width(10.dp))
        Text("Оплатить", fontWeight = FontWeight.Bold, style = MaterialTheme.typography.titleMedium)
    }
}

@Composable
private fun CopyableAccountNumber(accountNumber: String?, color: Color) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var pendingCopy by remember(accountNumber) { mutableStateOf<Job?>(null) }
    val visible = HomePresentationRules.maskAccount(accountNumber)
    val payload = HomePresentationRules.accountCopyPayload(accountNumber)
    Row(
        modifier = Modifier
            .semantics { contentDescription = "Лицевой счёт $visible. Нажмите, чтобы скопировать полный номер." }
            .clickable(enabled = payload != null) {
                pendingCopy?.cancel()
                pendingCopy = scope.launch {
                    delay(HomePresentationRules.ACCOUNT_COPY_DELAY_MS)
                    payload?.let { copyAccountNumber(context, it) }
                }
            }
            .padding(vertical = 2.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(7.dp),
    ) {
        Text(visible, color = color, fontWeight = FontWeight.Medium)
        if (payload != null) Icon(Icons.Outlined.ContentCopy, null, tint = color.copy(alpha = .88f), modifier = Modifier.size(17.dp))
    }
}

private fun copyAccountNumber(context: Context, accountNumber: String) {
    val clipboard = context.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
    clipboard.setPrimaryClip(ClipData.newPlainText("Лицевой счёт", accountNumber))
    Toast.makeText(context, "Лицевой номер скопирован", Toast.LENGTH_SHORT).show()
}

@Composable
private fun ColdWatermark(color: Color, modifier: Modifier = Modifier) {
    Canvas(modifier) {
        val c = color.copy(alpha = .055f)
        val stroke = Stroke(width = 1.2.dp.toPx())
        val step = size.width / 7f
        repeat(8) { index ->
            val x = index * step
            drawCircle(c, radius = size.minDimension * (.09f + index * .008f), center = androidx.compose.ui.geometry.Offset(x, size.height * .82f), style = stroke)
        }
        drawLine(c, androidx.compose.ui.geometry.Offset(0f, size.height * .70f), androidx.compose.ui.geometry.Offset(size.width, size.height * .48f), strokeWidth = 1.dp.toPx())
        drawLine(c, androidx.compose.ui.geometry.Offset(0f, size.height * .78f), androidx.compose.ui.geometry.Offset(size.width, size.height * .58f), strokeWidth = 1.dp.toPx())
    }
}

private data class EquipmentDisplay(
    val name: String,
    val type: String?,
    val serial: String?,
    val verificationDate: LocalDate?,
    val meter: GasMeter?,
)

/** Only meters are subject to metrological verification; stoves and boilers are not. */
private fun EquipmentDisplay.isMeter(): Boolean =
    meter != null || type?.contains("сч", ignoreCase = true) == true || name.contains("счетчик", true) || name.contains("счётчик", true)

private fun equipmentDisplayRows(equipment: List<GasEquipment>, meters: List<GasMeter>): List<EquipmentDisplay> {
    if (equipment.isEmpty()) {
        return meters.map { meter ->
            EquipmentDisplay(meter.name, "Счётчик", meter.serialNumber, meter.nextVerificationDate, meter)
        }
    }
    return equipment.map { item ->
        val meter = meters.firstOrNull { candidate ->
            !item.serialNumber.isNullOrBlank() && item.serialNumber == candidate.serialNumber
        } ?: meters.firstOrNull { candidate ->
            candidate.name.contains(item.name, ignoreCase = true) || item.name.contains(candidate.name, ignoreCase = true)
        }
        EquipmentDisplay(
            name = item.name,
            type = item.type,
            serial = item.serialNumber ?: meter?.serialNumber,
            verificationDate = item.verificationDate ?: meter?.nextVerificationDate,
            meter = meter,
        )
    }
}

@Composable
private fun EquipmentAndMeteringCard(equipment: List<GasEquipment>, meters: List<GasMeter>) = SectionCard {
    val today = remember { LocalDate.now() }
    val rows = remember(equipment, meters) { equipmentDisplayRows(equipment, meters) }
    val meterRows = rows.filter { it.isMeter() }
    val knownDates = meterRows.count { it.verificationDate != null }
    val unknownDates = meterRows.size - knownDates

    Text("Оборудование и учёт", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold)
    FlowRow(horizontalArrangement = Arrangement.spacedBy(14.dp), verticalArrangement = Arrangement.spacedBy(2.dp)) {
        Text("Всего ${rows.size}", style = MaterialTheme.typography.bodySmall)
        if (meterRows.isNotEmpty()) {
            Text("Счётчиков: ${meterRows.size}", style = MaterialTheme.typography.bodySmall)
            if (unknownDates > 0) {
                Text("Без даты поверки: $unknownDates", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
        }
    }
    Text(
        "Поверка нужна только счётчикам. Если сервер не передал дату, приложение не считает счётчик просроченным.",
        style = MaterialTheme.typography.bodySmall,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
    )

    if (rows.isEmpty()) {
        Text("Для текущего объекта оборудование не найдено.", color = MaterialTheme.colorScheme.onSurfaceVariant)
        return@SectionCard
    }

    rows.forEachIndexed { index, row ->
        if (index > 0) HorizontalDivider()
        EquipmentRow(row, today)
    }
}

@Composable
private fun EquipmentRow(item: EquipmentDisplay, today: LocalDate) {
    val date = item.verificationDate
    val isPast = date?.isBefore(today) == true
    val dueSoon = date != null && !isPast && !date.isAfter(today.plusDays(90))
    val looksMeter = item.isMeter()

    // Two columns only: picture + text. The status badge sits under the name instead of a
    // third column, which on narrow or zoomed screens left the name a few characters wide.
    Row(
        Modifier.fillMaxWidth().padding(vertical = 7.dp),
        verticalAlignment = Alignment.Top,
    ) {
        Surface(
            modifier = Modifier.size(48.dp),
            shape = RoundedCornerShape(14.dp),
            color = MaterialTheme.colorScheme.surfaceContainerLow,
        ) {
            if (looksMeter) {
                val drawable = when (MeterVisualCatalog.resolve(item.name)) {
                    MeterVisualKind.VIZAR -> R.drawable.ic_meter_vizar
                    MeterVisualKind.GENERIC -> R.drawable.ic_meter_generic
                }
                Image(painterResource(drawable), "Счётчик ${item.name}", Modifier.padding(6.dp))
            } else {
                Box(contentAlignment = Alignment.Center) {
                    Icon(
                        if (item.type?.contains("плит", true) == true) Icons.Outlined.LocalFireDepartment else Icons.Outlined.Build,
                        null,
                        modifier = Modifier.size(24.dp),
                        tint = MaterialTheme.colorScheme.primary,
                    )
                }
            }
        }
        Spacer(Modifier.width(12.dp))
        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(3.dp)) {
            Text(
                item.name,
                style = MaterialTheme.typography.titleSmall,
                fontWeight = FontWeight.SemiBold,
                maxLines = 3,
                overflow = TextOverflow.Ellipsis,
            )
            Text(
                item.type ?: "Тип не указан",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
            )
            item.serial?.takeIf { it.isNotBlank() && !item.name.contains(it) }?.let {
                Text("№ $it", style = MaterialTheme.typography.bodySmall)
            }
            item.meter?.lastReading?.let {
                Text("Последнее показание: ${formatReading(it)}", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.primary)
            }
            if (looksMeter) FlowRow(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalArrangement = Arrangement.spacedBy(4.dp),
                itemVerticalAlignment = Alignment.CenterVertically,
            ) {
                when {
                    date == null -> VerificationBadge("Дата поверки не указана", Icons.Outlined.HelpOutline, MaterialTheme.colorScheme.surfaceContainerHigh, MaterialTheme.colorScheme.onSurfaceVariant)
                    isPast -> VerificationBadge("Дата поверки прошла", Icons.Outlined.Info, MaterialTheme.colorScheme.tertiaryContainer, MaterialTheme.colorScheme.onTertiaryContainer)
                    dueSoon -> VerificationBadge("Поверка скоро", Icons.Outlined.Schedule, MaterialTheme.colorScheme.tertiaryContainer, MaterialTheme.colorScheme.onTertiaryContainer)
                    else -> VerificationBadge("Поверка до", Icons.Outlined.CheckCircle, MaterialTheme.colorScheme.secondaryContainer, MaterialTheme.colorScheme.onSecondaryContainer)
                }
                date?.let {
                    Text(
                        it.format(DateTimeFormatter.ofPattern("dd.MM.yyyy")),
                        style = MaterialTheme.typography.bodySmall,
                        fontWeight = FontWeight.SemiBold,
                    )
                }
            }
        }
    }
}

@Composable
private fun VerificationBadge(
    label: String,
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    container: Color,
    content: Color,
) {
    Surface(shape = MaterialTheme.shapes.extraLarge, color = container) {
        Row(
            Modifier.padding(horizontal = 8.dp, vertical = 4.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(4.dp),
        ) {
            Icon(icon, null, Modifier.size(14.dp), tint = content)
            Text(label, style = MaterialTheme.typography.labelSmall, color = content, maxLines = 1)
        }
    }
}

@Composable
private fun ObjectCard(profile: UserProfile) = SectionCard {
    Text("Информация об объекте", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold)
    profile.totalAreaM2?.let { LabelValueRow("Площадь", "${formatDecimal(it)} м²") }
    profile.residentsCount?.let { LabelValueRow("Проживающих", "$it") }
    profile.accountNumber?.let {
        Row(
            Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text("Лицевой счёт", style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
            CopyableAccountNumber(it, MaterialTheme.colorScheme.onSurface)
        }
    }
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
            Text("Ваш центр обслуживания", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold)
        }
        Text(
            service.department?.takeIf { it.isNotBlank() } ?: "Газоснабжение и учёт газа",
            style = MaterialTheme.typography.bodyLarge,
            fontWeight = FontWeight.SemiBold,
        )
        HorizontalDivider()
        LabelValueRow("Название", service.name)
        if (service.phones.isEmpty()) {
            LabelValueRow("Телефон", "Не указан")
        } else {
            Text("Телефоны", style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
            // Compact list: each number is one tappable row instead of a padded button with a
            // separate label column, which left large empty gaps between numbers.
            Column {
                service.phones.forEach { phone ->
                    Row(
                        Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(12.dp))
                            .clickable {
                                val normalized = phone.replace(Regex("[^+\\d]"), "")
                                runCatching { context.startActivity(Intent(Intent.ACTION_DIAL, Uri.parse("tel:$normalized"))) }
                                    .onFailure { Toast.makeText(context, "На устройстве нет приложения для звонков", Toast.LENGTH_SHORT).show() }
                            }
                            .padding(vertical = 8.dp, horizontal = 4.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Icon(Icons.Outlined.Call, null, Modifier.size(18.dp), tint = MaterialTheme.colorScheme.primary)
                        Spacer(Modifier.width(10.dp))
                        Text(phone, color = MaterialTheme.colorScheme.primary, fontWeight = FontWeight.Medium)
                    }
                }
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
        verticalArrangement = Arrangement.spacedBy(12.dp),
        modifier = Modifier.padding(28.dp),
    ) {
        Icon(Icons.Outlined.CloudOff, null, Modifier.size(44.dp), tint = MaterialTheme.colorScheme.primary)
        Text(message, style = MaterialTheme.typography.titleMedium)
        Button(onClick = retry) { Text("Повторить") }
    }
}

private fun formatRub(value: Double): String = NumberFormat
    .getCurrencyInstance(Locale("ru", "RU"))
    .format(value)
    .replace('\u00A0', ' ')

private fun formatReading(value: Double): String = if (value % 1.0 == 0.0) {
    value.toLong().toString()
} else {
    String.format(Locale.US, "%.3f", value).trimEnd('0').trimEnd('.').replace('.', ',')
}

private fun formatDecimal(value: Double): String = NumberFormat.getNumberInstance(Locale("ru", "RU"))
    .apply { maximumFractionDigits = 2 }
    .format(value)
    .replace('\u00A0', ' ')
