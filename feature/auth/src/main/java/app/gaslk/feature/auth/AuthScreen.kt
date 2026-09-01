package app.gaslk.feature.auth

import android.graphics.BitmapFactory
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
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
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.*
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle

private val Ink = Color(0xFF09132E)
private val MutedInk = Color(0xFF53617D)
private val BrandBlue = Color(0xFF0869F4)
private val PipeOrange = Color(0xFFFF7900)
private val LeafGreen = Color(0xFF1E8A4A)
private val ScreenBlue = Color(0xFFEAF5FF)
private val FieldBorder = Color(0xFFD4DDEC)

@Composable
fun AuthScreen(onAuthenticated: () -> Unit, vm: AuthViewModel = hiltViewModel()) {
    var guestReadingsVisible by rememberSaveable { mutableStateOf(false) }
    if (guestReadingsVisible) {
        GuestReadingsScreen(onBack = { guestReadingsVisible = false })
        return
    }

    val state by vm.state.collectAsStateWithLifecycle()
    LaunchedEffect(vm) { vm.effects.collect { if (it is AuthEffect.Authenticated) onAuthenticated() } }

    Box(Modifier.fillMaxSize().background(ScreenBlue)) {
        HeroIllustrationLayer()
        ForegroundPipeDecoration(Modifier.align(Alignment.BottomCenter))

        Column(
            modifier = Modifier
                .fillMaxSize()
                .verticalScroll(rememberScrollState())
                .statusBarsPadding()
                .navigationBarsPadding(),
        ) {
            LoginTitleBlock(
                compact = state.mode != AuthMode.LOGIN,
                modifier = Modifier
                    .fillMaxWidth()
                    .height(if (state.mode == AuthMode.LOGIN) 360.dp else 292.dp),
            )
            LoginCard(
                state = state,
                vm = vm,
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 20.dp)
                    .offset(y = (-42).dp),
            )
            if (state.mode == AuthMode.LOGIN) {
                GuestReadingsEntryCard(
                    onClick = { guestReadingsVisible = true },
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 20.dp)
                        .offset(y = (-24).dp),
                )
            }
            Spacer(Modifier.height(if (state.mode == AuthMode.LOGIN) 70.dp else 28.dp))
        }
    }
}

@Composable
private fun HeroIllustrationLayer() {
    Box(Modifier.fillMaxSize().background(ScreenBlue)) {
        Image(
            painter = painterResource(R.drawable.gas_service_hero_v2),
            contentDescription = null,
            modifier = Modifier
                .align(Alignment.TopCenter)
                .fillMaxWidth()
                .height(560.dp),
            contentScale = ContentScale.Crop,
            alignment = Alignment.TopCenter,
        )
        Box(
            Modifier.fillMaxSize().background(
                Brush.horizontalGradient(
                    0.0f to Color.White.copy(alpha = 0.92f),
                    0.38f to Color.White.copy(alpha = 0.60f),
                    0.68f to Color.Transparent,
                ),
            ),
        )
        Box(
            Modifier.fillMaxSize().background(
                Brush.verticalGradient(
                    0.0f to Color.Transparent,
                    0.60f to ScreenBlue.copy(alpha = 0.12f),
                    1.0f to ScreenBlue.copy(alpha = 0.82f),
                ),
            ),
        )
    }
}

@Composable
private fun LoginTitleBlock(compact: Boolean, modifier: Modifier = Modifier) {
    Column(
        modifier = modifier.padding(start = 28.dp, top = if (compact) 18.dp else 28.dp, end = 16.dp),
        horizontalAlignment = Alignment.Start,
    ) {
        ChmngBrandMark(Modifier.size(if (compact) 52.dp else 62.dp))
        Spacer(Modifier.height(10.dp))
        Text("ЧМНГ", color = Ink, fontSize = if (compact) 29.sp else 34.sp, fontWeight = FontWeight.Black, letterSpacing = 0.4.sp)
        Text(
            "Личный кабинет",
            color = Ink,
            fontSize = if (compact) 27.sp else 33.sp,
            lineHeight = 37.sp,
            fontWeight = FontWeight.Bold,
        )
        Spacer(Modifier.height(12.dp))
        Text(
            "Управляйте объектами,\nплатежами и показаниями\nв одном месте",
            color = MutedInk,
            fontSize = if (compact) 15.sp else 17.sp,
            lineHeight = if (compact) 21.sp else 24.sp,
            modifier = Modifier.widthIn(max = 250.dp),
        )
    }
}

