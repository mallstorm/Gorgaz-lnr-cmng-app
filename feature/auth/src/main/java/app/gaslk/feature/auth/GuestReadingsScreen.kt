@file:OptIn(ExperimentalMaterial3Api::class, androidx.compose.foundation.layout.ExperimentalLayoutApi::class)

package app.gaslk.feature.auth

import android.content.Intent
import android.graphics.BitmapFactory
import android.net.Uri
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.Image
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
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
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.FilterQuality
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import app.gaslk.core.designsystem.GasTopBarTitle
import app.gaslk.core.designsystem.SectionCard
import app.gaslk.core.model.TariffCalculator
import app.gaslk.core.network.GuestBranch
import app.gaslk.core.network.GuestManagement
import app.gaslk.core.network.GuestReadingsConfig
import java.math.BigDecimal
import java.math.RoundingMode

private val GuestAccent = Color(0xFFFF8B2C)

/**
 * Native reading submission without a cabinet account. Mirrors the official
 * https://www.chmng.ru/pokazania/ flow: branch → management → account → meter → reading →
 * CAPTCHA + consent → server check (previous reading) → explicit confirmation → submit.
 */
@Composable
fun GuestReadingsScreen(onBack: () -> Unit, vm: GuestReadingsViewModel = hiltViewModel()) {
    val state by vm.state.collectAsStateWithLifecycle()
    val context = LocalContext.current

    BackHandler {
        when (state.step) {
            GuestStep.CONFIRM -> if (!state.busy) vm.edit()
            else -> onBack()
        }
    }

    Scaffold(
        topBar = {
            TopAppBar(
                title = { GasTopBarTitle("Передать показания", subtitle = "Без входа в личный кабинет") },
                navigationIcon = {
                    IconButton(onClick = { if (state.step == GuestStep.CONFIRM && !state.busy) vm.edit() else onBack() }) {
                        Icon(Icons.Outlined.ArrowBack, "Назад")
                    }
                },
            )
        },
    ) { padding ->
        Box(Modifier.fillMaxSize().padding(padding).imePadding()) {
            when {
                state.loading -> Column(
                    Modifier.fillMaxSize(),
                    verticalArrangement = Arrangement.spacedBy(14.dp, Alignment.CenterVertically),
                    horizontalAlignment = Alignment.CenterHorizontally,
                ) {
                    CircularProgressIndicator()
                    Text("Открываем форму ЧМНГ…", color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
                state.loadError != null -> LoadErrorPane(
                    message = state.loadError!!,
                    retry = vm::load,
                    openSite = { openUrl(context, GuestReadingsConfig.officialUrl) },
                )
                state.step == GuestStep.FORM -> FormPane(state, vm)
                state.step == GuestStep.CONFIRM -> ConfirmPane(state, vm)
                state.step == GuestStep.DONE -> DonePane(
                    state = state,
                    onPay = {
                        val v = state.verification
                        val url = GuestReadingsConfig.paymentUrl + "?branch=" + Uri.encode(v?.request?.branch?.id.orEmpty()) +
                            "&account=" + Uri.encode(v?.request?.accountNumber.orEmpty())
                        openUrl(context, url)
                    },
                    onAgain = vm::startOver,
                    onClose = onBack,
                )
            }
        }
    }
}

@Composable
private fun FormPane(state: GuestReadingsUiState, vm: GuestReadingsViewModel) {
    val focus = LocalFocusManager.current
    var managementPicker by rememberSaveable { mutableStateOf(false) }
    val showErrors = state.showErrors

    Column(
        Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 14.dp, vertical = 12.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        StepHeader(
            icon = Icons.Outlined.Speed,
            title = "Показания счётчика газа",
            text = "Данные отправляются в официальный сервис ЧМНГ. Перед отправкой вы увидите предыдущие показания и подтвердите новые.",
        )

        SectionCard {
            FieldTitle("1. Филиал")
            BranchSelector(state.branches, state.branch, vm::selectBranch)
            if (state.needsManagement) {
                FieldTitle("2. Управление / участок")
                PickerField(
                    value = state.management?.label,
                    placeholder = "Выберите управление",
                    isError = showErrors && state.management == null,
                    onClick = { managementPicker = true },
                )
                if (showErrors && state.management == null) ErrorText("Выберите управление")
            }
        }

        SectionCard {
            FieldTitle(if (state.needsManagement) "3. Лицевой счёт" else "2. Лицевой счёт")
            val length = state.branch?.accountLength
            SoftField(
                value = state.account,
                onValueChange = vm::setAccount,
                modifier = Modifier.fillMaxWidth(),
                singleLine = true,
                placeholder = { Text(state.management?.accountPrefix?.let { "$it…" } ?: "Номер лицевого счёта") },
                leadingIcon = { Icon(Icons.Outlined.Badge, null) },
                trailingIcon = {
                    IconButton(
                        onClick = vm::checkAccount,
                        enabled = state.accountError == null && state.account.isNotEmpty() && !state.metersLoading,
                    ) {
                        if (state.metersLoading) CircularProgressIndicator(Modifier.size(20.dp), strokeWidth = 2.dp)
                        else Icon(Icons.Outlined.FactCheck, "Проверить лицевой счёт", tint = MaterialTheme.colorScheme.primary)
                    }
                },
                isError = showErrors && state.accountError != null,
                supportingText = {
                    val text = when {
                        showErrors && state.accountError != null -> state.accountError
                        state.prefixWarning != null -> state.prefixWarning
                        length != null -> "${state.account.length} / $length"
                        else -> null
                    }
                    text?.let { Text(it) }
                },
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number, imeAction = ImeAction.Next),
            )
            MeterBlock(state, vm)
        }

        SectionCard {
            FieldTitle(if (state.needsManagement) "4. Текущие показания" else "3. Текущие показания")
            SoftField(
                value = state.reading,
                onValueChange = vm::setReading,
                modifier = Modifier.fillMaxWidth(),
                singleLine = true,
                placeholder = { Text("Например, 40174") },
                suffix = { Text("м³") },
                leadingIcon = { Icon(Icons.Outlined.Speed, null) },
                isError = showErrors && state.readingError != null,
                supportingText = { if (showErrors) state.readingError?.let { Text(it) } },
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal, imeAction = ImeAction.Next),
            )
            state.tariff?.let {
                Text(
                    "Цена ${TariffCalculator.formatPrice(it)} — стоимость расхода покажем после проверки.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }

        SectionCard {
            FieldTitle("Код с картинки")
            CaptchaRow(state, vm)
            SoftField(
                value = state.captchaWord,
                onValueChange = vm::setCaptchaWord,
                modifier = Modifier.fillMaxWidth(),
                singleLine = true,
                placeholder = { Text("Введите символы с картинки") },
                isError = showErrors && state.captchaError != null,
                supportingText = { if (showErrors) state.captchaError?.let { Text(it) } },
                keyboardOptions = KeyboardOptions(
                    capitalization = KeyboardCapitalization.None,
                    keyboardType = KeyboardType.Ascii,
                    imeAction = ImeAction.Done,
                ),
                keyboardActions = KeyboardActions(onDone = { focus.clearFocus(); vm.check() }),
            )
            CheckRow(
                checked = state.consent,
                onChange = vm::setConsent,
                text = "Даю согласие на обработку персональных данных",
                isError = showErrors && !state.consent,
            )
            CheckRow(
                checked = state.remember,
                onChange = vm::setRemember,
                text = "Запомнить филиал, участок и лицевой счёт на этом устройстве",
            )
        }

        state.formError?.let { ErrorBanner(it) }

        Button(
            onClick = { focus.clearFocus(); vm.check() },
            enabled = !state.busy,
            modifier = Modifier.fillMaxWidth().heightIn(min = 52.dp),
            shape = RoundedCornerShape(18.dp),
            colors = ButtonDefaults.buttonColors(containerColor = GuestAccent, contentColor = Color.White),
        ) {
            if (state.busy) CircularProgressIndicator(Modifier.size(20.dp), strokeWidth = 2.dp, color = Color.White)
            else {
                Icon(Icons.Outlined.FactCheck, null)
                Spacer(Modifier.width(8.dp))
                Text("Проверить данные", fontWeight = FontWeight.SemiBold)
            }
        }
        Spacer(Modifier.height(8.dp))
    }

    if (managementPicker) {
        ManagementPicker(
            items = state.managements,
            selected = state.management,
            onSelect = { vm.selectManagement(it); managementPicker = false },
            onDismiss = { managementPicker = false },
        )
    }
}

@Composable
private fun softFieldColor(): Color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.42f)

/** Filled, outline-free text field that matches the cards of the rest of the app. */
@Composable
private fun SoftField(
    value: String,
    onValueChange: (String) -> Unit,
    modifier: Modifier = Modifier,
    singleLine: Boolean = true,
    placeholder: @Composable (() -> Unit)? = null,
    leadingIcon: @Composable (() -> Unit)? = null,
    trailingIcon: @Composable (() -> Unit)? = null,
    suffix: @Composable (() -> Unit)? = null,
    supportingText: @Composable (() -> Unit)? = null,
    isError: Boolean = false,
    keyboardOptions: KeyboardOptions = KeyboardOptions.Default,
    keyboardActions: KeyboardActions = KeyboardActions.Default,
) {
    val container = softFieldColor()
    TextField(
        value = value,
        onValueChange = onValueChange,
        modifier = modifier,
        singleLine = singleLine,
        placeholder = placeholder,
        leadingIcon = leadingIcon,
        trailingIcon = trailingIcon,
        suffix = suffix,
        supportingText = supportingText,
        isError = isError,
        shape = RoundedCornerShape(16.dp),
        keyboardOptions = keyboardOptions,
        keyboardActions = keyboardActions,
        colors = TextFieldDefaults.colors(
            focusedContainerColor = container.copy(alpha = 0.6f),
            unfocusedContainerColor = container,
            errorContainerColor = MaterialTheme.colorScheme.errorContainer.copy(alpha = 0.5f),
            focusedIndicatorColor = Color.Transparent,
            unfocusedIndicatorColor = Color.Transparent,
            errorIndicatorColor = Color.Transparent,
            disabledIndicatorColor = Color.Transparent,
        ),
    )
}

@Composable
private fun BranchSelector(branches: List<GuestBranch>, selected: GuestBranch?, onSelect: (GuestBranch) -> Unit) {
    FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
        branches.forEach { branch ->
            FilterChip(
                selected = branch == selected,
                onClick = { onSelect(branch) },
                label = { Text(branch.shortLabel, maxLines = 1) },
                leadingIcon = if (branch == selected) {
                    { Icon(Icons.Outlined.Check, null, Modifier.size(18.dp)) }
                } else null,
            )
        }
    }
}

@Composable
private fun MeterBlock(state: GuestReadingsUiState, vm: GuestReadingsViewModel) {
    when {
        state.metersLoading -> Row(verticalAlignment = Alignment.CenterVertically) {
            CircularProgressIndicator(Modifier.size(16.dp), strokeWidth = 2.dp)
            Spacer(Modifier.width(8.dp))
            Text("Ищем счётчики по лицевому счёту…", style = MaterialTheme.typography.bodySmall)
        }
        state.meters.size > 1 -> {
            InfoLine(Icons.Outlined.CheckCircle, "Лицевой счёт найден · счётчиков: ${state.meters.size}")
            Text("Выберите счётчик", style = MaterialTheme.typography.labelLarge)
            state.meters.forEach { meter ->
                Row(
                    Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(12.dp))
                        .selectable(selected = state.meter == meter, role = Role.RadioButton, onClick = { vm.selectMeter(meter) })
                        .padding(vertical = 4.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    RadioButton(selected = state.meter == meter, onClick = null)
                    Spacer(Modifier.width(8.dp))
                    Text(meter.displayName)
                }
            }
            if (state.showErrors && state.meter == null) ErrorText("Выберите счётчик")
        }
        state.meters.size == 1 -> InfoLine(Icons.Outlined.CheckCircle, "Лицевой счёт найден · счётчик: ${state.meters.single().displayName}")
        state.metersError != null -> Row(verticalAlignment = Alignment.CenterVertically) {
            Text(
                state.metersError + " Можно продолжить: сервис определит счётчик сам.",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.weight(1f),
            )
            TextButton(onClick = vm::retryMeters) { Text("Повторить") }
        }
        state.metersChecked -> InfoLine(
            Icons.Outlined.GasMeter,
            "Сервис не вернул счётчики по этому номеру. Проверьте номер и филиал; если всё верно, счётчик определится при проверке.",
        )
    }
}

@Composable
private fun CaptchaRow(state: GuestReadingsUiState, vm: GuestReadingsViewModel) {
    val bitmap = remember(state.captcha) {
        state.captcha?.bytes?.let { BitmapFactory.decodeByteArray(it, 0, it.size)?.asImageBitmap() }
    }
    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
        Surface(
            shape = RoundedCornerShape(16.dp),
            color = softFieldColor(),
            modifier = Modifier.weight(1f).height(64.dp),
        ) {
            Box(contentAlignment = Alignment.Center) {
                when {
                    state.captchaLoading -> CircularProgressIndicator(Modifier.size(22.dp), strokeWidth = 2.dp)
                    bitmap != null -> Image(
                        bitmap = bitmap,
                        contentDescription = "Код с картинки",
                        modifier = Modifier.fillMaxSize().padding(6.dp).clip(RoundedCornerShape(10.dp)),
                        contentScale = ContentScale.Fit,
                        filterQuality = FilterQuality.None,
                    )
                    else -> Text("Нет изображения", style = MaterialTheme.typography.bodySmall)
                }
            }
        }
        FilledTonalIconButton(onClick = vm::refreshCaptcha, enabled = !state.captchaLoading) {
            Icon(Icons.Outlined.Refresh, "Другой код")
        }
    }
}

