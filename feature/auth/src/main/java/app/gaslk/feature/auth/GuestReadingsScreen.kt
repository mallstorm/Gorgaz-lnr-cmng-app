package app.gaslk.feature.auth

import android.content.Intent
import android.graphics.BitmapFactory
import android.net.Uri
import android.util.Base64
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.BorderStroke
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
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.FilterQuality
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import app.gaslk.core.network.*

@Composable
fun GuestReadingsScreen(
    onBack: () -> Unit,
    vm: GuestReadingsViewModel = hiltViewModel(),
) {
    val context = LocalContext.current
    val state by vm.state.collectAsStateWithLifecycle()

    fun leave() {
        vm.close()
        onBack()
    }

    fun officialSite() {
        runCatching {
            context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(GuestReadingsConfig.officialUrl)))
        }
    }

    fun back() {
        if (state.verification != null && !state.finalAttemptUncertain) vm.cancelVerification() else leave()
    }

    BackHandler(onBack = ::back)

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(Color(0xFFF4FAFF)),
    ) {
        GuestReadingsHero(
            onBack = ::back,
            modifier = Modifier
                .fillMaxWidth()
                .statusBarsPadding()
                .height(330.dp),
        )

        Surface(
            modifier = Modifier
                .fillMaxSize()
                .padding(top = 280.dp)
                .navigationBarsPadding(),
            shape = RoundedCornerShape(
                topStart = 30.dp,
                topEnd = 30.dp,
                bottomEnd = 0.dp,
                bottomStart = 0.dp,
            ),
            color = Color.White,
            tonalElevation = 0.dp,
            shadowElevation = 10.dp,
        ) {
            when {
                state.loading || state.bootstrap == null && state.error == null ->
                    GuestLoading()
                state.successMessage != null ->
                    GuestSuccess(state.successMessage!!, vm::startAnother, ::leave)
                state.verification != null ->
                    GuestConfirmation(
                        state = state,
                        submit = vm::submitVerified,
                        edit = vm::cancelVerification,
                        exit = ::leave,
                        officialSite = ::officialSite,
                    )
                state.bootstrap != null ->
                    GuestForm(state, vm, ::officialSite)
                else ->
                    GuestFatal(
                        state.error ?: "Не удалось загрузить форму",
                        vm::reload,
                        ::officialSite,
                    )
            }
        }
    }
}