@Composable
private fun ChmngBrandMark(modifier: Modifier = Modifier) {
    Canvas(modifier = modifier) {
        val w = size.width
        val h = size.height
        val outer = Path().apply {
            moveTo(w * .50f, h * .02f)
            cubicTo(w * .44f, h * .20f, w * .16f, h * .35f, w * .16f, h * .60f)
            cubicTo(w * .16f, h * .84f, w * .31f, h * .97f, w * .50f, h * .98f)
            cubicTo(w * .70f, h * .97f, w * .84f, h * .83f, w * .84f, h * .60f)
            cubicTo(w * .84f, h * .39f, w * .61f, h * .24f, w * .50f, h * .02f)
            close()
        }
        drawPath(outer, BrandBlue)
        val cutout = Path().apply {
            moveTo(w * .50f, h * .19f)
            cubicTo(w * .43f, h * .35f, w * .27f, h * .43f, w * .27f, h * .62f)
            cubicTo(w * .27f, h * .79f, w * .37f, h * .88f, w * .50f, h * .89f)
            cubicTo(w * .64f, h * .88f, w * .74f, h * .78f, w * .74f, h * .62f)
            cubicTo(w * .74f, h * .48f, w * .57f, h * .36f, w * .50f, h * .19f)
            close()
        }
        drawPath(cutout, Color.White)
        val flame = Path().apply {
            moveTo(w * .50f, h * .37f)
            cubicTo(w * .47f, h * .52f, w * .34f, h * .59f, w * .34f, h * .72f)
            cubicTo(w * .34f, h * .84f, w * .42f, h * .90f, w * .50f, h * .91f)
            cubicTo(w * .59f, h * .90f, w * .66f, h * .84f, w * .66f, h * .72f)
            cubicTo(w * .66f, h * .61f, w * .55f, h * .53f, w * .50f, h * .37f)
            close()
        }
        drawPath(flame, PipeOrange)
    }
}

@Composable
private fun LoginCard(state: AuthUiState, vm: AuthViewModel, modifier: Modifier = Modifier) {
    Surface(
        modifier = modifier.shadow(18.dp, RoundedCornerShape(34.dp), clip = false),
        shape = RoundedCornerShape(34.dp),
        color = Color.White.copy(alpha = 0.98f),
    ) {
        Column(
            modifier = Modifier.padding(horizontal = 22.dp, vertical = 24.dp),
            verticalArrangement = Arrangement.spacedBy(15.dp),
        ) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(14.dp)) {
                Surface(shape = RoundedCornerShape(20.dp), color = Color(0xFFEAF5FF)) {
                    Icon(
                        when (state.mode) {
                            AuthMode.LOGIN -> Icons.Outlined.PersonOutline
                            AuthMode.REGISTER -> Icons.Outlined.PersonAdd
                            AuthMode.RECOVER -> Icons.Outlined.Key
                        },
                        contentDescription = null,
                        modifier = Modifier.padding(14.dp).size(30.dp),
                        tint = BrandBlue,
                    )
                }
                Column(verticalArrangement = Arrangement.spacedBy(3.dp)) {
                    Text(
                        when (state.mode) {
                            AuthMode.LOGIN -> "Вход в аккаунт"
                            AuthMode.REGISTER -> "Регистрация"
                            AuthMode.RECOVER -> "Восстановление доступа"
                        },
                        color = Ink,
                        style = MaterialTheme.typography.titleLarge,
                        fontWeight = FontWeight.Bold,
                    )
                    Text(
                        when (state.mode) {
                            AuthMode.LOGIN -> "Используйте данные личного кабинета ЧМНГ"
                            AuthMode.REGISTER -> "Создайте аккаунт в официальном сервисе"
                            AuthMode.RECOVER -> "Получите инструкцию на свою почту"
                        },
                        color = MutedInk,
                        style = MaterialTheme.typography.bodyMedium,
                    )
                }
            }

            AuthTextField(state.login, vm::setLogin, "E-mail / логин", Icons.Outlined.PersonOutline, KeyboardType.Email)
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
                        color = MutedInk,
                    )
                }
            }

            state.info?.let { Text(it, color = LeafGreen, style = MaterialTheme.typography.bodyMedium) }
            state.error?.let { Text(it, color = MaterialTheme.colorScheme.error, style = MaterialTheme.typography.bodyMedium) }

            Button(
                onClick = vm::submit,
                enabled = !state.submitting,
                modifier = Modifier.fillMaxWidth().height(58.dp),
                shape = RoundedCornerShape(18.dp),
                colors = ButtonDefaults.buttonColors(containerColor = BrandBlue),
            ) {
                if (state.submitting) {
                    CircularProgressIndicator(Modifier.size(21.dp), color = Color.White, strokeWidth = 2.dp)
                } else {
                    Icon(
                        when (state.mode) {
                            AuthMode.LOGIN -> Icons.Outlined.Login
                            AuthMode.REGISTER -> Icons.Outlined.PersonAdd
                            AuthMode.RECOVER -> Icons.Outlined.Send
                        },
                        contentDescription = null,
                    )
                    Spacer(Modifier.width(9.dp))
                    Text(
                        when (state.mode) {
                            AuthMode.LOGIN -> "Войти"
                            AuthMode.REGISTER -> "Зарегистрироваться"
                            AuthMode.RECOVER -> "Отправить инструкцию"
                        },
                        fontSize = 17.sp,
                        fontWeight = FontWeight.SemiBold,
                    )
                }
            }

            when (state.mode) {
                AuthMode.LOGIN -> Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                    TextButton(onClick = { vm.setMode(AuthMode.REGISTER) }) { Text("Регистрация", color = BrandBlue) }
                    TextButton(onClick = { vm.setMode(AuthMode.RECOVER) }) { Text("Забыли пароль?", color = BrandBlue) }
                }
                else -> TextButton(onClick = { vm.setMode(AuthMode.LOGIN) }, modifier = Modifier.align(Alignment.CenterHorizontally)) {
                    Icon(Icons.Outlined.ArrowBack, null, tint = BrandBlue)
                    Spacer(Modifier.width(6.dp))
                    Text("Вернуться ко входу", color = BrandBlue)
                }
            }
            if (state.mode == AuthMode.LOGIN) {
                Row(verticalAlignment = Alignment.Top, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    Icon(Icons.Outlined.Lock, null, tint = LeafGreen, modifier = Modifier.size(22.dp))
                    Text(
                        "Пароль не сохраняется. После входа хранится только зашифрованная серверная сессия.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MutedInk,
                    )
                }
            }
        }
    }
}

