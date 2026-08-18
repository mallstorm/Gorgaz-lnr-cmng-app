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
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import app.gaslk.core.designsystem.AppThemeMode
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
                title = {
                    Text(
                        "ЧМНГ · Кабинет абонента",
                        fontWeight = FontWeight.SemiBold,
                    )
                },
                actions = {
                    IconButton(onClick = vm::refresh) {
                        Icon(Icons.Outlined.Refresh, contentDescription = "Обновить")
                    }
                    IconButton(onClick = vm::logout) {
                        Icon(Icons.Outlined.Logout, contentDescription = "Выйти")
                    }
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
                        .fillMaxWidth(if (wide) 0.90f else 1f)
                        .align(Alignment.TopCenter),
                    contentPadding = PaddingValues(horizontal = 18.dp, vertical = 14.dp),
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
                    item { MeteringDevicesCard(displayMeters) }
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
            Icon(Icons.Outlined.CloudOff, contentDescription = null)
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
    val decor = LocalAppThemeDecor.current

    Box {
        Surface(
            onClick = { if (data.accounts.isNotEmpty()) setExpanded(true) },
            shape = RoundedCornerShape(20.dp),
            color = decor.accountSelectorContainer,
            modifier = Modifier.fillMaxWidth(),
        ) {
            Row(
                Modifier.padding(horizontal = 16.dp, vertical = 13.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Icon(Icons.Outlined.Home, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
                Spacer(Modifier.width(12.dp))
                Column(Modifier.weight(1f)) {
                    Text("Текущий объект", fontWeight = FontWeight.SemiBold)
                    Text(
                        HomePresentationRules.maskAccount(current?.number ?: data.profile.accountNumber),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
                if (data.accounts.isNotEmpty()) {
                    Icon(Icons.Outlined.ExpandMore, contentDescription = "Выбрать объект")
                }
            }
        }

        DropdownMenu(expanded = expanded, onDismissRequest = { setExpanded(false) }) {
            data.accounts.forEach { account ->
                DropdownMenuItem(
                    text = {
                        Column {
                            Text(account.label ?: "Лицевой счёт")
                            Text(
                                HomePresentationRules.maskAccount(account.number),
                                style = MaterialTheme.typography.bodySmall,
                            )
                        }
                    },
                    onClick = { select(account.selector) },
                    leadingIcon = {
                        if (account.isCurrent) Icon(Icons.Outlined.CheckCircle, contentDescription = null)
                    },
                )
            }
            if (data.accounts.isNotEmpty()) {
                HorizontalDivider()
                DropdownMenuItem(
                    text = { Text("Управление объектами") },
                    onClick = { setExpanded(false); manage() },
                    leadingIcon = { Icon(Icons.Outlined.Settings, contentDescription = null) },
                )
            }
        }
    }
}

@Composable
private fun SubscriberBalanceHero(data: DashboardSnapshot, onPay: () -> Unit) {
    when (LocalAppThemeMode.current) {
        AppThemeMode.CLASSIC -> ClassicSubscriberBalanceHero(data, onPay)
        AppThemeMode.ARCTIC_BLUE,
        AppThemeMode.ICE_GLASS -> ModernSubscriberBalanceHero(data, onPay)
    }
}

@Composable
private fun ClassicSubscriberBalanceHero(data: DashboardSnapshot, onPay: () -> Unit) {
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
                .align(Alignment.Center)
                .width(150.dp)
                .fillMaxHeight()
                .padding(vertical = 28.dp),
        )

        if (maxWidth < 350.dp) {
            Column(
                Modifier.fillMaxWidth().padding(20.dp),
                verticalArrangement = Arrangement.spacedBy(14.dp),
            ) {
                FinancePane(data.balance, onPay, Modifier.fillMaxWidth())
                HorizontalDivider(color = Color.White.copy(alpha = .22f))
                SubscriberPane(data.profile, Modifier.fillMaxWidth())
            }
        } else {
            Row(
                Modifier.fillMaxWidth().height(IntrinsicSize.Min).padding(horizontal = 20.dp, vertical = 18.dp),
                horizontalArrangement = Arrangement.spacedBy(14.dp),
            ) {
                FinancePane(data.balance, onPay, Modifier.weight(.48f))
                VerticalDivider(
                    modifier = Modifier.fillMaxHeight().width(1.dp),
                    color = Color.White.copy(alpha = .28f),
                )
                SubscriberPane(data.profile, Modifier.weight(.52f))
            }
        }
    }
}

private data class FinancialPresentation(
    val title: String,
    val status: String,
    val headline: Double,
    val toPay: Double,
)

private fun financialPresentation(balance: Balance): FinancialPresentation {
    val raw = balance.headline?.rubles ?: 0.0
    return when (balance.headlineKind) {
        BalanceKind.DEBT -> FinancialPresentation("Задолженность", "Требуется оплата", raw.absoluteValue, raw.absoluteValue)
        BalanceKind.OVERPAYMENT -> FinancialPresentation("Переплата", "Есть переплата", raw.absoluteValue, 0.0)
        BalanceKind.ZERO -> FinancialPresentation("Оплачено полностью", "Нет задолженности", 0.0, 0.0)
        BalanceKind.UNKNOWN -> FinancialPresentation("Расчёты", "Статус расчётов", raw.absoluteValue, 0.0)
    }
}

@Composable
private fun ModernSubscriberBalanceHero(data: DashboardSnapshot, onPay: () -> Unit) {
    val decor = LocalAppThemeDecor.current
    val mode = LocalAppThemeMode.current
    val finance = remember(data.balance) { financialPresentation(data.balance) }
    val shape = RoundedCornerShape(30.dp)
    val gradient = Brush.linearGradient(listOf(decor.heroStart, decor.heroMiddle, decor.heroEnd))

    BoxWithConstraints(
        Modifier
            .fillMaxWidth()
            .clip(shape)
            .background(gradient),
    ) {
        ColdWatermark(
            color = if (decor.useLightHero) MaterialTheme.colorScheme.primary else Color.White,
            modifier = Modifier.matchParentSize(),
        )

        Column(
            Modifier.fillMaxWidth().padding(horizontal = 20.dp, vertical = 20.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp),
        ) {
            if (maxWidth < 355.dp) {
                Column(verticalArrangement = Arrangement.spacedBy(16.dp)) {
                    ModernFinanceSummary(finance, Modifier.fillMaxWidth())
                    HorizontalDivider(color = decor.heroDivider)
                    ModernSubscriberPane(data.profile, Modifier.fillMaxWidth())
                }
            } else {
                Row(
                    Modifier.fillMaxWidth().height(IntrinsicSize.Min),
                    horizontalArrangement = Arrangement.spacedBy(16.dp),
                ) {
                    ModernFinanceSummary(finance, Modifier.weight(.48f))
                    VerticalDivider(Modifier.fillMaxHeight().width(1.dp), color = decor.heroDivider)
                    ModernSubscriberPane(data.profile, Modifier.weight(.52f))
                }
            }

            HorizontalDivider(color = decor.heroDivider)
            ModernMetricsRow(data.balance, finance.toPay)
            if (mode == AppThemeMode.ARCTIC_BLUE) {
                Text(
                    when (data.balance.headlineKind) {
                        BalanceKind.OVERPAYMENT -> "Переплата будет учтена в следующих начислениях."
                        BalanceKind.DEBT -> "Сумма к оплате сформирована сервером личного кабинета."
                        BalanceKind.ZERO -> "Текущая задолженность отсутствует."
                        BalanceKind.UNKNOWN -> "Данные расчётов показаны без предположений о задолженности."
                    },
                    color = decor.heroMuted,
                    style = MaterialTheme.typography.bodySmall,
                )
            }
            ThemedPayButton(onPay)
        }
    }
}

@Composable
private fun ModernFinanceSummary(finance: FinancialPresentation, modifier: Modifier = Modifier) {
    val decor = LocalAppThemeDecor.current
    Column(modifier, verticalArrangement = Arrangement.spacedBy(9.dp)) {
        Surface(
            color = decor.heroStatSurface,
            shape = RoundedCornerShape(22.dp),
        ) {
            Row(
                Modifier.padding(horizontal = 12.dp, vertical = 6.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                Icon(
                    when (finance.title) {
                        "Задолженность" -> Icons.Outlined.WarningAmber
                        "Оплачено полностью" -> Icons.Outlined.CheckCircle
                        else -> Icons.Outlined.AcUnit
                    },
                    contentDescription = null,
                    tint = decor.heroContent,
                    modifier = Modifier.size(16.dp),
                )
                Text(finance.status, color = decor.heroContent, style = MaterialTheme.typography.labelMedium)
            }
        }
        Text(finance.title, color = decor.heroMuted, style = MaterialTheme.typography.titleMedium)
        Text(
            formatRub(finance.headline),
            color = decor.heroContent,
            fontWeight = FontWeight.Bold,
            fontSize = 35.sp,
            lineHeight = 39.sp,
            maxLines = 1,
            softWrap = false,
        )
    }
}

@Composable
private fun ModernMetricsRow(balance: Balance, toPay: Double) {
    val decor = LocalAppThemeDecor.current
    Row(
        Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        ModernStat(Icons.Outlined.ReceiptLong, "Начислено", formatRub(balance.accrued?.rubles ?: 0.0), Modifier.weight(1f))
        ModernStat(Icons.Outlined.CheckCircle, "Оплачено", formatRub(balance.paid?.rubles ?: 0.0), Modifier.weight(1f))
        ModernStat(Icons.Outlined.Payment, "К оплате", formatRub(toPay), Modifier.weight(1f))
    }
}

@Composable
private fun ModernStat(
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    label: String,
    value: String,
    modifier: Modifier = Modifier,
) {
    val decor = LocalAppThemeDecor.current
    Surface(
        modifier = modifier,
        color = decor.heroStatSurface,
        shape = RoundedCornerShape(16.dp),
    ) {
        Column(
            Modifier.padding(horizontal = 8.dp, vertical = 9.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(4.dp),
        ) {
            Icon(icon, contentDescription = null, tint = decor.heroContent, modifier = Modifier.size(18.dp))
            Text(label, color = decor.heroMuted, style = MaterialTheme.typography.labelSmall, maxLines = 1)
            Text(value, color = decor.heroContent, fontWeight = FontWeight.SemiBold, style = MaterialTheme.typography.bodySmall, maxLines = 1)
        }
    }
}

@Composable
private fun ModernSubscriberPane(profile: UserProfile, modifier: Modifier = Modifier) {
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
            fontSize = 18.sp,
            lineHeight = 21.sp,
            fontWeight = FontWeight.SemiBold,
            color = decor.heroContent,
            maxLines = 3,
            overflow = TextOverflow.Ellipsis,
        )
        Spacer(Modifier.height(2.dp))
        Text("Лицевой счёт", color = decor.heroMuted, style = MaterialTheme.typography.labelSmall)
        CopyableAccountNumber(profile.accountNumber, decor.heroContent, showCopyIcon = true)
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
private fun ThemedPayButton(onPay: () -> Unit) {
    val decor = LocalAppThemeDecor.current
    Button(
        onClick = onPay,
        modifier = Modifier.fillMaxWidth().height(56.dp),
        shape = RoundedCornerShape(24.dp),
        colors = ButtonDefaults.buttonColors(
            containerColor = decor.heroPayContainer,
            contentColor = decor.heroPayContent,
        ),
    ) {
        Icon(Icons.Outlined.Payment, contentDescription = null)
        Spacer(Modifier.width(10.dp))
        Text("Оплатить", fontWeight = FontWeight.Bold, style = MaterialTheme.typography.titleMedium)
    }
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

@Composable
private fun FinancePane(balance: Balance, onPay: () -> Unit, modifier: Modifier = Modifier) {
    val amount = balance.headline?.rubles ?: 0.0
    val title = when (balance.headlineKind) {
        BalanceKind.DEBT -> "Задолженность"
        BalanceKind.OVERPAYMENT -> "Переплата"
        BalanceKind.ZERO -> "Оплачено полностью"
        BalanceKind.UNKNOWN -> "Расчёты"
    }

    Column(modifier, verticalArrangement = Arrangement.spacedBy(11.dp)) {
        Text(title, color = Color.White.copy(alpha = .86f), style = MaterialTheme.typography.titleMedium)
        Text(
            formatRub(amount.absoluteValue),
            color = Color.White,
            fontWeight = FontWeight.Bold,
            fontSize = 29.sp,
            lineHeight = 32.sp,
            maxLines = 1,
            softWrap = false,
        )
        Spacer(Modifier.height(1.dp))
        Row(horizontalArrangement = Arrangement.spacedBy(14.dp)) {
            balance.accrued?.let { MiniStat("Начислено", formatRub(it.rubles)) }
            balance.paid?.let { MiniStat("Оплачено", formatRub(it.rubles)) }
        }
        Spacer(Modifier.height(2.dp))
        Button(
            onClick = onPay,
            shape = RoundedCornerShape(24.dp),
            contentPadding = PaddingValues(horizontal = 20.dp, vertical = 10.dp),
            colors = ButtonDefaults.buttonColors(
                containerColor = Color.White,
                contentColor = MaterialTheme.colorScheme.primary,
            ),
        ) {
            Icon(Icons.Outlined.Payment, contentDescription = null)
            Spacer(Modifier.width(8.dp))
            Text("Оплатить", fontWeight = FontWeight.SemiBold)
        }
    }
}

@Composable
private fun SubscriberPane(profile: UserProfile, modifier: Modifier = Modifier) {
    Column(modifier, verticalArrangement = Arrangement.spacedBy(4.dp)) {
        Surface(
            shape = MaterialTheme.shapes.extraLarge,
            color = Color.White.copy(alpha = .14f),
        ) {
            Text(
                "Абонент",
                modifier = Modifier.padding(horizontal = 11.dp, vertical = 4.dp),
                color = Color.White.copy(alpha = .92f),
                style = MaterialTheme.typography.labelMedium,
            )
        }

        Spacer(Modifier.height(2.dp))
        Text(
            profile.fullName?.takeIf { it.isNotBlank() } ?: "Данные абонента",
            fontSize = 17.sp,
            lineHeight = 20.sp,
            fontWeight = FontWeight.SemiBold,
            color = Color.White,
            maxLines = 3,
            overflow = TextOverflow.Ellipsis,
        )

        Spacer(Modifier.height(5.dp))
        Text("Лицевой счёт", color = Color.White.copy(alpha = .68f), style = MaterialTheme.typography.labelSmall)
        CopyableAccountNumber(profile.accountNumber, Color.White, showCopyIcon = true)

        profile.address?.takeIf { it.isNotBlank() }?.let { address ->
            Spacer(Modifier.height(4.dp))
            HorizontalDivider(color = Color.White.copy(alpha = .22f))
            Spacer(Modifier.height(3.dp))
            Text("Объект", color = Color.White.copy(alpha = .68f), style = MaterialTheme.typography.labelSmall)
            Text(
                HomePresentationRules.compactAddress(address),
                color = Color.White,
                fontSize = 13.5.sp,
                lineHeight = 17.sp,
                maxLines = 4,
                overflow = TextOverflow.Ellipsis,
            )
        }
    }
}

@Composable
private fun CopyableAccountNumber(
    accountNumber: String?,
    color: Color,
    showCopyIcon: Boolean = false,
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var pendingCopy by remember(accountNumber) { mutableStateOf<Job?>(null) }
    val visible = HomePresentationRules.maskAccount(accountNumber)
    val payload = HomePresentationRules.accountCopyPayload(accountNumber)

    Row(
        modifier = Modifier
            .semantics {
                contentDescription = "Лицевой счёт $visible. Нажмите, чтобы скопировать полный номер."
            }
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
        Text(
            text = visible,
            color = color,
            fontWeight = FontWeight.Medium,
        )
        if (showCopyIcon && payload != null) {
            Icon(
                Icons.Outlined.ContentCopy,
                contentDescription = null,
                tint = color.copy(alpha = .88f),
                modifier = Modifier.size(17.dp),
            )
        }
    }
}

private fun copyAccountNumber(context: Context, accountNumber: String) {
    val clipboard = context.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
    clipboard.setPrimaryClip(ClipData.newPlainText("Лицевой счёт", accountNumber))
    Toast.makeText(context, "Лицевой номер скопирован", Toast.LENGTH_SHORT).show()
}

@Composable
private fun FlameWatermark(modifier: Modifier = Modifier) {
    Canvas(modifier) {
        val w = size.width
        val h = size.height
        val outer = Path().apply {
            moveTo(w * .50f, h * .93f)
            cubicTo(w * .24f, h * .79f, w * .25f, h * .56f, w * .44f, h * .36f)
            cubicTo(w * .57f, h * .22f, w * .61f, h * .12f, w * .57f, h * .04f)
            cubicTo(w * .85f, h * .24f, w * .92f, h * .50f, w * .80f, h * .67f)
            cubicTo(w * .72f, h * .79f, w * .72f, h * .87f, w * .77f, h * .93f)
        }
        drawPath(
            outer,
            color = Color.White.copy(alpha = .14f),
            style = Stroke(width = 1.6.dp.toPx()),
        )

        val inner = Path().apply {
            moveTo(w * .58f, h * .92f)
            cubicTo(w * .45f, h * .80f, w * .47f, h * .67f, w * .58f, h * .55f)
            cubicTo(w * .65f, h * .47f, w * .68f, h * .39f, w * .66f, h * .32f)
            cubicTo(w * .80f, h * .48f, w * .81f, h * .67f, w * .71f, h * .79f)
            cubicTo(w * .66f, h * .85f, w * .64f, h * .89f, w * .67f, h * .93f)
        }
        drawPath(
            inner,
            color = Color.White.copy(alpha = .12f),
            style = Stroke(width = 1.3.dp.toPx()),
        )
    }
}

@Composable
private fun MiniStat(label: String, value: String) {
    Column {
        Text(label, style = MaterialTheme.typography.labelSmall, color = Color.White.copy(alpha = .70f))
        Text(
            value,
            color = Color.White,
            fontWeight = FontWeight.SemiBold,
            style = MaterialTheme.typography.bodyMedium,
            maxLines = 1,
        )
    }
}

@Composable
private fun MeteringDevicesCard(meters: List<GasMeter>) = SectionCard {
    val today = remember { LocalDate.now() }
    var expanded by remember(meters.map { it.operationKey + (it.serialNumber ?: "") }) {
        mutableStateOf(false)
    }
    val overdue = remember(meters, today) {
        meters.count { meter -> meter.nextVerificationDate?.isBefore(today) == true }
    }

    Text("Приборы учёта", style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.SemiBold)
    Row(horizontalArrangement = Arrangement.spacedBy(16.dp)) {
        Text("Всего ${meters.size}", style = MaterialTheme.typography.bodySmall)
        if (overdue > 0) {
            Text(
                "Просрочено $overdue",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.error,
            )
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

    HorizontalDivider()
    TextButton(
        onClick = { if (meters.size > 1) expanded = !expanded },
        modifier = Modifier.fillMaxWidth(),
        enabled = meters.size > 1,
    ) {
        Text(
            when {
                meters.size == 1 -> "Приборы учёта текущего объекта (1)"
                expanded -> "Свернуть список"
                else -> "Показать все приборы учёта (${meters.size})"
            },
        )
    }
}

@Composable
private fun MeterRow(meter: GasMeter, today: LocalDate) {
    val verificationDate = meter.nextVerificationDate
    val overdue = verificationDate?.isBefore(today) == true
    val dueSoon = verificationDate != null && !overdue && !verificationDate.isAfter(today.plusDays(90))
    val drawable = when (MeterVisualCatalog.resolve(meter.name)) {
        MeterVisualKind.VIZAR -> R.drawable.ic_meter_vizar
        MeterVisualKind.GENERIC -> R.drawable.ic_meter_generic
    }

    Row(
        Modifier.fillMaxWidth().padding(vertical = 5.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Surface(
            modifier = Modifier.size(76.dp),
            shape = RoundedCornerShape(18.dp),
            color = MaterialTheme.colorScheme.surfaceContainerLow,
        ) {
            Image(
                painter = painterResource(drawable),
                contentDescription = "Прибор учёта ${meter.name}",
                modifier = Modifier.padding(8.dp),
            )
        }
        Spacer(Modifier.width(12.dp))

        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
            Text(
                meter.name,
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.SemiBold,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            Text(
                "№ счётчика",
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            Text(
                meter.serialNumber?.takeIf { it.isNotBlank() } ?: "Не указан",
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.SemiBold,
                color = if (meter.serialNumber.isNullOrBlank()) {
                    MaterialTheme.colorScheme.onSurfaceVariant
                } else {
                    MaterialTheme.colorScheme.onSurface
                },
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }

        Spacer(Modifier.width(8.dp))
        Column(
            modifier = Modifier.widthIn(max = 122.dp),
            horizontalAlignment = Alignment.End,
            verticalArrangement = Arrangement.spacedBy(4.dp),
        ) {
            when {
                overdue -> StatusBadge(
                    "Поверка просрочена",
                    MaterialTheme.colorScheme.errorContainer,
                    MaterialTheme.colorScheme.onErrorContainer,
                    Icons.Outlined.ErrorOutline,
                )
                dueSoon -> StatusBadge(
                    "Поверка скоро",
                    MaterialTheme.colorScheme.tertiaryContainer,
                    MaterialTheme.colorScheme.onTertiaryContainer,
                    Icons.Outlined.Schedule,
                )
                verificationDate != null -> StatusBadge(
                    "Поверка пройдена",
                    MaterialTheme.colorScheme.secondaryContainer,
                    MaterialTheme.colorScheme.onSecondaryContainer,
                    Icons.Outlined.CheckCircle,
                )
            }
            verificationDate?.let {
                Text(
                    "Следующая поверка",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                Text(
                    it.format(DateTimeFormatter.ofPattern("dd.MM.yyyy")),
                    style = MaterialTheme.typography.bodySmall,
                    fontWeight = FontWeight.SemiBold,
                )
            } ?: Text(
                "Дата поверки не указана",
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
    }
}

@Composable
private fun StatusBadge(
    label: String,
    container: Color,
    content: Color,
    icon: androidx.compose.ui.graphics.vector.ImageVector,
) {
    Surface(shape = MaterialTheme.shapes.extraLarge, color = container) {
        Row(
            Modifier.padding(horizontal = 8.dp, vertical = 4.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(4.dp),
        ) {
            Icon(icon, contentDescription = null, Modifier.size(14.dp), tint = content)
            Text(label, style = MaterialTheme.typography.labelSmall, color = content, maxLines = 1)
        }
    }
}

@Composable
private fun ObjectCard(profile: UserProfile) = SectionCard {
    Text("Информация об объекте", style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.SemiBold)
    profile.totalAreaM2?.let {
        LabelValueRow("Площадь", "${it.toString().replace('.', ',')} м²")
    }
    profile.residentsCount?.let { LabelValueRow("Проживающих", "$it") }
    profile.accountNumber?.let {
        Row(
            Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(
                "Лицевой счёт",
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            CopyableAccountNumber(it, MaterialTheme.colorScheme.onSurface, showCopyIcon = true)
        }
    }
}

@Composable
private fun ReceiptCard(receipt: Receipt, onOpen: () -> Unit) = SectionCard {
    Row(verticalAlignment = Alignment.CenterVertically) {
        Icon(Icons.Outlined.ReceiptLong, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
        Spacer(Modifier.width(10.dp))
        Column {
            Text("Последняя квитанция", style = MaterialTheme.typography.titleMedium)
            Text(receipt.monthLabel, style = MaterialTheme.typography.headlineSmall, fontWeight = FontWeight.SemiBold)
        }
    }
    Text(
        "PDF-квитанция доступна",
        style = MaterialTheme.typography.bodySmall,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
    )
    TextButton(onClick = onOpen) {
        Icon(Icons.Outlined.Visibility, contentDescription = null)
        Spacer(Modifier.width(8.dp))
        Text("Открыть квитанции")
    }
}

@Composable
private fun ServiceCard(service: ServiceCenter) {
    val context = LocalContext.current
    SectionCard {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Icon(Icons.Outlined.SupportAgent, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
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
                Icon(Icons.Outlined.Call, contentDescription = null)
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
        Icon(Icons.Outlined.CloudOff, contentDescription = null, Modifier.size(44.dp), tint = MaterialTheme.colorScheme.primary)
        Text(message, style = MaterialTheme.typography.titleMedium)
        Button(onClick = retry) { Text("Повторить") }
    }
}

private fun formatRub(value: Double): String = NumberFormat
    .getCurrencyInstance(Locale("ru", "RU"))
    .format(value)
