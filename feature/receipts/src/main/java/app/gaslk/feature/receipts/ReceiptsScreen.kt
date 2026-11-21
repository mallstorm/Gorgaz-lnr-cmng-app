@file:OptIn(androidx.compose.foundation.layout.ExperimentalLayoutApi::class)

package app.gaslk.feature.receipts

import android.content.Intent
import app.gaslk.core.designsystem.GasTopBarTitle
import android.graphics.Bitmap
import android.graphics.pdf.PdfRenderer
import android.os.ParcelFileDescriptor
import androidx.compose.foundation.Image
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.gestures.rememberTransformableState
import androidx.compose.foundation.gestures.transformable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import androidx.core.content.FileProvider
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import app.gaslk.core.designsystem.GasPullToRefresh
import app.gaslk.core.designsystem.OnScreenVisible
import app.gaslk.core.designsystem.SectionCard
import app.gaslk.core.model.Receipt
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File
import kotlin.math.roundToInt

private const val MIN_PDF_ZOOM = 1f
private const val DOUBLE_TAP_PDF_ZOOM = 2.5f
private const val MAX_PDF_ZOOM = 4f
private const val MAX_RENDERED_PDF_PIXELS = 3_500_000

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ReceiptsScreen(onSessionEnded: () -> Unit, vm: ReceiptsViewModel = hiltViewModel()) {
    val state by vm.state.collectAsStateWithLifecycle()
    val context = LocalContext.current
    val snackbar = remember { SnackbarHostState() }
    var viewerFile by remember { mutableStateOf<File?>(null) }

    OnScreenVisible(vm::onVisible)

    LaunchedEffect(vm) {
        vm.effects.collect { effect ->
            when (effect) {
                is ReceiptsEffect.OpenPdf -> viewerFile = File(effect.filePath)
                is ReceiptsEffect.SharePdf -> {
                    val file = File(effect.filePath)
                    val uri = FileProvider.getUriForFile(context, "${context.packageName}.files", file)
                    val intent = Intent(Intent.ACTION_SEND).apply {
                        type = "application/pdf"
                        putExtra(Intent.EXTRA_STREAM, uri)
                        addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
                    }
                    runCatching { context.startActivity(Intent.createChooser(intent, "Поделиться квитанцией")) }
                        .onFailure { snackbar.showSnackbar("Не найдено приложение для отправки PDF") }
                }
                is ReceiptsEffect.Message -> snackbar.showSnackbar(effect.text)
                ReceiptsEffect.SessionExpired -> onSessionEnded()
            }
        }
    }

    Scaffold(
        snackbarHost = { SnackbarHost(snackbar) },
        topBar = {
            TopAppBar(
                title = { GasTopBarTitle("Квитанции") },
                actions = {
                    IconButton(onClick = vm::retry) {
                        Icon(Icons.Outlined.Refresh, contentDescription = "Обновить квитанции")
                    }
                },
            )
        },
    ) { padding ->
        when (val s = state) {
            ReceiptsUiState.Loading -> Box(Modifier.fillMaxSize().padding(padding), contentAlignment = Alignment.Center) { CircularProgressIndicator() }
            is ReceiptsUiState.Error -> ErrorPane(s.message, vm::retry, Modifier.padding(padding))
            is ReceiptsUiState.Content -> GasPullToRefresh(
                refreshing = s.syncing,
                onRefresh = vm::retry,
                modifier = Modifier.fillMaxSize().padding(padding),
            ) { LazyColumn(
                modifier = Modifier.fillMaxSize(),
                contentPadding = PaddingValues(horizontal = 14.dp, vertical = 12.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                if (s.syncing) item {
                    Surface(shape = RoundedCornerShape(20.dp), color = MaterialTheme.colorScheme.secondaryContainer) {
                        Row(Modifier.fillMaxWidth().padding(14.dp), verticalAlignment = Alignment.CenterVertically) {
                            CircularProgressIndicator(Modifier.size(18.dp), strokeWidth = 2.dp)
                            Spacer(Modifier.width(10.dp))
                            Text("Получаем актуальный список квитанций…", style = MaterialTheme.typography.bodySmall)
                        }
                    }
                } else if (s.offline) item {
                    Surface(shape = RoundedCornerShape(20.dp), color = MaterialTheme.colorScheme.secondaryContainer) {
                        Row(Modifier.fillMaxWidth().padding(14.dp), verticalAlignment = Alignment.CenterVertically) {
                            Icon(Icons.Outlined.CloudOff, contentDescription = null)
                            Spacer(Modifier.width(10.dp))
                            Text("Офлайн-режим: список взят из защищённого кэша. Открыть можно только PDF, который уже был загружен на устройство.", style = MaterialTheme.typography.bodySmall)
                        }
                    }
                }
                if (s.preferenceRequiresRefresh) item {
                    Surface(shape = RoundedCornerShape(20.dp), color = MaterialTheme.colorScheme.errorContainer) {
                        Row(Modifier.fillMaxWidth().padding(14.dp), verticalAlignment = Alignment.CenterVertically) {
                            Icon(Icons.Outlined.WarningAmber, contentDescription = null, tint = MaterialTheme.colorScheme.onErrorContainer)
                            Spacer(Modifier.width(10.dp))
                            Column(Modifier.weight(1f)) {
                                Text("Проверьте состояние электронной квитанции", fontWeight = FontWeight.SemiBold, color = MaterialTheme.colorScheme.onErrorContainer)
                                Text("Предыдущее изменение не удалось перепроверить. Переключатель заблокирован до обновления данных.", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onErrorContainer)
                            }
                            TextButton(onClick = vm::retry) { Text("Обновить") }
                        }
                    }
                }
                item {
                    Surface(shape = RoundedCornerShape(22.dp), color = MaterialTheme.colorScheme.secondaryContainer.copy(alpha = .55f)) {
                        Row(Modifier.padding(16.dp), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                            Icon(Icons.Outlined.ReceiptLong, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
                            Column {
                                Text("Электронный архив", fontWeight = FontWeight.SemiBold)
                                Text("PDF загружается только через вашу авторизованную сессию. Локальная архивная копия хранится в зашифрованном виде; открытая PDF создаётся только временно для просмотра или отправки.", style = MaterialTheme.typography.bodySmall)
                            }
                        }
                    }
                }
                s.electronicReceipt?.let { pref ->
                    item {
                        SectionCard {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Icon(Icons.Outlined.MarkEmailRead, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
                                Spacer(Modifier.width(12.dp))
                                Column(Modifier.weight(1f)) {
                                    Text("Электронные квитанции", fontWeight = FontWeight.SemiBold)
                                    Text(pref.email ?: "E-mail из профиля", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                }
                                if (s.preferenceBusy) CircularProgressIndicator(Modifier.size(22.dp), strokeWidth = 2.dp)
                                else Switch(
                                    checked = pref.enabled == true,
                                    onCheckedChange = vm::setElectronicReceiptEnabled,
                                    enabled = !s.offline && pref.enabled != null && !s.preferenceRequiresRefresh,
                                )
                            }
                            Text(
                                if (s.preferenceRequiresRefresh) "Сначала обновите раздел, чтобы исключить повторное изменение с неизвестным результатом."
                                else "Настройка изменяется непосредственно в личном кабинете. В офлайн-режиме переключатель недоступен.",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                    }
                }
                if (s.receipts.isEmpty()) item { SectionCard { Text("Квитанции пока не найдены.") } }
                itemsIndexed(s.receipts, key = { _, r -> r.url }) { _, receipt ->
                    ReceiptRow(receipt, s.busyUrl != null, s.busyUrl == receipt.url, receipt.url in s.archivedUrls, vm::open, vm::share)
                }
            } }
        }
    }

    viewerFile?.let { file -> PdfViewerDialog(file = file, onClose = { viewerFile = null }) }
}

@Composable
private fun ReceiptRow(receipt: Receipt, anyBusy: Boolean, busy: Boolean, archived: Boolean, open: (Receipt) -> Unit, share: (Receipt) -> Unit) = SectionCard {
    Row(verticalAlignment = Alignment.CenterVertically) {
        Icon(Icons.Outlined.PictureAsPdf, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
        Spacer(Modifier.width(12.dp))
        Column(Modifier.weight(1f)) {
            Text(receipt.monthLabel, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold)
            Text(if (archived) "PDF · защищённый локальный архив" else "PDF · доступна онлайн", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
        if (busy) CircularProgressIndicator(Modifier.size(24.dp), strokeWidth = 2.dp)
    }
    FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
        Button(onClick = { open(receipt) }, enabled = !anyBusy) {
            Icon(Icons.Outlined.Visibility, contentDescription = null)
            Spacer(Modifier.width(6.dp))
            Text("Открыть")
        }
        OutlinedButton(onClick = { share(receipt) }, enabled = !anyBusy) {
            Icon(Icons.Outlined.Share, contentDescription = null)
            Spacer(Modifier.width(6.dp))
            Text("Поделиться")
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun PdfViewerDialog(file: File, onClose: () -> Unit) {
    androidx.compose.ui.window.Dialog(
        onDismissRequest = onClose,
        properties = androidx.compose.ui.window.DialogProperties(usePlatformDefaultWidth = false),
    ) {
        Surface(Modifier.fillMaxSize(), color = MaterialTheme.colorScheme.background) {
            Scaffold(
                topBar = {
                    TopAppBar(
                        title = {
                            Column {
                                Text("Квитанция")
                                Text(
                                    "Разведите пальцы или коснитесь дважды",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                )
                            }
                        },
                        navigationIcon = {
                            IconButton(onClick = onClose) {
                                Icon(Icons.Outlined.Close, "Закрыть")
                            }
                        },
                    )
                },
            ) { padding ->
                val pageCount by produceState<Int?>(initialValue = null, file) { value = readPageCount(file) }
                when (val count = pageCount) {
                    null -> Box(Modifier.fillMaxSize().padding(padding), contentAlignment = Alignment.Center) { CircularProgressIndicator() }
                    0 -> Box(Modifier.fillMaxSize().padding(padding), contentAlignment = Alignment.Center) { Text("Не удалось открыть PDF") }
                    else -> LazyColumn(
                        modifier = Modifier.fillMaxSize().padding(padding),
                        contentPadding = PaddingValues(10.dp),
                        verticalArrangement = Arrangement.spacedBy(10.dp),
                    ) {
                        items(count) { index -> PdfPage(file, index) }
                    }
                }
            }
        }
    }
}

@Composable
private fun PdfPage(file: File, index: Int) {
    val bitmap by produceState<Bitmap?>(initialValue = null, file, index) { value = renderPage(file, index) }
    Surface(shape = RoundedCornerShape(8.dp), tonalElevation = 2.dp) {
        val page = bitmap
        if (page == null) {
            Box(Modifier.fillMaxWidth().height(300.dp), contentAlignment = Alignment.Center) {
                CircularProgressIndicator()
            }
        } else {
            ZoomablePdfPage(page = page, pageNumber = index + 1)
        }
    }
}

@Composable
private fun ZoomablePdfPage(page: Bitmap, pageNumber: Int) {
    var scale by remember(page) { mutableFloatStateOf(MIN_PDF_ZOOM) }
    var offset by remember(page) { mutableStateOf(Offset.Zero) }
    var viewportSize by remember(page) { mutableStateOf(IntSize.Zero) }

    val transformState = rememberTransformableState { zoomChange, panChange, _ ->
        val previousScale = scale
        val targetScale = (previousScale * zoomChange).coerceIn(MIN_PDF_ZOOM, MAX_PDF_ZOOM)
        val scaledOffset = if (previousScale > 0f) offset * (targetScale / previousScale) else offset
        scale = targetScale
        offset = clampPdfOffset(
            candidate = scaledOffset + panChange,
            scale = targetScale,
            viewportSize = viewportSize,
        )
    }

    Box(
        modifier = Modifier
            .fillMaxWidth()
            .aspectRatio(page.width.toFloat() / page.height.toFloat())
            .clipToBounds()
            .onSizeChanged { size ->
                viewportSize = size
                offset = clampPdfOffset(offset, scale, size)
            }
            .transformable(
                state = transformState,
                canPan = { scale > MIN_PDF_ZOOM + 0.01f },
            )
            .pointerInput(page) {
                detectTapGestures(
                    onDoubleTap = { tapPosition ->
                        if (scale > MIN_PDF_ZOOM + 0.01f) {
                            scale = MIN_PDF_ZOOM
                            offset = Offset.Zero
                        } else {
                            scale = DOUBLE_TAP_PDF_ZOOM
                            val center = Offset(viewportSize.width / 2f, viewportSize.height / 2f)
                            offset = clampPdfOffset(
                                candidate = (center - tapPosition) * (DOUBLE_TAP_PDF_ZOOM - 1f),
                                scale = DOUBLE_TAP_PDF_ZOOM,
                                viewportSize = viewportSize,
                            )
                        }
                    },
                )
            },
    ) {
        Image(
            bitmap = page.asImageBitmap(),
            contentDescription = "Страница $pageNumber квитанции",
            modifier = Modifier
                .fillMaxSize()
                .graphicsLayer {
                    scaleX = scale
                    scaleY = scale
                    translationX = offset.x
                    translationY = offset.y
                },
            contentScale = ContentScale.Fit,
        )

        if (scale > MIN_PDF_ZOOM + 0.01f) {
            Surface(
                modifier = Modifier.align(Alignment.BottomEnd).padding(10.dp),
                shape = RoundedCornerShape(14.dp),
                color = MaterialTheme.colorScheme.surface.copy(alpha = 0.9f),
                tonalElevation = 2.dp,
            ) {
                Text(
                    text = "${(scale * 100).roundToInt()}%",
                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
                    style = MaterialTheme.typography.labelMedium,
                    fontWeight = FontWeight.SemiBold,
                )
            }
        }
    }
}

private fun clampPdfOffset(candidate: Offset, scale: Float, viewportSize: IntSize): Offset {
    if (scale <= MIN_PDF_ZOOM || viewportSize == IntSize.Zero) return Offset.Zero
    val maxX = viewportSize.width * (scale - MIN_PDF_ZOOM) / 2f
    val maxY = viewportSize.height * (scale - MIN_PDF_ZOOM) / 2f
    return Offset(
        x = candidate.x.coerceIn(-maxX, maxX),
        y = candidate.y.coerceIn(-maxY, maxY),
    )
}

private suspend fun readPageCount(file: File): Int = withContext(Dispatchers.IO) {
    runCatching {
        ParcelFileDescriptor.open(file, ParcelFileDescriptor.MODE_READ_ONLY).use { fd -> PdfRenderer(fd).use { it.pageCount } }
    }.getOrDefault(0)
}

private suspend fun renderPage(file: File, index: Int): Bitmap? = withContext(Dispatchers.IO) {
    runCatching {
        ParcelFileDescriptor.open(file, ParcelFileDescriptor.MODE_READ_ONLY).use { fd ->
            PdfRenderer(fd).use { renderer ->
                renderer.openPage(index).use { page ->
                    val sourcePixels = page.width.toLong() * page.height.toLong()
                    val scaled = kotlin.math.min(
                        2f,
                        kotlin.math.sqrt(MAX_RENDERED_PDF_PIXELS.toDouble() / sourcePixels.coerceAtLeast(1L)).toFloat(),
                    )
                    val width = (page.width * scaled).toInt().coerceAtLeast(1)
                    val height = (page.height * scaled).toInt().coerceAtLeast(1)
                    val bitmap = Bitmap.createBitmap(width, height, Bitmap.Config.ARGB_8888)
                    bitmap.eraseColor(android.graphics.Color.WHITE)
                    page.render(bitmap, null, null, PdfRenderer.Page.RENDER_MODE_FOR_DISPLAY)
                    bitmap
                }
            }
        }
    }.getOrNull()
}

@Composable
private fun ErrorPane(message: String, retry: () -> Unit, modifier: Modifier = Modifier) = Box(modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
    Column(Modifier.padding(28.dp), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(12.dp)) {
        Icon(Icons.Outlined.CloudOff, contentDescription = null, modifier = Modifier.size(44.dp), tint = MaterialTheme.colorScheme.primary)
        Text(message)
        Button(onClick = retry) { Text("Повторить") }
    }
}