@Composable
private fun GuestReadingsEntryCard(onClick: () -> Unit, modifier: Modifier = Modifier) {
    Surface(
        modifier = modifier
            .shadow(12.dp, RoundedCornerShape(28.dp), clip = false)
            .clickable(role = Role.Button, onClick = onClick),
        shape = RoundedCornerShape(28.dp),
        color = Color.White.copy(alpha = 0.98f),
    ) {
        Row(Modifier.padding(horizontal = 18.dp, vertical = 18.dp), verticalAlignment = Alignment.CenterVertically) {
            Surface(shape = RoundedCornerShape(18.dp), color = Color(0xFFFFF0DE)) {
                Icon(Icons.Outlined.Speed, null, tint = PipeOrange, modifier = Modifier.padding(13.dp).size(28.dp))
            }
            Spacer(Modifier.width(14.dp))
            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(3.dp)) {
                Text("Передать показания без входа", color = Ink, fontWeight = FontWeight.Bold, style = MaterialTheme.typography.titleMedium)
                Text("Откроется официальная гостевая форма", color = MutedInk, style = MaterialTheme.typography.bodySmall)
            }
            Icon(Icons.Outlined.ChevronRight, "Открыть", tint = PipeOrange, modifier = Modifier.size(32.dp))
        }
    }
}

@Composable
private fun AuthTextField(value: String, onValueChange: (String) -> Unit, label: String, icon: ImageVector, keyboardType: KeyboardType) {
    OutlinedTextField(
        value = value,
        onValueChange = onValueChange,
        placeholder = { Text(label, color = MutedInk) },
        leadingIcon = { Icon(icon, null, tint = MutedInk) },
        singleLine = true,
        keyboardOptions = KeyboardOptions(keyboardType = keyboardType),
        modifier = Modifier.fillMaxWidth().heightIn(min = 58.dp),
        shape = RoundedCornerShape(18.dp),
        colors = OutlinedTextFieldDefaults.colors(
            focusedBorderColor = BrandBlue,
            unfocusedBorderColor = FieldBorder,
            focusedContainerColor = Color.White,
            unfocusedContainerColor = Color.White,
        ),
    )
}

