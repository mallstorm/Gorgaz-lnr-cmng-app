package app.gaslk.feature.auth

import android.annotation.SuppressLint
import android.content.Intent
import android.graphics.Bitmap
import android.net.Uri
import android.webkit.CookieManager
import android.webkit.WebResourceError
import android.webkit.WebResourceRequest
import android.webkit.WebSettings
import android.webkit.WebView
import android.webkit.WebViewClient
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView

private val GuestInk = Color(0xFF09132E)
private val GuestMuted = Color(0xFF53617D)
private val GuestBlue = Color(0xFF0869F4)
private val GuestScreenBlue = Color(0xFFEAF5FF)

@Composable
internal fun GuestReadingsScreen(onBack: () -> Unit) {
    val context = LocalContext.current
    var webView by remember { mutableStateOf<WebView?>(null) }
    var loading by remember { mutableStateOf(true) }
    var loadError by remember { mutableStateOf<String?>(null) }

    fun openInBrowser() {
        runCatching { context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(OFFICIAL_GUEST_READINGS_URL))) }
    }

    BackHandler {
        val active = webView
        if (active?.canGoBack() == true) active.goBack() else onBack()
    }

    DisposableEffect(Unit) {
        onDispose {
            webView?.apply {
                stopLoading()
                loadUrl("about:blank")
                clearHistory()
                removeAllViews()
                destroy()
            }
            webView = null
        }
    }

    Box(Modifier.fillMaxSize().background(GuestScreenBlue)) {
        GuestBackground()
        ForegroundPipeDecoration(Modifier.align(Alignment.BottomCenter))
        Column(Modifier.fillMaxSize().statusBarsPadding().navigationBarsPadding()) {
            GuestHeroHeader(
                onBack = {
                    val active = webView
                    if (active?.canGoBack() == true) active.goBack() else onBack()
                },
                modifier = Modifier.fillMaxWidth().height(230.dp),
            )
            Surface(
                modifier = Modifier
                    .fillMaxWidth()
                    .weight(1f)
                    .padding(horizontal = 12.dp, vertical = 8.dp)
                    .shadow(16.dp, RoundedCornerShape(30.dp), clip = false),
                shape = RoundedCornerShape(30.dp),
                color = Color.White,
            ) {
                Box(Modifier.fillMaxSize()) {
                    OfficialFormWebView(
                        modifier = Modifier.fillMaxSize().clip(RoundedCornerShape(30.dp)),
                        onWebViewReady = { webView = it },
                        onLoadingChanged = { loading = it },
                        onMainFrameError = { loadError = it },
                    )
                    if (loading) {
                        LinearProgressIndicator(
                            modifier = Modifier.align(Alignment.TopCenter).fillMaxWidth(),
                            color = GuestBlue,
                        )
                    }
                    loadError?.let { message ->
                        GuestFormError(
                            message = message,
                            onRetry = {
                                loadError = null
                                loading = true
                                webView?.loadUrl(OFFICIAL_GUEST_READINGS_URL)
                            },
                            onOpenInBrowser = ::openInBrowser,
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun GuestBackground() {
    Box(Modifier.fillMaxSize()) {
        Image(
            painter = painterResource(R.drawable.gas_service_hero_v2),
            contentDescription = null,
            modifier = Modifier
                .align(Alignment.TopCenter)
                .fillMaxWidth()
                .height(310.dp),
            contentScale = ContentScale.Crop,
            alignment = Alignment.TopCenter,
        )
        Box(
            Modifier.fillMaxSize().background(
                Brush.verticalGradient(
                    0.0f to Color.White.copy(alpha = .34f),
                    .28f to GuestScreenBlue.copy(alpha = .55f),
                    1.0f to GuestScreenBlue.copy(alpha = .92f),
                ),
            ),
        )
    }
}

@Composable
private fun GuestHeroHeader(onBack: () -> Unit, modifier: Modifier = Modifier) {
    Column(modifier = modifier.padding(horizontal = 16.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            IconButton(onClick = onBack) {
                Icon(Icons.Outlined.ArrowBack, "Назад", tint = GuestInk, modifier = Modifier.size(30.dp))
            }
            Spacer(Modifier.width(8.dp))
            Column {
                Text("Передать показания", color = GuestInk, fontSize = 28.sp, lineHeight = 32.sp, fontWeight = FontWeight.Bold)
                Text("Без входа в личный кабинет", color = GuestMuted, style = MaterialTheme.typography.bodyLarge)
            }
        }
        Spacer(Modifier.weight(1f))
        Row(
            modifier = Modifier
                .padding(start = 10.dp, bottom = 18.dp)
                .clip(RoundedCornerShape(50))
                .background(Color.White.copy(alpha = .94f))
                .padding(horizontal = 16.dp, vertical = 11.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(9.dp),
        ) {
            Icon(Icons.Outlined.Info, null, tint = GuestBlue, modifier = Modifier.size(21.dp))
            Text("Официальная гостевая форма ЧМНГ", color = GuestInk, fontWeight = FontWeight.Medium, style = MaterialTheme.typography.bodyMedium)
        }
    }
}

@SuppressLint("SetJavaScriptEnabled")
@Composable
private fun OfficialFormWebView(
    modifier: Modifier = Modifier,
    onWebViewReady: (WebView) -> Unit,
    onLoadingChanged: (Boolean) -> Unit,
    onMainFrameError: (String) -> Unit,
) {
    AndroidView(
        modifier = modifier,
        factory = { context ->
            WebView(context).apply {
                setBackgroundColor(android.graphics.Color.WHITE)
                settings.apply {
                    javaScriptEnabled = true
                    domStorageEnabled = true
                    allowFileAccess = false
                    allowContentAccess = false
                    mixedContentMode = WebSettings.MIXED_CONTENT_NEVER_ALLOW
                    javaScriptCanOpenWindowsAutomatically = false
                    setSupportMultipleWindows(false)
                    mediaPlaybackRequiresUserGesture = true
                    safeBrowsingEnabled = true
                }
                val cookieManager = CookieManager.getInstance()
                cookieManager.setAcceptCookie(true)
                cookieManager.setAcceptThirdPartyCookies(this, false)
                setDownloadListener { _, _, _, _, _ -> Unit }
                webViewClient = object : WebViewClient() {
                    override fun shouldOverrideUrlLoading(view: WebView, request: WebResourceRequest): Boolean =
                        !GuestReadingsNavigationPolicy.isAllowed(request.url.toString())

                    override fun onPageStarted(view: WebView, url: String?, favicon: Bitmap?) {
                        onLoadingChanged(true)
                    }

                    override fun onPageFinished(view: WebView, url: String?) {
                        view.post { view.scrollTo(0, 0) }
                        onLoadingChanged(false)
                    }

                    override fun onReceivedError(view: WebView, request: WebResourceRequest, error: WebResourceError) {
                        if (request.isForMainFrame) {
                            onLoadingChanged(false)
                            onMainFrameError("Не удалось открыть официальный сервис. Проверьте подключение и повторите попытку.")
                        }
                    }
                }
                onWebViewReady(this)
                loadUrl(OFFICIAL_GUEST_READINGS_URL)
            }
        },
    )
}

@Composable
private fun GuestFormError(message: String, onRetry: () -> Unit, onOpenInBrowser: () -> Unit) {
    Surface(modifier = Modifier.fillMaxSize(), color = Color.White) {
        Column(
            modifier = Modifier.padding(24.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.Center,
        ) {
            Surface(shape = RoundedCornerShape(24.dp), color = Color(0xFFFFF0DE)) {
                Icon(Icons.Outlined.Speed, null, Modifier.padding(16.dp).size(42.dp), tint = Color(0xFFFF7900))
            }
            Spacer(Modifier.height(16.dp))
            Text("Форма временно недоступна", color = GuestInk, style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.SemiBold)
            Spacer(Modifier.height(8.dp))
            Text(message, style = MaterialTheme.typography.bodyMedium, color = GuestMuted)
            Spacer(Modifier.height(20.dp))
            Button(onClick = onRetry, colors = ButtonDefaults.buttonColors(containerColor = GuestBlue)) {
                Icon(Icons.Outlined.Refresh, null)
                Spacer(Modifier.size(8.dp))
                Text("Повторить")
            }
            TextButton(onClick = onOpenInBrowser) {
                Icon(Icons.Outlined.OpenInBrowser, null, tint = GuestBlue)
                Spacer(Modifier.width(8.dp))
                Text("Открыть официальный сайт", color = GuestBlue)
            }
        }
    }
}
