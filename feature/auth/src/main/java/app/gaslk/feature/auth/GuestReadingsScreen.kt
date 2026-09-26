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
import androidx.compose.ui.graphics.Color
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
            .background(Color(0xFFF3F8FB)),
    ) {
        Surface(
            modifier = Modifier
                .fillMaxSize()
                .statusBarsPadding()
                .navigationBarsPadding()
                .padding(horizontal = 8.dp, vertical = 6.dp),
            shape = RoundedCornerShape(28.dp),
            color = Color.White,
            tonalElevation = 0.dp,
            shadowElevation = 7.dp,
        ) {
            Box(Modifier.fillMaxSize()) {
                OfficialFormWebView(
                    onWebViewReady = { webView = it },
                    onLoadingChanged = { loading = it },
                    onMainFrameError = { loadError = it },
                )

                IconButton(
                    onClick = ::back,
                    modifier = Modifier
                        .align(Alignment.TopStart)
                        .padding(start = 8.dp, top = 6.dp)
                        .size(50.dp),
                ) {
                    Icon(
                        Icons.Outlined.ArrowBack,
                        contentDescription = "Назад",
                        modifier = Modifier.size(29.dp),
                        tint = Color(0xFF0B2747),
                    )
                }

                if (loading) {
                    LinearProgressIndicator(
                        modifier = Modifier
                            .align(Alignment.TopCenter)
                            .fillMaxWidth()
                            .padding(horizontal = 52.dp),
                        color = Color(0xFF1B6D98),
                        trackColor = Color.Transparent,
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
                        fun polish(delayMs: Long) {
                            view.postDelayed({
                                if (!view.isAttachedToWindow) return@postDelayed
                                view.evaluateJavascript(GUEST_READINGS_SAFE_POLISH_SCRIPT, null)
                            }, delayMs)
                        }

                        // The official page creates the selects dynamically. Re-run a bounded,
                        // idempotent polish pass without observing our own style mutations.
                        polish(0)
                        polish(350)
                        polish(900)
                        polish(1700)

                        view.postDelayed({
                            if (view.isAttachedToWindow) onLoadingChanged(false)
                        }, 300)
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

private val GUEST_READINGS_SAFE_POLISH_SCRIPT = """
(function () {
    try {
        var doc = document;
        if (!doc.body) return false;

        if (!doc.getElementById('gaslk-beta36-safe-polish')) {
            var style = doc.createElement('style');
            style.id = 'gaslk-beta36-safe-polish';
            style.textContent = [
                'html,body{background:#fff!important;overflow-x:hidden!important;}',
                '.gaslk-official-card{width:90%!important;max-width:90%!important;margin-left:auto!important;margin-right:auto!important;overflow:visible!important;box-sizing:border-box!important;}',
                '.gaslk-official-card select,.gaslk-official-card input,.gaslk-official-card textarea,.gaslk-official-card button{max-width:100%!important;box-sizing:border-box!important;}',
                '.gaslk-branch-anchor{position:relative!important;overflow:visible!important;z-index:50!important;}',
                '.gaslk-floating-branch-menu{position:fixed!important;z-index:2147483000!important;max-height:240px!important;overflow-y:auto!important;box-sizing:border-box!important;box-shadow:0 8px 18px rgba(0,0,0,.16)!important;}'
            ].join('');
            (doc.head || doc.documentElement).appendChild(style);
        }

        function norm(s) {
            return (s || '').replace(/\s+/g, ' ').trim().toLowerCase();
        }

        function isVisible(el) {
            if (!el || !el.getBoundingClientRect) return false;
            var r = el.getBoundingClientRect();
            var cs = window.getComputedStyle(el);
            return cs.display !== 'none' &&
                   cs.visibility !== 'hidden' &&
                   parseFloat(cs.opacity || '1') > 0 &&
                   r.width > 4 &&
                   r.height > 4;
        }

        function findBranch() {
            var selects = Array.prototype.slice.call(doc.querySelectorAll('select'));
            var byOptions = selects.find(function (el) {
                return Array.prototype.some.call(el.options || [], function (o) {
                    var t = norm(o.textContent);
                    return t.indexOf('луганскгаз') !== -1 ||
                           t.indexOf('херсонгаз') !== -1 ||
                           t.indexOf('запорожгаз') !== -1 ||
                           t.indexOf('донбассгаз') !== -1;
                });
            });
            if (byOptions) return byOptions;

            var all = Array.prototype.slice.call(doc.querySelectorAll('select,input'));
            return all.find(function (el) {
                var t = norm(
                    (el.getAttribute('placeholder') || '') + ' ' +
                    (el.getAttribute('aria-label') || '') + ' ' +
                    (el.getAttribute('title') || '') + ' ' +
                    (el.value || '')
                );
                return t.indexOf('филиал') !== -1;
            }) || null;
        }

        function findGrayCard(branch) {
            var node = branch ? branch.parentElement : null;
            var best = null;

            while (node && node !== doc.body) {
                var rect = node.getBoundingClientRect();
                if (rect.width > 180 && rect.width < window.innerWidth * 0.99) {
                    var cs = window.getComputedStyle(node);
                    var bg = cs.backgroundColor;
                    var radius = parseFloat(cs.borderRadius || '0');
                    var controls = node.querySelectorAll('select,input,textarea,button').length;

                    if (controls >= 2) best = node;

                    var grayish = false;
                    var m = bg && bg.match(/rgba?\((\d+),\s*(\d+),\s*(\d+)/i);
                    if (m) {
                        var rr = parseInt(m[1], 10);
                        var gg = parseInt(m[2], 10);
                        var bb = parseInt(m[3], 10);
                        var spread = Math.max(rr, gg, bb) - Math.min(rr, gg, bb);
                        grayish = rr > 190 && rr < 250 && gg > 190 && gg < 250 && bb > 190 && bb < 250 && spread < 18;
                    }

                    if (grayish && radius >= 8 && controls >= 2) return node;
                }
                node = node.parentElement;
            }
            return best;
        }

        function anchorFor(branch) {
            if (!branch) return null;
            var sibling = branch.nextElementSibling;
            if (sibling && sibling.classList && sibling.classList.contains('select2-container')) {
                return sibling;
            }
            return branch.parentElement || branch;
        }

        function findOpenMenu() {
            var preferred = Array.prototype.slice.call(doc.querySelectorAll(
                '.select2-dropdown,[role="listbox"],.dropdown-menu,.select-items,.choices__list--dropdown,.nice-select .list'
            )).filter(isVisible);
            if (preferred.length) return preferred[0];

            var nodes = Array.prototype.slice.call(doc.querySelectorAll('div,ul'));
            var candidates = nodes.filter(function (el) {
                if (!isVisible(el)) return false;
                if (el.querySelectorAll('input,select,textarea').length) return false;
                var t = norm(el.innerText);
                return t.indexOf('луганскгаз') !== -1 &&
                       t.indexOf('херсонгаз') !== -1 &&
                       t.indexOf('запорожгаз') !== -1;
            });

            if (!candidates.length) return null;

            candidates.sort(function (a, b) {
                var ar = a.getBoundingClientRect();
                var br = b.getBoundingClientRect();
                return (ar.width * ar.height) - (br.width * br.height);
            });
            return candidates[0];
        }

        function floatMenu(branch) {
            var menu = findOpenMenu();
            if (!menu || !branch) return;

            var anchor = anchorFor(branch);
            var rect = anchor.getBoundingClientRect();

            menu.classList.add('gaslk-floating-branch-menu');
            menu.style.left = rect.left + 'px';
            menu.style.top = rect.bottom + 'px';
            menu.style.width = rect.width + 'px';
            menu.style.maxWidth = rect.width + 'px';
            menu.style.margin = '0';
        }

        var branch = findBranch();
        if (!branch) return false;

        var card = findGrayCard(branch);
        if (card) {
            card.classList.add('gaslk-official-card');
        }

        var anchor = anchorFor(branch);
        if (anchor) {
            anchor.classList.add('gaslk-branch-anchor');
        }

        if (!branch.__gaslkOverlayBound) {
            branch.__gaslkOverlayBound = true;

            var trigger = anchor || branch;
            trigger.addEventListener('click', function () {
                window.setTimeout(function () { floatMenu(branch); }, 20);
                window.setTimeout(function () { floatMenu(branch); }, 100);
                window.setTimeout(function () { floatMenu(branch); }, 220);
            }, true);

            branch.addEventListener('change', function () {
                window.setTimeout(function () { floatMenu(branch); }, 20);
            }, true);
        }

        // The beta36 page had a separate native toolbar above the WebView. It is gone now,
        // so lift only a small amount; do not jump directly to the form and do not hide branding.
        if (!window.__gaslkLiftApplied) {
            window.__gaslkLiftApplied = true;
            window.requestAnimationFrame(function () {
                window.scrollTo(0, 18);
            });
        }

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
                    modifier = Modifier
                        .padding(16.dp)
                        .size(42.dp),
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
