package com.ronndu.folio

import android.content.Context
import android.graphics.*
import android.graphics.drawable.BitmapDrawable
import android.os.Build
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Outline
import android.graphics.ColorFilter
import android.graphics.Paint
import android.graphics.Path
import android.graphics.PixelFormat
import android.graphics.RectF
import android.graphics.drawable.Drawable
import android.graphics.drawable.GradientDrawable
import android.view.View
import android.view.ViewOutlineProvider
import android.widget.ImageView
import kotlin.math.cos
import kotlin.math.sin

/** Iconos vectoriales dibujados en código (cuadrícula de 24x24). */
class Glyph(private val t: String, private val fg: Int = Color.WHITE, private val hole: Int = Color.DKGRAY) : Drawable() {
    private val p = Paint(Paint.ANTI_ALIAS_FLAG)
    private val h = Paint(Paint.ANTI_ALIAS_FLAG)
    private var alphaV = 255

    private fun f(c: Canvas, l: Float, tp: Float, r: Float, b: Float, rad: Float, paint: Paint = p) =
        c.drawRoundRect(RectF(l, tp, r, b), rad, rad, paint)

    private fun poly(c: Canvas, paint: Paint, vararg v: Float) {
        val path = Path()
        path.moveTo(v[0], v[1])
        var i = 2
        while (i < v.size) { path.lineTo(v[i], v[i + 1]); i += 2 }
        path.close()
        c.drawPath(path, paint)
    }

