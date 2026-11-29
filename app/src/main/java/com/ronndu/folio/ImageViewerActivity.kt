package com.ronndu.folio

import android.content.Intent
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Color
import android.graphics.Matrix
import android.graphics.RectF
import android.net.Uri
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.view.GestureDetector
import android.view.Gravity
import android.view.MotionEvent
import android.view.ScaleGestureDetector
import android.view.View
import android.view.ViewGroup
import android.widget.FrameLayout
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.TextView
import androidx.appcompat.app.AppCompatActivity
import androidx.core.content.FileProvider
import java.io.File
import java.io.FileInputStream
import java.util.concurrent.Executors

/** Visor de imágenes propio: zoom con pellizco, doble toque, arrastrar y deslizar para cambiar. */
class ImageViewerActivity : AppCompatActivity() {
    private var items: Array<String> = emptyArray()
    private var names: Array<String> = emptyArray()
    private var idx = 0
    private val ui = Handler(Looper.getMainLooper())
    private val pool = Executors.newSingleThreadExecutor()
    private lateinit var iv: ImageView
    private lateinit var bar: LinearLayout
    private lateinit var tvName: TextView
    private val m = Matrix()
    private var bmp: Bitmap? = null
    private var minScale = 1f
    private var loadGen = 0

    override fun onCreate(b: Bundle?) {
        super.onCreate(b)
        window.statusBarColor = Color.BLACK
        window.navigationBarColor = Color.BLACK
        items = intent.getStringArrayExtra("uris") ?: emptyArray()
        names = intent.getStringArrayExtra("names") ?: emptyArray()
        idx = intent.getIntExtra("idx", 0).coerceIn(0, (items.size - 1).coerceAtLeast(0))
        if (items.isEmpty()) { finish(); return }
        val root = FrameLayout(this).apply { setBackgroundColor(Color.BLACK) }
        iv = ImageView(this).apply { scaleType = ImageView.ScaleType.MATRIX }
        root.addView(iv, ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT)
        tvName = TextView(this).apply { textSize = 15f; setTextColor(Color.WHITE); maxLines = 1 }
        bar = LinearLayout(this).apply {
            gravity = Gravity.CENTER_VERTICAL; setBackgroundColor(0x99000000.toInt()); setPadding(dp(16), dp(12), dp(12), dp(12))
        }
        bar.addView(tvName, LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f))
        bar.addView(glyph("share", Color.WHITE, Color.BLACK).apply { setOnClickListener { share() } }, dp(26), dp(26))
        root.addView(bar, FrameLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT, Gravity.TOP))
        setContentView(root)
        iv.setOnTouchListener { _, e -> sd.onTouchEvent(e); gd.onTouchEvent(e); true }
        iv.post { go(idx) }
    }

    private val sd by lazy {
        ScaleGestureDetector(this, object : ScaleGestureDetector.SimpleOnScaleGestureListener() {
            override fun onScale(d: ScaleGestureDetector): Boolean {
                val cs = curScale()
                val ns = (cs * d.scaleFactor).coerceIn(minScale, minScale * 8f)
                val f = ns / cs
                m.postScale(f, f, d.focusX, d.focusY); fix()
                return true
            }
        })
    }

    private val gd by lazy {
        GestureDetector(this, object : GestureDetector.SimpleOnGestureListener() {
            override fun onDown(e: MotionEvent) = true
            override fun onScroll(e1: MotionEvent?, e2: MotionEvent, dx: Float, dy: Float): Boolean {
                if (sd.isInProgress) return false
                m.postTranslate(-dx, -dy); fix()
                return true
            }
            override fun onDoubleTap(e: MotionEvent): Boolean {
                val cs = curScale()
                if (cs > minScale * 1.1f) fit() else { val f = minScale * 2.5f / cs; m.postScale(f, f, e.x, e.y); fix() }
                return true
            }
            override fun onFling(e1: MotionEvent?, e2: MotionEvent, vx: Float, vy: Float): Boolean {
                if (curScale() <= minScale * 1.05f && Math.abs(vx) > 1200 && Math.abs(vx) > Math.abs(vy)) {
                    go(if (vx < 0) idx + 1 else idx - 1)
                    return true
                }
                return false
            }
            override fun onSingleTapConfirmed(e: MotionEvent): Boolean {
                bar.visibility = if (bar.visibility == View.VISIBLE) View.GONE else View.VISIBLE
                return true
            }
        })
    }

    private fun curScale(): Float { val v = FloatArray(9); m.getValues(v); return v[Matrix.MSCALE_X] }

    private fun fix() {
        val b = bmp ?: return
        val r = RectF(0f, 0f, b.width.toFloat(), b.height.toFloat())
        m.mapRect(r)
        val vw = iv.width.toFloat(); val vh = iv.height.toFloat()
        var dx = 0f; var dy = 0f
        if (r.width() <= vw) dx = (vw - r.width()) / 2 - r.left
        else if (r.left > 0) dx = -r.left else if (r.right < vw) dx = vw - r.right
        if (r.height() <= vh) dy = (vh - r.height()) / 2 - r.top
        else if (r.top > 0) dy = -r.top else if (r.bottom < vh) dy = vh - r.bottom
        m.postTranslate(dx, dy)
        iv.imageMatrix = m
    }

    private fun fit() {
        val b = bmp ?: return
        val s = minOf(iv.width / b.width.toFloat(), iv.height / b.height.toFloat())
        minScale = s
        m.reset(); m.postScale(s, s); fix()
    }

    private fun stream(s: String) = if (s.startsWith("/")) FileInputStream(s) else contentResolver.openInputStream(Uri.parse(s))

    private fun decode(s: String): Bitmap? {
        val o = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        stream(s)?.use { BitmapFactory.decodeStream(it, null, o) }
        if (o.outWidth <= 0) return null
        var sample = 1
        while (o.outWidth / sample > 2600 || o.outHeight / sample > 2600) sample *= 2
        val o2 = BitmapFactory.Options().apply { inSampleSize = sample }
        var b = stream(s)?.use { BitmapFactory.decodeStream(it, null, o2) } ?: return null
        if (s.startsWith("/")) b = Thumbs.rotate(b, s)
        return b
    }

    private fun go(i: Int) {
        if (i < 0 || i >= items.size) return
        idx = i
        tvName.text = "${names.getOrElse(i) { "" }}  (${i + 1}/${items.size})"
        val g = ++loadGen
        pool.execute {
            val b = try { decode(items[i]) } catch (e: Throwable) { null }
            ui.post {
                if (g == loadGen) {
                    if (b == null) toast("No se puede mostrar esta imagen")
                    else { bmp = b; iv.setImageBitmap(b); fit() }
                }
            }
        }
    }

    private fun share() {
        val s = items[idx]
        val uri = if (s.startsWith("/")) FileProvider.getUriForFile(this, "$packageName.provider", File(s)) else Uri.parse(s)
        val i = Intent(Intent.ACTION_SEND).setType("image/*").putExtra(Intent.EXTRA_STREAM, uri).addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
        startActivity(Intent.createChooser(i, "Enviar imagen"))
    }

    override fun onDestroy() {
        super.onDestroy()
        ui.removeCallbacksAndMessages(null)
        pool.shutdownNow()
    }
}
