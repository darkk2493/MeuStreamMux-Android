package com.meustreammux.android

import android.app.Activity
import android.app.AlertDialog
import android.graphics.Color
import android.graphics.drawable.GradientDrawable
import android.graphics.drawable.StateListDrawable
import android.net.Uri
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.view.Gravity
import android.view.View
import android.view.WindowManager
import android.widget.Button
import android.widget.FrameLayout
import android.widget.HorizontalScrollView
import android.widget.LinearLayout
import android.widget.Toast
import androidx.media3.common.C
import androidx.media3.common.MediaItem
import androidx.media3.common.MimeTypes
import androidx.media3.common.PlaybackException
import androidx.media3.common.Player
import androidx.media3.common.Timeline
import androidx.media3.common.TrackSelectionOverride
import androidx.media3.common.Tracks
import androidx.media3.common.util.UnstableApi
import androidx.media3.datasource.DefaultDataSource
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
import okhttp3.Call
import okhttp3.Callback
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

    private val client = OkHttpClient.Builder().connectTimeout(8, TimeUnit.SECONDS)
        .readTimeout(25, TimeUnit.SECONDS).build()
    private val handler = Handler(Looper.getMainLooper())
    private lateinit var player: ExoPlayer
    private lateinit var surface: PlayerView
    private lateinit var toolbar: HorizontalScrollView
    private lateinit var center: Button
    private val syncButtons = mutableListOf<Button>()
    private var media: Media? = null
    private var resolveCall: Call? = null
    private var offset = 0.0
    private var selectAudio = false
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
                if (!selectAudio) return
                val choices = tracks.groups.filter { it.type == C.TRACK_TYPE_AUDIO }
                    .flatMap { group -> (0 until group.length).map { group to it } }
                val (group, index) = choices.getOrNull(media?.audioOrdinal ?: -1) ?: return
                selectAudio = false
                if (group.isTrackSupported(index)) choose(C.TRACK_TYPE_AUDIO, TrackSelectionOverride(group.mediaTrackGroup, index))
            }
            override fun onPlayerError(error: PlaybackException) {
                notice("Falha na reprodução (" + error.errorCodeName + ").")
            }
        })

        surface = PlayerView(this).apply {
            player = this@PlayerActivity.player
            controllerShowTimeoutMs = 3_000
        }
        val root = FrameLayout(this).apply { setBackgroundColor(0xff050508.toInt()) }
        root.addView(surface, FrameLayout.LayoutParams(-1, -1))
        toolbar = HorizontalScrollView(this).apply {
            isFillViewport = false
            isHorizontalScrollBarEnabled = false
        }
        val controls = LinearLayout(this).apply {
            gravity = Gravity.CENTER_VERTICAL
            setBackgroundColor(0xe6050508.toInt())
        }
        fun button(label: String, action: () -> Unit): Button = Button(this).apply {
            text = label
            isAllCaps = false
            setTextColor(Color.WHITE)
            background = StateListDrawable().apply {
                addState(intArrayOf(android.R.attr.state_focused), pill(0xff38bdf8.toInt()))
                addState(intArrayOf(), pill(0xff8b5cf6.toInt()))
            }
            layoutParams = LinearLayout.LayoutParams(-2, -2).apply { marginEnd = dp(4) }
            setOnClickListener { surface.showController(); action() }
            controls.addView(this)
        }
        for ((index, step) in listOf(-0.5, -0.1, 0.0, 0.1, 0.5).withIndex()) {
            val control = button(label(step)) {
                offset = if (step == 0.0) 0.0 else (offset + step).coerceIn(-60.0, 60.0)
                center.text = label(offset)
                handler.removeCallbacks(applySync)
                handler.postDelayed(applySync, 300)
            }
            if (index == 2) center = control
            syncButtons += control
        }
        button("Áudio") { showTracks(C.TRACK_TYPE_AUDIO) }
        button("Legendas") { showTracks(C.TRACK_TYPE_TEXT) }
        toolbar.addView(controls)
        root.addView(toolbar, FrameLayout.LayoutParams(-2, -2, Gravity.TOP or Gravity.END).apply {
            topMargin = dp(12)
            marginEnd = dp(12)
        })
        toolbar.visibility = View.GONE
        surface.setControllerVisibilityListener(PlayerView.ControllerVisibilityListener { visibility ->
            if (visibility != View.VISIBLE && toolbar.hasFocus()) surface.requestFocus()
            toolbar.visibility = visibility
        })
        setContentView(root)
        syncButtons.forEach { it.visibility = View.GONE }
        open(intent.data, intent.type)
    }

    private fun dp(value: Int) = (value * resources.displayMetrics.density).toInt()
    private fun pill(border: Int) = GradientDrawable().apply {
        setColor(0xff11101b.toInt())
        setStroke(dp(2), border)
        cornerRadius = dp(8).toFloat()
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
        if (uri.host !in setOf("localhost", "127.0.0.1") || uri.port != 7000 ||
            !(uri.path.orEmpty().contains("/stream/") || uri.path.orEmpty().startsWith("/hls/"))) {
            start(Media(video = uri, mime = mime))
            return
        }
        val endpoint = Uri.parse("http://127.0.0.1:7000/api/player/resolve").buildUpon()
            .appendQueryParameter("url", uri.toString()).build()
        resolveCall = client.newBuilder().followRedirects(false).callTimeout(22, TimeUnit.SECONDS).build()
            .newCall(Request.Builder().url(endpoint.toString()).build())
        resolveCall?.enqueue(object : Callback {
            override fun onFailure(call: Call, e: IOException) {
                if (!call.isCanceled()) runOnUiThread { notice("Inicie o servidor Player TV na porta 7000 e atualize as fontes.") }
            }
            override fun onResponse(call: Call, response: Response) {
                val resolved = response.use {
                    if (!it.isSuccessful) null else runCatching {
                        val data = JSONObject(it.body?.string().orEmpty())
                        Media(Uri.parse(data.getString("videoUrl")), data.optString("audioUrl")
                            .takeIf { value -> value.isNotBlank() && value != "null" }?.let(Uri::parse),
                            data.optString("title"), headers(data, "videoHeaders"), headers(data, "audioHeaders"),
                            data.optInt("audioTrackOrdinal", -1), data.optDouble("offsetSeconds", 0.0),
                            (data.optDouble("startSeconds", 0.0) * 1000).roundToLong())
                    }.getOrNull()
                }
                runOnUiThread {
                    if (isDestroyed || isFinishing) return@runOnUiThread
                    if (resolved == null) notice("Par direto indisponível. Atualize as fontes no Nuvio.")
                    else start(resolved)
                }
            }
        })
    }

    private fun headers(data: JSONObject, key: String): Map<String, String> {
        val objectValue = data.optJSONObject(key) ?: return emptyMap()
        return objectValue.keys().asSequence().associateWith { objectValue.getString(it) }
    }

    private fun start(value: Media) {
        media = value
        offset = value.offset
        center.text = label(offset)
        syncButtons.forEach { it.visibility = if (value.audio == null) View.GONE else View.VISIBLE }
        selectAudio = value.audioOrdinal >= 0
        prepare(value.startMs, true)
        surface.showController()
    }

    private fun source(uri: Uri, headers: Map<String, String>, mime: String?): MediaSource {
        val network = OkHttpDataSource.Factory(client).setDefaultRequestProperties(headers)
        val item = MediaItem.Builder().setUri(uri)
        if (mime.equals("application/x-mpegURL", true) || mime.equals(MimeTypes.APPLICATION_M3U8, true)) {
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
        AlertDialog.Builder(this).setTitle(if (type == C.TRACK_TYPE_AUDIO) "Áudio" else "Legendas")
            .setItems((labels + "Desligar").toTypedArray()) { _, index ->
                val track = choices.getOrNull(index)
                choose(type, track?.let { TrackSelectionOverride(it.first.mediaTrackGroup, it.second) })
                surface.showController()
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
}