    override fun draw(c: Canvas) {
        val bd = bounds
        c.save()
        c.translate(bd.left.toFloat(), bd.top.toFloat())
        c.scale(bd.width() / 24f, bd.height() / 24f)
        p.style = Paint.Style.FILL; p.color = fg; p.alpha = Color.alpha(fg) * alphaV / 255
        h.style = Paint.Style.FILL; h.color = hole
        h.xfermode = if (hole == Color.TRANSPARENT) PorterDuffXfermode(PorterDuff.Mode.CLEAR) else null
        val s = Paint(p).apply { style = Paint.Style.STROKE; strokeWidth = 2f; strokeCap = Paint.Cap.ROUND; strokeJoin = Paint.Join.ROUND }
        val s1 = Paint(s).apply { strokeWidth = 1.3f }
        val hs = Paint(h).apply { style = Paint.Style.STROKE; strokeWidth = 1.6f; strokeCap = Paint.Cap.ROUND }
        when (t) {
            "folder" -> { f(c, 2f, 8f, 22f, 19.5f, 2.5f); f(c, 2f, 4.5f, 10.5f, 10f, 1.5f) }
            "file" -> { f(c, 5f, 2.5f, 19f, 21.5f, 2.5f); poly(c, h, 13f, 2.5f, 19f, 8.5f, 13f, 8.5f) }
            "doc" -> { f(c, 5f, 2.5f, 19f, 21.5f, 2.5f); f(c, 8f, 8.5f, 16f, 10.1f, .8f, h); f(c, 8f, 12f, 16f, 13.6f, .8f, h); f(c, 8f, 15.5f, 13f, 17.1f, .8f, h) }
            "img" -> { f(c, 3f, 4f, 21f, 20f, 2.5f); c.drawCircle(8.5f, 9.5f, 1.9f, h); poly(c, h, 4.5f, 18.5f, 10f, 12f, 13f, 15.5f, 15.5f, 12.5f, 19.5f, 18.5f) }
            "aud" -> { c.drawCircle(8f, 17.5f, 3.2f, p); f(c, 10.2f, 4.5f, 12.6f, 17.5f, .5f); poly(c, p, 12.6f, 4.5f, 19f, 6.5f, 19f, 10.5f, 12.6f, 8.5f) }
            "vid" -> { f(c, 2.5f, 6f, 16f, 18f, 2.5f); poly(c, p, 17.5f, 10.2f, 22f, 7f, 22f, 17f, 17.5f, 13.8f) }
            "app" -> {
                c.drawArc(RectF(6f, 6f, 18f, 18f), 180f, 180f, true, p)
                f(c, 6f, 11.5f, 18f, 20f, 1.6f)
                f(c, 8.2f, 18.5f, 10.7f, 22.5f, 1f); f(c, 13.3f, 18.5f, 15.8f, 22.5f, 1f)
                c.drawCircle(9.6f, 9.4f, .95f, h); c.drawCircle(14.4f, 9.4f, .95f, h)
                c.drawLine(8.6f, 6.8f, 7f, 4.2f, s1); c.drawLine(15.4f, 6.8f, 17f, 4.2f, s1)
            }
            "arc" -> { f(c, 4f, 3f, 20f, 21f, 2.5f); f(c, 10.5f, 5f, 13.5f, 7f, .4f, h); f(c, 10.5f, 8.5f, 13.5f, 10.5f, .4f, h); f(c, 10.5f, 12f, 13.5f, 14f, .4f, h); f(c, 9.5f, 15.5f, 14.5f, 19f, 1f, h) }
            "other" -> { c.drawCircle(6f, 12f, 2.2f, p); c.drawCircle(12f, 12f, 2.2f, p); c.drawCircle(18f, 12f, 2.2f, p) }
            "clock" -> { c.drawCircle(12f, 12f, 9f, p); c.drawLine(12f, 12f, 12f, 6.5f, hs); c.drawLine(12f, 12f, 16f, 14.2f, hs) }
            "cloud" -> { c.drawCircle(8.2f, 14.3f, 3.7f, p); c.drawCircle(12.5f, 10.8f, 5f, p); c.drawCircle(17.2f, 14.3f, 3.7f, p); c.drawRect(8.2f, 14.3f, 17.2f, 18f, p) }
            "remote" -> { f(c, 2.5f, 4f, 21.5f, 16f, 2f); f(c, 4.5f, 6f, 19.5f, 14f, .8f, h); f(c, 10.5f, 16f, 13.5f, 19f, .5f); f(c, 7.5f, 19f, 16.5f, 20.8f, .9f) }
            "pc" -> { f(c, 5f, 5f, 19f, 16f, 1.6f); f(c, 6.8f, 6.8f, 17.2f, 14.2f, .6f, h); f(c, 2f, 17f, 22f, 19.5f, 1.2f) }
            "storage" -> { f(c, 3f, 6f, 21f, 18f, 2.8f); f(c, 6f, 13.3f, 13f, 14.9f, .8f, h); c.drawCircle(17.5f, 14.1f, 1.3f, h) }
            "download" -> { f(c, 10.5f, 3f, 13.5f, 12f, .6f); poly(c, p, 6.5f, 11f, 17.5f, 11f, 12f, 17f); f(c, 4f, 19f, 20f, 21.5f, 1.2f) }
            "chart" -> { f(c, 4f, 12f, 8.2f, 20f, 1f); f(c, 9.9f, 5f, 14.1f, 20f, 1f); f(c, 15.8f, 9f, 20f, 20f, 1f) }
            "star" -> {
                val pa = Path()
                for (i in 0 until 10) {
                    val r = if (i % 2 == 0) 10f else 4.4f
                    val a = -Math.PI / 2 + i * Math.PI / 5
                    val x = (12 + r * cos(a)).toFloat(); val y = (12.8 + r * sin(a)).toFloat()
                    if (i == 0) pa.moveTo(x, y) else pa.lineTo(x, y)
                }
                pa.close(); c.drawPath(pa, p)
            }
            "trash" -> { f(c, 9f, 2.5f, 15f, 5f, 1f); f(c, 4f, 5f, 20f, 7.5f, 1.2f); poly(c, p, 6f, 9f, 18f, 9f, 17f, 21f, 7f, 21f); c.drawLine(10f, 11.5f, 10.3f, 18.5f, hs); c.drawLine(14f, 11.5f, 13.7f, 18.5f, hs) }
            "home" -> { poly(c, p, 2.5f, 12f, 12f, 3.5f, 21.5f, 12f); f(c, 5f, 11f, 19f, 21f, 1f); f(c, 10f, 14.5f, 14f, 21f, .6f, h) }
            "gear" -> {
                c.drawCircle(12f, 12f, 6.6f, p)
                for (i in 0 until 8) { c.save(); c.rotate(i * 45f, 12f, 12f); f(c, 10.4f, 2.5f, 13.6f, 6f, 1f); c.restore() }
                c.drawCircle(12f, 12f, 2.8f, h)
            }
            "plus" -> { f(c, 10.5f, 4f, 13.5f, 20f, 1f); f(c, 4f, 10.5f, 20f, 13.5f, 1f) }
            "copy" -> { f(c, 9f, 3f, 20f, 16f, 2f); f(c, 2.5f, 6.5f, 16.5f, 22f, 2.8f, h); f(c, 4f, 8f, 15f, 20.5f, 2f) }
            "cut" -> { c.drawCircle(7f, 17.5f, 3f, s); c.drawCircle(17f, 17.5f, 3f, s); c.drawLine(8.8f, 15f, 17.5f, 3.5f, s); c.drawLine(15.2f, 15f, 6.5f, 3.5f, s) }
            "edit" -> poly(c, p, 4f, 20f, 5f, 15.2f, 16f, 4.2f, 19.8f, 8f, 8.8f, 19f)
            "share" -> {
                c.drawCircle(18f, 5.5f, 3f, p); c.drawCircle(6f, 12f, 3f, p); c.drawCircle(18f, 18.5f, 3f, p)
                c.drawLine(8.7f, 10.6f, 15.3f, 6.9f, s1); c.drawLine(8.7f, 13.4f, 15.3f, 17.1f, s1)
            }
            "play" -> poly(c, p, 8f, 5f, 19f, 12f, 8f, 19f)
            "pause" -> { f(c, 6.5f, 5f, 10.5f, 19f, 1f); f(c, 13.5f, 5f, 17.5f, 19f, 1f) }
            "next" -> { poly(c, p, 5f, 6f, 15f, 12f, 5f, 18f); f(c, 16.5f, 6f, 19f, 18f, .6f) }
            "prev" -> { poly(c, p, 19f, 6f, 9f, 12f, 19f, 18f); f(c, 5f, 6f, 7.5f, 18f, .6f) }
            "check" -> { val pa = Path(); pa.moveTo(5f, 12.5f); pa.lineTo(10f, 17.5f); pa.lineTo(19f, 7f); c.drawPath(pa, s) }
            "repeat", "repeat1" -> {
                f(c, 4f, 7f, 20f, 17f, 4f, s)
                f(c, 10f, 5f, 15f, 9f, 0f, h)
                poly(c, p, 13.5f, 4f, 13.5f, 10f, 17.5f, 7f)
                if (t == "repeat1") c.drawCircle(12f, 12f, 1.8f, p)
            }
            "search" -> { c.drawCircle(10f, 10f, 6f, s); c.drawLine(14.5f, 14.5f, 20.5f, 20.5f, s) }
            "tune" -> {
                c.drawLine(4f, 7f, 7f, 7f, s); c.drawLine(11f, 7f, 20f, 7f, s); c.drawCircle(9f, 7f, 2f, s1)
                c.drawLine(4f, 12f, 13f, 12f, s); c.drawLine(17f, 12f, 20f, 12f, s); c.drawCircle(15f, 12f, 2f, s1)
                c.drawLine(4f, 17f, 6f, 17f, s); c.drawLine(10f, 17f, 20f, 17f, s); c.drawCircle(8f, 17f, 2f, s1)
            }
            "list" -> for (y in listOf(6f, 12f, 18f)) { c.drawCircle(5f, y, 1.7f, p); f(c, 9f, y - 1.2f, 20f, y + 1.2f, 1.2f) }
            "grid" -> for (x in listOf(6f, 12f, 18f)) for (y in listOf(6f, 12f, 18f)) c.drawCircle(x, y, 1.9f, p)
            "details" -> for (y in listOf(5f, 10f, 15f, 20f)) { c.drawCircle(4.5f, y, 1.4f, p); f(c, 8f, y - 1f, 20f, y + 1f, 1f) }
            else -> c.drawCircle(12f, 12f, 6f, p)
        }
        c.restore()
    }

