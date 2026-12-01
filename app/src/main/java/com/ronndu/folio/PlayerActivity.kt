package com.ronndu.folio

import android.content.pm.ActivityInfo
import android.graphics.Color
import android.graphics.Typeface
import android.graphics.drawable.GradientDrawable
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.media.MediaMetadataRetriever
import android.media.MediaPlayer
import androidx.core.graphics.ColorUtils
import java.util.concurrent.Executors
import android.net.Uri
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.os.PowerManager
import android.view.Gravity
import android.view.View
import android.view.ViewGroup
import android.view.WindowManager
import android.widget.FrameLayout
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.MediaController
import android.widget.SeekBar
import android.widget.TextView
import android.widget.VideoView
import androidx.appcompat.app.AppCompatActivity
import java.io.File

/** Reproductor propio de audio y video. */
class PlayerActivity : AppCompatActivity() {
    private lateinit var pal: Pal
    private var items: Array<String> = emptyArray()
    private var names: Array<String> = emptyArray()
    private var idx = 0
    private var isVideo = false
    private val ui = Handler(Looper.getMainLooper())

    // audio
    private var mp: MediaPlayer? = null
    private var ready = false
    private var repeat = 0
    private lateinit var seek: SeekBar
    private lateinit var tvName: TextView
    private lateinit var tvSub: TextView
    private lateinit var tvCur: TextView
    private lateinit var tvTot: TextView
    private lateinit var btnPlay: ImageView
    private lateinit var btnRep: ImageView
    private lateinit var cover: ImageView
    private lateinit var rootBox: LinearLayout
    private val pool = Executors.newSingleThreadExecutor()
    private var gen = 0

    // video
    private lateinit var vv: VideoView

    private fun fmt(ms: Int) = String.format("%d:%02d", ms / 60000, ms / 1000 % 60)

    override fun onCreate(b: Bundle?) {
        super.onCreate(b)
        pal = T.cur(this)
        window.statusBarColor = pal.bar
        window.navigationBarColor = pal.bg
        window.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
        items = intent.getStringArrayExtra("uris") ?: emptyArray()
        names = intent.getStringArrayExtra("names") ?: emptyArray()
        idx = intent.getIntExtra("idx", 0).coerceIn(0, (items.size - 1).coerceAtLeast(0))
        isVideo = intent.getBooleanExtra("video", false)
        if (items.isEmpty()) { finish(); return }
        if (isVideo) buildVideo() else buildAudio()
    }

    // ---------- AUDIO ----------
    private fun round(g: String, size: Int, fill: Int, glyphFg: Int, hole: Int): ImageView {
        val v = glyph(g, glyphFg, hole)
        if (fill != 0) v.background = GradientDrawable().apply { shape = GradientDrawable.OVAL; setColor(fill) }
        val pd = dp(size) / 4
        v.setPadding(pd, pd, pd, pd)
        return v
    }

