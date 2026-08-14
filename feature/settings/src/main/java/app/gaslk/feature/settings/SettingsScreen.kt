package app.gaslk.feature.settings

import android.Manifest
import android.content.pm.PackageManager
import android.os.Build
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.*
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import app.gaslk.core.designsystem.SectionCard
import app.gaslk.core.security.DeviceUnlockPolicy

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SettingsScreen(onBack: () -> Unit, vm: SettingsViewModel = hiltViewModel()) {
    val state by vm.state.collectAsStateWithLifecycle()
    val context = LocalContext.current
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
        Column(
            Modifier.fillMaxSize().padding(padding).padding(18.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp),
        ) {
            SectionCard {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Icon(Icons.Outlined.NotificationsActive, null, tint = MaterialTheme.colorScheme.primary)
                    Spacer(Modifier.width(12.dp))
                    Column(Modifier.weight(1f)) {
                        Text("Напоминания о показаниях", fontWeight = FontWeight.SemiBold)
                        Text(
                            "Напоминание в начале периода 15–25 числа и повторное ближе к его окончанию, если показания ещё не отмечены как переданные.",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                    Switch(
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
            }

            if (state.remindersEnabled) {
                SectionCard {
                    Text("Время напоминания", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold)
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        listOf(9, 12, 18).forEach { hour ->
                            FilterChip(
                                selected = state.reminderHour == hour,
                                onClick = { vm.setReminderHour(hour) },
                                label = { Text("%02d:00".format(hour)) },
                            )
                        }
                    }
                    Text(
                        "WorkManager запускает задачу надёжно, но Android может немного сдвигать фоновое выполнение ради экономии батареи.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }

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

            if (state.biometricLockEnabled) {
                SectionCard {
                    Text("Блокировать после ухода в фон", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold)
                    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            RelockChip("Сразу", 0, state.relockTimeoutSeconds, vm::setRelockTimeoutSeconds)
                            RelockChip("30 сек.", 30, state.relockTimeoutSeconds, vm::setRelockTimeoutSeconds)
                        }
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            RelockChip("2 мин.", 120, state.relockTimeoutSeconds, vm::setRelockTimeoutSeconds)
                            RelockChip("5 мин.", 300, state.relockTimeoutSeconds, vm::setRelockTimeoutSeconds)
                        }
                    }
                    Text(
                        "После выбранного интервала возвращение в приложение снова потребует системную разблокировку. Серверная сессия при этом не удаляется.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }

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

@Composable
private fun RelockChip(
    label: String,
    seconds: Int,
    selectedSeconds: Int,
    onSelect: (Int) -> Unit,
) {
    FilterChip(
        selected = selectedSeconds == seconds,
        onClick = { onSelect(seconds) },
        label = { Text(label) },
    )
}