@Composable
private fun GuestReadingsHero(
    onBack: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val context = LocalContext.current
    val burner = remember(context) {
        val encoded = context.resources.openRawResource(R.raw.guest_readings_burner_b64)
            .bufferedReader()
            .use { it.readText() }
        val bytes = Base64.decode(encoded, Base64.DEFAULT)
        BitmapFactory.decodeByteArray(bytes, 0, bytes.size)?.asImageBitmap()
    }

    Box(
        modifier = modifier.background(
            Brush.verticalGradient(
                listOf(
                    Color(0xFF024180),
                    Color(0xFF00529F),
                    Color(0xFF0A85CF),
                ),
            ),
        ),
    ) {
        burner?.let {
            Image(
                bitmap = it,
                contentDescription = "Газовая конфорка",
                modifier = Modifier
                    .align(Alignment.TopCenter)
                    .fillMaxWidth()
                    .height(198.dp),
                contentScale = ContentScale.FillWidth,
                filterQuality = FilterQuality.High,
            )
        }

        Canvas(Modifier.matchParentSize()) {
            val waveBack = Path().apply {
                moveTo(0f, size.height * 0.69f)
                cubicTo(
                    size.width * 0.22f, size.height * 0.82f,
                    size.width * 0.43f, size.height * 0.58f,
                    size.width * 0.67f, size.height * 0.67f,
                )
                cubicTo(
                    size.width * 0.84f, size.height * 0.75f,
                    size.width * 0.91f, size.height * 0.58f,
                    size.width, size.height * 0.52f,
                )
                lineTo(size.width, size.height)
                lineTo(0f, size.height)
                close()
            }
            drawPath(waveBack, color = Color(0xFF0A8EDC).copy(alpha = 0.46f))

            val waveFront = Path().apply {
                moveTo(0f, size.height * 0.81f)
                cubicTo(
                    size.width * 0.23f, size.height * 0.67f,
                    size.width * 0.47f, size.height * 0.88f,
                    size.width * 0.70f, size.height * 0.76f,
                )
                cubicTo(
                    size.width * 0.86f, size.height * 0.68f,
                    size.width * 0.93f, size.height * 0.72f,
                    size.width, size.height * 0.66f,
                )
                lineTo(size.width, size.height)
                lineTo(0f, size.height)
                close()
            }
            drawPath(waveFront, color = Color(0xFF3AAAF0).copy(alpha = 0.36f))
        }

        IconButton(
            onClick = onBack,
            modifier = Modifier
                .align(Alignment.TopStart)
                .padding(start = 12.dp, top = 8.dp)
                .size(52.dp),
        ) {
            Icon(
                Icons.Outlined.ArrowBack,
                contentDescription = "Назад",
                modifier = Modifier.size(31.dp),
                tint = Color.White,
            )
        }

        Column(
            modifier = Modifier
                .align(Alignment.TopCenter)
                .padding(top = 198.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            Text(
                "ЧЕРНОМОРНЕФТЕГАЗ",
                style = MaterialTheme.typography.titleLarge,
                fontWeight = FontWeight.ExtraBold,
                color = Color.White,
            )
            Spacer(Modifier.height(7.dp))
            Text(
                "ПЕРЕДАТЬ ПОКАЗАНИЯ",
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.SemiBold,
                color = Color(0xFFD9F1FF),
            )
        }
    }
}

@Composable
private fun GuestForm(
    state: GuestReadingsUiState,
    vm: GuestReadingsViewModel,
    officialSite: () -> Unit,
) {
    val canVerify =
        state.selectedBranch != null &&
            state.selectedManagement != null &&
            state.accountNumber.length == 12 &&
            state.reading.isNotBlank() &&
            state.meters.isNotEmpty() &&
            state.selectedMeter != null &&
            state.captchaWord.isNotBlank() &&
            state.consent

    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 22.dp, vertical = 24.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp),
    ) {
        Choice(
            value = state.selectedBranch?.label ?: "Выберите филиал",
            items = state.bootstrap!!.branches,
            itemLabel = { it.label },
            select = vm::selectBranch,
        )

        if (state.selectedBranch != null) {
            Choice(
                value = state.selectedManagement?.label ?: "Выберите управление / участок",
                items = state.managementOptions,
                itemLabel = { it.label },
                select = vm::selectManagement,
            )
        }

        if (state.selectedManagement != null) {
            OutlinedTextField(
                value = state.accountNumber,
                onValueChange = vm::setAccount,
                modifier = Modifier.fillMaxWidth(),
                label = { Text("Номер лицевого счёта") },
                singleLine = true,
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                shape = RoundedCornerShape(18.dp),
                colors = GuestTextFieldColors(),
            )

            OutlinedTextField(
                value = state.reading,
                onValueChange = vm::setReading,
                modifier = Modifier.fillMaxWidth(),
                label = { Text("Текущие показания счётчика") },
                singleLine = true,
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                shape = RoundedCornerShape(18.dp),
                colors = GuestTextFieldColors(),
            )

            if (state.accountNumber.length == 12 && state.reading.isNotBlank()) {
                OutlinedButton(
                    onClick = vm::loadMeters,
                    enabled = !state.loadingMeters,
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(54.dp),
                    shape = RoundedCornerShape(18.dp),
                    border = BorderStroke(1.dp, Color(0xFF8CBDE0)),
                ) {
                    if (state.loadingMeters) {
                        CircularProgressIndicator(Modifier.size(20.dp), strokeWidth = 2.dp)
                    } else {
                        Icon(Icons.Outlined.Search, contentDescription = null)
                        Spacer(Modifier.width(8.dp))
                        Text(if (state.meters.isEmpty()) "Найти счётчик" else "Обновить счётчики")
                    }
                }
            }
        }

        if (state.meters.isNotEmpty()) {
            Choice(
                value = state.selectedMeter?.displayName ?: "Выберите счётчик",
                items = state.meters,
                itemLabel = { it.displayName },
                select = vm::selectMeter,
            )
            GuestCaptcha(state, vm)
        }

        Row(
            modifier = Modifier
                .fillMaxWidth()
                .clickable { vm.setConsent(!state.consent) },
            verticalAlignment = Alignment.Top,
        ) {
            Checkbox(
                checked = state.consent,
                onCheckedChange = vm::setConsent,
            )
            Text(
                "Даю согласие на обработку персональных данных",
                modifier = Modifier.padding(top = 11.dp, end = 8.dp),
                style = MaterialTheme.typography.bodyMedium,
                color = Color(0xFF173A5E),
            )
        }

        Button(
            onClick = vm::verify,
            enabled = canVerify && !state.verifying,
            modifier = Modifier
                .fillMaxWidth()
                .height(58.dp),
            shape = RoundedCornerShape(18.dp),
            colors = ButtonDefaults.buttonColors(
                containerColor = Color(0xFF087ACD),
                disabledContainerColor = Color(0xFFB9D7EB),
                contentColor = Color.White,
                disabledContentColor = Color.White.copy(alpha = 0.92f),
            ),
        ) {
            if (state.verifying) {
                CircularProgressIndicator(
                    modifier = Modifier.size(21.dp),
                    strokeWidth = 2.dp,
                    color = Color.White,
                )
            } else {
                Text(
                    "ПЕРЕДАТЬ ПОКАЗАНИЯ",
                    fontWeight = FontWeight.Bold,
                )
            }
        }

        GuestError(state.error, officialSite)
        Spacer(Modifier.height(12.dp))
    }
}

