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
                        fun applyPresentation(delayMs: Long) {
                            view.postDelayed({
                                if (!view.isAttachedToWindow) return@postDelayed
                                view.evaluateJavascript(GUEST_READINGS_PRESENTATION_SCRIPT, null)
                            }, delayMs)
                        }

                        applyPresentation(0)
                        applyPresentation(250)
                        applyPresentation(800)
                        applyPresentation(1600)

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

private val GUEST_READINGS_PRESENTATION_SCRIPT = """
(function () {
    try {
        var doc = document;
        if (!doc.body) return false;

        if (!doc.querySelector('meta[name="viewport"]')) {
            var viewport = doc.createElement('meta');
            viewport.name = 'viewport';
            viewport.content = 'width=device-width, initial-scale=1, maximum-scale=1';
            (doc.head || doc.documentElement).appendChild(viewport);
        }

        if (!doc.getElementById('gaslk-beta36-polish')) {
            var style = doc.createElement('style');
            style.id = 'gaslk-beta36-polish';
            style.textContent = [
                'html,body{margin:0!important;padding:0!important;background:#fff!important;overflow-x:hidden!important;}',
                'body{box-sizing:border-box!important;}',
                '*,*:before,*:after{box-sizing:border-box!important;}',
                '.gaslk-form-card{width:90%!important;max-width:90%!important;margin:12px auto 26px!important;padding:16px!important;background:#ececec!important;border-radius:22px!important;overflow:visible!important;position:relative!important;}',
                '.gaslk-form-card>div,.gaslk-form-card>section{max-width:100%!important;}',
                '.gaslk-form-card select,.gaslk-form-card input[type="text"],.gaslk-form-card input[type="number"],.gaslk-form-card input[type="tel"],.gaslk-form-card input[type="email"],.gaslk-form-card textarea{width:100%!important;max-width:100%!important;min-height:52px!important;border-radius:11px!important;box-sizing:border-box!important;}',
                '.gaslk-form-card input[type="checkbox"]{width:25px!important;height:25px!important;}',
                '.gaslk-form-card button,.gaslk-form-card input[type="submit"],.gaslk-form-card input[type="button"]{max-width:100%!important;box-sizing:border-box!important;}',
                '.gaslk-branch-wrap{position:relative!important;overflow:visible!important;z-index:30!important;}',
                '.gaslk-branch-menu{position:fixed!important;z-index:2147483646!important;background:#ececec!important;border:2px solid #8b8b8b!important;border-radius:0 0 12px 12px!important;box-shadow:0 8px 18px rgba(0,0,0,.16)!important;overflow-y:auto!important;max-height:245px!important;box-sizing:border-box!important;}',
                '.select2-container{width:100%!important;}',
                '.select2-container--open{z-index:2147483645!important;}',
                '.select2-dropdown{z-index:2147483646!important;box-sizing:border-box!important;}',
                '.select2-results__options{max-height:245px!important;overflow-y:auto!important;}',
                '.gaslk-form-card .select2-container{max-width:100%!important;}'
            ].join('');
            (doc.head || doc.documentElement).appendChild(style);
        }

        function textOf(el) {
            return ((el && el.textContent) || '').replace(/\s+/g, ' ').trim().toLowerCase();
        }

        function isVisible(el) {
            if (!el || !el.getBoundingClientRect) return false;
            var style = window.getComputedStyle(el);
            var rect = el.getBoundingClientRect();
            return style.display !== 'none' &&
                   style.visibility !== 'hidden' &&
                   rect.width > 2 &&
                   rect.height > 2;
        }

        function findBranch() {
            var controls = Array.prototype.slice.call(doc.querySelectorAll('select,input'));
            return controls.find(function (el) {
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
            }) || null;
        }

        function hasSubmit(root) {
            if (!root) return false;
            return Array.prototype.some.call(
                root.querySelectorAll('button,input[type="submit"],input[type="button"]'),
                function (el) {
                    var t = (textOf(el) + ' ' + (el.value || '').toLowerCase()).trim();
                    return t.indexOf('передать') !== -1 ||
                           t.indexOf('отправить') !== -1;
                }
            );
        }

        function findFormCard(branch) {
            if (!branch) return null;

            var form = branch.closest('form');
            if (form && hasSubmit(form)) return form;

            var node = branch.parentElement;
            var fallback = null;
            while (node && node !== doc.body) {
                var controls = node.querySelectorAll('select,input,textarea').length;
                if (!fallback && controls >= 2) fallback = node;
                if (controls >= 3 && hasSubmit(node)) return node;
                node = node.parentElement;
            }
            return fallback;
        }

        function markBranchWrap(branch) {
            if (!branch) return;
            var wrap =
                branch.closest('.select2-container') ||
                branch.closest('.select-wrapper') ||
                branch.closest('.field') ||
                branch.closest('.form-group') ||
                branch.parentElement;
            if (wrap) wrap.classList.add('gaslk-branch-wrap');
        }

        function positionBranchMenu(branch) {
            if (!branch) return;

            var select2Open = doc.querySelector('.select2-container--open');
            var select2Dropdown = doc.querySelector('.select2-dropdown');
            if (select2Open && select2Dropdown && isVisible(select2Dropdown)) {
                var select2Rect = select2Open.getBoundingClientRect();
                select2Dropdown.style.setProperty('position', 'fixed', 'important');
                select2Dropdown.style.setProperty('left', select2Rect.left + 'px', 'important');
                select2Dropdown.style.setProperty('top', select2Rect.bottom + 'px', 'important');
                select2Dropdown.style.setProperty('width', select2Rect.width + 'px', 'important');
                select2Dropdown.style.setProperty('max-width', select2Rect.width + 'px', 'important');
                select2Dropdown.style.setProperty('z-index', '2147483646', 'important');
                return;
            }

            var candidates = Array.prototype.slice.call(
                doc.querySelectorAll(
                    '[role="listbox"],ul.dropdown-menu,.dropdown-menu,.select-items,.choices__list--dropdown,.nice-select .list,div,ul'
                )
            );

            var menus = candidates.filter(function (el) {
                if (!isVisible(el)) return false;
                if (el === doc.body || el === doc.documentElement) return false;
                if (el.querySelectorAll('input,select,textarea,button').length > 0) return false;

                var t = textOf(el);
                return t.indexOf('луганскгаз') !== -1 &&
                       t.indexOf('херсонгаз') !== -1 &&
                       t.indexOf('запорожгаз') !== -1;
            });

            if (!menus.length) return;

            menus.sort(function (a, b) {
                var ra = a.getBoundingClientRect();
                var rb = b.getBoundingClientRect();
                return (ra.width * ra.height) - (rb.width * rb.height);
            });

            var menu = menus[0];
            var anchor = branch;
            var select2 = branch.nextElementSibling;
            if (select2 && select2.classList && select2.classList.contains('select2-container')) {
                anchor = select2;
            }

            var rect = anchor.getBoundingClientRect();
            menu.classList.add('gaslk-branch-menu');
            menu.style.setProperty('left', rect.left + 'px', 'important');
            menu.style.setProperty('top', rect.bottom + 'px', 'important');
            menu.style.setProperty('width', rect.width + 'px', 'important');
            menu.style.setProperty('max-width', rect.width + 'px', 'important');
        }

        function polish() {
            var branch = findBranch();
            if (!branch) return false;

            var card = findFormCard(branch);
            if (card) {
                card.classList.add('gaslk-form-card');
                card.style.setProperty('overflow', 'visible', 'important');
            }

            markBranchWrap(branch);
            positionBranchMenu(branch);

            if (!window.__gaslkInitialLiftDone) {
                window.__gaslkInitialLiftDone = true;
                window.requestAnimationFrame(function () {
                    window.scrollTo(0, 32);
                });
            }

            return true;
        }

        polish();

        if (!window.__gaslkPresentationObserver) {
            window.__gaslkPresentationObserver = new MutationObserver(function () {
                window.requestAnimationFrame(polish);
            });
            window.__gaslkPresentationObserver.observe(doc.body, {
                childList: true,
                subtree: true,
                attributes: true,
                attributeFilter: ['class', 'style']
            });
            window.addEventListener('resize', polish, { passive: true });
            window.addEventListener('scroll', function () {
                var branch = findBranch();
                if (branch) positionBranchMenu(branch);
            }, { passive: true });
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
