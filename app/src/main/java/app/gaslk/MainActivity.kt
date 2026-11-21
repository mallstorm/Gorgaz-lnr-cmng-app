@file:OptIn(androidx.compose.foundation.layout.ExperimentalLayoutApi::class)

package app.gaslk

import android.content.Intent
import android.os.Bundle
import android.widget.Toast
import androidx.activity.compose.BackHandler
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.viewModels
import androidx.biometric.BiometricPrompt
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.selection.selectable
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.focus.focusProperties
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.sp
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import androidx.fragment.app.FragmentActivity
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.navigation.NavGraph.Companion.findStartDestination
import androidx.navigation.NavHostController
import androidx.navigation.compose.*
import app.gaslk.core.designsystem.GasTheme
import app.gaslk.core.designsystem.GasTopBarTitle
import app.gaslk.core.designsystem.HouseLoadingBackdrop
import app.gaslk.core.reminders.ReminderNavigation
import app.gaslk.core.security.DeviceUnlockPolicy
import app.gaslk.core.session.AppSessionState
import app.gaslk.feature.accounts.AccountsScreen
import app.gaslk.feature.auth.AppLockScreen
import app.gaslk.feature.auth.AuthScreen
import app.gaslk.feature.auth.GuestReadingsScreen
import app.gaslk.feature.home.AnalyticsScreen
import app.gaslk.feature.home.DashboardScreen
import app.gaslk.feature.home.EquipmentScreen
import app.gaslk.feature.payments.PaymentsScreen
import app.gaslk.feature.profile.ProfileScreen
import app.gaslk.feature.readings.ReadingsScreen
import app.gaslk.feature.receipts.ReceiptsScreen
import app.gaslk.feature.service.ServiceScreen
import app.gaslk.feature.settings.NotificationsScreen
import app.gaslk.feature.settings.SettingsScreen
import dagger.hilt.android.AndroidEntryPoint
import kotlinx.coroutines.flow.MutableStateFlow

private const val HOME = "home"
private const val READINGS = "readings"
private const val RECEIPTS = "receipts"
private const val MORE = "more"
private const val PAYMENTS = "payments"
private const val ACCOUNTS = "accounts"
private const val SETTINGS = "settings"
private const val NOTIFICATIONS = "notifications"
private const val PROFILE = "profile"
private const val SERVICE = "service"
private const val EQUIPMENT = "equipment"
private const val ANALYTICS = "analytics"

@AndroidEntryPoint
class MainActivity : FragmentActivity() {
    private val vm: AppViewModel by viewModels()
    private val notificationTarget = MutableStateFlow<String?>(null)

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        consumeNavigationIntent(intent)
        enableEdgeToEdge()
        setContent {
            GasTheme {
                val state by vm.sessionState.collectAsStateWithLifecycle()
                val target by notificationTarget.collectAsStateWithLifecycle()
                Root(state, target)
            }
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        consumeNavigationIntent(intent)
    }

    override fun onStart() {
        super.onStart()
        vm.appForegrounded()
    }

    override fun onStop() {
        vm.appBackgrounded()
        super.onStop()
    }

    private fun consumeNavigationIntent(intent: Intent?) {
        val target = intent?.getStringExtra(ReminderNavigation.EXTRA_TARGET)
        if (
            target == ReminderNavigation.TARGET_READINGS ||
            target == ReminderNavigation.TARGET_PAYMENTS ||
            target == ReminderNavigation.TARGET_RECEIPTS
        ) {
            notificationTarget.value = target
        }
        intent?.removeExtra(ReminderNavigation.EXTRA_TARGET)
    }

