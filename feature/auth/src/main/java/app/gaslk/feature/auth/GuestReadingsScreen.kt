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

private val GUEST_FORM_VIEWPORT_FIX_JS = """
    (function() {
      if (window.__gaslkGuestViewportFixInstalled) {
        if (window.__gaslkEnsureSubmitVisible) {
          window.__gaslkEnsureSubmitVisible();
        }
        return;
      }

      window.__gaslkGuestViewportFixInstalled = true;
      var recentInteractionUntil = 0;
      var timer = 0;

      function isVisible(element) {
        if (!element) return false;
        var style = window.getComputedStyle(element);
        if (style.display === 'none' || style.visibility === 'hidden' || style.opacity === '0') return false;
        var rect = element.getBoundingClientRect();
        return rect.width > 0 && rect.height > 0;
      }

      function findSubmitControl() {
        var nodes = document.querySelectorAll('button,input[type="submit"],input[type="button"],a');
        for (var i = 0; i < nodes.length; i++) {
          var node = nodes[i];
          var label = (node.innerText || node.value || node.textContent || '')
            .replace(/\s+/g, ' ')
            .trim()
            .toUpperCase();
          if (label.indexOf('ПЕРЕДАТЬ ПОКАЗАНИЯ') !== -1 && isVisible(node)) {
            return node;
          }
        }
        return null;
      }

      function ensureSubmitVisible() {
        if (Date.now() > recentInteractionUntil) return;
        var control = findSubmitControl();
        if (!control) return;

        var rect = control.getBoundingClientRect();
        var bottomGap = 24;
        var overflow = rect.bottom - (window.innerHeight - bottomGap);
        if (overflow > 0) {
          window.scrollBy({
            top: Math.ceil(overflow),
            left: 0,
            behavior: 'smooth'
          });
        }
      }

      function scheduleEnsureVisible() {
        if (timer) window.clearTimeout(timer);
        timer = window.setTimeout(ensureSubmitVisible, 160);
        window.setTimeout(ensureSubmitVisible, 420);
        window.setTimeout(ensureSubmitVisible, 850);
      }

      function markSelectInteraction(target) {
        if (!target) return;
        var select = target.tagName === 'SELECT'
          ? target
          : (target.closest ? target.closest('select') : null);
        if (!select) return;
        recentInteractionUntil = Date.now() + 2500;
        scheduleEnsureVisible();
      }

      document.addEventListener('change', function(event) {
        markSelectInteraction(event.target);
      }, true);

      document.addEventListener('click', function(event) {
        markSelectInteraction(event.target);
      }, true);

      var spacer = document.getElementById('gaslk-guest-form-bottom-spacer');
      if (!spacer && document.body) {
        spacer = document.createElement('div');
        spacer.id = 'gaslk-guest-form-bottom-spacer';
        spacer.setAttribute('aria-hidden', 'true');
        spacer.style.height = '32px';
        spacer.style.width = '1px';
        spacer.style.pointerEvents = 'none';
        document.body.appendChild(spacer);
      }

      var observer = new MutationObserver(function() {
        if (Date.now() <= recentInteractionUntil) {
          scheduleEnsureVisible();
        }
      });

      observer.observe(document.documentElement || document.body, {
        childList: true,
        subtree: true,
        attributes: true,
        attributeFilter: ['style', 'class', 'hidden']
      });

      window.__gaslkEnsureSubmitVisible = ensureSubmitVisible;
    })();
""".trimIndent()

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

    // Keep the beta36 WebView untouched; only the native shell is positioned here.
    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(Color.White),
    ) {
        Surface(
            modifier = Modifier
                .fillMaxSize()
                .statusBarsPadding()
                .navigationBarsPadding()
                .padding(start = 8.dp, end = 8.dp, top = 4.dp, bottom = 8.dp),
            shape = RoundedCornerShape(26.dp),
            color = Color.White,
            tonalElevation = 0.dp,
            shadowElevation = 6.dp,
        ) {
            Column(Modifier.fillMaxSize()) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(34.dp)
                        .padding(start = 8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    IconButton(onClick = {
                        val active = webView
                        if (active?.canGoBack() == true) active.goBack() else onBack()
                    }) {
                        Icon(
                            Icons.Outlined.ArrowBack,
                            contentDescription = "Назад",
                            modifier = Modifier
                                .size(28.dp)
                                .offset(y = 3.dp),
                            tint = Color(0xFF0B2747),
                        )
                    }
                }

                Box(Modifier.weight(1f).fillMaxWidth()) {
                    OfficialFormWebView(
                        onWebViewReady = { webView = it },
                        onLoadingChanged = { loading = it },
                        onMainFrameError = { loadError = it },
                    )

                    if (loading) {
                        LinearProgressIndicator(
                            modifier = Modifier
                                .align(Alignment.TopCenter)
                                .fillMaxWidth(),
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
                        view.post {
                            view.scrollTo(0, 0)
                            view.evaluateJavascript(GUEST_FORM_VIEWPORT_FIX_JS, null)
                        }
                        onLoadingChanged(false)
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
