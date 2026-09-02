package app.gaslk.feature.auth

import android.graphics.BitmapFactory
import androidx.compose.foundation.Image
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.FilterQuality
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.res.painterResource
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
        Box(Modifier.fillMaxSize().padding(padding)) {
            Image(
                painter = painterResource(R.drawable.auth_background),
                contentDescription = null,
                modifier = Modifier.fillMaxSize(),
                contentScale = ContentScale.Crop,
                alignment = Alignment.TopCenter,
            )
            Surface(
                modifier = Modifier.fillMaxSize(),
                color = Color.White.copy(alpha = 0.18f),
            ) {}
            LazyColumn(
                modifier = Modifier.fillMaxSize(),
                contentPadding = PaddingValues(start = 24.dp, top = 54.dp, end = 24.dp, bottom = 28.dp),
                verticalArrangement = Arrangement.spacedBy(16.dp),
            ) {
                item { WelcomeBlock() }
                item { LoginCard(state = state, vm = vm) }
                if (state.mode == AuthMode.LOGIN) {
                    item {
                        GuestReadingsCard(onClick = { guestReadingsVisible = true })
                    }
                }
            }
        }
    }
}

@Composable
private fun WelcomeBlock() {
    Column(
        modifier = Modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        Icon(
            Icons.Outlined.LocalFireDepartment,
            contentDescription = null,
            tint = MaterialTheme.colorScheme.primary,
            modifier = Modifier.size(64.dp),
        )
        Text(
            "ЧМНГ\nЛичный кабинет",
            style = MaterialTheme.typography.headlineLarge,
            fontWeight = FontWeight.ExtraBold,
            color = Color(0xFF071426),
        )
        Text(
            "Управляйте объектами,\nплатежами и показаниями\nв одном месте",
            style = MaterialTheme.typography.titleMedium,
            color = Color(0xFF5C6675),
        )
    }
}

