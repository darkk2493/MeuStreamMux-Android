package com.meustreammux.android

import android.app.Activity
import android.content.Intent
import android.graphics.Color
import android.net.Uri
import android.os.Bundle
import android.text.InputType
import android.view.Gravity
import android.view.View
import android.webkit.JavascriptInterface
import android.webkit.WebResourceError
import android.webkit.WebResourceRequest
import android.webkit.WebResourceResponse
import android.webkit.WebView
import android.webkit.WebViewClient
import android.widget.Button
import android.widget.EditText
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.TextView
import android.widget.Toast
import androidx.media3.common.util.UnstableApi
import androidx.webkit.WebViewCompat
import androidx.webkit.WebViewFeature
import okhttp3.HttpUrl
import okhttp3.HttpUrl.Companion.toHttpUrlOrNull
import org.json.JSONObject

@UnstableApi
class MainActivity : Activity() {
    private var web: WebView? = null
    private val prefs by lazy { getSharedPreferences("player-tv", MODE_PRIVATE) }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val remembered = prefs.getString("server", "").orEmpty()
        val url = serverUrl(remembered)
        if (url == null) showSetup(remembered) else showCatalog(url)
    }

    private fun serverUrl(raw: String): HttpUrl? {
        val input = raw.trim()
        val url = (if ("://" in input) input else "http://$input").toHttpUrlOrNull() ?: return null
        if (url.username.isNotEmpty() || url.password.isNotEmpty() || url.encodedPath !in setOf("/", "/app", "/app/") ||
            url.query != null || url.fragment != null) return null
        return url.newBuilder().encodedPath("/app").build()
    }

    private fun showSetup(value: String, error: String? = null) {
        destroyWeb()
        fullscreen(false)
        val page = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            gravity = Gravity.CENTER
            setPadding(32, 24, 32, 24)
            setBackgroundColor(0xff050508.toInt())
        }
        page.addView(ImageView(this).apply {
            setImageResource(R.mipmap.ic_launcher)
            contentDescription = "MeuStreamMux Player"
        }, LinearLayout.LayoutParams(96, 96))
        page.addView(TextView(this).apply {
            text = "Servidor MeuStreamMux"
            textSize = 24f
            setTextColor(Color.WHITE)
        })
        val address = EditText(this).apply {
            hint = "http://192.168.0.15:7000"
            inputType = InputType.TYPE_CLASS_TEXT or InputType.TYPE_TEXT_VARIATION_URI
            setSingleLine(true)
            setText(value)
            setSelectAllOnFocus(true)
        }
        page.addView(address, LinearLayout.LayoutParams(-1, -2))
        val open = Button(this).apply {
            text = "Abrir vitrine"
            setOnClickListener {
                val url = serverUrl(address.text.toString())
                if (url == null) address.error = "Informe um endereço HTTP ou HTTPS do servidor."
                else {
                    prefs.edit().putString("server", url.toString()).apply()
                    showCatalog(url)
                }
            }
        }
        page.addView(open)
        if (error != null) page.addView(TextView(this).apply {
            text = error
            setTextColor(0xffc4b5fd.toInt())
        })
        setContentView(page)
        if (value.isBlank()) address.requestFocus() else open.requestFocus()
    }

    @Suppress("SetJavaScriptEnabled")
    private fun showCatalog(url: HttpUrl) {
        destroyWeb()
        fullscreen(true)
        val origin = url.newBuilder().encodedPath("/").build().toString().removeSuffix("/")
        val view = WebView(this)
        web = view
        view.setBackgroundColor(0xff050508.toInt())
        view.isFocusableInTouchMode = true
        view.settings.apply {
            javaScriptEnabled = true
            domStorageEnabled = true
            allowFileAccess = false
            allowContentAccess = false
            javaScriptCanOpenWindowsAutomatically = false
        }
        val bridgeAvailable = WebViewFeature.isFeatureSupported(WebViewFeature.WEB_MESSAGE_LISTENER)
        if (bridgeAvailable) {
            val bridge = PlaybackBridge()
            WebViewCompat.addWebMessageListener(view, "MuxPlayback", setOf(origin)) { sender, message, _, mainFrame, _ ->
                if (mainFrame && web === sender && isCatalog(sender.url, url)) {
                    message.data?.let(bridge::play)
                }
            }
        }
        view.webViewClient = object : WebViewClient() {
            override fun shouldOverrideUrlLoading(view: WebView, request: WebResourceRequest): Boolean {
                if (!request.isForMainFrame) return false
                val target = request.url
                if (target.scheme == "meustreammux" && isCatalog(view.url, url)) {
                    startActivity(Intent(this@MainActivity, PlayerActivity::class.java).setData(target))
                    return true
                }
                return !isCatalog(target.toString(), url)
            }

            override fun onPageFinished(view: WebView, address: String) {
                if (web !== view || !isCatalog(address, url)) return
                view.evaluateJavascript(TV_FOCUS_SCRIPT, null)
                if (bridgeAvailable) {
                    view.evaluateJavascript(
                        "window.MeuStreamMux = {play: value => MuxPlayback.postMessage(typeof value === 'string' ? value : JSON.stringify(value))};",
                        null
                    )
                }
            }

            override fun onReceivedHttpError(view: WebView, request: WebResourceRequest, response: WebResourceResponse) {
                if (request.isForMainFrame && web === view) {
                    showSetup(origin, "A vitrine /app respondeu HTTP ${response.statusCode}. Confira a versão e o endereço do servidor.")
                }
            }

            override fun onReceivedError(view: WebView, request: WebResourceRequest, error: WebResourceError) {
                if (request.isForMainFrame && web === view) {
                    showSetup(origin, "Não foi possível abrir a vitrine. Confira o servidor e a conexão Wi-Fi.")
                }
            }
        }
        setContentView(view)
        view.requestFocus()
        view.loadUrl(url.toString())
    }

    @Suppress("DEPRECATION")
    private fun fullscreen(enabled: Boolean) {
        window.decorView.systemUiVisibility = if (enabled) {
            View.SYSTEM_UI_FLAG_FULLSCREEN or View.SYSTEM_UI_FLAG_HIDE_NAVIGATION or
                View.SYSTEM_UI_FLAG_IMMERSIVE_STICKY
        } else 0
    }

    private fun isCatalog(address: String?, server: HttpUrl): Boolean {
        val target = address?.toHttpUrlOrNull() ?: return false
        return target.scheme == server.scheme && target.host == server.host && target.port == server.port &&
            target.encodedPath in setOf("/app", "/app/")
    }

    private inner class PlaybackBridge {
        @JavascriptInterface
        fun play(jsonPayload: String) {
            if (jsonPayload.length > 65_536) return
            val data = runCatching { JSONObject(jsonPayload) }.getOrNull() ?: return
            val video = data.optString("videoUrl").toHttpUrlOrNull() ?: return
            if (video.username.isNotEmpty() || video.password.isNotEmpty()) return
            runOnUiThread {
                if (!isFinishing && !isDestroyed) {
                    startActivity(Intent(this@MainActivity, PlayerActivity::class.java)
                        .putExtra(PlayerActivity.EXTRA_PLAYBACK, jsonPayload))
                }
            }
        }
    }

    @Deprecated("Android TV back navigation")
    override fun onBackPressed() {
        if (web == null) super.onBackPressed()
        else showSetup(prefs.getString("server", "").orEmpty())
    }

    private fun destroyWeb() {
        val old = web ?: return
        web = null
        old.stopLoading()
        (old.parent as? android.view.ViewGroup)?.removeView(old)
        old.destroy()
    }

    override fun onDestroy() {
        destroyWeb()
        super.onDestroy()
    }

    private companion object {
        val TV_FOCUS_SCRIPT = """
            (() => {
              if (window.muxTvFocus) return;
              window.muxTvFocus = true;
              const style = document.createElement('style');
              style.textContent = ':focus-visible{outline:3px solid #38bdf8!important;outline-offset:4px}';
              document.head.append(style);
              const selector = 'a[href],button,input,select,textarea,[role=button],[tabindex]';
              document.addEventListener('keydown', event => {
                const directions = {ArrowLeft:[-1,0],ArrowRight:[1,0],ArrowUp:[0,-1],ArrowDown:[0,1]};
                const direction = directions[event.key];
                const current = document.activeElement;
                if (!direction || event.defaultPrevented || current?.matches('input,select,textarea,[contenteditable=true]')) return;
                document.querySelectorAll('[role=button]:not([tabindex])').forEach(item => { item.tabIndex = 0; });
                const items = [...document.querySelectorAll(selector)].filter(item =>
                  !item.disabled && item.tabIndex >= 0 && item.getClientRects().length && getComputedStyle(item).visibility === 'visible');
                if (!items.length) return;
                if (!items.includes(current)) {
                  items[0].focus();
                  event.preventDefault();
                  return;
                }
                const rect = current.getBoundingClientRect();
                const center = box => [box.left + box.width / 2, box.top + box.height / 2];
                const [x,y] = center(rect);
                const [dx,dy] = direction;
                let next, best = Infinity;
                for (const item of items) {
                  if (item === current) continue;
                  const [cx,cy] = center(item.getBoundingClientRect());
                  const ahead = (cx-x)*dx + (cy-y)*dy;
                  if (ahead <= 1) continue;
                  const cross = Math.abs((cx-x)*dy + (cy-y)*dx);
                  const score = ahead + 3*cross;
                  if (score < best) { best = score; next = item; }
                }
                if (next) {
                  next.focus({preventScroll:true});
                  next.scrollIntoView({block:'nearest',inline:'nearest'});
                  event.preventDefault();
                }
              });
            })();
        """.trimIndent()
    }
}
