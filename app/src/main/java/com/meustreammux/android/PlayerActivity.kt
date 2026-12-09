package com.meustreammux.android

import android.app.Activity
import android.app.AlertDialog
import android.content.Intent
import android.graphics.Color
import android.graphics.drawable.GradientDrawable
import android.graphics.drawable.StateListDrawable
import android.net.Uri
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.view.Gravity
import android.view.KeyEvent
import android.view.MotionEvent
import android.view.View
import android.view.WindowManager
import android.widget.Button
import android.widget.FrameLayout
import android.widget.HorizontalScrollView
import android.widget.ImageButton
import android.widget.LinearLayout
import android.widget.TextView
import android.widget.Toast
import androidx.media3.common.C
import androidx.media3.common.Format
import androidx.media3.common.MediaItem
import androidx.media3.common.MimeTypes
import androidx.media3.common.PlaybackException
import androidx.media3.common.Player
import androidx.media3.common.Timeline
import androidx.media3.common.TrackSelectionOverride
import androidx.media3.common.Tracks
import androidx.media3.common.VideoSize
import androidx.media3.common.util.UnstableApi
import androidx.media3.datasource.DefaultDataSource
import androidx.media3.datasource.HttpDataSource
import androidx.media3.datasource.okhttp.OkHttpDataSource
import androidx.media3.exoplayer.DefaultLoadControl
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.exoplayer.source.DefaultMediaSourceFactory
import androidx.media3.exoplayer.source.FilteringMediaSource
import androidx.media3.exoplayer.source.ForwardingTimeline
import androidx.media3.exoplayer.source.MediaSource
import androidx.media3.exoplayer.source.MergingMediaSource
import androidx.media3.exoplayer.source.WrappingMediaSource
import androidx.media3.ui.PlayerView
import androidx.media3.ui.DefaultTimeBar
import androidx.media3.ui.TimeBar
import okhttp3.Call
import okhttp3.Callback
import okhttp3.HttpUrl
import okhttp3.HttpUrl.Companion.toHttpUrlOrNull
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.Response
import org.json.JSONObject
import java.io.IOException
import java.util.Locale
import java.util.concurrent.TimeUnit
import kotlin.math.roundToLong

@UnstableApi
class PlayerActivity : Activity() {
    private data class Media(
        val video: Uri, val audio: Uri? = null, val title: String = "",
        val videoHeaders: Map<String, String> = emptyMap(), val audioHeaders: Map<String, String> = emptyMap(),
        val audioOrdinal: Int = -1, val offset: Double = 0.0, val startMs: Long = 0,
        val mime: String? = null
    )

