@file:OptIn(androidx.compose.foundation.layout.ExperimentalLayoutApi::class)

package app.gaslk.feature.accounts

import androidx.compose.foundation.layout.*
import app.gaslk.core.designsystem.GasTopBarTitle
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import app.gaslk.core.designsystem.SectionCard
import app.gaslk.core.model.AccountRef
import app.gaslk.core.model.AccountVerificationType

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun AccountsScreen(onSessionEnded: () -> Unit, onBack: () -> Unit = {}, vm: AccountsViewModel = hiltViewModel()) {
    val state by vm.state.collectAsStateWithLifecycle()
    val snackbar = remember { SnackbarHostState() }
    LaunchedEffect(vm) {
        vm.effects.collect { effect ->
            when (effect) {
                is AccountsEffect.Message -> snackbar.showSnackbar(effect.text)
                AccountsEffect.SessionExpired -> onSessionEnded()
            }
        }
    }

    val content = state as? AccountsUiState.Content
    Scaffold(
        snackbarHost = { SnackbarHost(snackbar) },
        topBar = {
            TopAppBar(
                title = { GasTopBarTitle("Мои объекты") },
                navigationIcon = { IconButton(onClick = onBack) { Icon(Icons.Outlined.ArrowBack, "Назад") } },
                actions = {
                    IconButton(onClick = vm::retry, enabled = content?.busy != true) {
                        Icon(Icons.Outlined.Refresh, "Обновить список")
                    }
                    IconButton(
                        onClick = vm::openAdd,
                        enabled = content?.busy != true && content?.requiresRefreshBeforeMutation != true,
                    ) { Icon(Icons.Outlined.Add, "Добавить") }
                },
            )
        },
    ) { padding ->
        when (val s = state) {
            AccountsUiState.Loading -> Box(Modifier.fillMaxSize().padding(padding), contentAlignment = Alignment.Center) { CircularProgressIndicator() }
            is AccountsUiState.Error -> ErrorPane(s.message, vm::retry, Modifier.padding(padding))
            is AccountsUiState.Content -> LazyColumn(
                modifier = Modifier.fillMaxSize().padding(padding),
                contentPadding = PaddingValues(horizontal = 14.dp, vertical = 12.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                if (s.requiresRefreshBeforeMutation) {
                    item {
                        Surface(shape = MaterialTheme.shapes.large, color = MaterialTheme.colorScheme.errorContainer) {
                            Row(Modifier.fillMaxWidth().padding(14.dp), verticalAlignment = Alignment.CenterVertically) {
                                Icon(Icons.Outlined.WarningAmber, contentDescription = null, tint = MaterialTheme.colorScheme.onErrorContainer)
                                Spacer(Modifier.width(10.dp))
                                Column(Modifier.weight(1f)) {
                                    Text("Нужно проверить прошлое изменение", fontWeight = FontWeight.SemiBold, color = MaterialTheme.colorScheme.onErrorContainer)
                                    Text("Добавление, удаление и смена основного ЛС заблокированы до обновления списка, чтобы не повторить операцию с неизвестным результатом.", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onErrorContainer)
                                }
                                TextButton(onClick = vm::retry) { Text("Обновить") }
                            }
                        }
                    }
                }
                item {
                    SectionCard {
                        Text("Лицевые счета", style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.SemiBold)
                        Text("Дополнительные объекты работают в одной авторизованной учётной записи. Изменения подтверждаются повторным чтением списка с сервера.", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                }
                items(s.accounts, key = { it.selector }) { account ->
                    AccountCard(account, s.busy || s.requiresRefreshBeforeMutation, vm::requestPrimary, vm::requestDelete)
                }
                if (s.accounts.isEmpty()) item { SectionCard { Text("Связанные лицевые счета не найдены.") } }
                item {
                    OutlinedButton(
                        onClick = vm::openAdd,
                        modifier = Modifier.fillMaxWidth(),
                        enabled = !s.busy && !s.requiresRefreshBeforeMutation,
                    ) {
                        Icon(Icons.Outlined.AddHomeWork, contentDescription = null)
                        Spacer(Modifier.width(8.dp))
                        Text("Добавить лицевой счёт")
                    }
                }
            }
        }
    }

    if (content?.showAdd == true) AddAccountDialog(content, vm)
    content?.pendingDelete?.let { account ->
        AlertDialog(
            onDismissRequest = vm::cancelDelete,
            icon = { Icon(Icons.Outlined.DeleteOutline, contentDescription = null) },
            title = { Text("Удалить объект?") },
            text = { Text("Лицевой счёт ${mask(account.number)} будет отвязан от учётной записи. Данные на стороне газоснабжающей организации не удаляются.") },
            confirmButton = { Button(onClick = vm::confirmDelete, colors = ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.error)) { Text("Удалить") } },
            dismissButton = { TextButton(onClick = vm::cancelDelete) { Text("Отмена") } },
        )
    }
    content?.pendingPrimary?.let { account ->
        AlertDialog(
            onDismissRequest = vm::cancelPrimary,
            icon = { Icon(Icons.Outlined.StarOutline, contentDescription = null) },
            title = { Text("Сделать основным?") },
            text = { Text("Лицевой счёт ${mask(account.number)} станет основным для учётной записи.") },
            confirmButton = { Button(onClick = vm::confirmPrimary) { Text("Подтвердить") } },
            dismissButton = { TextButton(onClick = vm::cancelPrimary) { Text("Отмена") } },
        )
    }
}

@Composable
private fun AccountCard(account: AccountRef, disabled: Boolean, primary: (AccountRef) -> Unit, delete: (AccountRef) -> Unit) = SectionCard {
    Row(verticalAlignment = Alignment.CenterVertically) {
        Icon(if (account.isCurrent) Icons.Outlined.Home else Icons.Outlined.House, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
        Spacer(Modifier.width(12.dp))
        Column(Modifier.weight(1f)) {
            Text(account.label ?: if (account.isPrimary) "Основной объект" else "Объект", fontWeight = FontWeight.SemiBold)
            Text(mask(account.number), color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
        if (account.isPrimary) AssistChip(onClick = {}, label = { Text("Основной") }, leadingIcon = { Icon(Icons.Outlined.Star, contentDescription = null, Modifier.size(16.dp)) })
    }
    FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        if (!account.isPrimary) TextButton(onClick = { primary(account) }, enabled = !disabled) { Icon(Icons.Outlined.StarOutline, contentDescription = null); Spacer(Modifier.width(6.dp)); Text("Основной") }
        if (!account.isPrimary) TextButton(onClick = { delete(account) }, enabled = !disabled, colors = ButtonDefaults.textButtonColors(contentColor = MaterialTheme.colorScheme.error)) { Icon(Icons.Outlined.DeleteOutline, contentDescription = null); Spacer(Modifier.width(6.dp)); Text("Удалить") }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun AddAccountDialog(s: AccountsUiState.Content, vm: AccountsViewModel) {
    AlertDialog(
        onDismissRequest = vm::closeAdd,
        icon = { Icon(Icons.Outlined.AddHomeWork, contentDescription = null) },
        title = { Text("Добавить лицевой счёт") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                OutlinedTextField(s.newAccount, vm::updateAccount, label = { Text("Номер ЛС · 12 цифр") }, singleLine = true, keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number), modifier = Modifier.fillMaxWidth())
                OutlinedTextField(s.newAddress, vm::updateAddress, label = { Text("Адрес объекта") }, singleLine = true, modifier = Modifier.fillMaxWidth())
                Text("Подтвердить по", style = MaterialTheme.typography.labelLarge)
                SingleChoiceSegmentedButtonRow(Modifier.fillMaxWidth()) {
                    AccountVerificationType.entries.forEachIndexed { index, type ->
                        SegmentedButton(
                            selected = s.verificationType == type,
                            onClick = { vm.selectVerificationType(type) },
                            shape = SegmentedButtonDefaults.itemShape(index, AccountVerificationType.entries.size),
                        ) { Text(if (type == AccountVerificationType.METER) "№ счётчика" else "Сумме оплаты") }
                    }
                }
                OutlinedTextField(
                    s.verification,
                    vm::updateVerification,
                    label = { Text(if (s.verificationType == AccountVerificationType.METER) "Заводской номер счётчика" else "Сумма одной из оплат, ₽") },
                    singleLine = true,
                    keyboardOptions = KeyboardOptions(
                        keyboardType = if (s.verificationType == AccountVerificationType.AMOUNT) KeyboardType.Decimal else KeyboardType.Ascii,
                    ),
                    modifier = Modifier.fillMaxWidth(),
                )
                s.validationError?.let { Text(it, color = MaterialTheme.colorScheme.error, style = MaterialTheme.typography.bodySmall) }
                Text("Для подтверждения принадлежности официальный кабинет использует номер прибора учёта либо сумму одной из предыдущих оплат.", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
        },
        confirmButton = { Button(onClick = vm::attach, enabled = !s.busy && !s.requiresRefreshBeforeMutation) { Text("Добавить") } },
        dismissButton = { TextButton(onClick = vm::closeAdd, enabled = !s.busy) { Text("Отмена") } },
    )
}

@Composable
private fun ErrorPane(message: String, retry: () -> Unit, modifier: Modifier = Modifier) = Box(modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
    Column(Modifier.padding(28.dp), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(12.dp)) {
        Icon(Icons.Outlined.CloudOff, contentDescription = null, modifier = Modifier.size(44.dp), tint = MaterialTheme.colorScheme.primary)
        Text(message)
        Button(onClick = retry) { Text("Повторить") }
    }
}

private fun mask(number: String): String = if (number.length <= 4) number else "••••••••${number.takeLast(4)}"
