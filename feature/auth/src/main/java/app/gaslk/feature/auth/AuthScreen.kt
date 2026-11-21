@file:OptIn(androidx.compose.foundation.layout.ExperimentalLayoutApi::class)

package app.gaslk.feature.auth

import android.graphics.BitmapFactory
import android.util.Base64
import androidx.compose.foundation.Image
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.background
import androidx.compose.ui.draw.blur
import androidx.compose.ui.draw.alpha
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.autofill.ContentType
import androidx.compose.ui.semantics.contentType
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.FilterQuality
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.positionInRoot
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import kotlin.math.roundToInt
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle

private val GuestOrange = Color(0xFFFF8B2C)

@Composable
fun AuthScreen(onAuthenticated: () -> Unit, vm: AuthViewModel = hiltViewModel()) {
    var guestReadingsVisible by rememberSaveable { mutableStateOf(false) }
    if (guestReadingsVisible) {
        GuestReadingsScreen(onBack = { guestReadingsVisible = false })
        return
    }

    val state by vm.state.collectAsStateWithLifecycle()
    LaunchedEffect(vm) { vm.effects.collect { if (it is AuthEffect.Authenticated) onAuthenticated() } }

    Box(Modifier.fillMaxSize()) {
        ApprovedAuthBackdrop(modifier = Modifier.matchParentSize())

        if (state.mode == AuthMode.LOGIN) {
            BoxWithConstraints(
                modifier = Modifier
                    .fillMaxSize()
                    .statusBarsPadding()
                    .navigationBarsPadding(),
            ) {
                val imeVisible = WindowInsets.ime.getBottom(LocalDensity.current) > 0
                val headerAlpha by animateFloatAsState(
                    targetValue = if (imeVisible) 0f else 1f,
                    label = "auth header visibility",
                )

                ApprovedBrandHeader(
                    mode = state.mode,
                    modifier = Modifier
                        .align(Alignment.TopStart)
                        .width(maxWidth * 0.58f)
                        .padding(start = 28.dp, top = 28.dp)
                        .alpha(headerAlpha),
                )

                // Anchor both actions to the safe bottom edge. This removes the outer page
                // scroll and keeps the guest action above the system navigation bar.
                Column(
                    modifier = Modifier
                        .align(Alignment.BottomCenter)
                        .fillMaxWidth()
                        .padding(start = 20.dp, end = 20.dp, top = 12.dp, bottom = 42.dp)
                        .imePadding(),
                    verticalArrangement = Arrangement.spacedBy(12.dp),
                ) {
                    AuthFormCard(
                        state = state,
                        vm = vm,
                        compact = true,
                        modifier = Modifier.fillMaxWidth(),
                    )

                    GuestReadingsEntryCard(
                        onClick = { guestReadingsVisible = true },
                        modifier = Modifier.fillMaxWidth(),
                    )
                }
            }
        } else {
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .verticalScroll(rememberScrollState())
                    .statusBarsPadding()
                    .navigationBarsPadding(),
            ) {
                BoxWithConstraints(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(292.dp),
                ) {
                    ApprovedBrandHeader(
                        mode = state.mode,
                        modifier = Modifier
                            .align(Alignment.TopStart)
                            .width(maxWidth * 0.69f)
                            .padding(start = 28.dp, top = 18.dp),
                    )
                }

                AuthFormCard(
                    state = state,
                    vm = vm,
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 20.dp)
                        .offset(y = (-26).dp),
                )

                Spacer(Modifier.height(54.dp))
            }
        }
    }
}

