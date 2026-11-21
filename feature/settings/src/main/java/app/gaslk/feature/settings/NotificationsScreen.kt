package app.gaslk.feature.settings

import android.Manifest
import app.gaslk.core.designsystem.GasTopBarTitle
import android.app.DatePickerDialog
import android.app.TimePickerDialog
import android.content.pm.PackageManager
import android.os.Build
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import app.gaslk.core.designsystem.SectionCard
import app.gaslk.core.reminders.PaymentReminderMode
import app.gaslk.core.reminders.VerificationDateSource
import app.gaslk.core.reminders.VerificationEquipmentEntry
import java.time.LocalDate
import java.time.LocalTime
import java.time.MonthDay
import java.time.format.DateTimeFormatter

private enum class NotificationPermissionTarget { PAYMENT, VERIFICATION, READINGS }

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun NotificationsScreen(
    onBack: () -> Unit,
    vm: NotificationsViewModel = hiltViewModel(),
) {
    val state by vm.state.collectAsStateWithLifecycle()
    val context = LocalContext.current
    var permissionGranted by remember {
        mutableStateOf(
            Build.VERSION.SDK_INT < 33 || ContextCompat.checkSelfPermission(
                context,
                Manifest.permission.POST_NOTIFICATIONS,
            ) == PackageManager.PERMISSION_GRANTED,
        )
    }
    var pendingTarget by remember { mutableStateOf<NotificationPermissionTarget?>(null) }
    val permissionLauncher = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { granted ->
        permissionGranted = granted
        if (granted) {
            when (pendingTarget) {
                NotificationPermissionTarget.PAYMENT -> vm.setPaymentEnabled(true)
                NotificationPermissionTarget.VERIFICATION -> vm.setVerificationEnabled(true)
                NotificationPermissionTarget.READINGS -> vm.setReadingsEnabled(true)
                null -> Unit
            }
        }
        pendingTarget = null
    }

    LaunchedEffect(Unit) { vm.refresh() }

    fun requestOrEnable(target: NotificationPermissionTarget, enable: () -> Unit) {
        if (Build.VERSION.SDK_INT >= 33 && !permissionGranted) {
            pendingTarget = target
            permissionLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
        } else enable()
    }

    Scaffold(
        topBar = {
            TopAppBar(
                title = { GasTopBarTitle("Уведомления") },
                navigationIcon = {
                    IconButton(onClick = onBack) { Icon(Icons.Outlined.ArrowBack, "Назад") }
                },
            )
        },
    ) { padding ->
        LazyColumn(
            modifier = Modifier.fillMaxSize().padding(padding),
            contentPadding = PaddingValues(horizontal = 14.dp, vertical = 12.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            if (!permissionGranted && Build.VERSION.SDK_INT >= 33) {
                item {
                    SectionCard {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Icon(Icons.Outlined.NotificationsOff, null, tint = MaterialTheme.colorScheme.error)
                            Spacer(Modifier.width(10.dp))
                            Column(Modifier.weight(1f)) {
                                Text("Уведомления Android выключены", fontWeight = FontWeight.SemiBold)
                                Text(
                                    "Разрешение будет запрошено только когда вы включите один из типов уведомлений.",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                )
                            }
                        }
                    }
                }
            }

            item {
                SectionCard {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(Icons.Outlined.Payment, null, tint = MaterialTheme.colorScheme.primary)
                        Spacer(Modifier.width(12.dp))
                        Column(Modifier.weight(1f)) {
                            Text("Напоминания об оплате", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold)
                            Text(
                                "Срок задаётся вручную и не зависит от периода, указанного на сервере.",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                        Switch(
                            modifier = Modifier.semantics { contentDescription = "Напоминания об оплате" },
                            checked = state.payment.enabled,
                            onCheckedChange = { enabled ->
                                if (!enabled) vm.setPaymentEnabled(false)
                                else requestOrEnable(NotificationPermissionTarget.PAYMENT) { vm.setPaymentEnabled(true) }
                            },
                        )
                    }

                    if (state.payment.enabled) {
                        HorizontalDivider()
                        Text("Режим", style = MaterialTheme.typography.labelLarge)
                        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            FilterChip(
                                modifier = Modifier.weight(1f),
                                selected = state.payment.mode == PaymentReminderMode.SINGLE_DATE,
                                onClick = { vm.setPaymentMode(PaymentReminderMode.SINGLE_DATE) },
                                label = { Text("Дата", maxLines = 1, overflow = TextOverflow.Ellipsis) },
                                leadingIcon = { Icon(Icons.Outlined.Event, null, Modifier.size(18.dp)) },
                            )
                            FilterChip(
                                modifier = Modifier.weight(1f),
                                selected = state.payment.mode == PaymentReminderMode.PERIOD,
                                onClick = { vm.setPaymentMode(PaymentReminderMode.PERIOD) },
                                label = { Text("Период", maxLines = 1, overflow = TextOverflow.Ellipsis) },
                                leadingIcon = { Icon(Icons.Outlined.DateRange, null, Modifier.size(18.dp)) },
                            )
                        }

                        when (state.payment.mode) {
                            PaymentReminderMode.SINGLE_DATE -> {
                                PaymentDateButton(
                                    label = "Дата",
                                    value = state.payment.singleDate?.format(DateTimeFormatter.ofPattern("dd.MM.yyyy")) ?: "Не выбрана",
                                    onClick = {
                                        showLocalDatePicker(context, state.payment.singleDate ?: LocalDate.now()) {
                                            vm.setPaymentSingleDate(it)
                                        }
                                    },
                                )
                            }
                            PaymentReminderMode.PERIOD -> {
                                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                    PaymentDateButton(
                                        modifier = Modifier.weight(1f),
                                        label = "Начало",
                                        value = state.payment.periodStart?.format(DateTimeFormatter.ofPattern("dd.MM")) ?: "Не выбрано",
                                        onClick = {
                                            showMonthDayPicker(context, state.payment.periodStart ?: MonthDay.from(LocalDate.now())) {
                                                vm.setPaymentPeriodStart(it)
                                            }
                                        },
                                    )
                                    PaymentDateButton(
                                        modifier = Modifier.weight(1f),
                                        label = "Конец",
                                        value = state.payment.periodEnd?.format(DateTimeFormatter.ofPattern("dd.MM")) ?: "Не выбран",
                                        onClick = {
                                            showMonthDayPicker(context, state.payment.periodEnd ?: MonthDay.from(LocalDate.now())) {
                                                vm.setPaymentPeriodEnd(it)
                                            }
                                        },
                                    )
                                }
                                Row(verticalAlignment = Alignment.CenterVertically) {
                                    Column(Modifier.weight(1f)) {
                                        Text("Напоминать каждый день в период", fontWeight = FontWeight.Medium)
                                        Text(
                                            "Если выключено — push придёт только в первый и последний день периода.",
                                            style = MaterialTheme.typography.bodySmall,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                                        )
                                    }
                                    Switch(
                                        checked = state.payment.repeatDailyInPeriod,
                                        onCheckedChange = vm::setPaymentRepeatDaily,
                                    )
                                }
                            }
                        }

                        PaymentDateButton(
                            label = "Время",
                            value = state.payment.notificationTime.format(DateTimeFormatter.ofPattern("HH:mm")),
                            onClick = {
                                showTimePicker(context, state.payment.notificationTime, vm::setPaymentTime)
                            },
                            icon = { Icon(Icons.Outlined.Schedule, null) },
                        )

                        val missing = when (state.payment.mode) {
                            PaymentReminderMode.SINGLE_DATE -> state.payment.singleDate == null
                            PaymentReminderMode.PERIOD -> state.payment.periodStart == null || state.payment.periodEnd == null
                        }
                        if (missing) {
                            Text(
                                "Выберите дату или границы периода. До этого push не отправляется.",
                                color = MaterialTheme.colorScheme.tertiary,
                                style = MaterialTheme.typography.bodySmall,
                            )
                        }
                        Text(
                            "Время рассчитывается по локальному часовому поясу телефона. Android может немного сдвинуть фоновое выполнение ради экономии батареи.",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                }
            }

            item {
                SectionCard {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(Icons.Outlined.FactCheck, null, tint = MaterialTheme.colorScheme.primary)
                        Spacer(Modifier.width(12.dp))
                        Column(Modifier.weight(1f)) {
                            Text("Уведомления о поверках", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold)
                            Text(
                                "Информационные напоминания по серверной или вручную заданной дате.",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                        Switch(
                            checked = state.verificationEnabled,
                            onCheckedChange = { enabled ->
                                if (!enabled) vm.setVerificationEnabled(false)
                                else requestOrEnable(NotificationPermissionTarget.VERIFICATION) { vm.setVerificationEnabled(true) }
                            },
                        )
                    }
                    Text(
                        "Если дата отсутствует, уведомление не создаётся. Дата в прошлом отображается информационно и сама по себе не означает ограничение услуг.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    HorizontalDivider()
                    Text("Даты поверки оборудования", fontWeight = FontWeight.SemiBold)
                    if (state.verificationEquipment.isEmpty()) {
                        Text(
                            "Данные появятся после загрузки главного экрана текущего объекта.",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    } else {
                        state.verificationEquipment.forEachIndexed { index, entry ->
                            if (index > 0) HorizontalDivider()
                            VerificationDateEditor(
                                entry = entry,
                                onEnabledChange = { vm.setEquipmentVerificationEnabled(entry.id, it) },
                                onSetDate = { vm.setManualVerificationDate(entry.id, it) },
                                onUseServer = { vm.setManualVerificationDate(entry.id, null) },
                            )
                        }
                    }
                }
            }

            item {
                SectionCard {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(Icons.Outlined.Speed, null, tint = MaterialTheme.colorScheme.primary)
                        Spacer(Modifier.width(12.dp))
                        Column(Modifier.weight(1f)) {
                            Text("Передача показаний", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold)
                            Text(
                                "Существующие напоминания о периоде передачи показаний.",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                        Switch(
                            checked = state.readingsEnabled,
                            onCheckedChange = { enabled ->
                                if (!enabled) vm.setReadingsEnabled(false)
                                else requestOrEnable(NotificationPermissionTarget.READINGS) { vm.setReadingsEnabled(true) }
                            },
                        )
                    }
                    if (state.readingsEnabled) {
                        Text("Время напоминания", style = MaterialTheme.typography.labelLarge)
                        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            ReminderHourChip(9, state.readingsHour, vm::setReadingsHour, Modifier.weight(1f))
                            ReminderHourChip(12, state.readingsHour, vm::setReadingsHour, Modifier.weight(1f))
                            ReminderHourChip(18, state.readingsHour, vm::setReadingsHour, Modifier.weight(1f))
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun PaymentDateButton(
    label: String,
    value: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    icon: @Composable (() -> Unit)? = null,
) {
    OutlinedButton(onClick = onClick, modifier = modifier.fillMaxWidth()) {
        if (icon != null) icon() else Icon(Icons.Outlined.CalendarMonth, null)
        Spacer(Modifier.width(8.dp))
        Column(Modifier.weight(1f), horizontalAlignment = Alignment.Start) {
            Text(label, style = MaterialTheme.typography.labelSmall, maxLines = 1)
            Text(value, fontWeight = FontWeight.SemiBold, maxLines = 1, overflow = TextOverflow.Ellipsis)
        }
    }
}

@Composable
private fun VerificationDateEditor(
    entry: VerificationEquipmentEntry,
    onEnabledChange: (Boolean) -> Unit,
    onSetDate: (LocalDate) -> Unit,
    onUseServer: () -> Unit,
) {
    val context = LocalContext.current
    val formatter = remember { DateTimeFormatter.ofPattern("dd.MM.yyyy") }
    val date = entry.effectiveDate
    val source = when (entry.source) {
        VerificationDateSource.SERVER -> "С сервера"
        VerificationDateSource.MANUAL -> "Вручную"
        VerificationDateSource.DISABLED -> "Отключено"
        VerificationDateSource.UNKNOWN -> "Не определено"
    }

    Column(Modifier.fillMaxWidth().padding(vertical = 8.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f)) {
                Text(entry.name, fontWeight = FontWeight.SemiBold)
                entry.type?.let { Text(it, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant) }
            }
            AssistChip(onClick = {}, label = { Text(source, maxLines = 1) }, modifier = Modifier.padding(start = 8.dp))
        }
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f)) {
                Text("Учитывать поверку", fontWeight = FontWeight.Medium)
                Text(
                    "Если выключить, этот прибор не будет считаться просроченным и не попадёт в напоминания.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
            Switch(
                checked = entry.verificationEnabled,
                onCheckedChange = onEnabledChange,
            )
        }
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f)) {
                Text("Дата поверки", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                Text(
                    if (entry.verificationEnabled) date?.format(formatter) ?: "Не определено" else "Поверка отключена",
                    fontWeight = FontWeight.SemiBold,
                )
                if (entry.verificationEnabled && date?.isBefore(LocalDate.now()) == true) {
                    Text(
                        "Дата находится в прошлом — информационный статус.",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.tertiary,
                    )
                }
            }
            OutlinedButton(
                onClick = { showLocalDatePicker(context, date ?: LocalDate.now(), onSetDate) },
                enabled = entry.verificationEnabled,
            ) {
                Icon(Icons.Outlined.EditCalendar, null)
                Spacer(Modifier.width(6.dp))
                Text("Изменить")
            }
        }
        if (entry.verificationEnabled && entry.source == VerificationDateSource.MANUAL) {
            TextButton(onClick = onUseServer) {
                Text(if (entry.serverDate == null) "Очистить ручную дату" else "Использовать дату сервера")
            }
        }
    }
}

@Composable
private fun ReminderHourChip(
    hour: Int,
    selectedHour: Int,
    onSelect: (Int) -> Unit,
    modifier: Modifier = Modifier,
) {
    FilterChip(
        modifier = modifier,
        selected = selectedHour == hour,
        onClick = { onSelect(hour) },
        label = { Text("%02d:00".format(hour), maxLines = 1) },
    )
}

private fun showLocalDatePicker(
    context: android.content.Context,
    initial: LocalDate,
    onSelected: (LocalDate) -> Unit,
) {
    DatePickerDialog(
        context,
        { _, year, month, day -> onSelected(LocalDate.of(year, month + 1, day)) },
        initial.year,
        initial.monthValue - 1,
        initial.dayOfMonth,
    ).show()
}

private fun showMonthDayPicker(
    context: android.content.Context,
    initial: MonthDay,
    onSelected: (MonthDay) -> Unit,
) {
    val year = LocalDate.now().year
    DatePickerDialog(
        context,
        { _, _, month, day -> onSelected(MonthDay.of(month + 1, day)) },
        year,
        initial.monthValue - 1,
        initial.dayOfMonth,
    ).show()
}

private fun showTimePicker(
    context: android.content.Context,
    initial: LocalTime,
    onSelected: (LocalTime) -> Unit,
) {
    TimePickerDialog(
        context,
        { _, hour, minute -> onSelected(LocalTime.of(hour, minute)) },
        initial.hour,
        initial.minute,
        true,
    ).show()
}