package app.gaslk.feature.auth

import android.annotation.SuppressLint
import android.content.Intent
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.net.Uri
import android.util.Base64
import android.webkit.CookieManager
import android.webkit.WebResourceError
import android.webkit.WebResourceRequest
import android.webkit.WebSettings
import android.webkit.WebView
import android.webkit.WebViewClient
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.ArrowBack
import androidx.compose.material.icons.outlined.OpenInBrowser
import androidx.compose.material.icons.outlined.Refresh
import androidx.compose.material.icons.outlined.Speed
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.compose.ui.platform.LocalContext

@Composable
fun GuestReadingsScreen(onBack: () -> Unit) {
    val context = LocalContext.current
    var webView by remember { mutableStateOf<WebView?>(null) }
    var loading by remember { mutableStateOf(true) }
    var loadError by remember { mutableStateOf<String?>(null) }

    fun openInBrowser() {
        runCatching {
            context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(OFFICIAL_GUEST_READINGS_URL)))
        }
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

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(Color(0xFFF3FAFF)),
    ) {
        GuestReadingsHero(
            onBack = {
                val active = webView
                if (active?.canGoBack() == true) active.goBack() else onBack()
            },
            modifier = Modifier
                .fillMaxWidth()
                .statusBarsPadding()
                .height(324.dp),
        )

        Surface(
            modifier = Modifier
                .fillMaxSize()
                .padding(top = 272.dp)
                .navigationBarsPadding(),
            shape = RoundedCornerShape(
                topStart = 30.dp,
                topEnd = 30.dp,
                bottomEnd = 0.dp,
                bottomStart = 0.dp,
            ),
            color = Color.White,
            tonalElevation = 0.dp,
            shadowElevation = 12.dp,
        ) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(top = 10.dp),
            ) {
                OfficialFormWebView(
                    onWebViewReady = { webView = it },
                    onLoadingChanged = { loading = it },
                    onMainFrameError = { loadError = it },
                )

                if (loading) {
                    LinearProgressIndicator(
                        modifier = Modifier
                            .align(Alignment.TopCenter)
                            .fillMaxWidth()
                            .padding(horizontal = 26.dp),
                        color = Color(0xFF118EE5),
                        trackColor = Color(0xFFDDEEFF),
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

@Composable
private fun GuestReadingsHero(
    onBack: () -> Unit,
    modifier: Modifier = Modifier,
) {
    Box(
        modifier = modifier.background(
            Brush.verticalGradient(
                listOf(
                    Color(0xFF08376D),
                    Color(0xFF075395),
                    Color(0xFF0B71BF),
                ),
            ),
        ),
    ) {
        Canvas(Modifier.matchParentSize()) {
            val first = Path().apply {
                moveTo(0f, size.height * 0.64f)
                cubicTo(
                    size.width * 0.22f,
                    size.height * 0.78f,
                    size.width * 0.42f,
                    size.height * 0.44f,
                    size.width * 0.66f,
                    size.height * 0.58f,
                )
                cubicTo(
                    size.width * 0.80f,
                    size.height * 0.66f,
                    size.width * 0.88f,
                    size.height * 0.42f,
                    size.width,
                    size.height * 0.36f,
                )
                lineTo(size.width, size.height)
                lineTo(0f, size.height)
                close()
            }
            drawPath(first, color = Color(0xFF1499EE).copy(alpha = 0.38f))

            val second = Path().apply {
                moveTo(0f, size.height * 0.76f)
                cubicTo(
                    size.width * 0.25f,
                    size.height * 0.55f,
                    size.width * 0.48f,
                    size.height * 0.82f,
                    size.width * 0.70f,
                    size.height * 0.66f,
                )
                cubicTo(
                    size.width * 0.84f,
                    size.height * 0.56f,
                    size.width * 0.92f,
                    size.height * 0.62f,
                    size.width,
                    size.height * 0.54f,
                )
                lineTo(size.width, size.height)
                lineTo(0f, size.height)
                close()
            }
            drawPath(second, color = Color(0xFF56B8F3).copy(alpha = 0.24f))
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
                .padding(top = 44.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            GuestReadingsFlame(modifier = Modifier.size(104.dp))
            Spacer(Modifier.height(6.dp))
            Text(
                "ЧЕРНОМОРНЕФТЕГАЗ",
                style = MaterialTheme.typography.titleLarge,
                fontWeight = FontWeight.ExtraBold,
                color = Color.White,
            )
            Spacer(Modifier.height(6.dp))
            Text(
                "ПЕРЕДАТЬ ПОКАЗАНИЯ",
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.SemiBold,
                color = Color(0xFFD5EEFF),
            )
        }
    }
}

@Composable
private fun GuestReadingsFlame(modifier: Modifier = Modifier) {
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
            colorFilter = ColorFilter.tint(Color.White),
        )
    }
}

@SuppressLint("SetJavaScriptEnabled")
@Composable
private fun OfficialFormWebView(
    onWebViewReady: (WebView) -> Unit,
    onLoadingChanged: (Boolean) -> Unit,
    onMainFrameError: (String) -> Unit,
) {
    AndroidView(
        modifier = Modifier.fillMaxSize(),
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
                    override fun shouldOverrideUrlLoading(
                        view: WebView,
                        request: WebResourceRequest,
                    ): Boolean = !GuestReadingsNavigationPolicy.isAllowed(request.url.toString())

                    override fun onPageStarted(view: WebView, url: String?, favicon: Bitmap?) {
                        onLoadingChanged(true)
                    }

                    override fun onPageFinished(view: WebView, url: String?) {
                        view.evaluateJavascript(GUEST_READINGS_STYLE_SCRIPT) {
                            view.post { view.scrollTo(0, 0) }
                            onLoadingChanged(false)
                        }
                    }

                    override fun onReceivedError(
                        view: WebView,
                        request: WebResourceRequest,
                        error: WebResourceError,
                    ) {
                        if (request.isForMainFrame) {
                            onLoadingChanged(false)
                            onMainFrameError(
                                "Не удалось открыть официальный сервис. Проверьте подключение и повторите попытку.",
                            )
                        }
                    }
                }
                onWebViewReady(this)
                loadUrl(OFFICIAL_GUEST_READINGS_URL)
            }
        },
    )
}