@Composable
private fun LoginCard(state: AuthUiState, vm: AuthViewModel) {
    ElevatedCard(
        shape = RoundedCornerShape(30.dp),
        colors = CardDefaults.elevatedCardColors(containerColor = Color.White.copy(alpha = 0.96f)),
        elevation = CardDefaults.elevatedCardElevation(defaultElevation = 8.dp),
        modifier = Modifier.fillMaxWidth(),
    ) {
        Column(
            Modifier.padding(horizontal = 20.dp, vertical = 22.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp),
        ) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(14.dp)) {
                Surface(shape = RoundedCornerShape(18.dp), color = Color(0xFFEAF5FF)) {
                    Icon(
                        Icons.Outlined.Person,
                        contentDescription = null,
                        Modifier.padding(14.dp).size(34.dp),
                        tint = Color(0xFF0676E8),
                    )
                }
                Column {
                    Text(
                        when (state.mode) {
                            AuthMode.LOGIN -> "Вход в аккаунт"
                            AuthMode.REGISTER -> "Регистрация"
                            AuthMode.RECOVER -> "Восстановление доступа"
                        },
                        style = MaterialTheme.typography.titleLarge,
                        fontWeight = FontWeight.ExtraBold,
                        color = Color(0xFF071426),
                    )
                    Text(
                        when (state.mode) {
                            AuthMode.LOGIN -> "Используйте данные личного кабинета"
                            AuthMode.REGISTER -> "Создайте доступ к сервису"
                            AuthMode.RECOVER -> "Получите инструкцию на e-mail"
                        },
                        style = MaterialTheme.typography.bodyMedium,
                        color = Color(0xFF687487),
                    )
                }
            }

            OutlinedTextField(
                value = state.login,
                onValueChange = vm::setLogin,
                placeholder = { Text(if (state.mode == AuthMode.RECOVER) "E-mail аккаунта" else "E-mail / логин") },
                leadingIcon = { Icon(Icons.Outlined.Person, contentDescription = null, tint = Color(0xFF0676E8)) },
                singleLine = true,
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Email),
                shape = RoundedCornerShape(18.dp),
                modifier = Modifier.fillMaxWidth(),
            )

            if (state.mode != AuthMode.RECOVER) {
                PasswordField(
                    label = "Пароль",
                    value = state.password,
                    onValue = vm::setPassword,
                    visible = state.passwordVisible,
                    toggle = vm::togglePassword,
                )
            }
            if (state.mode == AuthMode.REGISTER) {
                PasswordField(
                    label = "Повторите пароль",
                    value = state.passwordRetype,
                    onValue = vm::setPasswordRetype,
                    visible = state.passwordVisible,
                    toggle = vm::togglePassword,
                )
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
                modifier = Modifier.fillMaxWidth().height(58.dp),
                shape = RoundedCornerShape(18.dp),
                colors = ButtonDefaults.buttonColors(containerColor = Color(0xFF0676E8), contentColor = Color.White),
            ) {
                if (state.submitting) {
                    CircularProgressIndicator(Modifier.size(20.dp), strokeWidth = 2.dp, color = Color.White)
                } else {
                    Icon(
                        if (state.mode == AuthMode.RECOVER) Icons.Outlined.MarkEmailRead else Icons.Outlined.Login,
                        contentDescription = null,
                    )
                    Spacer(Modifier.width(10.dp))
                    Text(
                        when (state.mode) {
                            AuthMode.LOGIN -> "Войти"
                            AuthMode.REGISTER -> "Зарегистрироваться"
                            AuthMode.RECOVER -> "Отправить инструкцию"
                        },
                        fontWeight = FontWeight.SemiBold,
                    )
                }
            }

            when (state.mode) {
                AuthMode.LOGIN -> Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                    TextButton(onClick = { vm.setMode(AuthMode.REGISTER) }) { Text("Регистрация") }
                    TextButton(onClick = { vm.setMode(AuthMode.RECOVER) }) { Text("Забыли пароль?") }
                }
                else -> TextButton(onClick = { vm.setMode(AuthMode.LOGIN) }, modifier = Modifier.align(Alignment.CenterHorizontally)) {
                    Icon(Icons.Outlined.ArrowBack, null)
                    Spacer(Modifier.width(6.dp))
                    Text("Вернуться ко входу")
                }
            }
            if (state.mode == AuthMode.LOGIN) {
                Row(horizontalArrangement = Arrangement.spacedBy(10.dp), verticalAlignment = Alignment.Top) {
                    Icon(Icons.Outlined.Lock, contentDescription = null, tint = Color(0xFF26A656), modifier = Modifier.size(22.dp))
                    Text(
                        "Пароль не сохраняется. После входа хранится только зашифрованная серверная сессия.",
                        style = MaterialTheme.typography.bodySmall,
                        color = Color(0xFF687487),
                    )
                }
            }
        }
    }
}

@Composable
private fun GuestReadingsCard(onClick: () -> Unit) {
    Surface(
        onClick = onClick,
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(24.dp),
        color = Color.White.copy(alpha = 0.97f),
        tonalElevation = 2.dp,
        shadowElevation = 6.dp,
    ) {
        Row(
            Modifier.padding(16.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(14.dp),
        ) {
            Surface(shape = RoundedCornerShape(16.dp), color = Color(0xFFFF8B25)) {
                Icon(
                    Icons.Outlined.Speed,
                    contentDescription = null,
                    Modifier.padding(16.dp).size(34.dp),
                    tint = Color.White,
                )
            }
            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                Text(
                    "Передать показания без входа",
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.ExtraBold,
                    color = Color(0xFF071426),
                )
                Text(
                    "Откроется официальная гостевая форма",
                    style = MaterialTheme.typography.bodyMedium,
                    color = Color(0xFF687487),
                )
            }
            Icon(Icons.Outlined.ChevronRight, contentDescription = null, tint = Color(0xFFFF7A00), modifier = Modifier.size(34.dp))
        }
    }
}

@Composable
private fun PasswordField(label: String, value: String, onValue: (String) -> Unit, visible: Boolean, toggle: () -> Unit) {
    OutlinedTextField(
        value = value,
        onValueChange = onValue,
        placeholder = { Text(label) },
        leadingIcon = { Icon(Icons.Outlined.Lock, contentDescription = null, tint = Color(0xFF0676E8)) },
        singleLine = true,
        visualTransformation = if (visible) VisualTransformation.None else PasswordVisualTransformation(),
        trailingIcon = { IconButton(onClick = toggle) { Icon(if (visible) Icons.Outlined.VisibilityOff else Icons.Outlined.Visibility, null) } },
        shape = RoundedCornerShape(18.dp),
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