@Composable
private fun GuestCaptcha(
    state: GuestReadingsUiState,
    vm: GuestReadingsViewModel,
) {
    val bitmap = remember(state.captchaBytes) {
        state.captchaBytes?.let { BitmapFactory.decodeByteArray(it, 0, it.size) }
    }
    var enlarged by remember { mutableStateOf(false) }

    Surface(
        modifier = Modifier
            .fillMaxWidth()
            .height(92.dp),
        shape = RoundedCornerShape(16.dp),
        color = Color(0xFFF4FAFF),
        border = BorderStroke(1.dp, Color(0xFFD0E3F1)),
    ) {
        Box(contentAlignment = Alignment.Center) {
            when {
                state.refreshingCaptcha ->
                    CircularProgressIndicator(Modifier.size(24.dp), strokeWidth = 2.dp)
                bitmap != null ->
                    Image(
                        bitmap = bitmap.asImageBitmap(),
                        contentDescription = "CAPTCHA",
                        modifier = Modifier
                            .fillMaxSize()
                            .padding(8.dp)
                            .clickable { enlarged = true },
                        contentScale = ContentScale.Fit,
                        filterQuality = FilterQuality.None,
                    )
                else ->
                    Text("CAPTCHA не загружена")
            }
        }
    }

    Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(6.dp),
    ) {
        OutlinedTextField(
            value = state.captchaWord,
            onValueChange = vm::setCaptchaWord,
            modifier = Modifier.weight(1f),
            label = { Text("Код с картинки") },
            singleLine = true,
            shape = RoundedCornerShape(18.dp),
            colors = GuestTextFieldColors(),
        )
        IconButton(
            onClick = vm::refreshCaptcha,
            enabled = !state.refreshingCaptcha,
        ) {
            Icon(Icons.Outlined.Refresh, contentDescription = "Обновить CAPTCHA")
        }
    }

    if (enlarged && bitmap != null) {
        AlertDialog(
            onDismissRequest = { enlarged = false },
            title = { Text("CAPTCHA") },
            text = {
                Image(
                    bitmap = bitmap.asImageBitmap(),
                    contentDescription = "Увеличенная CAPTCHA",
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(160.dp),
                    contentScale = ContentScale.FillWidth,
                    filterQuality = FilterQuality.None,
                )
            },
            confirmButton = {
                TextButton(onClick = { enlarged = false }) {
                    Text("Закрыть")
                }
            },
        )
    }
}

