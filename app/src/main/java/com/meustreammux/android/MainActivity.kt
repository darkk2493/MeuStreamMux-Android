package com.meustreammux.android

import android.Manifest
import android.app.Activity
import android.content.*
import android.content.pm.PackageManager
import android.graphics.Color
import android.net.Uri
import android.os.*
import android.provider.Settings
import android.view.View
import android.webkit.*
import android.widget.*
import org.json.JSONObject
import java.net.HttpURLConnection
import java.net.Proxy
import java.net.URL
import java.util.concurrent.Executors

class MainActivity : Activity() {
    private val local = "http://127.0.0.1:7000"
    private val main = Handler(Looper.getMainLooper())
    private val io = Executors.newSingleThreadExecutor()
    private var visible = false
    private var localLink: String? = null
    private var lanLink: String? = null
    private lateinit var status: TextView
    private lateinit var toggle: Button
    private lateinit var here: TextView
    private lateinit var network: TextView
    private lateinit var copyHere: Button
    private lateinit var copyLan: Button
    private lateinit var config: Button
    private lateinit var web: WebView
    private lateinit var logs: TextView
    private lateinit var logScroll: ScrollView

    private val poll = object : Runnable {
        override fun run() {
            if (!visible) return
            io.execute {
                val links = if (MuxBackgroundService.enabled) loadLinks() else null
                main.post {
                    if (!visible || isDestroyed) return@post
                    render(links)
                    main.postDelayed(this, 1000)
                }
            }
        }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val outer = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(20), dp(16), dp(20), dp(12))
            setBackgroundColor(Color.rgb(9, 11, 16))
        }
        val controls = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL }
        val scroll = ScrollView(this).apply { addView(controls) }
        outer.addView(scroll, LinearLayout.LayoutParams(-1, 0, 1f))
        controls.addView(label("MeuStreamMux", 28))
        status = label("Porta 7000 · servidor desligado", 16).also { controls.addView(it) }
        toggle = button(controls, "Ligar Servidor") { toggleServer() }.apply { minHeight = dp(58) }
        here = label("Neste aparelho", 14).also { controls.addView(it) }
        copyHere = button(controls, "Copiar Link para o Nuvio · Neste aparelho") { copy(localLink) }
        network = label("Na rede Wi-Fi/Ethernet", 14).also { controls.addView(it) }
        copyLan = button(controls, "Copiar Link para o Nuvio · Fire TV / rede") { copy(lanLink) }
        button(controls, "Desativar otimização de bateria") { requestBatteryExemption() }
        config = button(controls, "Abrir configurações") {
            if (web.visibility == View.VISIBLE) {
                web.visibility = View.GONE
                config.text = "Abrir configurações"
            } else {
                web.visibility = View.VISIBLE
                web.loadUrl("$local/configure")
                config.text = "Ocultar configurações"
            }
        }
        val logHeader = LinearLayout(this).apply { gravity = android.view.Gravity.CENTER_VERTICAL }
        logHeader.addView(label("Últimos Logs do Servidor", 16), LinearLayout.LayoutParams(0, -2, 1f))
        logHeader.addView(Button(this).apply {
            text = "Copiar Logs"
            isAllCaps = false
            setOnClickListener { copyLogs() }
        })
        controls.addView(logHeader)
        logs = label("", 12).apply {
            typeface = android.graphics.Typeface.MONOSPACE
            setPadding(dp(10), dp(8), dp(10), dp(8))
        }
        logScroll = ScrollView(this).apply {
            setBackgroundColor(Color.rgb(17, 24, 39))
            isFillViewport = true
            isFocusable = true
            isNestedScrollingEnabled = true
            addView(logs)
        }
        controls.addView(logScroll, LinearLayout.LayoutParams(-1, dp(200)))
        web = WebView(this).apply {
            visibility = View.GONE
            settings.javaScriptEnabled = true
            settings.domStorageEnabled = true
            settings.allowFileAccess = false
            settings.allowContentAccess = false
            settings.mixedContentMode = WebSettings.MIXED_CONTENT_NEVER_ALLOW
            webViewClient = object : WebViewClient() {
                override fun shouldOverrideUrlLoading(view: WebView, request: WebResourceRequest): Boolean {
                    val uri = request.url
                    return uri.scheme != "http" || uri.host != "127.0.0.1" || uri.port != 7000
                }
            }
        }
        outer.addView(web, LinearLayout.LayoutParams(-1, 0, 1.5f))
        setContentView(outer)
        render(null)
        toggle.requestFocus()
    }

    private fun toggleServer() {
        val intent = Intent(this, MuxBackgroundService::class.java)
        if (MuxBackgroundService.enabled) {
            stopService(intent)
        } else {
            if (Build.VERSION.SDK_INT >= 33 &&
                checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED &&
                !getPreferences(MODE_PRIVATE).getBoolean("notification-asked", false)) {
                getPreferences(MODE_PRIVATE).edit().putBoolean("notification-asked", true).apply()
                requestPermissions(arrayOf(Manifest.permission.POST_NOTIFICATIONS), 12)
            }
            startForegroundService(intent)
        }
    }

    private fun loadLinks(): JSONObject? {
        val c = URL("$local/api/config").openConnection(Proxy.NO_PROXY) as HttpURLConnection
        return try {
            c.connectTimeout = 800
            c.readTimeout = 1000
            if (c.responseCode != 200) null else {
                val data = JSONObject(c.inputStream.bufferedReader().use { it.readText() })
                if (data.optString("version") == "1.4.0" && data.optBoolean("ready")) data.optJSONObject("links") else null
            }
        } catch (_: Exception) { null } finally { c.disconnect() }
    }

    private fun render(links: JSONObject?) {
        val text = MuxBackgroundService.lastLogs().ifBlank { "Nenhum registro nesta sessão." }
        if (logs.text.toString() != text) {
            val follow = !logScroll.canScrollVertically(1)
            logs.text = text
            if (follow) logScroll.post {
                logScroll.scrollTo(0, (logs.height - logScroll.height).coerceAtLeast(0))
            }
        }
        localLink = links?.optString("local")?.takeIf { it.isNotEmpty() }
        lanLink = links?.optString("lan")?.takeIf { value ->
            val host = Uri.parse(value).host.orEmpty()
            host.isNotEmpty() && host != "localhost" && !host.startsWith("127.")
        }
        status.text = "Porta 7000 · " + when {
            localLink != null -> "online"
            MuxBackgroundService.enabled && MuxBackgroundService.message == "Servidor em execução" -> "verificando motor e binários"
            else -> MuxBackgroundService.message
        }
        toggle.text = if (MuxBackgroundService.enabled) "Desligar Servidor" else "Ligar Servidor"
        here.text = localLink ?: "Link local disponível quando o servidor estiver online."
        network.text = lanLink ?: "Link da rede indisponível. Conecte-se ao Wi-Fi ou Ethernet."
        copyHere.isEnabled = localLink != null
        copyLan.isEnabled = lanLink != null
        config.isEnabled = localLink != null
        if (!MuxBackgroundService.enabled && web.visibility == View.VISIBLE) {
            web.stopLoading()
            web.visibility = View.GONE
            config.text = "Abrir configurações"
        }
    }

    private fun requestBatteryExemption() {
        val power = getSystemService(PowerManager::class.java)
        if (power.isIgnoringBatteryOptimizations(packageName)) {
            Toast.makeText(this, "O app já está dispensado da otimização.", Toast.LENGTH_SHORT).show()
            return
        }
        val intent = Intent(Settings.ACTION_REQUEST_IGNORE_BATTERY_OPTIMIZATIONS, Uri.parse("package:$packageName"))
        try {
            startActivity(intent)
        } catch (_: ActivityNotFoundException) {
            try {
                startActivity(Intent(Settings.ACTION_IGNORE_BATTERY_OPTIMIZATION_SETTINGS))
            } catch (_: ActivityNotFoundException) {
                Toast.makeText(this, "Este aparelho não disponibiliza essa opção.", Toast.LENGTH_LONG).show()
            }
        }
    }

    private fun copyLogs() {
        val value = MuxBackgroundService.lastLogs()
        if (value.isBlank()) {
            Toast.makeText(this, "Nenhum log para copiar", Toast.LENGTH_SHORT).show()
            return
        }
        getSystemService(ClipboardManager::class.java)
            .setPrimaryClip(ClipData.newPlainText("Logs MeuStreamMux", value))
        Toast.makeText(this, "Logs copiados", Toast.LENGTH_SHORT).show()
    }

    private fun copy(value: String?) {
        if (value == null) return
        getSystemService(ClipboardManager::class.java).setPrimaryClip(ClipData.newPlainText("Manifesto MeuStreamMux", value))
        Toast.makeText(this, "Link copiado", Toast.LENGTH_SHORT).show()
    }

    private fun label(value: String, size: Int) = TextView(this).apply {
        text = value
        textSize = size.toFloat()
        setPadding(0, dp(5), 0, dp(5))
        setTextColor(Color.rgb(226, 232, 240))
    }
    private fun button(parent: LinearLayout, value: String, action: () -> Unit) = Button(this).apply {
        text = value
        isAllCaps = false
        setOnClickListener { action() }
        parent.addView(this, LinearLayout.LayoutParams(-1, -2))
    }
    private fun dp(n: Int) = (n * resources.displayMetrics.density + .5f).toInt()

    override fun onStart() { super.onStart(); visible = true; main.post(poll) }
    override fun onStop() { visible = false; main.removeCallbacks(poll); super.onStop() }
    override fun onDestroy() { web.destroy(); io.shutdownNow(); super.onDestroy() }
}
