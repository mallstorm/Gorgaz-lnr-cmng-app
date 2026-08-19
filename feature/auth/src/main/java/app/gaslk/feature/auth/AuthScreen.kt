package app.gaslk.feature.auth

import android.graphics.BitmapFactory
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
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
import androidx.compose.ui.graphics.Brush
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

    val background = Brush.verticalGradient(
        listOf(
            MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.28f),
            MaterialTheme.colorScheme.background,
            MaterialTheme.colorScheme.tertiaryContainer.copy(alpha = 0.12f),
        ),
    )

    Scaffold(containerColor = MaterialTheme.colorScheme.background) { padding ->
        LazyColumn(
            modifier = Modifier
                .fillMaxSize()
                .padding(padding)
                .background(background),
            contentPadding = PaddingValues(horizontal = 18.dp, vertical = 20.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp),
        ) {
            item {
                UtilityHeroIllustration(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(if (state.mode == AuthMode.LOGIN) 190.dp else 132.dp),
                    compact = state.mode != AuthMode.LOGIN,
                )
            }

            item {
                Column(
                    modifier = Modifier.padding(horizontal = 8.dp),
                    verticalArrangement = Arrangement.spacedBy(3.dp),
                ) {
                    Text(
                        "Газ · Личный кабинет",
                        style = MaterialTheme.typography.headlineSmall,
                        fontWeight = FontWeight.Bold,
                    )
                    Text(
                        when (state.mode) {
                            AuthMode.LOGIN -> "Управляйте объектами, платежами и показаниями в одном месте"
                            AuthMode.REGISTER -> "Регистрация в существующем сервисе"
                            AuthMode.RECOVER -> "Восстановление доступа к личному кабинету"
                        },
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }

            item {
                Card(
                    shape = RoundedCornerShape(30.dp),
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface.copy(alpha = 0.98f)),
                    elevation = CardDefaults.cardElevation(defaultElevation = 2.dp),
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Column(
                        Modifier.padding(horizontal = 22.dp, vertical = 24.dp),
                        verticalArrangement = Arrangement.spacedBy(15.dp),
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(12.dp),
                        ) {
                            Surface(
                                shape = RoundedCornerShape(18.dp),
                                color = MaterialTheme.colorScheme.primaryContainer,
                            ) {
                                Icon(
                                    Icons.Outlined.LocalFireDepartment,
                                    contentDescription = null,
                                    modifier = Modifier.padding(12.dp).size(28.dp),
                                    tint = MaterialTheme.colorScheme.primary,
                                )
                            }
                            Column {
                                Text(
                                    when (state.mode) {
                                        AuthMode.LOGIN -> "Вход в аккаунт"
                                        AuthMode.REGISTER -> "Создать учётную запись"
                                        AuthMode.RECOVER -> "Восстановить доступ"
                                    },
                                    style = MaterialTheme.typography.titleLarge,
                                    fontWeight = FontWeight.SemiBold,
                                )
                                if (state.mode == AuthMode.LOGIN) {
                                    Text(
                                        "Используйте данные личного кабинета ЧМНГ",
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    )
                                }
                            }
                        }

                        OutlinedTextField(
                            value = state.login,
                            onValueChange = vm::setLogin,
                            label = { Text("E-mail / логин") },
                            leadingIcon = { Icon(Icons.Outlined.PersonOutline, contentDescription = null) },
                            singleLine = true,
                            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Email),
                            modifier = Modifier.fillMaxWidth(),
                            shape = RoundedCornerShape(18.dp),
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

                        state.info?.let {
                            AssistChip(
                                onClick = {},
                                label = { Text(it) },
                                leadingIcon = { Icon(Icons.Outlined.Info, contentDescription = null, Modifier.size(18.dp)) },
                            )
                        }
                        state.error?.let { Text(it, color = MaterialTheme.colorScheme.error, style = MaterialTheme.typography.bodyMedium) }

                        Button(
                            onClick = vm::submit,
                            enabled = !state.submitting,
                            modifier = Modifier.fillMaxWidth().height(56.dp),
                            shape = RoundedCornerShape(20.dp),
                        ) {
                            if (state.submitting) {
                                CircularProgressIndicator(Modifier.size(20.dp), strokeWidth = 2.dp)
                            } else {
                                Icon(
                                    when (state.mode) {
                                        AuthMode.LOGIN -> Icons.Outlined.Login
                                        AuthMode.REGISTER -> Icons.Outlined.PersonAdd
                                        AuthMode.RECOVER -> Icons.Outlined.MarkEmailRead
                                    },
                                    contentDescription = null,
                                )
                                Spacer(Modifier.width(8.dp))
                                Text(
                                    when (state.mode) {
                                        AuthMode.LOGIN -> "Войти"
                                        AuthMode.REGISTER -> "Зарегистрироваться"
                                        AuthMode.RECOVER -> "Отправить инструкцию"
                                    },
                                )
                            }
                        }

                        when (state.mode) {
                            AuthMode.LOGIN -> Row(
                                Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                            ) {
                                TextButton(onClick = { vm.setMode(AuthMode.REGISTER) }) { Text("Регистрация") }
                                TextButton(onClick = { vm.setMode(AuthMode.RECOVER) }) { Text("Забыли пароль?") }
                            }
                            else -> TextButton(
                                onClick = { vm.setMode(AuthMode.LOGIN) },
                                modifier = Modifier.align(Alignment.CenterHorizontally),
                            ) {
                                Icon(Icons.Outlined.ArrowBack, contentDescription = null)
                                Spacer(Modifier.width(6.dp))
                                Text("Вернуться ко входу")
                            }
                        }

                        if (state.mode == AuthMode.LOGIN) {
                            Row(
                                verticalAlignment = Alignment.Top,
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                            ) {
                                Icon(
                                    Icons.Outlined.Lock,
                                    contentDescription = null,
                                    tint = MaterialTheme.colorScheme.primary,
                                    modifier = Modifier.size(18.dp),
                                )
                                Text(
                                    "Пароль не сохраняется. После входа хранится только зашифрованная серверная сессия.",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                )
                            }
                        }
                    }
                }
            }

            if (state.mode == AuthMode.LOGIN) {
                item {
                    Surface(
                        onClick = { guestReadingsVisible = true },
                        modifier = Modifier.fillMaxWidth(),
                        shape = RoundedCornerShape(26.dp),
                        color = MaterialTheme.colorScheme.secondaryContainer.copy(alpha = 0.82f),
                        tonalElevation = 1.dp,
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 20.dp, vertical = 18.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(14.dp),
                        ) {
                            Surface(
                                shape = RoundedCornerShape(18.dp),
                                color = MaterialTheme.colorScheme.surface.copy(alpha = 0.80f),
                            ) {
                                Icon(
                                    Icons.Outlined.Speed,
                                    contentDescription = null,
                                    modifier = Modifier.padding(12.dp).size(28.dp),
                                    tint = MaterialTheme.colorScheme.primary,
                                )
                            }
                            Column(Modifier.weight(1f)) {
                                Text(
                                    "Передать показания без входа",
                                    style = MaterialTheme.typography.titleMedium,
                                    fontWeight = FontWeight.SemiBold,
                                )
                                Text(
                                    "Откроется официальная гостевая форма",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                )
                            }
                            Icon(Icons.Outlined.ChevronRight, contentDescription = null)
                        }
                    }
                }
            }

            item { Spacer(Modifier.height(8.dp)) }
        }
    }
}

@Composable
private fun PasswordField(label: String, value: String, onValue: (String) -> Unit, visible: Boolean, toggle: () -> Unit) {
    OutlinedTextField(
        value = value,
        onValueChange = onValue,
        label = { Text(label) },
        leadingIcon = { Icon(Icons.Outlined.Key, contentDescription = null) },
        singleLine = true,
        visualTransformation = if (visible) VisualTransformation.None else PasswordVisualTransformation(),
        trailingIcon = {
            IconButton(onClick = toggle) {
                Icon(if (visible) Icons.Outlined.VisibilityOff else Icons.Outlined.Visibility, contentDescription = null)
            }
        },
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(18.dp),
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
                shape = RoundedCornerShape(18.dp),
            )
            IconButton(onClick = vm::refreshCaptcha, enabled = !state.captchaLoading) {
                Icon(Icons.Outlined.Refresh, "Обновить CAPTCHA")
            }
        }
        Text(
            "CAPTCHA запрашивается у сервера и не распознаётся автоматически.",
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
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
                TextButton(onClick = { expanded = false }) { Text("Закрыть") }
            },
        )
    }
}