    override fun setAlpha(a: Int) { alphaV = a }
    override fun setColorFilter(cf: ColorFilter?) {}
    @Suppress("OVERRIDE_DEPRECATION")
    override fun getOpacity() = PixelFormat.TRANSLUCENT
}

private val GR = mapOf(
    "storage" to Triple("#8E9BFF", "#5B6CF0", "#3A3FBF"),
    "download" to Triple("#FFD54F", "#FFA726", "#EF6C00"),
    "chart" to Triple("#5CE1E6", "#12B5CB", "#0B7A8C"),
    "img" to Triple("#E07BFF", "#B04DE0", "#6D2AA8"),
    "aud" to Triple("#5EE6C2", "#1FB89A", "#0B7A66"),
    "vid" to Triple("#FF8A80", "#F0504A", "#B3261E"),
    "doc" to Triple("#7CC4FF", "#3B8FEB", "#1D5BBF"),
    "app" to Triple("#B6E86B", "#7CB342", "#4C8B1F"),
    "arc" to Triple("#C1A394", "#8D6E63", "#5D4037"),
    "clock" to Triple("#FFC070", "#FF8A25", "#E0530F"),
    "cloud" to Triple("#7FD6FF", "#2FA8F0", "#126FC0"),
    "remote" to Triple("#C9AFA5", "#9A7C70", "#5D4037"),
    "pc" to Triple("#9DB4C0", "#6C8794", "#3E5460"),
    "folder" to Triple("#FFD27A", "#FFA33D", "#E8730C"),
    "file" to Triple("#B0C4CE", "#78909C", "#4A6572"),
    "other" to Triple("#B0C4CE", "#78909C", "#4A6572")
)

