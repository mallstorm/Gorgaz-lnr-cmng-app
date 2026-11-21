package app.gaslk.feature.payments

import android.annotation.SuppressLint
import android.content.ActivityNotFoundException
import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.net.Uri
import android.net.http.SslError
import android.webkit.CookieManager
import android.webkit.SslErrorHandler
import android.webkit.WebChromeClient
import android.webkit.WebResourceRequest
import android.webkit.WebSettings
import android.webkit.WebView
import android.webkit.WebViewClient
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.layout.*
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Close
import androidx.compose.material.icons.outlined.Lock
import androidx.compose.material.icons.outlined.WarningAmber
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import app.gaslk.core.security.MintsifryTrust

/** Classifies navigation inside the payment page. Pure and unit-tested. */
internal object PaymentNavigationPolicy {
    enum class Action { LOAD_IN_PAGE, RETURN_TO_APP, OPEN_EXTERNAL, BLOCK }

    private val returnHosts = listOf("chmng.ru")

    fun isReturnHost(host: String?): Boolean {
        val normalized = host?.lowercase()?.trimEnd('.') ?: return false
        return returnHosts.any { normalized == it || normalized.endsWith(".$it") }
    }

    /**
     * [leftMerchant] is true once the page has been on the bank/payment side. A payment page
     * hosted by the cabinet itself must not be closed by its own internal navigation.
     */
    fun classify(url: String, leftMerchant: Boolean = true): Action {
        val uri = runCatching { java.net.URI(url.trim()) }.getOrNull() ?: return Action.BLOCK
        return when (uri.scheme?.lowercase()) {
            "https" -> {
                val host = uri.host?.lowercase()?.trimEnd('.') ?: return Action.BLOCK
                if (leftMerchant && isReturnHost(host)) Action.RETURN_TO_APP else Action.LOAD_IN_PAGE
            }
            "http", "file", "content", "javascript", "data", "about", "blob" -> Action.BLOCK
            null -> Action.BLOCK
            // sbp://, bank100000000xxx://, intent://, tel:, mailto: — handed to the bank app / system.
            else -> Action.OPEN_EXTERNAL
        }
    }
}

/**
 * Full-screen payment page inside the app.
 *
 * Opening the bank page in Chrome failed with a certificate warning because Sber/SBP use the
 * national Russian Trusted Root CA. The WebView trusts that CA for .ru/.su/.рф hosts through the
 * app's network security config; [MintsifryTrust] is a second check for WebView builds that ignore
 * it. Bank-app links (SBP) leave the page through the system. Returning to chmng.ru or closing
 * the page ends the attempt and the balance is re-checked on the server.
 */
@Composable
internal fun PaymentWebViewDialog(url: String, onFinished: () -> Unit) {
    var title by remember { mutableStateOf("Защищённая оплата") }
    var host by remember { mutableStateOf(runCatching { Uri.parse(url).host }.getOrNull().orEmpty()) }
    var progress by remember { mutableIntStateOf(0) }
    var error by remember { mutableStateOf<String?>(null) }
    var webView by remember { mutableStateOf<WebView?>(null) }
    val finish by rememberUpdatedState(onFinished)

    Dialog(
        onDismissRequest = { finish() },
        properties = DialogProperties(usePlatformDefaultWidth = false, decorFitsSystemWindows = false, dismissOnClickOutside = false),
    ) {
        BackHandler {
            val active = webView
            if (active?.canGoBack() == true) active.goBack() else finish()
        }
        Surface(Modifier.fillMaxSize(), color = MaterialTheme.colorScheme.background) {
            Column(Modifier.fillMaxSize().systemBarsPadding().imePadding()) {
                Row(
                    Modifier.fillMaxWidth().padding(start = 4.dp, end = 12.dp, top = 4.dp, bottom = 4.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    IconButton(onClick = { finish() }) { Icon(Icons.Outlined.Close, "Закрыть оплату") }
                    Column(Modifier.weight(1f)) {
                        Text(title, fontWeight = FontWeight.SemiBold, maxLines = 1, overflow = TextOverflow.Ellipsis)
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Icon(Icons.Outlined.Lock, null, Modifier.size(13.dp), tint = MaterialTheme.colorScheme.primary)
                            Spacer(Modifier.width(4.dp))
                            Text(host, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 1, overflow = TextOverflow.Ellipsis)
                        }
                    }
                    TextButton(onClick = { finish() }) { Text("Готово") }
                }
                if (progress in 1..99) LinearProgressIndicator(progress = { progress / 100f }, modifier = Modifier.fillMaxWidth())
                else HorizontalDivider()

                Box(Modifier.weight(1f).fillMaxWidth()) {
                    AndroidView(
                        modifier = Modifier.fillMaxSize(),
                        factory = { context ->
                            createPaymentWebView(
                                context = context,
                                onTitle = { title = it.ifBlank { "Защищённая оплата" } },
                                onHost = { host = it },
                                onProgress = { progress = it },
                                onReturn = { finish() },
                                onError = { error = it },
                            ).also {
                                webView = it
                                it.loadUrl(url)
                            }
                        },
                        onRelease = { view ->
                            view.stopLoading()
                            view.destroy()
                        },
                    )
                    error?.let { message ->
                        Surface(Modifier.fillMaxSize(), color = MaterialTheme.colorScheme.background) {
                            Column(
                                Modifier.fillMaxSize().padding(28.dp),
                                verticalArrangement = Arrangement.spacedBy(12.dp, Alignment.CenterVertically),
                                horizontalAlignment = Alignment.CenterHorizontally,
                            ) {
                                Icon(Icons.Outlined.WarningAmber, null, Modifier.size(44.dp), tint = MaterialTheme.colorScheme.error)
                                Text(message)
                                Button(onClick = { error = null; webView?.reload() }) { Text("Повторить") }
                                TextButton(onClick = { finish() }) { Text("Закрыть") }
                            }
                        }
                    }
                }
            }
        }
    }
}

