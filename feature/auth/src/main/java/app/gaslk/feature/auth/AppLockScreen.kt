package app.gaslk.feature.auth

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Fingerprint
import androidx.compose.material.icons.outlined.LockOpen
import androidx.compose.material.icons.outlined.Logout
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp

/**
 * Local app lock, styled as the login page: the same house backdrop and brand header, a glass
 * card with the unlock action and, below it, the same "передать показания без входа" entry.
 */
@Composable
fun AppLockScreen(
    onUnlock: () -> Unit,
    onLogout: () -> Unit,
    onGuestReadings: () -> Unit,
) {
    var confirmLogout by remember { mutableStateOf(false) }
    // Ask for biometrics as soon as the lock appears; the button stays for retries.
    LaunchedEffect(Unit) { onUnlock() }

    Box(Modifier.fillMaxSize()) {
        ApprovedAuthBackdrop(Modifier.matchParentSize())
        BoxWithConstraints(Modifier.fillMaxSize().statusBarsPadding().navigationBarsPadding()) {
            Column(
                Modifier
                    .align(Alignment.TopStart)
                    .width(maxWidth * 0.62f)
                    .padding(start = 28.dp, top = 28.dp),
                verticalArrangement = Arrangement.spacedBy(5.dp),
            ) {
                RasterFireMark(Modifier.size(48.dp).padding(start = 4.dp))
                Spacer(Modifier.height(4.dp))
                Text("ЧМНГ", style = MaterialTheme.typography.headlineMedium, fontWeight = FontWeight.Bold, color = Color(0xFF0B2747))
                Text("Кабинет абонента", style = MaterialTheme.typography.headlineSmall, fontWeight = FontWeight.Bold, color = Color(0xFF0B2747))
                Spacer(Modifier.height(5.dp))
                Text("Приложение заблокировано", style = MaterialTheme.typography.bodyMedium, color = Color(0xFF52637A))
            }

            Column(
                Modifier
                    .align(Alignment.BottomCenter)
                    .fillMaxWidth()
                    .padding(start = 20.dp, end = 20.dp, top = 12.dp, bottom = 42.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                UnlockCard(onUnlock = onUnlock, onLogout = { confirmLogout = true })
                GuestReadingsEntryCard(onClick = onGuestReadings, modifier = Modifier.fillMaxWidth())
            }
        }
    }

    if (confirmLogout) {
        AlertDialog(
            onDismissRequest = { confirmLogout = false },
            icon = { Icon(Icons.Outlined.Logout, null) },
            title = { Text("Выйти из кабинета?") },
            text = { Text("Сохранённый вход и локальные данные будут удалены. Для входа понадобятся логин и пароль.") },
            confirmButton = { Button(onClick = { confirmLogout = false; onLogout() }) { Text("Выйти") } },
            dismissButton = { TextButton(onClick = { confirmLogout = false }) { Text("Отмена") } },
        )
    }
}

@Composable
private fun UnlockCard(onUnlock: () -> Unit, onLogout: () -> Unit) {
    val shape = RoundedCornerShape(28.dp)
    Surface(
        shape = shape,
        color = Color.Transparent,
        border = BorderStroke(1.dp, Color.White.copy(alpha = 0.76f)),
        shadowElevation = 5.dp,
        modifier = Modifier.fillMaxWidth(),
    ) {
        Box(Modifier.fillMaxWidth()) {
            FrostedGlassLayer(shape = shape, modifier = Modifier.matchParentSize())
            Column(
                Modifier.padding(horizontal = 18.dp, vertical = 18.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
            ) {
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                    Surface(shape = RoundedCornerShape(20.dp), color = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.6f)) {
                        Icon(
                            Icons.Outlined.Fingerprint,
                            null,
                            Modifier.padding(12.dp).size(28.dp),
                            tint = MaterialTheme.colorScheme.primary,
                        )
                    }
                    Column(Modifier.weight(1f)) {
                        Text("Вход по биометрии", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold, color = Color(0xFF0B2747))
                        Text(
                            "Отпечаток, лицо или код разблокировки телефона",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                }
                Button(
                    onClick = onUnlock,
                    modifier = Modifier.fillMaxWidth().heightIn(min = 52.dp),
                    shape = RoundedCornerShape(18.dp),
                ) {
                    Icon(Icons.Outlined.LockOpen, null)
                    Spacer(Modifier.width(8.dp))
                    Text("Разблокировать", fontWeight = FontWeight.SemiBold)
                }
                TextButton(onClick = onLogout) {
                    Text("Выйти и войти другим аккаунтом", textAlign = TextAlign.Center)
                }
            }
        }
    }
}