    private fun buildAudio() {
        val root = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL; gravity = Gravity.CENTER_HORIZONTAL
            setPadding(dp(24), dp(40), dp(24), dp(28))
            background = GradientDrawable(GradientDrawable.Orientation.TOP_BOTTOM, intArrayOf(pal.bar, pal.bg))
        }
        rootBox = root
        cover = iconTile("aud", 280, 30, false, true)
        cover.elevation = dp(12).toFloat()
        root.addView(cover, dp(280), dp(280))
        tvName = TextView(this).apply {
            textSize = 20f; setTextColor(pal.tx); gravity = Gravity.CENTER; maxLines = 2
            setPadding(0, dp(28), 0, dp(4)); setTypeface(typeface, Typeface.BOLD)
        }
        tvSub = TextView(this).apply { textSize = 13f; setTextColor(pal.sub); gravity = Gravity.CENTER }
        root.addView(tvName, ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT)
        root.addView(tvSub, ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT)
        seek = SeekBar(this).apply {
            progressTintList = android.content.res.ColorStateList.valueOf(pal.ac)
            thumbTintList = android.content.res.ColorStateList.valueOf(pal.ac)
            setOnSeekBarChangeListener(object : SeekBar.OnSeekBarChangeListener {
                override fun onProgressChanged(sb: SeekBar?, p: Int, fromUser: Boolean) { if (fromUser && ready) mp?.seekTo(p) }
                override fun onStartTrackingTouch(sb: SeekBar?) {}
                override fun onStopTrackingTouch(sb: SeekBar?) {}
            })
        }
        root.addView(seek, LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT).apply { topMargin = dp(24) })
        tvCur = TextView(this).apply { textSize = 12f; setTextColor(pal.sub); text = "0:00" }
        tvTot = TextView(this).apply { textSize = 12f; setTextColor(pal.sub); text = "0:00" }
        val times = LinearLayout(this)
        times.addView(tvCur, LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f))
        times.addView(tvTot)
        root.addView(times, ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT)

        btnRep = round("repeat", 52, 0, pal.tx, pal.bg).apply { alpha = .4f; setOnClickListener { cycleRepeat() } }
        val prev = round("prev", 56, 0, pal.tx, pal.bg).apply { setOnClickListener { prev() } }
        btnPlay = round("play", 80, pal.ac, Color.BLACK, pal.ac).apply { setOnClickListener { toggle() } }
        val next = round("next", 56, 0, pal.tx, pal.bg).apply { setOnClickListener { next(false) } }
        val ctl = LinearLayout(this).apply { gravity = Gravity.CENTER_VERTICAL }
        ctl.addView(btnRep, dp(52), dp(52))
        ctl.addView(prev, dp(56), dp(56))
        ctl.addView(btnPlay, LinearLayout.LayoutParams(dp(80), dp(80)).apply { setMargins(dp(10), 0, dp(10), 0) })
        ctl.addView(next, dp(56), dp(56))
        ctl.addView(View(this), dp(52), dp(52))
        root.addView(ctl, LinearLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT).apply { topMargin = dp(24) })
        setContentView(root)
        ui.post(tick)
        load(idx)
    }

    private val tick = object : Runnable {
        override fun run() {
            val m = mp
            if (m != null && ready) {
                try { seek.progress = m.currentPosition; tvCur.text = fmt(m.currentPosition) } catch (e: Exception) { }
            }
            ui.postDelayed(this, 500)
        }
    }

    private fun load(i: Int) {
        idx = i; ready = false
        val g = ++gen
        loadMeta(i, g)
        mp?.release()
        tvName.text = names.getOrElse(i) { "" }
        tvSub.text = "${i + 1} de ${items.size}"
        seek.progress = 0; tvCur.text = "0:00"
        val m = MediaPlayer()
        mp = m
        try {
            val s = items[i]
            if (s.startsWith("/")) m.setDataSource(s) else m.setDataSource(this, Uri.parse(s))
            m.setWakeMode(this, PowerManager.PARTIAL_WAKE_LOCK)
            m.setOnCompletionListener { next(true) }
            m.setOnPreparedListener {
                ready = true
                seek.max = it.duration; tvTot.text = fmt(it.duration)
                it.start(); updPlay()
            }
            m.setOnErrorListener { _, _, _ -> toast("No se puede reproducir este archivo"); true }
            m.prepareAsync()
        } catch (e: Exception) { toast("No se puede reproducir este archivo") }
        updPlay()
    }

    private fun decodeBytes(d: ByteArray): Bitmap? {
        val o = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        BitmapFactory.decodeByteArray(d, 0, d.size, o)
        var s = 1
        while (o.outWidth / s > 1200 || o.outHeight / s > 1200) s *= 2
        return BitmapFactory.decodeByteArray(d, 0, d.size, BitmapFactory.Options().apply { inSampleSize = s })
    }

    private fun loadMeta(i: Int, g: Int) {
        val s = items[i]
        pool.execute {
            var bmp: Bitmap? = null
            var title: String? = null
            var artist: String? = null
            var album: String? = null
            val r = MediaMetadataRetriever()
            try {
                if (s.startsWith("/")) r.setDataSource(s) else r.setDataSource(this, Uri.parse(s))
                val d = r.embeddedPicture
                if (d != null) bmp = decodeBytes(d)
                title = r.extractMetadata(MediaMetadataRetriever.METADATA_KEY_TITLE)
                artist = r.extractMetadata(MediaMetadataRetriever.METADATA_KEY_ARTIST)
                album = r.extractMetadata(MediaMetadataRetriever.METADATA_KEY_ALBUM)
            } catch (e: Exception) {
            } finally {
                try { r.release() } catch (e: Exception) { }
            }
            if (bmp == null && s.startsWith("/")) bmp = Thumbs.folderCover(File(s).parentFile)
            val b = bmp; val t = title; val a = artist; val al = album
            ui.post { if (g == gen) applyMeta(i, b, t, a, al) }
        }
    }

    private fun applyMeta(i: Int, b: Bitmap?, t: String?, a: String?, al: String?) {
        if (!t.isNullOrBlank()) tvName.text = t
        val sub = listOfNotNull(a, al).filter { it.isNotBlank() }.joinToString(" · ")
        tvSub.text = if (sub.isNotEmpty()) sub + "  ·  ${i + 1}/${items.size}" else "${i + 1} de ${items.size}"
        if (b != null) {
            cover.setPadding(0, 0, 0, 0)
            cover.scaleType = ImageView.ScaleType.CENTER_CROP
            cover.setImageBitmap(b)
            val avg = Bitmap.createScaledBitmap(b, 1, 1, true).getPixel(0, 0)
            rootBox.background = GradientDrawable(GradientDrawable.Orientation.TOP_BOTTOM, intArrayOf(ColorUtils.blendARGB(avg, Color.BLACK, .35f), pal.bg))
        } else {
            applyTile(cover, "aud", 280, 30, false, true)
            rootBox.background = GradientDrawable(GradientDrawable.Orientation.TOP_BOTTOM, intArrayOf(pal.bar, pal.bg))
        }
    }

    private fun updPlay() {
        btnPlay.setImageDrawable(Glyph(if (mp?.isPlaying == true && ready) "pause" else "play", Color.BLACK, pal.ac))
    }

    private fun toggle() {
        val m = mp ?: return
        if (!ready) return
        if (m.isPlaying) m.pause() else {
            if (m.currentPosition >= m.duration - 300) m.seekTo(0)
            m.start()
        }
        updPlay()
    }

    private fun next(auto: Boolean) {
        if (auto && repeat == 2) { mp?.seekTo(0); mp?.start(); updPlay(); return }
        if (idx < items.size - 1) load(idx + 1)
        else if (repeat == 1) load(0)
        else if (!auto) load(0)
        else updPlay()
    }

    private fun prev() {
        val m = mp
        if (m != null && ready && m.currentPosition > 3000) { m.seekTo(0); return }
        load(if (idx > 0) idx - 1 else items.size - 1)
    }

    private fun cycleRepeat() {
        repeat = (repeat + 1) % 3
        btnRep.setImageDrawable(Glyph(if (repeat == 2) "repeat1" else "repeat", pal.tx, pal.bg))
        btnRep.alpha = if (repeat == 0) .4f else 1f
        toast(listOf("Repetir: desactivado", "Repetir: toda la lista", "Repetir: una canción")[repeat])
    }

    // ---------- VIDEO ----------
    private fun buildVideo() {
        requestedOrientation = ActivityInfo.SCREEN_ORIENTATION_FULL_SENSOR
        val fl = FrameLayout(this).apply { setBackgroundColor(Color.BLACK) }
        vv = VideoView(this)
        fl.addView(vv, FrameLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT, Gravity.CENTER))
        tvName = TextView(this).apply {
            textSize = 15f; setTextColor(Color.WHITE); setBackgroundColor(0x88000000.toInt())
            setPadding(dp(14), dp(10), dp(14), dp(10)); maxLines = 1
        }
        fl.addView(tvName, FrameLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT, Gravity.TOP))
        val mc = MediaController(this)
        mc.setPrevNextListeners({ vplay(idx + 1) }, { vplay(idx - 1) })
        vv.setMediaController(mc)
        vv.setOnCompletionListener { if (idx < items.size - 1) vplay(idx + 1) }
        vv.setOnErrorListener { _, _, _ -> toast("No se puede reproducir este video"); true }
        setContentView(fl)
        vplay(idx)
    }

    private fun vplay(i: Int) {
        if (i < 0 || i >= items.size) return
        idx = i
        tvName.text = names.getOrElse(i) { "" }
        val s = items[i]
        vv.setVideoURI(if (s.startsWith("/")) Uri.fromFile(File(s)) else Uri.parse(s))
        vv.start()
    }

    override fun onPause() {
        super.onPause()
        if (isVideo && ::vv.isInitialized) vv.pause()
    }

    override fun onDestroy() {
        super.onDestroy()
        ui.removeCallbacksAndMessages(null)
        mp?.release(); mp = null
    }
}