private val GUEST_READINGS_STYLE_SCRIPT = """
(function () {
    try {
        var doc = document;
        if (!doc.getElementById('gaslk-native-theme')) {
            var style = doc.createElement('style');
            style.id = 'gaslk-native-theme';
            style.textContent = [
                'html,body{margin:0!important;padding:0!important;background:#fff!important;color:#0b2747!important;min-height:100%!important;overflow-x:hidden!important;font-family:system-ui,-apple-system,BlinkMacSystemFont,"Roboto",sans-serif!important;}',
                'body{padding:8px 10px 28px!important;}',
                '*,*:before,*:after{box-sizing:border-box!important;}',
                'form.gaslk-form-card{width:auto!important;max-width:none!important;margin:0 4px 28px!important;padding:8px 8px 28px!important;background:#fff!important;border:0!important;border-radius:26px!important;box-shadow:none!important;}',
                'select,input,textarea,button{font-family:inherit!important;}',
                'select,input[type="text"],input[type="number"],input[type="tel"],input[type="email"],textarea{min-height:56px!important;border:1.5px solid #bfd7ea!important;border-radius:16px!important;background:#f5faff!important;color:#0b2747!important;font-size:16px!important;padding:0 16px!important;outline:none!important;box-shadow:none!important;}',
                'textarea{padding-top:12px!important;padding-bottom:12px!important;}',
                'select:focus,input[type="text"]:focus,input[type="number"]:focus,input[type="tel"]:focus,input[type="email"]:focus,textarea:focus{border-color:#138ee3!important;box-shadow:0 0 0 2px rgba(19,142,227,.12)!important;}',
                '.select2-container{width:100%!important;}',
                '.select2-container .select2-selection--single{height:56px!important;border:1.5px solid #bfd7ea!important;border-radius:16px!important;background:#f5faff!important;}',
                '.select2-container .select2-selection--single .select2-selection__rendered{line-height:54px!important;padding-left:16px!important;color:#34506f!important;font-size:16px!important;}',
                '.select2-container .select2-selection--single .select2-selection__arrow{height:54px!important;right:10px!important;}',
                'input[type="checkbox"]{width:25px!important;height:25px!important;accent-color:#118ee5!important;vertical-align:middle!important;}',
                'button,input[type="submit"],input[type="button"],.btn,.button{min-height:56px!important;border:0!important;border-radius:18px!important;background:linear-gradient(90deg,#06447d 0%,#108fe7 100%)!important;color:#fff!important;font-size:16px!important;font-weight:700!important;padding:0 20px!important;box-shadow:0 8px 20px rgba(8,93,163,.20)!important;}',
                'button:disabled,input[type="submit"]:disabled,.btn:disabled{opacity:.46!important;box-shadow:none!important;}',
                'label{color:#173a5e!important;}',
                'img[alt*="ЧЕРНОМОРНЕФТЕГАЗ"],img[alt*="Черноморнефтегаз"]{display:none!important;}'
            ].join('');
            (doc.head || doc.documentElement).appendChild(style);
        }

        function refine() {
            var headings = doc.querySelectorAll('h1,h2');
            Array.prototype.forEach.call(headings, function (el) {
                var text = (el.textContent || '').replace(/\\s+/g, ' ').trim().toLowerCase();
                if (text === 'передать показания') {
                    el.style.setProperty('display', 'none', 'important');
                    el.style.setProperty('margin', '0', 'important');
                }
            });

            var images = doc.querySelectorAll('img');
            Array.prototype.forEach.call(images, function (el) {
                var alt = (el.getAttribute('alt') || '').toLowerCase();
                if (alt.indexOf('черноморнефтегаз') !== -1) {
                    el.style.setProperty('display', 'none', 'important');
                }
            });

            var branch = null;
            var candidates = doc.querySelectorAll('select,input');
            Array.prototype.some.call(candidates, function (el) {
                var hint = ((el.getAttribute('placeholder') || '') + ' ' + (el.getAttribute('aria-label') || '') + ' ' + (el.value || '')).toLowerCase();
                if (hint.indexOf('филиал') !== -1) {
                    branch = el;
                    return true;
                }
                return false;
            });
            if (!branch && candidates.length) branch = candidates[0];

            var form = branch ? branch.closest('form') : doc.querySelector('form');
            if (form) form.classList.add('gaslk-form-card');
        }

        refine();
        if (!window.__gaslkNativeObserver) {
            window.__gaslkNativeObserver = new MutationObserver(function () { refine(); });
            window.__gaslkNativeObserver.observe(doc.body, { childList: true, subtree: true });
        }
        true;
    } catch (e) {
        false;
    }
})();
""".trimIndent()