@Composable
private fun GuestConfirmation(
    state: GuestReadingsUiState,
    submit: () -> Unit,
    edit: () -> Unit,
    exit: () -> Unit,
    officialSite: () -> Unit,
) {
    val value = state.verification ?: return
    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(22.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp),
    ) {
        Text(
            "Проверьте данные",
            style = MaterialTheme.typography.headlineSmall,
            fontWeight = FontWeight.Bold,
            color = Color(0xFF0B2747),
        )

        Surface(
            shape = RoundedCornerShape(20.dp),
            color = Color(0xFFF5FAFF),
            border = BorderStroke(1.dp, Color(0xFFD7E6F2)),
        ) {
            Column(
                Modifier.padding(18.dp),
                verticalArrangement = Arrangement.spacedBy(11.dp),
            ) {
                PairRow("Филиал", value.branchLabel)
                PairRow("Управление", value.managementLabel)
                PairRow("Лицевой счёт", value.accountNumber)
                PairRow("Предыдущее", value.beforeValue)
                PairRow("Новое", value.newValue)
                PairRow("Дата", value.date)
            }
        }

        GuestError(state.error, officialSite)

        Button(
            onClick = submit,
            enabled = !state.submitting && !state.finalAttemptUncertain,
            modifier = Modifier
                .fillMaxWidth()
                .height(56.dp),
            shape = RoundedCornerShape(18.dp),
            colors = ButtonDefaults.buttonColors(containerColor = Color(0xFF087ACD)),
        ) {
            if (state.submitting) {
                CircularProgressIndicator(
                    Modifier.size(20.dp),
                    strokeWidth = 2.dp,
                    color = Color.White,
                )
            } else {
                Text(
                    if (state.finalAttemptUncertain) "ПОВТОР ЗАБЛОКИРОВАН" else "ОТПРАВИТЬ",
                    fontWeight = FontWeight.Bold,
                )
            }
        }

        OutlinedButton(
            onClick = if (state.finalAttemptUncertain) exit else edit,
            enabled = !state.submitting,
            modifier = Modifier.fillMaxWidth(),
            shape = RoundedCornerShape(18.dp),
        ) {
            Text(if (state.finalAttemptUncertain) "Вернуться ко входу" else "Вернуться и исправить")
        }
    }
}

@Composable
private fun PairRow(label: String, value: String) {
    Row(Modifier.fillMaxWidth()) {
        Text(
            label,
            modifier = Modifier.weight(0.9f),
            color = Color(0xFF64788E),
        )
        Text(
            value,
            modifier = Modifier.weight(1.1f),
            fontWeight = FontWeight.Medium,
            color = Color(0xFF0B2747),
        )
    }
}

@Composable
private fun GuestLoading() {
    Box(
        Modifier.fillMaxSize(),
        contentAlignment = Alignment.Center,
    ) {
        Column(
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            CircularProgressIndicator(color = Color(0xFF087ACD))
            Text("Загружаем форму…", color = Color(0xFF52637A))
        }
    }
}