    @Composable
    private fun Root(state: AppSessionState, launchTarget: String?) {
        var guestReadingsVisible by rememberSaveable { mutableStateOf(false) }
        if (guestReadingsVisible) {
            GuestReadingsScreen(onBack = { guestReadingsVisible = false })
            return
        }

        val locked = state as? AppSessionState.Locked
        val keepCabinet = state == AppSessionState.Authenticated ||
            state == AppSessionState.AuthenticatedOffline ||
            locked?.resume == AppSessionState.Authenticated ||
            locked?.resume == AppSessionState.AuthenticatedOffline
        val focus = LocalFocusManager.current
        LaunchedEffect(locked != null) {
            if (locked != null) focus.clearFocus(force = true)
        }
        if (keepCabinet) {
            // Keep NavHost/ViewModels alive at the same composition location.
            // The hidden cabinet cannot receive focus or expose accessibility content.
            Box(Modifier.fillMaxSize()) {
                Box(
                    if (locked != null) Modifier.fillMaxSize().alpha(0f)
                        .focusProperties { canFocus = false }
                        .clearAndSetSemantics {}
                    else Modifier.fillMaxSize(),
                ) {
                    AuthenticatedShell(
                        onSessionEnded = vm::sessionExpired,
                        onLoggedOut = vm::loggedOut,
                        launchTarget = if (locked == null) launchTarget else null,
                        onLaunchTargetConsumed = { notificationTarget.value = null },
                    )
                }
                if (locked != null) {
                    Surface(Modifier.fillMaxSize(), color = MaterialTheme.colorScheme.background) {
                        UnlockScreen(
                            onUnlock = ::requestUnlock,
                            onLogout = vm::loggedOut,
                            onGuestReadings = { guestReadingsVisible = true },
                        )
                    }
                }
            }
        } else {
            when (state) {
                AppSessionState.Booting,
                AppSessionState.Validating -> FullLoading("Подождите, обновляем информацию…")
                AppSessionState.Guest,
                AppSessionState.Expired -> AuthScreen(onAuthenticated = vm::authenticated)
                is AppSessionState.Locked -> UnlockScreen(
                    onUnlock = ::requestUnlock,
                    onLogout = vm::loggedOut,
                    onGuestReadings = { guestReadingsVisible = true },
                )
                is AppSessionState.CompatibilityError -> CompatibilityPane(
                    message = state.message,
                    retry = vm::retryValidation,
                    logout = vm::loggedOut,
                )
                AppSessionState.Authenticated,
                AppSessionState.AuthenticatedOffline -> Unit
            }
        }
        // Registered after the retained NavHost, so Back cannot navigate behind the lock.
        BackHandler(enabled = locked != null) {}
    }

    private fun requestUnlock() {
        if (!DeviceUnlockPolicy.isAvailable(this)) {
            Toast.makeText(
                this,
                "Системная разблокировка недоступна. Используйте выход и войдите заново.",
                Toast.LENGTH_LONG,
            ).show()
            return
        }
        val prompt = BiometricPrompt(
            this,
            ContextCompat.getMainExecutor(this),
            object : BiometricPrompt.AuthenticationCallback() {
                override fun onAuthenticationSucceeded(result: BiometricPrompt.AuthenticationResult) {
                    vm.biometricUnlocked()
                }
            },
        )
        prompt.authenticate(DeviceUnlockPolicy.promptInfo())
    }
}

@Composable
private fun FullLoading(text: String) = Box(
    Modifier
        .fillMaxSize()
        .semantics { contentDescription = text },
) {
    HouseLoadingBackdrop(
        modifier = Modifier.matchParentSize(),
        withStatusCard = true,
    )
}

@Composable
private fun UnlockScreen(
    onUnlock: () -> Unit,
    onLogout: () -> Unit,
    onGuestReadings: () -> Unit,
) = AppLockScreen(
    onUnlock = onUnlock,
    onLogout = onLogout,
    onGuestReadings = onGuestReadings,
)

@Composable
private fun CompatibilityPane(message: String, retry: () -> Unit, logout: () -> Unit) = Box(
    Modifier.fillMaxSize().padding(28.dp),
    contentAlignment = Alignment.Center,
) {
    Column(
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(14.dp),
    ) {
        Icon(
            Icons.Outlined.BuildCircle,
            contentDescription = null,
            modifier = Modifier.size(52.dp),
            tint = MaterialTheme.colorScheme.primary,
        )
        Text("Требуется проверка совместимости", style = MaterialTheme.typography.titleLarge)
        Text(message, textAlign = TextAlign.Center)
        Button(onClick = retry) { Text("Проверить снова") }
        TextButton(onClick = logout) { Text("Выйти") }
    }
}