@SuppressLint("SetJavaScriptEnabled")
private fun createPaymentWebView(
    context: Context,
    onTitle: (String) -> Unit,
    onHost: (String) -> Unit,
    onProgress: (Int) -> Unit,
    onReturn: () -> Unit,
    onError: (String) -> Unit,
): WebView = WebView(context).also { web ->
    configurePaymentWebView(web, onTitle, onHost, onProgress, onReturn, onError)
}

@SuppressLint("SetJavaScriptEnabled")
private fun configurePaymentWebView(
    web: WebView,
    onTitle: (String) -> Unit,
    onHost: (String) -> Unit,
    onProgress: (Int) -> Unit,
    onReturn: () -> Unit,
    onError: (String) -> Unit,
) = with(web) {
    settings.apply {
        javaScriptEnabled = true // payment and 3-D Secure pages require scripts
        domStorageEnabled = true
        allowFileAccess = false
        allowContentAccess = false
        javaScriptCanOpenWindowsAutomatically = false
        setSupportMultipleWindows(false)
        mixedContentMode = WebSettings.MIXED_CONTENT_NEVER_ALLOW
        safeBrowsingEnabled = true
        loadWithOverviewMode = true
        useWideViewPort = true
        builtInZoomControls = true
        displayZoomControls = false
    }
    val cookies = CookieManager.getInstance()
    cookies.setAcceptCookie(true)
    // Bank 3-D Secure forms are frequently embedded from another domain.
    cookies.setAcceptThirdPartyCookies(web, true)
    webChromeClient = object : WebChromeClient() {
        override fun onProgressChanged(view: WebView, newProgress: Int) = onProgress(newProgress)
        override fun onReceivedTitle(view: WebView, title: String?) = onTitle(title.orEmpty())
    }
    webViewClient = object : WebViewClient() {
        private var leftMerchant = false

        override fun shouldOverrideUrlLoading(view: WebView, request: WebResourceRequest): Boolean {
            if (!request.isForMainFrame) return false
            val target = request.url.toString()
            return when (PaymentNavigationPolicy.classify(target, leftMerchant)) {
                PaymentNavigationPolicy.Action.LOAD_IN_PAGE -> false
                PaymentNavigationPolicy.Action.RETURN_TO_APP -> { onReturn(); true }
                PaymentNavigationPolicy.Action.OPEN_EXTERNAL -> {
                    when (val result = openExternal(view.context, request.url)) {
                        ExternalResult.Opened -> Unit
                        is ExternalResult.LoadInPage -> view.loadUrl(result.url)
                        ExternalResult.NotFound -> onError(
                            "Не найдено банковское приложение для этой ссылки. Выберите другой банк или оплатите картой.",
                        )
                    }
                    true
                }
                PaymentNavigationPolicy.Action.BLOCK -> true
            }
        }

        override fun onPageStarted(view: WebView, url: String?, favicon: Bitmap?) {
            val host = url?.let { Uri.parse(it).host } ?: return
            onHost(host)
            if (!PaymentNavigationPolicy.isReturnHost(host)) leftMerchant = true
        }

        override fun onReceivedSslError(view: WebView, handler: SslErrorHandler, error: SslError) {
            val host = runCatching { Uri.parse(error.url).host }.getOrNull()
            val leaf = MintsifryTrust.x509(error.certificate)
            val trusted = error.primaryError == SslError.SSL_UNTRUSTED &&
                leaf != null &&
                MintsifryTrust.isTrusted(view.context, listOf(leaf), host)
            if (trusted) {
                handler.proceed()
            } else {
                handler.cancel()
                onError("Платёжная страница не прошла проверку безопасности соединения. Оплата остановлена.")
            }
        }
    }
}

private sealed interface ExternalResult {
    data object Opened : ExternalResult
    data class LoadInPage(val url: String) : ExternalResult
    data object NotFound : ExternalResult
}

private fun openExternal(context: Context, uri: Uri): ExternalResult {
    val intent = if (uri.scheme.equals("intent", true)) {
        runCatching { Intent.parseUri(uri.toString(), Intent.URI_INTENT_SCHEME) }.getOrNull()?.apply {
            // A page must not be able to target arbitrary components of other apps.
            component = null
            selector = null
            addCategory(Intent.CATEGORY_BROWSABLE)
        }
    } else {
        Intent(Intent.ACTION_VIEW, uri).addCategory(Intent.CATEGORY_BROWSABLE)
    } ?: return ExternalResult.NotFound
    intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
    return try {
        context.startActivity(intent)
        ExternalResult.Opened
    } catch (_: ActivityNotFoundException) {
        // Bank pages provide a web fallback for users without the app: keep it inside the page.
        intent.getStringExtra("browser_fallback_url")
            ?.takeIf { PaymentNavigationPolicy.classify(it) == PaymentNavigationPolicy.Action.LOAD_IN_PAGE }
            ?.let { ExternalResult.LoadInPage(it) }
            ?: ExternalResult.NotFound
    } catch (_: SecurityException) {
        ExternalResult.NotFound
    }
}
