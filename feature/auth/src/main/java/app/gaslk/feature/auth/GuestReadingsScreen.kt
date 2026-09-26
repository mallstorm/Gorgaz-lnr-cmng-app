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
import androidx.compose.ui.graphics.FilterQuality
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView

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

    fun back() {
        val active = webView
        if (active?.canGoBack() == true) active.goBack() else onBack()
    }

    BackHandler(onBack = ::back)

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
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(top = 10.dp),
            ) {
                OfficialGuestFormWebView(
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

@SuppressLint("SetJavaScriptEnabled")
@Composable
private fun OfficialGuestFormWebView(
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
                    loadWithOverviewMode = false
                    useWideViewPort = false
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
                        fun isolate(delayMs: Long) {
                            view.postDelayed({
                                if (!view.isAttachedToWindow) return@postDelayed
                                view.evaluateJavascript(GUEST_FORM_ISOLATION_SCRIPT, null)
                            }, delayMs)
                        }

                        isolate(0)
                        isolate(250)
                        isolate(800)
                        isolate(1600)
                        view.postDelayed({
                            if (view.isAttachedToWindow) onLoadingChanged(false)
                        }, 350)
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

private val GUEST_FORM_ISOLATION_SCRIPT = """
(function () {
    try {
        var doc = document;
        if (!doc.body) return false;

        if (!doc.getElementById('gaslk-form-theme')) {
            var style = doc.createElement('style');
            style.id = 'gaslk-form-theme';
            style.textContent = [
                'html,body{background:#fff!important;color:#0b2747!important;overflow-x:hidden!important;font-family:system-ui,-apple-system,BlinkMacSystemFont,"Roboto",sans-serif!important;}',
                'body{margin:0!important;padding:0 12px 28px!important;}',
                '*,*:before,*:after{box-sizing:border-box!important;}',
                'select,input,textarea,button{font-family:inherit!important;}',
                'select,input[type="text"],input[type="number"],input[type="tel"],input[type="email"],textarea{min-height:56px!important;border:1.5px solid #bfd7ea!important;border-radius:16px!important;background:#f5faff!important;color:#0b2747!important;font-size:16px!important;padding:0 16px!important;outline:none!important;box-shadow:none!important;}',
                'select:focus,input[type="text"]:focus,input[type="number"]:focus,input[type="tel"]:focus,input[type="email"]:focus,textarea:focus{border-color:#138ee3!important;box-shadow:0 0 0 2px rgba(19,142,227,.12)!important;}',
                '.select2-container{width:100%!important;}',
                '.select2-container .select2-selection--single{height:56px!important;border:1.5px solid #bfd7ea!important;border-radius:16px!important;background:#f5faff!important;}',
                '.select2-container .select2-selection--single .select2-selection__rendered{line-height:54px!important;padding-left:16px!important;color:#355b7c!important;font-size:16px!important;}',
                '.select2-container .select2-selection--single .select2-selection__arrow{height:54px!important;right:10px!important;}',
                'input[type="checkbox"]{width:25px!important;height:25px!important;accent-color:#118ee5!important;vertical-align:middle!important;}',
                'button,input[type="submit"],input[type="button"],.btn,.button{min-height:56px!important;border:0!important;border-radius:18px!important;background:linear-gradient(90deg,#06447d 0%,#108fe7 100%)!important;color:#fff!important;font-size:16px!important;font-weight:700!important;padding:0 20px!important;box-shadow:0 8px 20px rgba(8,93,163,.18)!important;}',
                'button:disabled,input[type="submit"]:disabled,.btn:disabled{opacity:.46!important;box-shadow:none!important;}',
                'label{color:#173a5e!important;}'
            ].join('');
            (doc.head || doc.documentElement).appendChild(style);
        }

        function textOf(el) {
            return ((el && el.textContent) || '').replace(/\s+/g, ' ').trim().toLowerCase();
        }

        function hideBrandNode(el) {
            if (!el) return;
            el.style.setProperty('display', 'none', 'important');
            var parent = el.parentElement;
            var depth = 0;
            while (parent && parent !== doc.body && depth < 3) {
                var controls = parent.querySelectorAll('select,input,textarea,button').length;
                var text = textOf(parent);
                if (controls === 0 && (
                    text === '' ||
                    text === 'черноморнефтегаз' ||
                    text === 'передать показания' ||
                    text === 'черноморнефтегаз передать показания'
                )) {
                    parent.style.setProperty('display', 'none', 'important');
                    parent = parent.parentElement;
                    depth++;
                } else {
                    break;
                }
            }
        }

        Array.prototype.forEach.call(doc.querySelectorAll('img'), function (img) {
            var alt = (img.getAttribute('alt') || '').toLowerCase();
            if (alt.indexOf('черноморнефтегаз') !== -1) hideBrandNode(img);
        });

        Array.prototype.forEach.call(doc.querySelectorAll('h1,h2,h3'), function (el) {
            var t = textOf(el);
            if (t === 'передать показания' || t === 'черноморнефтегаз') hideBrandNode(el);
        });

        var controls = Array.prototype.slice.call(doc.querySelectorAll('select,input'));
        var branch = controls.find(function (el) {
            var hint = [
                el.getAttribute('placeholder') || '',
                el.getAttribute('aria-label') || '',
                el.getAttribute('title') || '',
                el.value || ''
            ].join(' ').toLowerCase();

            if (hint.indexOf('филиал') !== -1) return true;

            if (el.tagName === 'SELECT') {
                return Array.prototype.some.call(el.options || [], function (option) {
                    var t = (option.textContent || '').toLowerCase();
                    return t.indexOf('луганскгаз') !== -1 ||
                           t.indexOf('херсонгаз') !== -1 ||
                           t.indexOf('запорожгаз') !== -1 ||
                           t.indexOf('донбассгаз') !== -1;
                });
            }
            return false;
        });

        if (!branch) return false;

        var target = branch.closest('form');
        if (!target) {
            target = branch.parentElement;
            while (target && target !== doc.body) {
                var enoughControls = target.querySelectorAll('select,input,textarea').length >= 3;
                var hasSubmit = Array.prototype.some.call(
                    target.querySelectorAll('button,input[type="submit"],input[type="button"]'),
                    function (el) {
                        var t = textOf(el) + ' ' + (el.value || '').toLowerCase();
                        return t.indexOf('передать') !== -1;
                    }
                );
                if (enoughControls && hasSubmit) break;
                target = target.parentElement;
            }
        }

        if (target && target !== doc.body) {
            target.style.setProperty('width', '100%', 'important');
            target.style.setProperty('max-width', 'none', 'important');
            target.style.setProperty('margin-left', '0', 'important');
            target.style.setProperty('margin-right', '0', 'important');
            target.style.setProperty('padding-left', '0', 'important');
            target.style.setProperty('padding-right', '0', 'important');
        }

        var top = branch.getBoundingClientRect().top + window.pageYOffset;
        window.scrollTo({ top: Math.max(0, top - 10), left: 0, behavior: 'auto' });
        return true;
    } catch (e) {
        return false;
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
        color = Color.White,
    ) {
        Column(
            modifier = Modifier.padding(24.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.Center,
        ) {
            Icon(
                Icons.Outlined.Speed,
                contentDescription = null,
                modifier = Modifier.size(52.dp),
                tint = MaterialTheme.colorScheme.error,
            )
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
            Button(
                onClick = onRetry,
                shape = RoundedCornerShape(18.dp),
            ) {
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