@Composable
private fun GuestSuccess(
    message: String,
    another: () -> Unit,
    back: () -> Unit,
) {
    Box(
        Modifier
            .fillMaxSize()
            .padding(24.dp),
        contentAlignment = Alignment.Center,
    ) {
        Column(
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Icon(
                Icons.Outlined.CheckCircle,
                contentDescription = null,
                modifier = Modifier.size(64.dp),
                tint = Color(0xFF087ACD),
            )
            Text(
                "Показания отправлены",
                style = MaterialTheme.typography.headlineSmall,
                fontWeight = FontWeight.Bold,
                color = Color(0xFF0B2747),
            )
            Text(message, color = Color(0xFF52637A))
            Button(
                onClick = another,
                shape = RoundedCornerShape(18.dp),
                colors = ButtonDefaults.buttonColors(containerColor = Color(0xFF087ACD)),
            ) {
                Text("Передать ещё показания")
            }
            TextButton(onClick = back) {
                Text("Вернуться ко входу")
            }
        }
    }
}

@Composable
private fun GuestFatal(
    message: String,
    retry: () -> Unit,
    officialSite: () -> Unit,
) {
    Box(
        Modifier
            .fillMaxSize()
            .padding(24.dp),
        contentAlignment = Alignment.Center,
    ) {
        Column(
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Icon(
                Icons.Outlined.Speed,
                contentDescription = null,
                modifier = Modifier.size(52.dp),
                tint = MaterialTheme.colorScheme.error,
            )
            Text(
                "Форма недоступна",
                style = MaterialTheme.typography.titleLarge,
                fontWeight = FontWeight.Bold,
            )
            Text(message)
            Button(
                onClick = retry,
                shape = RoundedCornerShape(18.dp),
            ) {
                Text("Повторить")
            }
            TextButton(onClick = officialSite) {
                Text("Открыть официальный сайт")
            }
        }
    }
}

@Composable
private fun GuestError(
    message: String?,
    officialSite: () -> Unit,
) {
    if (message == null) return
    Text(
        message,
        color = MaterialTheme.colorScheme.error,
        style = MaterialTheme.typography.bodyMedium,
    )
    TextButton(onClick = officialSite) {
        Icon(Icons.Outlined.OpenInBrowser, contentDescription = null)
        Spacer(Modifier.width(6.dp))
        Text("Открыть официальный сайт")
    }
}

@Composable
private fun <T> Choice(
    value: String,
    items: List<T>,
    itemLabel: (T) -> String,
    select: (T) -> Unit,
) {
    var expanded by remember { mutableStateOf(false) }

    Box(Modifier.fillMaxWidth()) {
        Surface(
            modifier = Modifier
                .fillMaxWidth()
                .heightIn(min = 58.dp)
                .clip(RoundedCornerShape(18.dp))
                .clickable(enabled = items.isNotEmpty()) { expanded = true },
            shape = RoundedCornerShape(18.dp),
            color = Color(0xFFF5FAFF),
            border = BorderStroke(1.dp, Color(0xFFBFD7EA)),
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 18.dp, vertical = 15.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(
                    value,
                    modifier = Modifier.weight(1f),
                    color = Color(0xFF355B7C),
                    style = MaterialTheme.typography.bodyLarge,
                )
                Icon(
                    Icons.Outlined.KeyboardArrowDown,
                    contentDescription = null,
                    tint = Color(0xFF355B7C),
                )
            }
        }

        DropdownMenu(
            expanded = expanded,
            onDismissRequest = { expanded = false },
        ) {
            items.forEach { item ->
                DropdownMenuItem(
                    text = { Text(itemLabel(item)) },
                    onClick = {
                        expanded = false
                        select(item)
                    },
                )
            }
        }
    }
}

@Composable
private fun GuestTextFieldColors() = OutlinedTextFieldDefaults.colors(
    focusedContainerColor = Color(0xFFF5FAFF),
    unfocusedContainerColor = Color(0xFFF5FAFF),
    focusedBorderColor = Color(0xFF138EE3),
    unfocusedBorderColor = Color(0xFFBFD7EA),
)
