package app.gaslk.feature.auth

import android.graphics.BitmapFactory
import androidx.compose.foundation.Image
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.FilterQuality
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle

@Composable
fun AuthScreen(onAuthenticated: () -> Unit, vm: AuthViewModel = hiltViewModel()) {
    var guestReadingsVisible by rememberSaveable { mutableStateOf(false) }
    if (guestReadingsVisible) {
        GuestReadingsScreen(onBack = { guestReadingsVisible = false })
        return
    }

    val state by vm.state.collectAsStateWithLifecycle()
    LaunchedEffect(vm) { vm.effects.collect { if (it is AuthEffect.Authenticated) onAuthenticated() } }

    Scaffold(containerColor = MaterialTheme.colorScheme.background) { padding ->
        Box(Modifier.fillMaxSize().padding(padding).padding(horizontal = 20.dp), contentAlignment = Alignment.Center) {
            Card(
                shape = RoundedCornerShape(32.dp),
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                modifier = Modifier.fillMaxWidth(),
            ) {
                Column(Modifier.padding(24.dp), verticalArrangement = Arrangement.spacedBy(16.dp)) {
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                        Surface(shape = RoundedCornerShape(20.dp), color = MaterialTheme.colorScheme.primaryContainer) {
                            Icon(Icons.Outlined.LocalFireDepartment, null, Modifier.padding(14.dp).size(30.dp), tint = MaterialTheme.colorScheme.primary)
                        }
                        Column {
                            Text("Газ · Личный кабинет", style = MaterialTheme.typography.headlineSmall, fontWeight = FontWeight.SemiBold)
                            Text(
                                when (state.mode) {
                                    AuthMode.LOGIN -> "Вход в существующий аккаунт"
                                    AuthMode.REGISTER -> "Регистрация в сервисе"
                                    AuthMode.RECOVER -> "Восстановление доступа"
                                },
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                    }

                    OutlinedTextField(
                        value = state.login,
                        onValueChange = vm::setLogin,
                        label = { Text("E-mail / логин") },
                        singleLine = true,
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Email),
                        modifier = Modifier.fillMaxWidth(),
                    )

                    if (state.mode != AuthMode.RECOVER) {
                        PasswordField("Пароль", state.password, vm::setPassword, state.passwordVisible, vm::togglePassword)
                    }
                    if (state.mode == AuthMode.REGISTER) {
                        PasswordField("Повторите пароль", state.passwordRetype, vm::setPasswordRetype, state.passwordVisible, vm::togglePassword)
                        CaptchaPane(state, vm)
                        Row(verticalAlignment = Alignment.Top) {
                            Checkbox(checked = state.consent, onCheckedChange = vm::setConsent)
                            Text(
                                "Даю согласие на обработку персональных данных для регистрации в существующем сервисе.",
                                modifier = Modifier.padding(top = 10.dp).clickable { vm.setConsent(!state.consent) },
                                style = MaterialTheme.typography.bodySmall,
                            )
                        }
                    }

                    state.info?.let { Text(it, color = MaterialTheme.colorScheme.primary, style = MaterialTheme.typography.bodyMedium) }
                    state.error?.let { Text(it, color = MaterialTheme.colorScheme.error, style = MaterialTheme.typography.bodyMedium) }

                    Button(
                        onClick = vm::submit,
                        enabled = !state.submitting,
                        modifier = Modifier.fillMaxWidth().height(54.dp),
                        shape = RoundedCornerShape(18.dp),
                    ) {
                        if (state.submitting) CircularProgressIndicator(Modifier.size(20.dp), strokeWidth = 2.dp)
                        else Text(when (state.mode) { AuthMode.LOGIN -> "Войти"; AuthMode.REGISTER -> "Зарегистрироваться"; AuthMode.RECOVER -> "Отправить инструкцию" })
                    }

                    when (state.mode) {
                        AuthMode.LOGIN -> Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                            TextButton(onClick = { vm.setMode(AuthMode.REGISTER) }) { Text("Регистрация") }
                            TextButton(onClick = { vm.setMode(AuthMode.RECOVER) }) { Text("Забыли пароль?") }
                        }
                        else -> TextButton(onClick = { vm.setMode(AuthMode.LOGIN) }, modifier = Modifier.align(Alignment.CenterHorizontally)) {
                            Icon(Icons.Outlined.ArrowBack, null); Spacer(Modifier.width(6.dp)); Text("Вернуться ко входу")
                        }
                    }
                    if (state.mode == AuthMode.LOGIN) {
                        Text(
                            "Пароль не сохраняется. После входа хранится только зашифрованная серверная сессия.",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                }
            }

            if (state.mode == AuthMode.LOGIN) {
                Box(
                    modifier = Modifier
                        .align(Alignment.BottomCenter)
                        .fillMaxWidth()
                        .padding(horizontal = 24.dp, vertical = 28.dp),
                ) {
                    Button(
                        onClick = { guestReadingsVisible = true },
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(54.dp),
                        shape = RoundedCornerShape(18.dp),
                        colors = ButtonDefaults.buttonColors(
                            containerColor = MaterialTheme.colorScheme.secondaryContainer,
                            contentColor = MaterialTheme.colorScheme.onSecondaryContainer,
                        ),
                    ) {
                        Text("Передать показания")
                    }
                }
            }
        }
    }
}

@Composable
private fun PasswordField(label: String, value: String, onValue: (String) -> Unit, visible: Boolean, toggle: () -> Unit) {
    OutlinedTextField(
        value = value,
        onValueChange = onValue,
        label = { Text(label) },
        singleLine = true,
        visualTransformation = if (visible) VisualTransformation.None else PasswordVisualTransformation(),
        trailingIcon = { IconButton(onClick = toggle) { Icon(if (visible) Icons.Outlined.VisibilityOff else Icons.Outlined.Visibility, null) } },
        modifier = Modifier.fillMaxWidth(),
    )
}

@Composable
private fun CaptchaPane(state: AuthUiState, vm: AuthViewModel) {
    val captchaBitmap = remember(state.captchaBytes) {
        state.captchaBytes?.let { bytes ->
            BitmapFactory.decodeByteArray(bytes, 0, bytes.size)
        }
    }
    var expanded by remember { mutableStateOf(false) }

    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Text("Проверка CAPTCHA", style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.SemiBold)
        Surface(shape = RoundedCornerShape(16.dp), color = MaterialTheme.colorScheme.surfaceContainer, modifier = Modifier.fillMaxWidth()) {
            Box(Modifier.height(86.dp).fillMaxWidth(), contentAlignment = Alignment.Center) {
                when {
                    state.captchaLoading -> CircularProgressIndicator(Modifier.size(24.dp), strokeWidth = 2.dp)
                    state.captchaBytes != null && captchaBitmap != null -> {
                        Image(
                            bitmap = captchaBitmap.asImageBitmap(),
                            contentDescription = "CAPTCHA. Нажмите, чтобы увеличить",
                            modifier = Modifier
                                .fillMaxSize()
                                .padding(horizontal = 12.dp, vertical = 8.dp)
                                .clickable { expanded = true },
                            contentScale = ContentScale.Fit,
                            filterQuality = FilterQuality.None,
                        )
                        Icon(
                            Icons.Outlined.ZoomIn,
                            contentDescription = "Увеличить CAPTCHA",
                            modifier = Modifier
                                .align(Alignment.TopEnd)
                                .padding(8.dp)
                                .size(20.dp),
                            tint = MaterialTheme.colorScheme.primary,
                        )
                    }
                    state.captchaBytes != null -> Text("Не удалось показать CAPTCHA")
                    else -> TextButton(onClick = vm::refreshCaptcha) { Text("Загрузить CAPTCHA") }
                }
            }
        }
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            OutlinedTextField(
                value = state.captchaWord,
                onValueChange = vm::setCaptchaWord,
                label = { Text("Код с картинки") },
                singleLine = true,
                modifier = Modifier.weight(1f),
            )
            IconButton(onClick = vm::refreshCaptcha, enabled = !state.captchaLoading) { Icon(Icons.Outlined.Refresh, "Обновить CAPTCHA") }
        }
        Text("CAPTCHA запрашивается у сервера и не распознаётся автоматически.", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
    }

    if (expanded && captchaBitmap != null) {
        AlertDialog(
            onDismissRequest = { expanded = false },
            title = { Text("CAPTCHA крупным планом") },
            text = {
                Surface(
                    shape = RoundedCornerShape(16.dp),
                    color = MaterialTheme.colorScheme.surfaceContainer,
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Image(
                        bitmap = captchaBitmap.asImageBitmap(),
                        contentDescription = "Увеличенная CAPTCHA",
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(150.dp)
                            .padding(12.dp),
                        contentScale = ContentScale.FillWidth,
                        filterQuality = FilterQuality.None,
                    )
                }
            },
            confirmButton = {
                TextButton(onClick = { expanded = false }) {
                    Text("Закрыть")
                }
            },
        )
    }
}