@Composable
private fun AuthenticatedShell(
    onSessionEnded: () -> Unit,
    onLoggedOut: () -> Unit,
    launchTarget: String?,
    onLaunchTargetConsumed: () -> Unit,
) {
    val nav = rememberNavController()
    val entry by nav.currentBackStackEntryAsState()
    val route = entry?.destination?.route
    val main = setOf(HOME, READINGS, RECEIPTS, MORE)

    LaunchedEffect(launchTarget) {
        when (launchTarget) {
            ReminderNavigation.TARGET_READINGS -> nav.navigateMain(READINGS)
            ReminderNavigation.TARGET_PAYMENTS -> nav.navigate(PAYMENTS) { launchSingleTop = true }
            ReminderNavigation.TARGET_RECEIPTS -> nav.navigateMain(RECEIPTS)
        }
        if (launchTarget != null) onLaunchTargetConsumed()
    }

    BoxWithConstraints(Modifier.fillMaxSize()) {
        val expanded = maxWidth >= 840.dp
        if (expanded) {
            Row(Modifier.fillMaxSize()) {
                AppNavigationRail(current = route, nav = nav)
                VerticalDivider(Modifier.fillMaxHeight())
                AppNavHost(
                    nav = nav,
                    onSessionEnded = onSessionEnded,
                    onLoggedOut = onLoggedOut,
                    modifier = Modifier.weight(1f),
                )
            }
        } else {
            // Each destination has its own Scaffold/TopAppBar that already pads for the status
            // bar. The shell must not add system insets again (that produced an empty strip above
            // every title); it only reserves the bottom bar and marks that space as consumed.
            Scaffold(
                contentWindowInsets = WindowInsets(0, 0, 0, 0),
                bottomBar = {
                    if (route in main) AppBottomBar(current = route, nav = nav)
                },
            ) { padding ->
                AppNavHost(
                    nav = nav,
                    onSessionEnded = onSessionEnded,
                    onLoggedOut = onLoggedOut,
                    modifier = Modifier.padding(padding).consumeWindowInsets(padding),
                )
            }
        }
    }
}

@Composable
private fun AppNavHost(
    nav: NavHostController,
    onSessionEnded: () -> Unit,
    onLoggedOut: () -> Unit,
    modifier: Modifier = Modifier,
) {
    NavHost(
        navController = nav,
        startDestination = HOME,
        modifier = modifier,
    ) {
        composable(HOME) {
            DashboardScreen(
                onSessionEnded = onSessionEnded,
                onLoggedOut = onLoggedOut,
                onOpenReadings = { nav.navigateMain(READINGS) },
                onOpenReceipts = { nav.navigateMain(RECEIPTS) },
                onOpenPayments = { nav.navigate(PAYMENTS) },
                onOpenAccounts = { nav.navigate(ACCOUNTS) },
                onOpenAnalytics = { nav.navigate(ANALYTICS) },
            )
        }
        composable(READINGS) {
            ReadingsScreen(onSessionEnded = onSessionEnded)
        }
        composable(RECEIPTS) {
            ReceiptsScreen(onSessionEnded = onSessionEnded)
        }
        composable(MORE) {
            MoreScreen(
                onAccounts = { nav.navigate(ACCOUNTS) },
                onPayments = { nav.navigate(PAYMENTS) },
                onSettings = { nav.navigate(SETTINGS) },
                onProfile = { nav.navigate(PROFILE) },
                onService = { nav.navigate(SERVICE) },
                onEquipment = { nav.navigate(EQUIPMENT) },
            )
        }
        composable(PAYMENTS) {
            PaymentsScreen(
                onSessionEnded = onSessionEnded,
                onBack = { nav.popBackStack() },
            )
        }
        composable(ACCOUNTS) {
            AccountsScreen(
                onSessionEnded = onSessionEnded,
                onBack = { nav.popBackStack() },
            )
        }
        composable(SETTINGS) {
            SettingsScreen(
                onBack = { nav.popBackStack() },
                onNotifications = { nav.navigate(NOTIFICATIONS) },
            )
        }
        composable(NOTIFICATIONS) {
            NotificationsScreen(onBack = { nav.popBackStack() })
        }
        composable(PROFILE) {
            ProfileScreen(
                onBack = { nav.popBackStack() },
                onSessionEnded = onSessionEnded,
            )
        }
        composable(SERVICE) {
            ServiceScreen(
                onBack = { nav.popBackStack() },
                onSessionEnded = onSessionEnded,
            )
        }
        composable(EQUIPMENT) {
            EquipmentScreen(
                onBack = { nav.popBackStack() },
                onSessionEnded = onSessionEnded,
            )
        }
        composable(ANALYTICS) {
            AnalyticsScreen(
                onBack = { nav.popBackStack() },
                onSessionEnded = onSessionEnded,
            )
        }
    }
}

@Composable
private fun AppNavigationRail(current: String?, nav: NavHostController) {
    NavigationRail(
        modifier = Modifier.fillMaxHeight().systemBarsPadding(),
        header = {
            Icon(
                Icons.Outlined.LocalFireDepartment,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.primary,
                modifier = Modifier.padding(vertical = 16.dp).size(30.dp),
            )
        },
    ) {
        RailItem("Главная", HOME, Icons.Outlined.Home, current, nav)
        RailItem("Показания", READINGS, Icons.Outlined.Speed, current, nav)
        RailItem("Квитанции", RECEIPTS, Icons.Outlined.ReceiptLong, current, nav)
        RailItem("Ещё", MORE, Icons.Outlined.MoreHoriz, current, nav)
    }
}