    private val client = OkHttpClient.Builder().connectTimeout(30, TimeUnit.SECONDS)
        .readTimeout(30, TimeUnit.SECONDS).writeTimeout(30, TimeUnit.SECONDS)
        .followRedirects(true).followSslRedirects(true).build()
    private val resolver = client.newBuilder().followRedirects(false).callTimeout(18, TimeUnit.SECONDS).build()
    private val handler = Handler(Looper.getMainLooper())
    private lateinit var player: ExoPlayer
    private lateinit var surface: PlayerView
    private lateinit var controlsOverlay: FrameLayout
    private lateinit var titleView: TextView
    private lateinit var technicalBadges: LinearLayout
    private lateinit var technicalDetails: TextView
    private lateinit var clockView: TextView
    private lateinit var timeBar: DefaultTimeBar
    private lateinit var playPause: ImageButton
    private lateinit var center: Button
    private lateinit var syncControls: HorizontalScrollView
    private var media: Media? = null
    private var resolveCall: Call? = null
    private var offset = 0.0
    private var selectAudio = false
    private var scrubbing = false
    private var dialogOpen = false
    private val hideControls = Runnable {
        if (!scrubbing && !dialogOpen) {
            controlsOverlay.visibility = View.GONE
            surface.requestFocus()
        }
    }
    private val tick = object : Runnable {
        override fun run() {
            if (controlsOverlay.visibility != View.VISIBLE) return
            val duration = player.duration
            timeBar.setEnabled(player.isCurrentMediaItemSeekable && duration > 0)
            timeBar.setDuration(duration)
            timeBar.setBufferedPosition(player.bufferedPosition)
            updateTechnicalInfo()
            if (!scrubbing) {
                timeBar.setPosition(player.currentPosition)
                updateClock(player.currentPosition)
            }
            handler.postDelayed(this, 250)
        }
    }
    private val applySync = Runnable {
        if (player.currentMediaItem != null) prepare(player.currentPosition, player.playWhenReady)
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        window.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
        @Suppress("DEPRECATION")
        window.decorView.systemUiVisibility = View.SYSTEM_UI_FLAG_FULLSCREEN or
            View.SYSTEM_UI_FLAG_HIDE_NAVIGATION or View.SYSTEM_UI_FLAG_IMMERSIVE_STICKY

        player = ExoPlayer.Builder(this).setLoadControl(
            DefaultLoadControl.Builder().setBufferDurationsMs(15_000, 45_000, 1_500, 3_000)
                .setTargetBufferBytes(48 * 1024 * 1024).setPrioritizeTimeOverSizeThresholds(false).build()
        ).build()
        player.trackSelectionParameters = player.trackSelectionParameters.buildUpon()
            .setTrackTypeDisabled(C.TRACK_TYPE_TEXT, true).setPreferredAudioLanguages("por", "pt-BR", "pt").build()
        player.addListener(object : Player.Listener {
            override fun onTracksChanged(tracks: Tracks) {
                updateTechnicalInfo()
                if (!selectAudio) return
                val choices = tracks.groups.filter { it.type == C.TRACK_TYPE_AUDIO }
                    .flatMap { group -> (0 until group.length).map { group to it } }
                val (group, index) = choices.getOrNull(media?.audioOrdinal ?: -1) ?: return
                selectAudio = false
                if (group.isTrackSupported(index)) choose(C.TRACK_TYPE_AUDIO, TrackSelectionOverride(group.mediaTrackGroup, index))
            }
            override fun onVideoSizeChanged(videoSize: VideoSize) = updateTechnicalInfo()
            override fun onPlayerError(error: PlaybackException) {
                val http = generateSequence(error.cause) { it.cause }
                    .filterIsInstance<HttpDataSource.InvalidResponseCodeException>().firstOrNull()
                notice(if (http != null) "A fonte respondeu HTTP ${http.responseCode}."
                    else "Falha na reprodução (" + error.errorCodeName + ").")
                showControls()
            }
            override fun onPlayWhenReadyChanged(playWhenReady: Boolean, reason: Int) {
                playPause.setImageResource(if (playWhenReady) R.drawable.player_pause else R.drawable.player_play)
                playPause.contentDescription = if (playWhenReady) "Pausar" else "Reproduzir"
            }
        })

        surface = PlayerView(this).apply {
            player = this@PlayerActivity.player
            useController = false
            isFocusableInTouchMode = true
            setOnClickListener { showControls() }
        }
        val root = FrameLayout(this).apply { setBackgroundColor(0xff050508.toInt()) }
        root.addView(surface, FrameLayout.LayoutParams(-1, -1))
        controlsOverlay = FrameLayout(this)
        root.addView(controlsOverlay, FrameLayout.LayoutParams(-1, -1))
        val bottom = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(24), dp(24), dp(24), dp(12))
            background = GradientDrawable(GradientDrawable.Orientation.TOP_BOTTOM,
                intArrayOf(0x00000000, 0xe6050508.toInt()))
        }
        controlsOverlay.addView(bottom, FrameLayout.LayoutParams(-1, -2, Gravity.BOTTOM))
        val header = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(24), dp(16), dp(24), dp(24))
            background = GradientDrawable(GradientDrawable.Orientation.TOP_BOTTOM,
                intArrayOf(0xb3050508.toInt(), 0x00000000))
        }
        titleView = TextView(this).apply {
            setTextColor(Color.WHITE)
            textSize = 21f
            maxLines = 1
            ellipsize = android.text.TextUtils.TruncateAt.END
        }
        header.addView(titleView)
        technicalBadges = LinearLayout(this).apply { setPadding(0, dp(6), 0, 0) }
        header.addView(HorizontalScrollView(this).apply {
            isHorizontalScrollBarEnabled = false
            isFocusable = false
            addView(technicalBadges)
        })
        technicalDetails = TextView(this).apply {
            textSize = 13f
            setTextColor(Color.WHITE)
            setPadding(dp(12), dp(8), dp(12), dp(8))
            background = GradientDrawable().apply {
                cornerRadius = dp(10).toFloat()
                setColor(0xe6050508.toInt())
                setStroke(dp(1), 0xff64479a.toInt())
            }
            visibility = View.GONE
        }
        header.addView(technicalDetails, LinearLayout.LayoutParams(-2, -2).apply { topMargin = dp(6) })
        controlsOverlay.addView(header, FrameLayout.LayoutParams(-1, -2, Gravity.TOP))
        clockView = TextView(this).apply {
            gravity = Gravity.END
            textSize = 13f
            typeface = android.graphics.Typeface.MONOSPACE
            setTextColor(0xffe7e2ee.toInt())
        }
        bottom.addView(clockView, LinearLayout.LayoutParams(-1, -2))
        timeBar = DefaultTimeBar(this).apply {
            setPlayedColor(0xff8b5cf6.toInt())
            setScrubberColor(Color.TRANSPARENT)
            setBufferedColor(0x88ffffff.toInt())
            setUnplayedColor(0x40ffffff)
            setOnFocusChangeListener { _, focused ->
                setScrubberColor(if (focused || scrubbing) Color.WHITE else Color.TRANSPARENT)
            }
            setContentDescription("Posição de reprodução")
            addListener(object : TimeBar.OnScrubListener {
                override fun onScrubStart(timeBar: TimeBar, position: Long) {
                    scrubbing = true
                    setScrubberColor(Color.WHITE)
                    showControls()
                    updateClock(position)
                }
                override fun onScrubMove(timeBar: TimeBar, position: Long) = updateClock(position)
                override fun onScrubStop(timeBar: TimeBar, position: Long, canceled: Boolean) {
                    scrubbing = false
                    setScrubberColor(if (this@apply.hasFocus()) Color.WHITE else Color.TRANSPARENT)
                    if (!canceled && player.isCurrentMediaItemSeekable) player.seekTo(position)
                    showControls()
                }
            })
        }
        bottom.addView(timeBar, LinearLayout.LayoutParams(-1, dp(30)))
        val row = LinearLayout(this).apply {
            gravity = Gravity.CENTER
        }
        bottom.addView(row, LinearLayout.LayoutParams(-1, -2))
        iconControl(row, R.drawable.player_rewind, "Retroceder 10 segundos") { skip(-10_000) }
        playPause = iconControl(row, R.drawable.player_play, "Reproduzir", emphasized = true) {
            if (player.playWhenReady) player.pause() else player.play()
        }
        iconControl(row, R.drawable.player_forward, "Avançar 10 segundos") { skip(10_000) }
        iconControl(row, R.drawable.player_audio, "Faixa de áudio") { showTracks(C.TRACK_TYPE_AUDIO) }
        iconControl(row, R.drawable.player_captions, "Legendas") { showTracks(C.TRACK_TYPE_TEXT) }
        control(row, "Info") {
            technicalDetails.visibility = if (technicalDetails.visibility == View.VISIBLE) View.GONE else View.VISIBLE
            updateTechnicalInfo()
        }
        val syncRow = LinearLayout(this).apply { gravity = Gravity.CENTER }
        syncControls = HorizontalScrollView(this).apply {
            isHorizontalScrollBarEnabled = false
            isFillViewport = true
            addView(syncRow)
        }
        bottom.addView(syncControls)
        val syncLabel = TextView(this).apply {
            text = "Sincronia de voz"
            setTextColor(Color.WHITE)
            setPadding(0, 0, dp(10), 0)
        }
        syncRow.addView(syncLabel)
        for ((index, step) in listOf(-0.5, -0.1, 0.0, 0.1, 0.5).withIndex()) {
            val control = control(syncRow, label(step)) {
                offset = if (step == 0.0) 0.0 else (offset + step).coerceIn(-60.0, 60.0)
                center.text = label(offset)
                handler.removeCallbacks(applySync)
                handler.postDelayed(applySync, 300)
            }
            if (index == 2) {
                center = control
                center.contentDescription = "Zerar atraso de áudio"
            }
        }
        controlsOverlay.visibility = View.GONE
        setContentView(root)
        syncControls.visibility = View.GONE
        val payload = intent.getStringExtra(EXTRA_PLAYBACK)
        val direct = payload?.takeIf { it.length <= 65_536 }?.let {
            runCatching { directMedia(JSONObject(it), 0L) }.getOrNull()
        }
        if (direct != null) {
            start(direct)
        } else if (intent.data == null) {
            AlertDialog.Builder(this).setTitle("MeuStreamMux Player")
                .setMessage("Abra um vídeo no Nuvio e selecione MeuStreamMux Player. Para fontes MeuStreamMux, use o endereço do servidor na rede local.")
                .setPositiveButton("Fechar") { _, _ -> finish() }
                .setOnCancelListener { finish() }.show()
        } else {
            open(intent.data, intent.type)
        }
    }

    private fun dp(value: Int) = (value * resources.displayMetrics.density).toInt()

    private var badgeLabels = emptyList<String>()

    private fun updateTechnicalInfo() {
        if (!::technicalBadges.isInitialized || controlsOverlay.visibility != View.VISIBLE) return
        fun selected(type: Int): Format? {
            return player.currentTracks.groups.filter { it.type == type }
                .flatMap { group -> (0 until group.length).filter { group.isTrackSelected(it) }
                    .map { group.getTrackFormat(it) } }.singleOrNull()
        }
        val video = player.videoFormat ?: selected(C.TRACK_TYPE_VIDEO)
        val audio = player.audioFormat ?: selected(C.TRACK_TYPE_AUDIO)
        val width = player.videoSize.width.takeIf { it > 0 } ?: video?.width ?: 0
        val height = player.videoSize.height.takeIf { it > 0 } ?: video?.height ?: 0
        val resolution = when {
            height == 2160 -> "4K 2160p"
            width >= 3840 && height in 1..2159 -> "4K"
            height > 0 -> "${height}p"
            else -> null
        }
        val videoCodec = codecName(video)
        val audioCodec = codecName(audio)
        val color = video?.colorInfo
        val hdr = when {
            video?.sampleMimeType == "video/dolby-vision" ||
                video?.codecs?.substringBefore('.')?.lowercase(Locale.ROOT) in DOLBY_VISION_CODES -> "Dolby Vision"
            color?.colorTransfer == C.COLOR_TRANSFER_HLG -> "HLG"
            color?.colorTransfer == C.COLOR_TRANSFER_ST2084 ->
                if (color?.hdrStaticInfo != null) "HDR10" else "HDR (PQ)"
            else -> null
        }
        val language = audio?.language?.takeIf { it.isNotBlank() && !it.equals("und", true) }?.let {
            when (it.lowercase(Locale.ROOT).replace('_', '-')) {
                "pt-br", "por-br" -> "PT-BR"
                "pt", "por" -> "PT"
                else -> it.uppercase(Locale.ROOT)
            }
        }
        val fps = video?.frameRate?.takeIf { it.isFinite() && it > 0 }?.let {
            String.format(Locale.ROOT, "%.2f fps", it)
        }
        val videoBitrate = bitrate(video)
        val groups = listOfNotNull(
            resolution,
            listOfNotNull(videoCodec, hdr).joinToString(" · ").ifBlank { null },
            listOfNotNull(audioCodec, language).joinToString(" · ").ifBlank { null },
            listOfNotNull(fps, videoBitrate).joinToString(" • ").ifBlank { null }
        )
        if (groups != badgeLabels) {
            badgeLabels = groups
            technicalBadges.removeAllViews()
            groups.forEach { label ->
                technicalBadges.addView(TextView(this).apply {
                    text = label
                    textSize = 12f
                    setTextColor(0xffeee9f6.toInt())
                    setPadding(dp(8), dp(3), dp(8), dp(3))
                    background = GradientDrawable().apply {
                        cornerRadius = dp(8).toFloat()
                        setColor(0xd9251d35.toInt())
                    }
                }, LinearLayout.LayoutParams(-2, -2).apply { marginEnd = dp(6) })
            }
        }
        if (technicalDetails.visibility == View.VISIBLE) {
            val dimensions = if (width > 0 && height > 0) "$width × $height" else resolution
            val channels = audio?.channelCount?.takeIf { it > 0 }?.let { "$it canais" }
            val sampleRate = audio?.sampleRate?.takeIf { it > 0 }?.let { "$it Hz" }
            val videoFields = listOfNotNull(dimensions, videoCodec, hdr, fps, videoBitrate, video?.codecs)
            val audioFields = listOfNotNull(audioCodec, language, channels, sampleRate, bitrate(audio))
            val details = "Vídeo  ${videoFields.joinToString(" · ").ifBlank { "Dados indisponíveis" }}\n" +
                "Áudio  ${audioFields.joinToString(" · ").ifBlank { "Dados indisponíveis" }}"
            if (technicalDetails.text != details) technicalDetails.text = details
        }
    }

    private fun bitrate(format: Format?): String? {
        format ?: return null
        val average = format.averageBitrate > 0
        val value = if (average) format.averageBitrate else format.peakBitrate
        if (value <= 0) return null
        val rate = if (value >= 1_000_000) String.format(Locale.ROOT, "%.1f Mbps", value / 1_000_000.0)
        else String.format(Locale.ROOT, "%.0f kbps", value / 1_000.0)
        return if (average) rate else "$rate pico"
    }

    private fun codecName(format: Format?): String? = when (val mime = format?.sampleMimeType) {
        "video/hevc" -> "HEVC"
        "video/avc" -> "H.264"
        "video/dolby-vision" -> "Dolby Vision"
        "video/av01" -> "AV1"
        "video/x-vnd.on2.vp9" -> "VP9"
        "audio/eac3" -> "EAC3"
        "audio/eac3-joc" -> "EAC3 Atmos"
        "audio/ac3" -> "AC3"
        "audio/mp4a-latm" -> "AAC"
        "audio/true-hd" -> "TrueHD"
        "audio/vnd.dts" -> "DTS"
        "audio/vnd.dts.hd" -> "DTS-HD"
        "audio/opus" -> "Opus"
        "audio/flac" -> "FLAC"
        "audio/mpeg" -> "MP3"
        else -> mime?.substringAfter('/')?.uppercase(Locale.ROOT)
    }
    private fun iconControl(
        row: LinearLayout, icon: Int, label: String, emphasized: Boolean = false, action: () -> Unit
    ): ImageButton = ImageButton(this).apply {
        contentDescription = label
        setImageResource(icon)
        isFocusable = true
        background = controlBackground(emphasized)
        val size = dp(if (emphasized) 48 else 40)
        row.addView(this, LinearLayout.LayoutParams(size, size).apply { setMargins(dp(4), dp(2), dp(4), dp(2)) })
        setOnClickListener { showControls(); action() }
    }

    private fun control(row: LinearLayout, label: String, action: () -> Unit): Button = Button(this).apply {
        text = label
        isAllCaps = false
        setTextColor(Color.WHITE)
        minimumWidth = 0
        minWidth = 0
        setPadding(dp(10), 0, dp(10), 0)
        background = controlBackground()
        layoutParams = LinearLayout.LayoutParams(-2, dp(40)).apply { marginEnd = dp(6) }
        setOnClickListener { showControls(); action() }
        row.addView(this)
    }

    private fun showControls() {
        val wasHidden = controlsOverlay.visibility != View.VISIBLE
        controlsOverlay.visibility = View.VISIBLE
        if (wasHidden) playPause.requestFocus()
        handler.removeCallbacks(tick)
        handler.post(tick)
        handler.removeCallbacks(hideControls)
        handler.postDelayed(hideControls, 3_000)
    }

    private fun skip(delta: Long) {
        if (!player.isCurrentMediaItemSeekable) return
        val lastPosition = player.duration.takeIf { it > 0 } ?: Long.MAX_VALUE
        player.seekTo((player.currentPosition + delta).coerceIn(0, lastPosition))
    }

    private fun updateClock(position: Long) {
        fun time(ms: Long): String {
            if (ms < 0) return "00:00"
            val total = ms / 1000
            val hours = total / 3600
            val minutes = total / 60 % 60
            val seconds = total % 60
            return if (hours > 0) String.format(Locale.ROOT, "%d:%02d:%02d", hours, minutes, seconds)
            else String.format(Locale.ROOT, "%02d:%02d", minutes, seconds)
        }
        clockView.text = "${time(position)} / ${time(player.duration)}"
    }

    override fun dispatchKeyEvent(event: KeyEvent): Boolean {
        if (event.action == KeyEvent.ACTION_DOWN && event.keyCode != KeyEvent.KEYCODE_BACK && !dialogOpen) {
            val wasHidden = controlsOverlay.visibility != View.VISIBLE
            showControls()
            if (wasHidden && event.keyCode in KeyEvent.KEYCODE_DPAD_UP..KeyEvent.KEYCODE_DPAD_CENTER) return true
        }
        return super.dispatchKeyEvent(event)
    }

    override fun dispatchTouchEvent(event: MotionEvent): Boolean {
        if (event.action == MotionEvent.ACTION_DOWN && !dialogOpen) showControls()
        return super.dispatchTouchEvent(event)
    }
    private fun controlBackground(emphasized: Boolean = false) = StateListDrawable().apply {
        fun shape(fill: Int, border: Int) = GradientDrawable().apply {
            setColor(fill)
            setStroke(dp(2), border)
            cornerRadius = dp(24).toFloat()
        }
        addState(intArrayOf(android.R.attr.state_focused), shape(0xff503889.toInt(), 0xffe6d8ff.toInt()))
        addState(intArrayOf(), shape(if (emphasized) 0xff7048ca.toInt() else 0x332a2039, Color.TRANSPARENT))
    }
    private fun label(seconds: Double): String = if (kotlin.math.abs(seconds) < 0.05) "0.0s"
        else String.format(Locale.ROOT, "%+.1fs", seconds)

    private fun notice(message: String) {
        if (!isFinishing && !isDestroyed) Toast.makeText(this, message, Toast.LENGTH_LONG).show()
    }

    private fun open(raw: Uri?, mime: String?) {
        val uri = if (raw?.scheme == "meustreammux") {
            raw.takeIf { it.host == "play" }?.getQueryParameter("url")?.let(Uri::parse)
        } else raw
        if (uri == null || uri.scheme !in setOf("http", "https", "file", "content")) {
            notice("Link de reprodução inválido.")
            finish()
            return
        }
        val http = uri.toString().toHttpUrlOrNull()
        val path = http?.encodedPath.orEmpty()
        val streamList = STREAM_PATH.matches(path)
        val card = CARD_PATH.matchEntire(path)
        if (http == null || http.port !in setOf(7000, 7001) || (!streamList && card == null)) {
            start(Media(video = uri, mime = mime))
            return
        }
        val base = http.newBuilder().query(null).fragment(null)
        val resolveUrl = base.encodedPath("/api/player/resolve").addQueryParameter("url", http.toString()).build()
        val metaUrl = card?.let {
            http.newBuilder().query(null).fragment(null).encodedPath("/api/player/meta/" + it.groupValues[1]).build()
        }
        val seconds = (card?.groupValues?.get(2)?.toDoubleOrNull() ?: http.queryParameter("start")?.toDoubleOrNull() ?: 0.0)
            .takeIf { it.isFinite() && it >= 0 } ?: 0.0
        val startMs = (seconds.coerceAtMost(999999.0) * 1000).roundToLong()
        fun fallback() {
            if (!streamList) {
                start(Media(video = uri, mime = MimeTypes.APPLICATION_M3U8))
                return
            }
            requestJson(http) { data ->
                val streams = data?.optJSONArray("streams")
                val candidate = (0 until (streams?.length() ?: 0)).firstNotNullOfOrNull { index ->
                    val item = streams?.optJSONObject(index)
                    playbackUrl(http, item?.optString("url").orEmpty())?.let { Uri.parse(it.toString()) }
                }
                if (candidate == null) notice("Nenhuma fonte reproduzível. Confira o servidor no PC e atualize a lista.")
                else start(Media(video = candidate))
            }
        }
        requestJson(resolveUrl) { data ->
            val direct = directMedia(data, startMs)
            when {
                direct != null -> start(direct)
                metaUrl != null -> requestJson(metaUrl, timeoutMs = 3000) { meta ->
                    directMedia(meta, startMs)?.let(::start) ?: fallback()
                }
                else -> fallback()
            }
        }
    }

    private fun playbackUrl(server: HttpUrl, value: String): HttpUrl? {
        if (value.isBlank()) return null
        val target = server.resolve(value) ?: return null
        if (target.host in setOf("localhost", "127.0.0.1") && target.port == server.port &&
            CARD_PATH.matches(target.encodedPath)) {
            return target.newBuilder().scheme(server.scheme).host(server.host).port(server.port).build()
        }
        return target
    }

    private fun requestJson(url: HttpUrl, timeoutMs: Int = 18_000, onResult: (JSONObject?) -> Unit) {
        fun deliver(data: JSONObject?) = runOnUiThread {
            if (!isDestroyed && !isFinishing) onResult(data)
        }
        resolveCall = resolver.newCall(Request.Builder().url(url).build()).also { call ->
            call.timeout().timeout(timeoutMs.toLong(), TimeUnit.MILLISECONDS)
            call.enqueue(object : Callback {
                override fun onFailure(call: Call, e: IOException) {
                    deliver(null)
                }
                override fun onResponse(call: Call, response: Response) {
                    val data = response.use {
                        if (!it.isSuccessful) null else runCatching {
                            JSONObject(it.peekBody(512 * 1024L).string())
                        }.getOrNull()
                    }
                    deliver(data)
                }
            })
        }
    }

    private fun directMedia(data: JSONObject?, fallbackStartMs: Long): Media? {
        data ?: return null
        val video = data.optString("videoUrl").toHttpUrlOrNull() ?: return null
        val audio = data.optString("audioUrl").takeUnless { it.isBlank() || it == "null" }
        val audioUrl = audio?.toHttpUrlOrNull()
        if (audio != null && audioUrl == null) return null
        val offsetSeconds = data.optDouble("offsetSeconds", 0.0).takeIf { it.isFinite() } ?: 0.0
        val startMs = data.optDouble("startSeconds").takeIf { it.isFinite() && it >= 0 }
            ?.let { (it.coerceAtMost(999999.0) * 1000).roundToLong() } ?: fallbackStartMs
        return Media(Uri.parse(video.toString()), audioUrl?.let { Uri.parse(it.toString()) },
            data.optString("title"), headers(data, "videoHeaders"), headers(data, "audioHeaders"),
            data.optInt("audioTrackOrdinal", -1), offsetSeconds, startMs)
    }

    private fun headers(data: JSONObject, key: String): Map<String, String> {
        val objectValue = data.optJSONObject(key) ?: return emptyMap()
        return objectValue.keys().asSequence().associateWith { objectValue.getString(it) }
    }

    private fun start(value: Media) {
        media = value
        offset = value.offset
        titleView.text = value.title.ifBlank {
            intent.getCharSequenceExtra(Intent.EXTRA_TITLE)?.toString().orEmpty()
        }
        titleView.visibility = if (titleView.text.isBlank()) View.GONE else View.VISIBLE
        center.text = label(offset)
        syncControls.visibility = if (value.audio == null) View.GONE else View.VISIBLE
        selectAudio = value.audioOrdinal >= 0
        prepare(value.startMs, true)
        showControls()
    }

    private fun source(uri: Uri, headers: Map<String, String>, mime: String?): MediaSource {
        val network = OkHttpDataSource.Factory(client)
            .setUserAgent("Mozilla/5.0 (Windows NT 10.0; Win64; x64) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/131.0.0.0 Safari/537.36")
            .setDefaultRequestProperties(headers)
        val item = MediaItem.Builder().setUri(uri)
        val path = uri.path.orEmpty()
        if (mime.equals("application/x-mpegURL", true) || mime.equals(MimeTypes.APPLICATION_M3U8, true) ||
            path.endsWith(".m3u8", true) || path.endsWith("/stream/", true)) {
            item.setMimeType(MimeTypes.APPLICATION_M3U8)
        }
        return DefaultMediaSourceFactory(DefaultDataSource.Factory(this, network)).createMediaSource(item.build())
    }

    private fun prepare(position: Long, play: Boolean) {
        val value = media ?: return
        val video = source(value.video, value.videoHeaders, value.mime)
        val combined = value.audio?.let {
            val externalAudio = FilteringMediaSource(source(it, value.audioHeaders, null), C.TRACK_TYPE_AUDIO)
            MergingMediaSource(true, false,
                FilteringMediaSource(video, setOf(C.TRACK_TYPE_VIDEO, C.TRACK_TYPE_TEXT)),
                ShiftedAudio(externalAudio, (offset * 1_000_000).roundToLong()))
        } ?: video
        player.setMediaSource(combined, position)
        player.playWhenReady = play
        player.prepare()
    }

    private fun choose(type: Int, override: TrackSelectionOverride?) {
        val params = player.trackSelectionParameters.buildUpon().clearOverridesOfType(type)
            .setTrackTypeDisabled(type, override == null)
        if (override != null) params.addOverride(override)
        player.trackSelectionParameters = params.build()
    }

    private fun showTracks(type: Int) {
        val choices = player.currentTracks.groups.filter { it.type == type }.flatMap { group ->
            (0 until group.length).filter { group.isTrackSupported(it) }.map { group to it }
        }
        val labels = choices.mapIndexed { ordinal, (group, index) ->
            val format = group.getTrackFormat(index)
            format.label ?: format.language ?: "Faixa ${ordinal + 1}"
        }
        dialogOpen = true
        AlertDialog.Builder(this).setTitle(if (type == C.TRACK_TYPE_AUDIO) "Áudio" else "Legendas")
            .setItems((labels + "Desligar").toTypedArray()) { _, index ->
                val track = choices.getOrNull(index)
                choose(type, track?.let { TrackSelectionOverride(it.first.mediaTrackGroup, it.second) })
            }.setOnDismissListener {
                dialogOpen = false
                showControls()
            }.show()
    }

    override fun onStop() {
        player.pause()
        super.onStop()
    }

    override fun onDestroy() {
        resolveCall?.cancel()
        handler.removeCallbacksAndMessages(null)
        surface.player = null
        player.release()
        super.onDestroy()
    }

    private class ShiftedAudio(child: MediaSource, private val delayUs: Long) : WrappingMediaSource(child) {
        override fun onChildSourceInfoRefreshed(newTimeline: Timeline) {
            refreshSourceInfo(object : ForwardingTimeline(newTimeline) {
                override fun getPeriod(index: Int, period: Timeline.Period, setIds: Boolean): Timeline.Period {
                    // MergingMediaSource translates child timestamps into the first source's timeline.
                    return super.getPeriod(index, period, setIds).apply { positionInWindowUs += delayUs }
                }
            })
        }
    }

    companion object {
        private val DOLBY_VISION_CODES = setOf("dvhe", "dvh1", "dvav", "dva1", "dav1")
        const val EXTRA_PLAYBACK = "com.meustreammux.android.PLAYBACK"
        private val STREAM_PATH = Regex("^/(?:[^/]+/){0,2}stream/(movie|series)/[^/]+\\.json$")
        private val CARD_PATH = Regex("^/hls/([\\w.-]{1,395})(?:/at/(\\d+(?:\\.\\d+)?))?/index\\.m3u8$")
    }
}
