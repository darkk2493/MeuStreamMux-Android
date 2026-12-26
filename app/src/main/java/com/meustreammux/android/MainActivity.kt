package com.meustreammux.android

import android.Manifest
import android.app.Activity
import android.content.*
import android.content.pm.PackageManager
import android.content.res.ColorStateList
import android.graphics.Color
import android.graphics.Typeface
import android.graphics.drawable.GradientDrawable
import android.graphics.drawable.StateListDrawable
import android.net.ConnectivityManager
import android.net.NetworkCapabilities
import android.net.Uri
import android.os.*
import android.provider.Settings
import android.view.Gravity
import android.view.View
import android.view.WindowInsets
import android.view.WindowManager
import android.webkit.*
import android.widget.*
import org.json.JSONObject
import java.net.HttpURLConnection
import java.net.Inet4Address
import java.net.Proxy
import java.net.URL
import java.util.concurrent.Executors

class MainActivity : Activity() {
    private val port get() = MuxBackgroundService.activePort
    private val main = Handler(Looper.getMainLooper())
    private val io = Executors.newSingleThreadExecutor()
    private var visible = false
    private var checkingEngine = false
    private var launchError: String? = null
    private var panelPort = 0
    private val appBackground = Color.rgb(6, 8, 12)
    private val surface = Color.rgb(17, 24, 31)
    private val border = Color.rgb(36, 51, 47)
    private val textForegroundColor = Color.rgb(241, 245, 249)
    private val muted = Color.rgb(148, 163, 184)
    private val accent = Color.rgb(52, 211, 153)
    private val mint = Color.rgb(52, 211, 153)
    private lateinit var home: ScrollView
    private lateinit var configuration: LinearLayout
    private lateinit var closeConfig: Button
    private lateinit var logToggle: Button
    private lateinit var logPanel: LinearLayout
    private var localLink: String? = null
    private var lanLink: String? = null
    private lateinit var status: TextView
    private lateinit var toggle: Button
    private lateinit var updateBtn: Button
    private var updateApkUrl: String = "https://github.com/darkk2493/MeuStreamMux-Android/releases/latest/download/MeuStreamMux-v1.2.0-universal-preview.apk"
    private lateinit var motor: TextView
    private lateinit var network: TextView
    private lateinit var copyHere: Button
    private lateinit var copyLan: Button
    private lateinit var config: Button
    private lateinit var web: WebView
    private lateinit var logs: TextView
    private lateinit var logScroll: ScrollView

    private val poll = object : Runnable {
        override fun run() {
            if (!visible || checkingEngine) return
            checkingEngine = true
            io.execute {
                val health = if (MuxBackgroundService.enabled) checkEngine() else null
                val connection = runCatching { localConnection() }.getOrDefault(Connection(false, null))
                main.post {
                    checkingEngine = false
                    if (!visible || isDestroyed) return@post
                    render(health, connection)
                    main.removeCallbacks(this)
                    main.postDelayed(this, if (MuxBackgroundService.enabled && health?.online != true) 250 else 1000)
                }
            }
        }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val root = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setBackgroundColor(appBackground)
        }
        applyInsets(root)