/** Mosaico premium: degradado de 3 tonos, brillo superior, sombra inferior, borde de cristal y glifo con relieve. */
class TileDrawable(t: String, private val c1: Int, private val c2: Int, private val c3: Int, private val rad: Float) : Drawable() {
    private val bg = Paint(Paint.ANTI_ALIAS_FLAG)
    private val gl = Paint(Paint.ANTI_ALIAS_FLAG)
    private val bd = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.STROKE; color = 0x40FFFFFF }
    private val shadow = Glyph(t, 0x66000000, 0x00FFFFFF)
    private val main = Glyph(t, Color.WHITE, Color.TRANSPARENT)

    override fun draw(c: Canvas) {
        val b = RectF(bounds)
        val w = b.width(); val h = b.height()
        if (w <= 0f) return
        val path = Path().apply { addRoundRect(b, rad, rad, Path.Direction.CW) }
        bg.shader = LinearGradient(b.left, b.top, b.right, b.bottom, intArrayOf(c1, c2, c3), floatArrayOf(0f, .5f, 1f), Shader.TileMode.CLAMP)
        c.drawPath(path, bg)
        c.save()
        c.clipPath(path)
        gl.shader = LinearGradient(0f, b.top, 0f, b.top + h * .55f, 0x59FFFFFF, 0x00FFFFFF, Shader.TileMode.CLAMP)
        c.drawRect(b.left, b.top, b.right, b.top + h * .55f, gl)
        gl.shader = LinearGradient(0f, b.bottom - h * .35f, 0f, b.bottom, 0x00000000, 0x38000000, Shader.TileMode.CLAMP)
        c.drawRect(b.left, b.bottom - h * .35f, b.right, b.bottom, gl)
        c.restore()
        bd.strokeWidth = maxOf(1f, w / 60f)
        val hf = bd.strokeWidth / 2
        c.drawRoundRect(RectF(b.left + hf, b.top + hf, b.right - hf, b.bottom - hf), rad, rad, bd)
        val inset = (w * .24f).toInt()
        val off = maxOf(1, (w / 38f).toInt())
        val l = bounds.left + inset; val tp = bounds.top + inset; val r = bounds.right - inset; val bt = bounds.bottom - inset
        shadow.setBounds(l, tp + off, r, bt + off)
        shadow.draw(c)
        val n = c.saveLayer(l.toFloat(), tp.toFloat(), r.toFloat(), bt.toFloat(), null)
        main.setBounds(l, tp, r, bt)
        main.draw(c)
        c.restoreToCount(n)
    }

    override fun setAlpha(a: Int) {}
    override fun setColorFilter(cf: ColorFilter?) {}
    @Suppress("OVERRIDE_DEPRECATION")
    override fun getOpacity() = PixelFormat.TRANSLUCENT
}

fun Context.applyTile(v: ImageView, t: String, sizeDp: Int, radDp: Int = sizeDp / 4, elev: Boolean = false) {
    val g = GR[t] ?: GR["file"]!!
    v.background = null
    v.setPadding(0, 0, 0, 0)
    v.scaleType = ImageView.ScaleType.FIT_XY
    v.clipToOutline = true
    v.outlineProvider = object : ViewOutlineProvider() {
        override fun getOutline(view: View, o: Outline) { o.setRoundRect(0, 0, view.width, view.height, dp(radDp).toFloat()) }
    }
    v.setImageDrawable(TileDrawable(t, Color.parseColor(g.first), Color.parseColor(g.second), Color.parseColor(g.third), dp(radDp).toFloat()))
    if (elev) {
        v.elevation = dp(7).toFloat()
        if (Build.VERSION.SDK_INT >= 28) {
            v.outlineSpotShadowColor = Color.parseColor(g.third)
            v.outlineAmbientShadowColor = Color.parseColor(g.second)
        }
    } else v.elevation = 0f
}

fun Context.iconTile(t: String, sizeDp: Int, radDp: Int = sizeDp / 4, elev: Boolean = false): ImageView =
    ImageView(this).also { applyTile(it, t, sizeDp, radDp, elev) }

fun Context.glyph(t: String, fg: Int, hole: Int): ImageView = ImageView(this).apply { setImageDrawable(Glyph(t, fg, hole)) }

fun Context.glyphIcon(t: String, color: Int): Drawable {
    val s = dp(24)
    val b = Bitmap.createBitmap(s, s, Bitmap.Config.ARGB_8888)
    val g = Glyph(t, color, 0x00FFFFFF)
    g.setBounds(0, 0, s, s)
    g.draw(Canvas(b))
    return BitmapDrawable(resources, b)
}