@Composable
private fun ApprovedBrandHeader(
    mode: AuthMode,
    modifier: Modifier = Modifier,
) {
    val title = when (mode) {
        AuthMode.LOGIN -> "Личный кабинет"
        AuthMode.REGISTER -> "Регистрация"
        AuthMode.RECOVER -> "Восстановление доступа"
    }
    val subtitle = when (mode) {
        AuthMode.LOGIN -> "Управляйте платежами и показаниями"
        AuthMode.REGISTER -> "Создайте учётную запись в существующем сервисе ЧМНГ"
        AuthMode.RECOVER -> "Восстановите доступ к личному кабинету ЧМНГ"
    }

    Column(
        modifier = modifier,
        verticalArrangement = Arrangement.spacedBy(5.dp),
        horizontalAlignment = Alignment.Start,
    ) {
        RasterFireMark(
            modifier = Modifier
                .size(if (mode == AuthMode.LOGIN) 48.dp else 52.dp)
                .padding(start = 4.dp),
        )
        Spacer(Modifier.height(4.dp))
        Text(
            "ЧМНГ",
            style = if (mode == AuthMode.LOGIN) MaterialTheme.typography.headlineMedium else MaterialTheme.typography.headlineSmall,
            fontWeight = FontWeight.Bold,
            color = Color(0xFF0B2747),
        )
        Text(
            title,
            style = if (mode == AuthMode.LOGIN) MaterialTheme.typography.headlineMedium else MaterialTheme.typography.headlineSmall,
            fontWeight = FontWeight.Bold,
            color = Color(0xFF0B2747),
        )
        Spacer(Modifier.height(5.dp))
        Text(
            subtitle,
            style = MaterialTheme.typography.bodyMedium,
            color = Color(0xFF52637A),
        )
    }
}

@Composable
private fun RasterFireMark(modifier: Modifier = Modifier) {
    val context = LocalContext.current
    val image = remember(context) {
        val encoded = context.resources.openRawResource(R.raw.auth_fire_mark_b64)
            .bufferedReader()
            .use { it.readText() }
        val bytes = Base64.decode(encoded, Base64.DEFAULT)
        BitmapFactory.decodeByteArray(bytes, 0, bytes.size)?.asImageBitmap()
    }
    image?.let {
        Image(
            bitmap = it,
            contentDescription = "Пламя ЧМНГ",
            modifier = modifier,
            contentScale = ContentScale.Fit,
            filterQuality = FilterQuality.High,
        )
    }
}

@Composable
private fun FrostedGlassLayer(
    shape: Shape,
    modifier: Modifier = Modifier,
) {
    val configuration = LocalConfiguration.current
    var originInRoot by remember { mutableStateOf(Offset.Zero) }

    Box(
        modifier = modifier
            .onGloballyPositioned { originInRoot = it.positionInRoot() }
            .clip(shape),
    ) {
        // Draw the same scene behind this panel, at its original screen position, then
        // blur it. Android 13 renders this as a real backdrop blur rather than transparency.
        ApprovedAuthBackdrop(
            modifier = Modifier
                // requiredSize() is intentionally larger than this clipped panel. Without
                // an unbounded TopStart wrapper Compose centers the oversized child, so the
                // cloned backdrop can end halfway through the login card near the bottom.
                .wrapContentSize(Alignment.TopStart, unbounded = true)
                .requiredSize(
                    width = configuration.screenWidthDp.dp,
                    height = configuration.screenHeightDp.dp,
                )
                .offset {
                    IntOffset(
                        x = -originInRoot.x.roundToInt(),
                        y = -originInRoot.y.roundToInt(),
                    )
                }
                .blur(26.dp),
        )
        Box(
            modifier = Modifier
                .matchParentSize()
                .background(Color(0xFFEAF7FF).copy(alpha = 0.24f)),
        )
    }
}