        val controls = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(16), dp(14), dp(16), dp(24))
        }
        home = ScrollView(this).apply {
            isFillViewport = true
            addView(controls)
        }
        root.addView(home, LinearLayout.LayoutParams(-1, -1))

        val heading = LinearLayout(this).apply { gravity = Gravity.CENTER_VERTICAL }
        val logo = ImageView(this).apply {
            setImageResource(R.drawable.ic_launcher_foreground)
            scaleType = ImageView.ScaleType.FIT_CENTER
            background = rounded(surface, dp(18), border)
            importantForAccessibility = View.IMPORTANT_FOR_ACCESSIBILITY_NO
        }
        heading.addView(logo, LinearLayout.LayoutParams(dp(56), dp(56)).apply { marginEnd = dp(14) })
        val identity = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL }
        identity.addView(label("MeuStreamMux", 22).apply { setTypeface(null, Typeface.BOLD) })
        identity.addView(label("Dual-Stream 4K • Áudio PT-BR", 13, muted))
        status = label("Parado", 12).apply {
            setPadding(dp(10), dp(5), dp(10), dp(5))
            accessibilityLiveRegion = View.ACCESSIBILITY_LIVE_REGION_POLITE
        }
        identity.addView(status, LinearLayout.LayoutParams(-2, -2).apply { topMargin = dp(5) })
        heading.addView(identity, LinearLayout.LayoutParams(0, -2, 1f))
        controls.addView(heading)
        val checklist = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            background = rounded(Color.argb(224, 17, 24, 31), dp(20), border)
            setPadding(dp(16), dp(13), dp(16), dp(13))
        }
        checklist.addView(label("Servidor", 18).apply { setTypeface(null, Typeface.BOLD) })
        toggle = button(checklist, "Ligar Servidor", primary = true) { toggleServer() }
        motor = label("", 14).also { checklist.addView(it) }
        network = label("", 14).also { checklist.addView(it) }
        checklist.addView(label("Na 1ª busca no Nuvio, aguarde ~20s e toque em atualizar (↻)", 13, muted))
        checklist.addView(label("Dica: Para melhor desempenho em 4K, rode o MeuStreamMux no celular Android ou PC Windows e conecte à TV via Wi-Fi.", 12, muted).apply {
            setPadding(0, dp(8), 0, 0)
        })
        controls.addView(checklist, LinearLayout.LayoutParams(-1, -2).apply { topMargin = dp(12) })

        config = button(controls, "Abrir configurações", primary = true) { showConfiguration() }
        val connections = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            background = rounded(Color.argb(224, 17, 24, 31), dp(20), border)
            setPadding(dp(16), dp(14), dp(16), dp(16))
            addView(label("Conexões", 18).apply { setTypeface(null, Typeface.BOLD) })
        }
        controls.addView(connections, LinearLayout.LayoutParams(-1, -2).apply { topMargin = dp(16) })
        copyHere = button(connections, "Copiar Link Local (127.0.0.1)") { copy(localLink) }
        copyLan = button(connections, "Copiar Link de Rede (Wi-Fi)") { copy(lanLink) }
        updateBtn = button(controls, "Atualizar App", primary = true) { openUpdateUrl() }.apply { visibility = View.GONE }
        checkAppUpdate()

        button(controls, "Otimização de bateria (opcional)") { requestBatteryExemption() }

        logToggle = button(controls, "Últimos Logs do Servidor  ▾") {
            val expand = logPanel.visibility != View.VISIBLE
            logPanel.visibility = if (expand) View.VISIBLE else View.GONE
            logToggle.text = if (expand) "Últimos Logs do Servidor  ▴" else "Últimos Logs do Servidor  ▾"
            if (expand) logScroll.post { logScroll.scrollTo(0, (logs.height - logScroll.height).coerceAtLeast(0)) }
        }
        logPanel = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            background = rounded(surface, dp(14), border)
            setPadding(dp(10), 0, dp(10), dp(10))
            visibility = View.GONE
        }
        button(logPanel, "Copiar Logs") { copyLogs() }
        logs = label("", 12).apply {
            typeface = Typeface.MONOSPACE
            setPadding(dp(8), dp(8), dp(8), dp(8))
        }
        logScroll = ScrollView(this).apply {
            setBackgroundColor(appBackground)
            isFillViewport = true
            isFocusable = true
            isNestedScrollingEnabled = true
            addView(logs)
        }
        logPanel.addView(logScroll, LinearLayout.LayoutParams(-1, dp(180)))
        controls.addView(logPanel)

        configuration = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            visibility = View.GONE
        }
        val configBar = LinearLayout(this).apply {
            setBackgroundColor(surface)
            setPadding(dp(12), dp(4), dp(12), dp(8))
        }
        closeConfig = button(configBar, "✕ Fechar Configurações") { hideConfiguration() }
        configuration.addView(configBar)
        web = WebView(this).apply {
            setBackgroundColor(appBackground)
            settings.javaScriptEnabled = true
            settings.domStorageEnabled = true
            settings.allowFileAccess = false
            settings.allowContentAccess = false
            settings.mixedContentMode = WebSettings.MIXED_CONTENT_NEVER_ALLOW
            webViewClient = object : WebViewClient() {
                override fun shouldOverrideUrlLoading(view: WebView, request: WebResourceRequest): Boolean {
                    val uri = request.url
                    return uri.scheme != "http" || uri.host != "127.0.0.1" || uri.port != port
                }
            }
        }
        configuration.addView(web, LinearLayout.LayoutParams(-1, 0, 1f))
        root.addView(configuration, LinearLayout.LayoutParams(-1, -1))
        setContentView(root)
        root.requestApplyInsets()
        render(null)
        toggle.requestFocus()
    }

    @Suppress("DEPRECATION")
    private fun applyInsets(root: View) {
        window.setSoftInputMode(WindowManager.LayoutParams.SOFT_INPUT_ADJUST_RESIZE)
        window.statusBarColor = Color.TRANSPARENT
        window.navigationBarColor = Color.TRANSPARENT
        if (Build.VERSION.SDK_INT >= 30) {
            window.setDecorFitsSystemWindows(false)
        } else {
            window.decorView.systemUiVisibility = View.SYSTEM_UI_FLAG_LAYOUT_STABLE or
                View.SYSTEM_UI_FLAG_LAYOUT_FULLSCREEN or View.SYSTEM_UI_FLAG_LAYOUT_HIDE_NAVIGATION
        }
        root.setOnApplyWindowInsetsListener { view, insets ->
            if (Build.VERSION.SDK_INT >= 30) {
                val safe = insets.getInsets(WindowInsets.Type.systemBars() or
                    WindowInsets.Type.displayCutout() or WindowInsets.Type.ime())
                view.setPadding(safe.left, safe.top, safe.right, safe.bottom)
                WindowInsets.CONSUMED
            } else {
                view.setPadding(insets.systemWindowInsetLeft, insets.systemWindowInsetTop,
                    insets.systemWindowInsetRight, insets.systemWindowInsetBottom)
                insets.consumeSystemWindowInsets()
            }
        }
    }

    private fun showConfiguration() {
        val current = port
        if (current == 0) return
        home.visibility = View.GONE
        configuration.visibility = View.VISIBLE
        if (panelPort != current) {
            web.loadUrl("http://127.0.0.1:$current/configure")
            panelPort = current
        }
        closeConfig.requestFocus()
    }

    private fun hideConfiguration() {
        configuration.visibility = View.GONE
        home.visibility = View.VISIBLE
        if (config.isEnabled) config.requestFocus() else toggle.requestFocus()
    }

    @Suppress("DEPRECATION")
    override fun onBackPressed() {
        if (configuration.visibility == View.VISIBLE) hideConfiguration() else super.onBackPressed()
    }

    private fun toggleServer() {
        val intent = Intent(this, MuxBackgroundService::class.java)
        if (MuxBackgroundService.enabled) {
            stopService(intent)
        } else {
            launchError = null
            try {
                startForegroundService(intent)
            } catch (error: RuntimeException) {
                launchError = MuxBackgroundService.safeLog(error.message ?: error.javaClass.simpleName)
                render(null)
                return
            }
            if (Build.VERSION.SDK_INT >= 33 &&
                checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED &&
                !getPreferences(MODE_PRIVATE).getBoolean("notification-asked", false)) {
                getPreferences(MODE_PRIVATE).edit().putBoolean("notification-asked", true).apply()
                requestPermissions(arrayOf(Manifest.permission.POST_NOTIFICATIONS), 12)
            }
        }
        main.removeCallbacks(poll)
        main.post(poll)
    }

    private fun readServerJson(current: Int, path: String): JSONObject {
        val c = URL("http://127.0.0.1:$current$path").openConnection(Proxy.NO_PROXY) as HttpURLConnection
        try {
            c.connectTimeout = 800
            c.readTimeout = 1000
            val status = c.responseCode
            check(status == 200) { "$path respondeu HTTP $status." }
            return JSONObject(c.inputStream.bufferedReader().use { it.readText() })
        } finally { c.disconnect() }
    }

    private data class EngineHealth(val online: Boolean, val port: Int, val links: JSONObject? = null, val detail: String? = null)

    private fun checkEngine(): EngineHealth? {
        val current = port
        if (current == 0) return null
        try {
            check(readServerJson(current, "/manifest.json").optString("id") == "local.meustreammux") {
                "A porta $current respondeu com outro aplicativo."
            }
        } catch (error: Exception) {
            return EngineHealth(false, current, detail = MuxBackgroundService.safeLog(error.message ?: error.javaClass.simpleName))
        }
        return try {
            val data = readServerJson(current, "/api/config")
            EngineHealth(true, current, data.optJSONObject("links"),
                if (data.optBoolean("ready")) null else "FFmpeg ou FFprobe indisponivel. Confira os logs.")
        } catch (error: Exception) {
            EngineHealth(true, current, detail = MuxBackgroundService.safeLog(error.message ?: error.javaClass.simpleName))
        }
    }

    private data class Connection(val wifi: Boolean, val ipv4: String?)

    private fun localConnection(): Connection {
        val manager = getSystemService(ConnectivityManager::class.java) ?: return Connection(false, null)
        var wifi = false
        var wifiIp: String? = null
        var ethernetIp: String? = null
        for (network in manager.allNetworks) {
            val caps = manager.getNetworkCapabilities(network) ?: continue
            val isWifi = caps.hasTransport(NetworkCapabilities.TRANSPORT_WIFI)
            if (!isWifi && !caps.hasTransport(NetworkCapabilities.TRANSPORT_ETHERNET)) continue
            wifi = wifi || isWifi
            val ip = manager.getLinkProperties(network)?.linkAddresses?.asSequence()
                ?.map { it.address }?.filterIsInstance<Inet4Address>()
                ?.firstOrNull { !it.isLoopbackAddress && !it.isLinkLocalAddress }?.hostAddress
            if (isWifi && wifiIp == null) wifiIp = ip
            if (!isWifi && ethernetIp == null) ethernetIp = ip
        }
        return Connection(wifi, wifiIp ?: ethernetIp)
    }

    private fun render(health: EngineHealth?, connection: Connection = Connection(false, null)) {
        val text = MuxBackgroundService.lastLogs().ifBlank { "Nenhum registro nesta sessão." }
        if (logs.text.toString() != text) {
            val follow = !logScroll.canScrollVertically(1)
            logs.text = text
            if (follow) logScroll.post {
                logScroll.scrollTo(0, (logs.height - logScroll.height).coerceAtLeast(0))
            }
        }
        val running = MuxBackgroundService.enabled
        val port = this.port
        val online = running && port > 0 && health?.online == true && health.port == port
        localLink = if (online) health?.links?.optString("local")?.takeIf { it.isNotEmpty() }
            ?: "http://127.0.0.1:$port/manifest.json" else null
        val configuredLan = if (online) health?.links?.optString("lan")?.takeIf { value ->
            val host = Uri.parse(value).host.orEmpty()
            host.isNotEmpty() && host != "localhost" && !host.startsWith("127.")
        } else null
        val localPath = localLink?.let { Uri.parse(it).encodedPath }
        lanLink = configuredLan ?: connection.ipv4?.takeIf { localPath != null }?.let { "http://$it:$port$localPath" }
        val detail = launchError ?: health?.detail
        val badge = when {
            online -> "Servidor Ativo • Porta $port"
            running -> "Iniciando servidor…"
            else -> "Parado"
        }
        if (status.text.toString() != badge || status.background == null) {
            status.text = badge
            status.setTextColor(if (online) mint else muted)
            status.background = rounded(if (online) Color.rgb(15, 48, 41) else surface, dp(20), if (online) mint else border)
        }
        motor.text = when {
            online -> "● Motor & Porta $port · Ativo"
            running -> "◌ Motor · ${MuxBackgroundService.message}"
            MuxBackgroundService.message == "Servidor desligado" -> "○ Motor · Parado"
            else -> "○ Motor · Parado · ${MuxBackgroundService.message}"
        }
        if (detail != null) motor.append(" | $detail")
        motor.setTextColor(if (online && detail == null) mint else muted)
        val ip = connection.ipv4
        network.text = when {
            connection.wifi -> "● Wi-Fi conectado · IP local: ${ip ?: "indisponível"}"
            ip != null -> "● Ethernet · IP local: $ip"
            else -> "○ Wi-Fi desconectado · IP local indisponível"
        }
        network.setTextColor(if (ip != null) mint else muted)
        toggle.text = if (running) "Desligar Servidor" else "Ligar Servidor"
        copyHere.isEnabled = online
        copyLan.isEnabled = lanLink != null
        config.isEnabled = online
        if (panelPort != 0 && panelPort != port) {
            if (configuration.visibility == View.VISIBLE) hideConfiguration()
            web.stopLoading()
            panelPort = 0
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

    private fun label(value: String, size: Int, color: Int = textForegroundColor) = TextView(this).apply {
        text = value
        textSize = size.toFloat()
        setPadding(0, dp(3), 0, dp(3))
        setTextColor(color)
    }

    private fun rounded(color: Int, radius: Int, stroke: Int) = GradientDrawable().apply {
        setColor(color)
        cornerRadius = radius.toFloat()
        setStroke(dp(1), stroke)
    }

    private fun button(parent: LinearLayout, value: String, primary: Boolean = false, action: () -> Unit) = Button(this).apply {
        text = value
        isAllCaps = false
        minHeight = dp(if (primary) 56 else 48)
        setPadding(dp(14), dp(10), dp(14), dp(10))
        val fill = if (primary) Color.rgb(16, 185, 129) else surface
        background = StateListDrawable().apply {
            addState(intArrayOf(-android.R.attr.state_enabled), rounded(appBackground, dp(12), border))
            addState(intArrayOf(android.R.attr.state_pressed), rounded(if (primary) mint else Color.rgb(27, 72, 61), dp(12), accent))
            addState(intArrayOf(android.R.attr.state_focused), rounded(if (primary) mint else Color.rgb(27, 72, 61), dp(12), accent))
            addState(intArrayOf(), rounded(fill, dp(12), border))
        }
        setTextColor(ColorStateList(
            arrayOf(intArrayOf(-android.R.attr.state_enabled), intArrayOf()), intArrayOf(muted, if (primary) appBackground else textForegroundColor)
        ))
        setOnClickListener { action() }
        parent.addView(this, LinearLayout.LayoutParams(-1, -2).apply { topMargin = dp(8) })
    }

    private fun checkAppUpdate() {
        io.execute {
            try {
                val conn = URL("https://githubusercontent.com/darkk2493/MeuStreamMux-Android/main/version.json").openConnection() as HttpURLConnection
                conn.connectTimeout = 4000
                conn.readTimeout = 4000
                if (conn.responseCode == 200) {
                    val json = JSONObject(conn.inputStream.bufferedReader().use { it.readText() })
                    val remoteCode = json.optLong("versionCode", 0L)
                    val remoteName = json.optString("versionName", "")
                    val apkUrl = json.optString("apkUrl", "").takeIf { it.startsWith("https://") }
                    val localCode = if (Build.VERSION.SDK_INT >= 28) {
                        packageManager.getPackageInfo(packageName, 0).longVersionCode
                    } else {
                        @Suppress("DEPRECATION")
                        packageManager.getPackageInfo(packageName, 0).versionCode.toLong()
                    }
                    if (remoteCode > localCode && remoteName.isNotEmpty()) {
                        main.post {
                            if (isDestroyed) return@post
                            if (apkUrl != null) updateApkUrl = apkUrl
                            updateBtn.text = "Atualizar App (v$remoteName disponivel)"
                            updateBtn.visibility = View.VISIBLE
                        }
                    }
                }
                conn.disconnect()
            } catch (_: Exception) { }
        }
    }

    private fun openUpdateUrl() {
        try {
            startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(updateApkUrl)))
        } catch (_: Exception) {
            Toast.makeText(this, "Abra https://github.com/darkk2493/MeuStreamMux-Android/releases", Toast.LENGTH_LONG).show()
        }
    }

    private fun dp(n: Int) = (n * resources.displayMetrics.density + .5f).toInt()

    override fun onStart() { super.onStart(); visible = true; main.post(poll) }
    override fun onStop() { visible = false; main.removeCallbacks(poll); super.onStop() }
    override fun onDestroy() { web.destroy(); io.shutdownNow(); super.onDestroy() }
}