@Composable
private fun RailItem(
    label: String,
    target: String,
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    current: String?,
    nav: NavHostController,
) {
    NavigationRailItem(
        selected = current == target,
        onClick = { nav.navigateMain(target) },
        icon = { Icon(icon, contentDescription = null) },
        label = { Text(label, maxLines = 1) },
        alwaysShowLabel = true,
    )
}

@Composable
private fun AppBottomBar(current: String?, nav: NavHostController) {
    Surface(
        color = MaterialTheme.colorScheme.surfaceContainer,
        tonalElevation = 3.dp,
    ) {
        Row(
            modifier = Modifier.fillMaxWidth().navigationBarsPadding(),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            BottomItem("Главная", HOME, Icons.Outlined.Home, current, nav)
            BottomItem("Показания", READINGS, Icons.Outlined.Speed, current, nav)
            BottomItem("Квитанции", RECEIPTS, Icons.Outlined.ReceiptLong, current, nav)
            BottomItem("Ещё", MORE, Icons.Outlined.MoreHoriz, current, nav)
        }
    }
}

@Composable
private fun RowScope.BottomItem(
    label: String,
    target: String,
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    current: String?,
    nav: NavHostController,
) {
    val selected = current == target
    val contentColor = if (selected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant
    Column(
        modifier = Modifier
            .weight(1f)
            .selectable(
                selected = selected,
                role = Role.Tab,
                onClick = { nav.navigateMain(target) },
            )
            .semantics { contentDescription = label }
            .padding(horizontal = 4.dp, vertical = 6.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(3.dp),
    ) {
        Surface(
            shape = MaterialTheme.shapes.extraLarge,
            color = if (selected) MaterialTheme.colorScheme.secondaryContainer else MaterialTheme.colorScheme.surfaceContainer,
        ) {
            Icon(
                imageVector = icon,
                contentDescription = null,
                tint = contentColor,
                modifier = Modifier.padding(horizontal = 14.dp, vertical = 4.dp),
            )
        }
        Text(
            text = label,
            style = MaterialTheme.typography.labelSmall,
            color = contentColor,
            fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Normal,
            maxLines = 1,
            softWrap = false,
            overflow = androidx.compose.ui.text.style.TextOverflow.Ellipsis,
        )
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun MoreScreen(
    onAccounts: () -> Unit,
    onPayments: () -> Unit,
    onSettings: () -> Unit,
    onProfile: () -> Unit,
    onService: () -> Unit,
    onEquipment: () -> Unit,
) {
    Scaffold(topBar = { TopAppBar(title = { GasTopBarTitle("Ещё") }) }) { padding ->
        BoxWithConstraints(Modifier.fillMaxSize().padding(padding)) {
            val wide = maxWidth >= 760.dp
            androidx.compose.foundation.lazy.LazyColumn(
                Modifier
                    .fillMaxHeight()
                    .fillMaxWidth(if (wide) 0.86f else 1f)
                    .align(Alignment.TopCenter),
                contentPadding = PaddingValues(horizontal = 14.dp, vertical = 12.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                item { MenuRow("Профиль и объект", "Персональные данные и сведения об объекте", Icons.Outlined.Person, onProfile) }
                item { MenuRow("Мои объекты", "Управление лицевыми счетами", Icons.Outlined.HomeWork, onAccounts) }
                item { MenuRow("Приборы учёта", "Счётчики и сроки поверки текущего объекта", Icons.Outlined.GasMeter, onEquipment) }
                item { MenuRow("Центр обслуживания", "Телефоны и история обращений", Icons.Outlined.SupportAgent, onService) }
                item { MenuRow("Оплата", "СБП / QR или банковская карта", Icons.Outlined.Payment, onPayments) }
                item { MenuRow("Настройки", "Оформление, уведомления и безопасность", Icons.Outlined.Settings, onSettings) }
            }
        }
    }
}

@Composable
private fun MenuRow(
    title: String,
    subtitle: String,
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    onClick: () -> Unit,
) {
    Surface(
        onClick = onClick,
        shape = MaterialTheme.shapes.large,
        color = MaterialTheme.colorScheme.surfaceContainer,
    ) {
        ListItem(
            headlineContent = { Text(title, fontWeight = FontWeight.SemiBold, maxLines = 2) },
            supportingContent = { Text(subtitle) },
            leadingContent = { Icon(icon, contentDescription = null, tint = MaterialTheme.colorScheme.primary) },
            trailingContent = { Icon(Icons.Outlined.ChevronRight, contentDescription = null) },
        )
    }
}

private fun NavHostController.navigateMain(route: String) {
    navigate(route) {
        popUpTo(graph.findStartDestination().id) { saveState = true }
        launchSingleTop = true
        restoreState = true
    }
}