@Composable
private fun PasswordField(label: String, value: String, onValue: (String) -> Unit, visible: Boolean, toggle: () -> Unit) {
    OutlinedTextField(
        value = value,
        onValueChange = onValue,
        placeholder = { Text(label, color = MutedInk) },
        leadingIcon = { Icon(Icons.Outlined.Lock, null, tint = MutedInk) },
        singleLine = true,
        visualTransformation = if (visible) VisualTransformation.None else PasswordVisualTransformation(),
        trailingIcon = {
            IconButton(onClick = toggle) {
                Icon(
                    if (visible) Icons.Outlined.VisibilityOff else Icons.Outlined.Visibility,
                    if (visible) "Скрыть пароль" else "Показать пароль",
                    tint = MutedInk,
                )
            }
        },
        modifier = Modifier.fillMaxWidth().heightIn(min = 58.dp),
        shape = RoundedCornerShape(18.dp),
        colors = OutlinedTextFieldDefaults.colors(
            focusedBorderColor = BrandBlue,
            unfocusedBorderColor = FieldBorder,
            focusedContainerColor = Color.White,
            unfocusedContainerColor = Color.White,
        ),
    )
}

@Composable
private fun CaptchaPane(state: AuthUiState, vm: AuthViewModel) {
    val captchaBitmap = remember(state.captchaBytes) {
        state.captchaBytes?.let { bytes -> BitmapFactory.decodeByteArray(bytes, 0, bytes.size) }
    }
    var expanded by remember { mutableStateOf(false) }

    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Text("Проверка CAPTCHA", color = Ink, style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.SemiBold)
        Surface(shape = RoundedCornerShape(16.dp), color = Color(0xFFF4F7FB), modifier = Modifier.fillMaxWidth()) {
            Box(Modifier.height(86.dp).fillMaxWidth(), contentAlignment = Alignment.Center) {
                when {
                    state.captchaLoading -> CircularProgressIndicator(Modifier.size(24.dp), strokeWidth = 2.dp)
                    state.captchaBytes != null && captchaBitmap != null -> {
                        Image(
                            bitmap = captchaBitmap.asImageBitmap(),
                            contentDescription = "CAPTCHA. Нажмите, чтобы увеличить",
                            modifier = Modifier.fillMaxSize().padding(horizontal = 12.dp, vertical = 8.dp).clickable { expanded = true },
                            contentScale = ContentScale.Fit,
                            filterQuality = FilterQuality.None,
                        )
                        Icon(Icons.Outlined.ZoomIn, "Увеличить CAPTCHA", Modifier.align(Alignment.TopEnd).padding(8.dp).size(20.dp), tint = BrandBlue)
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
                placeholder = { Text("Код с картинки") },
                singleLine = true,
                modifier = Modifier.weight(1f),
                shape = RoundedCornerShape(16.dp),
            )
            IconButton(onClick = vm::refreshCaptcha, enabled = !state.captchaLoading) { Icon(Icons.Outlined.Refresh, "Обновить CAPTCHA") }
        }
        Text("CAPTCHA запрашивается у сервера и не распознаётся автоматически.", style = MaterialTheme.typography.bodySmall, color = MutedInk)
    }

    if (expanded && captchaBitmap != null) {
        AlertDialog(
            onDismissRequest = { expanded = false },
            title = { Text("CAPTCHA крупным планом") },
            text = {
                Surface(shape = RoundedCornerShape(16.dp), color = Color(0xFFF4F7FB), modifier = Modifier.fillMaxWidth()) {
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

@Composable
internal fun ForegroundPipeDecoration(modifier: Modifier = Modifier) {
    Canvas(modifier = modifier.fillMaxWidth().height(98.dp)) {
        val y = size.height * .67f
        drawLine(
            color = Color(0xFF9E4400).copy(alpha = .25f),
            start = Offset(size.width * .43f, y + 7.dp.toPx()),
            end = Offset(size.width * 1.03f, y + 7.dp.toPx()),
            strokeWidth = 23.dp.toPx(),
            cap = StrokeCap.Round,
        )
        drawLine(
            color = PipeOrange,
            start = Offset(size.width * .43f, y),
            end = Offset(size.width * 1.03f, y),
            strokeWidth = 18.dp.toPx(),
            cap = StrokeCap.Round,
        )
        drawLine(
            color = Color.White.copy(alpha = .35f),
            start = Offset(size.width * .44f, y - 4.dp.toPx()),
            end = Offset(size.width, y - 4.dp.toPx()),
            strokeWidth = 3.dp.toPx(),
            cap = StrokeCap.Round,
        )
        drawOval(LeafGreen.copy(alpha = .92f), topLeft = Offset(12.dp.toPx(), 50.dp.toPx()), size = Size(28.dp.toPx(), 48.dp.toPx()))
        drawOval(Color(0xFF55A84A).copy(alpha = .92f), topLeft = Offset(35.dp.toPx(), 40.dp.toPx()), size = Size(25.dp.toPx(), 43.dp.toPx()))
    }
}