@Composable
private fun GuestFormError(
    message: String,
    onRetry: () -> Unit,
    onOpenInBrowser: () -> Unit,
) {
    Surface(
        modifier = Modifier.fillMaxSize(),
        color = MaterialTheme.colorScheme.surface,
    ) {
        Column(
            modifier = Modifier.padding(22.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.Center,
        ) {
            Surface(
                shape = RoundedCornerShape(22.dp),
                color = MaterialTheme.colorScheme.errorContainer,
            ) {
                Icon(
                    Icons.Outlined.Speed,
                    contentDescription = null,
                    modifier = Modifier.padding(16.dp).size(42.dp),
                    tint = MaterialTheme.colorScheme.onErrorContainer,
                )
            }
            Spacer(Modifier.height(14.dp))
            Text(
                "Форма временно недоступна",
                style = MaterialTheme.typography.titleLarge,
                fontWeight = FontWeight.SemiBold,
            )
            Spacer(Modifier.height(8.dp))
            Text(
                message,
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            Spacer(Modifier.height(20.dp))
            Button(onClick = onRetry, shape = RoundedCornerShape(18.dp)) {
                Icon(Icons.Outlined.Refresh, contentDescription = null)
                Spacer(Modifier.size(8.dp))
                Text("Повторить")
            }
            TextButton(onClick = onOpenInBrowser) {
                Icon(Icons.Outlined.OpenInBrowser, contentDescription = null)
                Spacer(Modifier.size(8.dp))
                Text("Открыть официальный сайт")
            }
        }
    }
}