@Composable
private fun AuthFormCard(
    state: AuthUiState,
    vm: AuthViewModel,
    compact: Boolean = false,
    modifier: Modifier = Modifier,
) {
    val panelShape = RoundedCornerShape(if (compact) 26.dp else 32.dp)
    Card(
        shape = panelShape,
        colors = CardDefaults.cardColors(
            // The blur layer behind the content supplies the glass; this stays transparent.
            containerColor = if (compact) Color.Transparent
            else MaterialTheme.colorScheme.surface.copy(alpha = 0.975f),
        ),
        border = if (compact) BorderStroke(1.dp, Color.White.copy(alpha = 0.76f)) else null,
        elevation = CardDefaults.cardElevation(defaultElevation = 5.dp),
        modifier = modifier.fillMaxWidth(),
    ) {
        Box(Modifier.fillMaxWidth()) {
            if (compact) {
                FrostedGlassLayer(
                    shape = panelShape,
                    modifier = Modifier.matchParentSize(),
                )
            }
            Column(
            Modifier.padding(horizontal = if (compact) 18.dp else 22.dp, vertical = if (compact) 18.dp else 24.dp),
            verticalArrangement = Arrangement.spacedBy(if (compact) 10.dp else 15.dp),
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                Surface(
                    shape = RoundedCornerShape(20.dp),
                    color = MaterialTheme.colorScheme.primaryContainer.copy(alpha = if (compact) 0.48f else 0.88f),
                ) {
                    Icon(
                        when (state.mode) {
                            AuthMode.LOGIN -> Icons.Outlined.PersonOutline
                            AuthMode.REGISTER -> Icons.Outlined.PersonAdd
                            AuthMode.RECOVER -> Icons.Outlined.MarkEmailRead
                        },
                        contentDescription = null,
                        modifier = Modifier.padding(if (compact) 9.dp else 13.dp).size(if (compact) 25.dp else 30.dp),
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
                        style = if (compact) MaterialTheme.typography.titleMedium else MaterialTheme.typography.titleLarge,
                        fontWeight = FontWeight.SemiBold,
                    )
                    Text(
                        when (state.mode) {
                            AuthMode.LOGIN -> "Используйте данные личного кабинета ЧМНГ"
                            AuthMode.REGISTER -> "Регистрация в существующем сервисе"
                            AuthMode.RECOVER -> "Получите инструкцию по восстановлению"
                        },
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }

            OutlinedTextField(
                value = state.login,
                onValueChange = vm::setLogin,
                label = { Text("E-mail / логин") },
                leadingIcon = { Icon(Icons.Outlined.PersonOutline, contentDescription = null) },
                singleLine = true,
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Email),
                modifier = Modifier
                    .fillMaxWidth()
                    .semantics {
                        contentType = when (state.mode) {
                            AuthMode.LOGIN -> ContentType.Username + ContentType.EmailAddress
                            AuthMode.REGISTER -> ContentType.NewUsername + ContentType.EmailAddress
                            AuthMode.RECOVER -> ContentType.Username + ContentType.EmailAddress
                        }
                    }
                    .then(if (compact) Modifier.heightIn(min = 58.dp) else Modifier),
                shape = RoundedCornerShape(18.dp),
                colors = GlassTextFieldColors(compact),
            )

            if (state.mode == AuthMode.REGISTER) {
                OutlinedTextField(state.firstName, vm::setFirstName, label = { Text("Имя") },
                    singleLine = true, modifier = Modifier.fillMaxWidth())
                OutlinedTextField(state.lastName, vm::setLastName, label = { Text("Фамилия") },
                    singleLine = true, modifier = Modifier.fillMaxWidth())
                OutlinedTextField(state.phone, vm::setPhone, label = { Text("Телефон") },
                    singleLine = true, keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Phone),
                    modifier = Modifier.fillMaxWidth())
            }

            if (state.mode != AuthMode.RECOVER) {
                PasswordField(
                    label = "Пароль",
                    value = state.password,
                    onValue = vm::setPassword,
                    visible = state.passwordVisible,
                    toggle = vm::togglePassword,
                    autofillContentType = if (state.mode == AuthMode.REGISTER) ContentType.NewPassword else ContentType.Password,
                    compact = compact,
                )
            }
            if (state.mode == AuthMode.REGISTER) {
                PasswordField(
                    label = "Повторите пароль",
                    value = state.passwordRetype,
                    onValue = vm::setPasswordRetype,
                    visible = state.passwordVisible,
                    toggle = vm::togglePassword,
                    autofillContentType = ContentType.NewPassword,
                    compact = compact,
                )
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
                modifier = Modifier.fillMaxWidth().height(if (compact) 50.dp else 58.dp),
                shape = RoundedCornerShape(if (compact) 18.dp else 20.dp),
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
                AuthMode.LOGIN -> FlowRow(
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
                        tint = Color(0xFF24A04A),
                        modifier = Modifier.size(18.dp),
                    )
                    Text(
                        "Логин и пароль хранятся только в зашифрованном виде с ключом Android Keystore и используются для скрытого восстановления входа. Ручной выход удаляет их.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }
            }
        }
    }
}

@Composable
private fun GuestReadingsEntryCard(
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val panelShape = RoundedCornerShape(28.dp)
    Surface(
        onClick = onClick,
        modifier = modifier,
        shape = panelShape,
        color = Color.Transparent,
        border = BorderStroke(1.dp, Color.White.copy(alpha = 0.74f)),
        tonalElevation = 3.dp,
        shadowElevation = 5.dp,
    ) {
        Box(Modifier.fillMaxWidth()) {
            FrostedGlassLayer(
                shape = panelShape,
                modifier = Modifier.matchParentSize(),
            )
            Row(
            modifier = Modifier.padding(horizontal = 18.dp, vertical = 17.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(14.dp),
        ) {
            Surface(
                shape = RoundedCornerShape(20.dp),
                color = GuestOrange,
            ) {
                Icon(
                    Icons.Outlined.Speed,
                    contentDescription = null,
                    modifier = Modifier.padding(13.dp).size(29.dp),
                    tint = Color.White,
                )
            }
            Column(Modifier.weight(1f)) {
                Text(
                    "Передать показания без входа",
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.Bold,
                    color = Color(0xFF0B2747),
                )
                Text(
                    "Откроется официальная гостевая форма",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
            Icon(
                Icons.Outlined.ChevronRight,
                contentDescription = null,
                tint = GuestOrange,
                modifier = Modifier.size(30.dp),
            )
            }
        }
    }
}

@Composable
private fun PasswordField(
    label: String,
    value: String,
    onValue: (String) -> Unit,
    visible: Boolean,
    toggle: () -> Unit,
    autofillContentType: ContentType,
    compact: Boolean = false,
) {
    OutlinedTextField(
        value = value,
        onValueChange = onValue,
        label = { Text(label) },
        leadingIcon = { Icon(Icons.Outlined.Lock, contentDescription = null) },
        singleLine = true,
        visualTransformation = if (visible) VisualTransformation.None else PasswordVisualTransformation(),
        trailingIcon = {
            IconButton(onClick = toggle) {
                Icon(if (visible) Icons.Outlined.VisibilityOff else Icons.Outlined.Visibility, contentDescription = null)
            }
        },
        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Password),
        modifier = Modifier
            .fillMaxWidth()
            .semantics { contentType = autofillContentType }
            .then(if (compact) Modifier.heightIn(min = 58.dp) else Modifier),
        shape = RoundedCornerShape(18.dp),
        colors = GlassTextFieldColors(compact),
    )
}

@Composable
private fun GlassTextFieldColors(compact: Boolean) = OutlinedTextFieldDefaults.colors(
    focusedContainerColor = if (compact) Color.White.copy(alpha = 0.20f) else Color.Transparent,
    unfocusedContainerColor = if (compact) Color.White.copy(alpha = 0.12f) else Color.Transparent,
    disabledContainerColor = if (compact) Color.White.copy(alpha = 0.08f) else Color.Transparent,
)

@Composable
private fun CaptchaPane(state: AuthUiState, vm: AuthViewModel) {
    val captchaBitmap = remember(state.captchaBytes) {
        state.captchaBytes?.let { bytes -> BitmapFactory.decodeByteArray(bytes, 0, bytes.size) }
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
                            modifier = Modifier.align(Alignment.TopEnd).padding(8.dp).size(20.dp),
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
                        modifier = Modifier.fillMaxWidth().height(150.dp).padding(12.dp),
                        contentScale = ContentScale.FillWidth,
                        filterQuality = FilterQuality.None,
                    )
                }
            },
            confirmButton = { TextButton(onClick = { expanded = false }) { Text("Закрыть") } },
        )
    }
}