@Composable
private fun ConfirmPane(state: GuestReadingsUiState, vm: GuestReadingsViewModel) {
    val v = state.verification ?: return
    val request = v.request
    Column(
        Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(horizontal = 14.dp, vertical = 12.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        StepHeader(
            icon = Icons.Outlined.FactCheck,
            title = "Проверьте данные",
            text = "Сервис нашёл лицевой счёт. Показания будут переданы только после нажатия «Отправить».",
        )
        SectionCard {
            SummaryRow("Филиал", request.branch.shortLabel)
            request.management?.let { SummaryRow("Участок", it.label) }
            SummaryRow("Лицевой счёт", request.accountNumber)
            request.meter?.let { SummaryRow("Счётчик", it.displayName) }
            HorizontalDivider()
            SummaryRow("Предыдущие показания", v.beforeValue.ifBlank { "—" }.let { "$it м³" })
            SummaryRow("Новые показания", "${request.reading.replace('.', ',')} м³", strong = true)
            v.consumption?.let { volume ->
                SummaryRow("Расход", "${formatVolume(volume)} м³", strong = true)
                if (volume < 0) ErrorText("Новые показания меньше предыдущих. Проверьте значение.")
            }
            state.consumptionCost()?.let { cost ->
                SummaryRow("Стоимость", "≈ ${TariffCalculator.formatRubles(cost)}", strong = true)
                state.tariff?.let {
                    Text(
                        "По вашей цене ${TariffCalculator.formatPrice(it)} (Настройки → Цена за м³)",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }
            SummaryRow("Дата", v.date)
            v.pay?.takeIf { it.signum() != 0 }?.let { pay ->
                HorizontalDivider()
                SummaryRow(
                    if (pay.signum() > 0) "Задолженность на начало месяца" else "Переплата на начало месяца",
                    TariffCalculator.formatRubles(pay.abs().setScale(2, RoundingMode.HALF_UP)),
                    strong = true,
                )
            }
        }
        state.formError?.let { ErrorBanner(it) }
        Button(
            onClick = vm::send,
            enabled = !state.busy && !state.submitUncertain,
            modifier = Modifier.fillMaxWidth().heightIn(min = 52.dp),
            shape = RoundedCornerShape(18.dp),
            colors = ButtonDefaults.buttonColors(containerColor = GuestAccent, contentColor = Color.White),
        ) {
            if (state.busy) CircularProgressIndicator(Modifier.size(20.dp), strokeWidth = 2.dp, color = Color.White)
            else {
                Icon(Icons.Outlined.Send, null)
                Spacer(Modifier.width(8.dp))
                Text("Отправить показания", fontWeight = FontWeight.SemiBold)
            }
        }
        OutlinedButton(
            onClick = vm::edit,
            enabled = !state.busy,
            modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp),
            shape = RoundedCornerShape(18.dp),
        ) { Text("Изменить данные") }
    }
}

@Composable
private fun DonePane(state: GuestReadingsUiState, onPay: () -> Unit, onAgain: () -> Unit, onClose: () -> Unit) {
    val pay = state.result?.pay
    Column(
        Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(24.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(14.dp),
    ) {
        Spacer(Modifier.height(24.dp))
        Surface(shape = RoundedCornerShape(32.dp), color = Color(0xFFE3F5E9)) {
            Icon(Icons.Outlined.CheckCircle, null, Modifier.padding(18.dp).size(56.dp), tint = Color(0xFF2E9D57))
        }
        Text(state.result?.message ?: "Ваши показания приняты!", style = MaterialTheme.typography.headlineSmall, fontWeight = FontWeight.Bold, textAlign = TextAlign.Center)
        state.verification?.let { v ->
            Text(
                "ЛС ${v.request.accountNumber} · ${v.request.reading.replace('.', ',')} м³ · ${v.date}",
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                textAlign = TextAlign.Center,
            )
        }
        if (pay != null && pay.signum() != 0) {
            val debt = pay.signum() > 0
            SectionCard {
                Text(
                    if (debt) "Задолженность на начало месяца" else "Переплата на начало месяца",
                    style = MaterialTheme.typography.labelLarge,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                Text(
                    TariffCalculator.formatRubles(pay.abs().setScale(2, RoundingMode.HALF_UP)),
                    style = MaterialTheme.typography.headlineSmall,
                    fontWeight = FontWeight.Bold,
                    color = if (debt) MaterialTheme.colorScheme.error else Color(0xFF2E9D57),
                )
                Text(
                    "Сумма указана без учёта оплат текущего месяца.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }
        if (pay != null && pay > BigDecimal.ZERO) {
            Button(onClick = onPay, modifier = Modifier.fillMaxWidth().heightIn(min = 50.dp), shape = RoundedCornerShape(18.dp)) {
                Icon(Icons.Outlined.Payment, null)
                Spacer(Modifier.width(8.dp))
                Text("Оплатить за газ")
            }
        }
        OutlinedButton(onClick = onAgain, modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp), shape = RoundedCornerShape(18.dp)) {
            Text("Передать ещё по другому счёту")
        }
        TextButton(onClick = onClose) { Text("Готово") }
    }
}

@Composable
private fun ManagementPicker(
    items: List<GuestManagement>,
    selected: GuestManagement?,
    onSelect: (GuestManagement) -> Unit,
    onDismiss: () -> Unit,
) {
    var query by rememberSaveable { mutableStateOf("") }
    val filtered = remember(items, query) {
        val q = query.trim().lowercase()
        if (q.isEmpty()) items else items.filter { it.label.lowercase().contains(q) || it.accountPrefix?.startsWith(q) == true }
    }
    ModalBottomSheet(onDismissRequest = onDismiss, sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)) {
        Column(Modifier.fillMaxWidth().padding(horizontal = 16.dp)) {
            Text("Управление / участок", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold)
            Spacer(Modifier.height(8.dp))
            SoftField(
                value = query,
                onValueChange = { query = it },
                modifier = Modifier.fillMaxWidth(),
                singleLine = true,
                leadingIcon = { Icon(Icons.Outlined.Search, null) },
                placeholder = { Text("Город, посёлок или начало ЛС") },
            )
        }
        LazyColumn(Modifier.fillMaxWidth().heightIn(max = 520.dp), contentPadding = PaddingValues(vertical = 8.dp)) {
            items(filtered, key = { it.label }) { item ->
                ListItem(
                    headlineContent = { Text(item.label) },
                    supportingContent = if (item.accountPrefix != null) {
                        { Text("ЛС начинается с ${item.accountPrefix}") }
                    } else null,
                    trailingContent = if (item == selected) {
                        { Icon(Icons.Outlined.CheckCircle, null, tint = MaterialTheme.colorScheme.primary) }
                    } else null,
                    modifier = Modifier.clickable { onSelect(item) },
                )
            }
            if (filtered.isEmpty()) item { Text("Ничего не найдено", Modifier.padding(16.dp)) }
        }
    }
}

@Composable
private fun PickerField(value: String?, placeholder: String, isError: Boolean, onClick: () -> Unit) {
    Surface(
        onClick = onClick,
        shape = RoundedCornerShape(16.dp),
        color = if (isError) MaterialTheme.colorScheme.errorContainer.copy(alpha = 0.5f) else softFieldColor(),
        modifier = Modifier.fillMaxWidth().semantics { contentDescription = value ?: placeholder },
    ) {
        Row(Modifier.padding(horizontal = 14.dp, vertical = 14.dp), verticalAlignment = Alignment.CenterVertically) {
            Icon(Icons.Outlined.Place, null, tint = MaterialTheme.colorScheme.onSurfaceVariant)
            Spacer(Modifier.width(10.dp))
            Text(
                value ?: placeholder,
                modifier = Modifier.weight(1f),
                color = if (value == null) MaterialTheme.colorScheme.onSurfaceVariant else MaterialTheme.colorScheme.onSurface,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
            )
            Icon(Icons.Outlined.ExpandMore, null)
        }
    }
}

@Composable
private fun StepHeader(icon: androidx.compose.ui.graphics.vector.ImageVector, title: String, text: String) {
    Row(verticalAlignment = Alignment.Top, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
        Surface(shape = RoundedCornerShape(16.dp), color = GuestAccent) {
            Icon(icon, null, Modifier.padding(10.dp).size(24.dp), tint = Color.White)
        }
        Column(Modifier.weight(1f)) {
            Text(title, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
            Text(text, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
    }
}

@Composable private fun FieldTitle(text: String) =
    Text(text, style = MaterialTheme.typography.labelLarge, fontWeight = FontWeight.SemiBold)

@Composable private fun ErrorText(text: String) =
    Text(text, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.error)

@Composable
private fun InfoLine(icon: androidx.compose.ui.graphics.vector.ImageVector, text: String) {
    Row(verticalAlignment = Alignment.CenterVertically) {
        Icon(icon, null, Modifier.size(18.dp), tint = MaterialTheme.colorScheme.primary)
        Spacer(Modifier.width(8.dp))
        Text(text, style = MaterialTheme.typography.bodySmall)
    }
}

@Composable
private fun CheckRow(checked: Boolean, onChange: (Boolean) -> Unit, text: String, isError: Boolean = false) {
    Row(
        Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(10.dp))
            .selectable(selected = checked, role = Role.Checkbox, onClick = { onChange(!checked) }),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Checkbox(checked = checked, onCheckedChange = null, modifier = Modifier.padding(8.dp))
        Text(
            text,
            style = MaterialTheme.typography.bodyMedium,
            color = if (isError) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.onSurface,
        )
    }
}

@Composable
private fun SummaryRow(label: String, value: String, strong: Boolean = false) {
    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.Top) {
        Text(label, color = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.weight(0.45f))
        Text(
            value,
            fontWeight = if (strong) FontWeight.Bold else FontWeight.Medium,
            textAlign = TextAlign.End,
            modifier = Modifier.weight(0.55f),
        )
    }
}

@Composable
private fun ErrorBanner(text: String) {
    Surface(shape = RoundedCornerShape(16.dp), color = MaterialTheme.colorScheme.errorContainer) {
        Row(Modifier.fillMaxWidth().padding(14.dp), verticalAlignment = Alignment.Top) {
            Icon(Icons.Outlined.ErrorOutline, null, tint = MaterialTheme.colorScheme.onErrorContainer)
            Spacer(Modifier.width(10.dp))
            Text(text, color = MaterialTheme.colorScheme.onErrorContainer, style = MaterialTheme.typography.bodyMedium)
        }
    }
}

@Composable
private fun LoadErrorPane(message: String, retry: () -> Unit, openSite: () -> Unit) {
    Column(
        Modifier.fillMaxSize().padding(28.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp, Alignment.CenterVertically),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Icon(Icons.Outlined.CloudOff, null, Modifier.size(48.dp), tint = MaterialTheme.colorScheme.primary)
        Text(message, textAlign = TextAlign.Center)
        Button(onClick = retry) { Text("Повторить") }
        TextButton(onClick = openSite) { Text("Открыть форму на сайте ЧМНГ") }
    }
}

private fun formatVolume(value: Double): String = BigDecimal.valueOf(value)
    .setScale(3, RoundingMode.HALF_UP).stripTrailingZeros()
    .let { if (it.scale() < 0) it.setScale(0) else it }
    .toPlainString().replace('.', ',')

private fun openUrl(context: android.content.Context, url: String) {
    runCatching { context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(url))) }
}
