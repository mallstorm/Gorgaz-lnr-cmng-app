package app.gaslk.feature.settings

import android.Manifest
import android.content.pm.PackageManager
import android.os.Build
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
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
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import app.gaslk.core.designsystem.AppThemeController
import app.gaslk.core.designsystem.AppThemeMode
import app.gaslk.core.designsystem.SectionCard
import app.gaslk.core.security.DeviceUnlockPolicy

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SettingsScreen(onBack: () -> Unit, vm: SettingsViewModel = hiltViewModel()) {
    val state by vm.state.collectAsStateWithLifecycle()
    val context = LocalContext.current
    AppThemeController.ensureInitialized(context)
    val selectedTheme = AppThemeController.modeState.value
    var notificationGranted by remember {
        mutableStateOf(
            Build.VERSION.SDK_INT < 33 || ContextCompat.checkSelfPermission(
                context,
                Manifest.permission.POST_NOTIFICATIONS,
            ) == PackageManager.PERMISSION_GRANTED,
        )
    }
    val permissionLauncher = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { granted ->
        notificationGranted = granted
        vm.setRemindersEnabled(granted)
    }

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text("Настройки") },
                navigationIcon = {
                    IconButton(onClick = onBack) { Icon(Icons.Outlined.ArrowBack, "Назад") }
                },
            )
        },
    ) { padding ->
        LazyColumn(
            Modifier.fillMaxSize().padding(padding),
            contentPadding = PaddingValues(18.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp),
        ) {
            item {
                SectionCard {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(Icons.Outlined.Palette, null, tint = MaterialTheme.colorScheme.primary)
                        Spacer(Modifier.width(12.dp))
                        Column {
                            Text("Оформление", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold)
                            Text(
                                "Выберите лицо приложения. Классическая тема сохранена без удаления.",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                    }
                    AppThemeMode.entries.forEach { mode ->
                        ThemeChoice(
                            mode = mode,
                            selected = selectedTheme == mode,
                            onSelect = { AppThemeController.set(context, mode) },
                        )
                    }
                    Text(
                        "Тема применяется сразу и сохраняется после закрытия приложения.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }

            item {
                SectionCard {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(Icons.Outlined.NotificationsActive, null, tint = MaterialTheme.colorScheme.primary)
                        Spacer(Modifier.width(12.dp))
                        Column(Modifier.weight(1f)) {
                            Text("Напоминания о показаниях", fontWeight = FontWeight.SemiBold)
                            Text(
                                "Напоминание в период 15–25 числа и повторное ближе к его окончанию, если показания ещё не отмечены как переданные.",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                        Switch(
                            modifier = Modifier.semantics {
                                contentDescription = "Напоминания о показаниях"
                            },
                            checked = state.remindersEnabled && notificationGranted,
                            onCheckedChange = { enabled ->
                                if (enabled && Build.VERSION.SDK_INT >= 33 && !notificationGranted) {
                                    permissionLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
                                } else {
                                    vm.setRemindersEnabled(enabled)
                                }
                            },
                        )
                    }
                    if (!notificationGranted && Build.VERSION.SDK_INT >= 33) {
                        Text(
                            "Android не разрешил уведомления. Включите их, чтобы получать напоминания.",
                            color = MaterialTheme.colorScheme.error,
                            style = MaterialTheme.typography.bodySmall,
                        )
                        OutlinedButton(onClick = { permissionLauncher.launch(Manifest.permission.POST_NOTIFICATIONS) }) {
                            Text("Разрешить уведомления")
                        }
                    }
                    Text(
                        "Нажатие на уведомление открывает раздел «Показания». Если приложение заблокировано, переход выполняется после системной разблокировки.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }

            if (state.remindersEnabled) {
                item {
                    SectionCard {
                        Text("Время напоминания", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold)
                        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                ReminderHourChip(9, state.reminderHour, vm::setReminderHour, Modifier.weight(1f))
                                ReminderHourChip(12, state.reminderHour, vm::setReminderHour, Modifier.weight(1f))
                                ReminderHourChip(18, state.reminderHour, vm::setReminderHour, Modifier.weight(1f))
                            }
                        }
                        Text(
                            "Android может немного сдвигать фоновое выполнение ради экономии батареи. Если задача запустилась позже, приложение всё равно напомнит в пределах соответствующего окна, а не пропустит уведомление полностью.",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                }
            }

            item {
                SectionCard {
                    val biometricAvailable = DeviceUnlockPolicy.isAvailable(context)
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(Icons.Outlined.Fingerprint, null, tint = MaterialTheme.colorScheme.primary)
                        Spacer(Modifier.width(12.dp))
                        Column(Modifier.weight(1f)) {
                            Text("Блокировка приложения", fontWeight = FontWeight.SemiBold)
                            Text(
                                "Защищать сохранённую сессию биометрией или кодом разблокировки устройства.",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                        Switch(
                            modifier = Modifier.semantics {
                                contentDescription = "Блокировка приложения"
                            },
                            checked = state.biometricLockEnabled,
                            enabled = biometricAvailable,
                            onCheckedChange = vm::setBiometricLockEnabled,
                        )
                    }
                    if (!biometricAvailable) {
                        Text(
                            "На устройстве не настроен поддерживаемый способ разблокировки.",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                    Text(
                        "Это локальная блокировка интерфейса; приложение не получает и не хранит биометрические данные.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }

            if (state.biometricLockEnabled) {
                item {
                    SectionCard {
                        Text("Блокировать после ухода в фон", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold)
                        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                RelockChip("Сразу", 0, state.relockTimeoutSeconds, vm::setRelockTimeoutSeconds, Modifier.weight(1f))
                                RelockChip("30 сек.", 30, state.relockTimeoutSeconds, vm::setRelockTimeoutSeconds, Modifier.weight(1f))
                            }
                            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                RelockChip("2 мин.", 120, state.relockTimeoutSeconds, vm::setRelockTimeoutSeconds, Modifier.weight(1f))
                                RelockChip("5 мин.", 300, state.relockTimeoutSeconds, vm::setRelockTimeoutSeconds, Modifier.weight(1f))
                            }
                        }
                        Text(
                            "После выбранного интервала возвращение в приложение снова потребует системную разблокировку. Серверная сессия при этом не удаляется.",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                }
            }

            item {
                SectionCard {
                    Icon(Icons.Outlined.Security, null, tint = MaterialTheme.colorScheme.primary)
                    Text("Локальные данные", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold)
                    Text(
                        "Кэш личного кабинета хранится локально для просмотра без сети. Содержимое шифруется AES-GCM ключом из Android Keystore перед записью в базу данных.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }
        }
    }
}

@Composable
private fun ThemeChoice(mode: AppThemeMode, selected: Boolean, onSelect: () -> Unit) {
    val preview = when (mode) {
        AppThemeMode.CLASSIC -> listOf(Color(0xFF0B6E8E), Color(0xFF2D7885))
        AppThemeMode.ARCTIC_BLUE -> listOf(Color(0xFF093E8E), Color(0xFF0966C4), Color(0xFF08A6D2))
        AppThemeMode.ICE_GLASS -> listOf(Color(0xFFF5FBFF), Color(0xFFDDF2FF), Color(0xFF8CCDF4))
    }
    Surface(
        modifier = Modifier
            .fillMaxWidth()
            .semantics { contentDescription = "Тема ${mode.title}" }
            .clickable(role = Role.RadioButton, onClick = onSelect),
        shape = RoundedCornerShape(18.dp),
        color = if (selected) MaterialTheme.colorScheme.primaryContainer else MaterialTheme.colorScheme.surfaceContainerLow,
        tonalElevation = if (selected) 1.dp else 0.dp,
    ) {
        Row(
            Modifier.padding(12.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Box(
                Modifier
                    .size(width = 58.dp, height = 40.dp)
                    .clip(RoundedCornerShape(12.dp))
                    .background(Brush.linearGradient(preview)),
            )
            Column(Modifier.weight(1f)) {
                Text(mode.title, fontWeight = FontWeight.SemiBold)
                Text(mode.description, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
            RadioButton(selected = selected, onClick = onSelect)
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
        label = { Text("%02d:00".format(hour)) },
    )
}

@Composable
private fun RelockChip(
    label: String,
    seconds: Int,
    selectedSeconds: Int,
    onSelect: (Int) -> Unit,
    modifier: Modifier = Modifier,
) {
    FilterChip(
        modifier = modifier,
        selected = selectedSeconds == seconds,
        onClick = { onSelect(seconds) },
        label = { Text(label) },
    )
}
