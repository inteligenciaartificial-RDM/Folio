package com.ronndu.folio

import android.content.Context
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
        p.style = Paint.Style.FILL; p.color = fg; p.alpha = alphaV
        h.style = Paint.Style.FILL; h.color = hole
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
    "storage" to ("#5C6BC0" to "#3949AB"), "download" to ("#FFB300" to "#F57C00"), "chart" to ("#26C6DA" to "#00838F"),
    "img" to ("#AB47BC" to "#6A1B9A"), "aud" to ("#26A69A" to "#00695C"), "vid" to ("#EF5350" to "#B71C1C"),
    "doc" to ("#42A5F5" to "#1565C0"), "app" to ("#9CCC65" to "#558B2F"), "arc" to ("#8D6E63" to "#4E342E"),
    "clock" to ("#FFA726" to "#E65100"), "cloud" to ("#4FC3F7" to "#0277BD"), "remote" to ("#A1887F" to "#5D4037"),
    "pc" to ("#78909C" to "#37474F"), "folder" to ("#FFB74D" to "#EF6C00"), "file" to ("#90A4AE" to "#546E7A"),
    "other" to ("#90A4AE" to "#546E7A")
)

fun Context.applyTile(v: ImageView, t: String, sizeDp: Int, radDp: Int = sizeDp / 4) {
    val (a, b) = GR[t] ?: ("#90A4AE" to "#546E7A")
    val c2 = Color.parseColor(b)
    v.background = GradientDrawable(GradientDrawable.Orientation.TL_BR, intArrayOf(Color.parseColor(a), c2)).apply { cornerRadius = dp(radDp).toFloat() }
    val pd = dp(sizeDp) / 4
    v.setPadding(pd, pd, pd, pd)
    v.scaleType = ImageView.ScaleType.FIT_CENTER
    v.clipToOutline = true
    v.outlineProvider = object : ViewOutlineProvider() {
        override fun getOutline(view: View, o: Outline) { o.setRoundRect(0, 0, view.width, view.height, dp(radDp).toFloat()) }
    }
    v.setImageDrawable(Glyph(t, Color.WHITE, c2))
}

fun Context.iconTile(t: String, sizeDp: Int, radDp: Int = sizeDp / 4): ImageView = ImageView(this).also { applyTile(it, t, sizeDp, radDp) }

fun Context.glyph(t: String, fg: Int, hole: Int): ImageView = ImageView(this).apply { setImageDrawable(Glyph(t, fg, hole)) }
