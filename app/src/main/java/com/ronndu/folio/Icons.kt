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

/* Glifos de Material Design Icons (Pictogrammers, licencia Apache-2.0). */
private val MDI = mapOf(
    "folder" to "M10,4H4C2.89,4 2,4.89 2,6V18A2,2 0 0,0 4,20H20A2,2 0 0,0 22,18V8C22,6.89 21.1,6 20,6H12L10,4Z",
    "file" to "M13,9V3.5L18.5,9M6,2C4.89,2 4,2.89 4,4V20A2,2 0 0,0 6,22H18A2,2 0 0,0 20,20V8L14,2H6Z",
    "doc" to "M13,9H18.5L13,3.5V9M6,2H14L20,8V20A2,2 0 0,1 18,22H6C4.89,22 4,21.1 4,20V4C4,2.89 4.89,2 6,2M15,18V16H6V18H15M18,14V12H6V14H18Z",
    "img" to "M8.5,13.5L11,16.5L14.5,12L19,18H5M21,19V5C21,3.89 20.1,3 19,3H5A2,2 0 0,0 3,5V19A2,2 0 0,0 5,21H19A2,2 0 0,0 21,19Z",
    "aud" to "M12,3V13.55C11.41,13.21 10.73,13 10,13C7.79,13 6,14.79 6,17C6,19.21 7.79,21 10,21C12.21,21 14,19.21 14,17V7H18V3H12Z",
    "vid" to "M17,10.5V7A1,1 0 0,0 16,6H4A1,1 0 0,0 3,7V17A1,1 0 0,0 4,18H16A1,1 0 0,0 17,17V13.5L21,17.5V6.5L17,10.5Z",
    "app" to "M16.61,15.15C16.15,15.15 15.77,14.78 15.77,14.32S16.15,13.5 16.61,13.5H16.61C17.07,13.5 17.45,13.86 17.45,14.32C17.45,14.78 17.07,15.15 16.61,15.15M7.41,15.15C6.95,15.15 6.57,14.78 6.57,14.32C6.57,13.86 6.95,13.5 7.41,13.5H7.41C7.87,13.5 8.24,13.86 8.24,14.32C8.24,14.78 7.87,15.15 7.41,15.15M16.91,10.14L18.58,7.26C18.67,7.09 18.61,6.88 18.45,6.79C18.28,6.69 18.07,6.75 17.97,6.91L16.29,9.83C14.94,9.21 13.5,8.9 12,8.9C10.5,8.9 9.05,9.21 7.71,9.83L6.03,6.91C5.93,6.75 5.72,6.69 5.55,6.79C5.39,6.88 5.33,7.09 5.42,7.26L7.09,10.14C4.22,11.71 2.25,14.67 2,18H22C21.75,14.67 19.78,11.71 16.91,10.14Z",
    "arc" to "M14,17H12V15H10V13H12V15H14M14,9H12V11H14V13H12V11H10V9H12V7H10V5H12V7H14M19,3H5C3.89,3 3,3.89 3,5V19A2,2 0 0,0 5,21H19A2,2 0 0,0 21,19V5C21,3.89 20.1,3 19,3Z",
    "clock" to "M12,20A8,8 0 0,0 20,12A8,8 0 0,0 12,4A8,8 0 0,0 4,12A8,8 0 0,0 12,20M12,2A10,10 0 0,1 22,12A10,10 0 0,1 12,22C6.47,22 2,17.5 2,12A10,10 0 0,1 12,2M12.5,7V12.25L17,14.92L16.25,16.15L11,13V7H12.5Z",
    "cloud" to "M6.5,20Q4.22,20 2.61,18.43Q1,16.85 1,14.58Q1,12.63 2.17,11.1Q3.35,9.57 5.25,9.15Q5.88,6.85 7.75,5.43Q9.63,4 12,4Q14.93,4 16.96,6.04Q19,8.07 19,11Q20.73,11.2 21.86,12.5Q23,13.78 23,15.5Q23,17.38 21.69,18.69Q20.38,20 18.5,20H6.5Z",
    "download" to "M5,20H19V18H5M19,9H15V3H9V9H5L12,16L19,9Z",
    "chart" to "M22,21H2V3H4V19H6V10H10V19H12V6H16V19H18V14H22V21Z",
    "remote" to "M21,16H3V4H21M21,2H3C1.89,2 1,2.89 1,4V16A2,2 0 0,0 3,18H10V20H8V22H16V20H14V18H21A2,2 0 0,0 23,16V4C23,2.89 22.1,2 21,2Z",
    "pc" to "M4,6H20V16H4M20,18A2,2 0 0,0 22,16V6C22,4.89 21.1,4 20,4H4C2.89,4 2,4.89 2,6V16A2,2 0 0,0 4,18H0V20H24V18H20Z",
    "storage" to "M12,3C7.58,3 4,4.79 4,7C4,9.21 7.58,11 12,11C16.42,11 20,9.21 20,7C20,4.79 16.42,3 12,3M4,9V12C4,14.21 7.58,16 12,16C16.42,16 20,14.21 20,12V9C20,11.21 16.42,13 12,13C7.58,13 4,11.21 4,9M4,14V17C4,19.21 7.58,21 12,21C16.42,21 20,19.21 20,17V14C20,16.21 16.42,18 12,18C7.58,18 4,16.21 4,14Z",
    "home" to "M10,20V14H14V20H19V12H22L12,3L2,12H5V20H10Z",
    "star" to "M12,17.27L18.18,21L16.54,13.97L22,9.24L14.81,8.62L12,2L9.19,8.62L2,9.24L7.45,13.97L5.82,21L12,17.27Z",
    "trash" to "M19,4H15.5L14.5,3H9.5L8.5,4H5V6H19M6,19A2,2 0 0,0 8,21H16A2,2 0 0,0 18,19V7H6V19Z",
    "copy" to "M19,21H8V7H19M19,5H8A2,2 0 0,0 6,7V21A2,2 0 0,0 8,23H19A2,2 0 0,0 21,21V7A2,2 0 0,0 19,5M16,1H4A2,2 0 0,0 2,3V17H4V3H16V1Z",
    "cut" to "M19,3L13,9L15,11L22,4V3M12,12.5A0.5,0.5 0 0,1 11.5,12A0.5,0.5 0 0,1 12,11.5A0.5,0.5 0 0,1 12.5,12A0.5,0.5 0 0,1 12,12.5M6,20A2,2 0 0,1 4,18C4,16.89 4.9,16 6,16A2,2 0 0,1 8,18C8,19.11 7.1,20 6,20M6,8A2,2 0 0,1 4,6C4,4.89 4.9,4 6,4A2,2 0 0,1 8,6C8,7.11 7.1,8 6,8M9.64,7.64C9.87,7.14 10,6.59 10,6A4,4 0 0,0 6,2A4,4 0 0,0 2,6A4,4 0 0,0 6,10C6.59,10 7.14,9.87 7.64,9.64L10,12L7.64,14.36C7.14,14.13 6.59,14 6,14A4,4 0 0,0 2,18A4,4 0 0,0 6,22A4,4 0 0,0 10,18C10,17.41 9.87,16.86 9.64,16.36L12,14L19,21H22V20L9.64,7.64Z",
    "edit" to "M20.71,7.04C21.1,6.65 21.1,6 20.71,5.63L18.37,3.29C18,2.9 17.35,2.9 16.96,3.29L15.12,5.12L18.87,8.87M3,17.25V21H6.75L17.81,9.93L14.06,6.18L3,17.25Z",
    "share" to "M18,16.08C17.24,16.08 16.56,16.38 16.04,16.85L8.91,12.7C8.96,12.47 9,12.24 9,12C9,11.76 8.96,11.53 8.91,11.3L15.96,7.19C16.5,7.69 17.21,8 18,8A3,3 0 0,0 21,5A3,3 0 0,0 18,2A3,3 0 0,0 15,5C15,5.24 15.04,5.47 15.09,5.7L8.04,9.81C7.5,9.31 6.79,9 6,9A3,3 0 0,0 3,12A3,3 0 0,0 6,15C6.79,15 7.5,14.69 8.04,14.19L15.16,18.34C15.11,18.55 15.08,18.77 15.08,19C15.08,20.61 16.39,21.91 18,21.91C19.61,21.91 20.92,20.61 20.92,19A2.92,2.92 0 0,0 18,16.08Z",
    "plus" to "M19,13H13V19H11V13H5V11H11V5H13V11H19V13Z",
    "check" to "M21,7L9,19L3.5,13.5L4.91,12.09L9,16.17L19.59,5.59L21,7Z",
    "search" to "M9.5,3A6.5,6.5 0 0,1 16,9.5C16,11.11 15.41,12.59 14.44,13.73L14.71,14H15.5L20.5,19L19,20.5L14,15.5V14.71L13.73,14.44C12.59,15.41 11.11,16 9.5,16A6.5,6.5 0 0,1 3,9.5A6.5,6.5 0 0,1 9.5,3M9.5,5C7,5 5,7 5,9.5C5,12 7,14 9.5,14C12,14 14,12 14,9.5C14,7 12,5 9.5,5Z",
    "tune" to "M3,17V19H9V17H3M3,5V7H13V5H3M13,21V19H21V17H13V15H11V21H13M7,9V11H3V13H7V15H9V9H7M21,13V11H11V13H21M15,9H17V7H21V5H17V3H15V9Z",
    "close" to "M19,6.41L17.59,5L12,10.59L6.41,5L5,6.41L10.59,12L5,17.59L6.41,19L12,13.41L17.59,19L19,17.59L13.41,12L19,6.41Z",
    "selectall" to "M9,9H15V15H9M7,17H17V7H7M15,5H17V3H15M15,21H17V19H15M19,17H21V15H19M19,9H21V7H19M19,13H21V11H19M19,21A2,2 0 0,0 21,19H19M7,21V19H5A2,2 0 0,0 7,21M5,5H7V3A2,2 0 0,0 5,5M3,17H5V15H3M3,9H5V7H3M3,13H5V11H3M11,21H13V19H11M11,5H13V3H11V5Z",
    "info" to "M11,9H13V7H11M12,20C7.59,20 4,16.41 4,12C4,7.59 7.59,4 12,4C16.41,4 20,7.59 20,12C20,16.41 16.41,20 12,20M12,2A10,10 0 0,0 2,12A10,10 0 0,0 12,22A10,10 0 0,0 22,12A10,10 0 0,0 12,2M11,17H13V11H11V17Z",
    "more" to "M12,16A2,2 0 0,1 14,18A2,2 0 0,1 12,20A2,2 0 0,1 10,18A2,2 0 0,1 12,16M12,10A2,2 0 0,1 14,12A2,2 0 0,1 12,14A2,2 0 0,1 10,12A2,2 0 0,1 12,10M12,4A2,2 0 0,1 14,6A2,2 0 0,1 12,8A2,2 0 0,1 10,6A2,2 0 0,1 12,4Z"
)

private val mdiCache = HashMap<String, Path?>()

private fun mdiPath(t: String): Path? {
    if (mdiCache.containsKey(t)) return mdiCache[t]
    val p = MDI[t]?.let { try { androidx.core.graphics.PathParser.createPathFromPathData(it) } catch (e: Throwable) { null } }
    mdiCache[t] = p
    return p
}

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
        val mp = mdiPath(t)
        if (mp != null) c.drawPath(mp, p) else when (t) {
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
            "invert" -> {
                val d = Paint(s).apply { strokeWidth = 1.8f; pathEffect = DashPathEffect(floatArrayOf(2.4f, 2f), 0f) }
                c.drawRoundRect(RectF(4f, 4f, 20f, 20f), 2f, 2f, d); f(c, 12f, 4f, 20f, 20f, 1.5f)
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
    "other" to Triple("#B0C4CE", "#78909C", "#4A6572"),
    "home" to Triple("#FFC27A", "#FF9A3D", "#E5731A"),
    "trash" to Triple("#FF9E9E", "#EF5350", "#C62828"),
    "plus" to Triple("#80CBC4", "#26A69A", "#00796B"),
    "gear" to Triple("#B0BEC5", "#78909C", "#455A64"),
    "star" to Triple("#FFE082", "#FFC107", "#FF8F00"),
    "info" to Triple("#90CAF9", "#42A5F5", "#1565C0"),
    "share" to Triple("#80DEEA", "#26C6DA", "#00838F"),
    "copy" to Triple("#CE93D8", "#AB47BC", "#6A1B9A")
)

/** Mosaico: modo tonal (elegante, por defecto) o glossy (degradado con brillo). */
class TileDrawable(
    t: String, private val c1: Int, private val c2: Int, private val c3: Int,
    private val rad: Float, private val tonal: Boolean, dark: Boolean
) : Drawable() {
    private val bg = Paint(Paint.ANTI_ALIAS_FLAG)
    private val gl = Paint(Paint.ANTI_ALIAS_FLAG)
    private val bd = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.STROKE }
    private val shadow = Glyph(t, 0x66000000, 0x00FFFFFF)
    private val main = Glyph(t, if (!tonal) Color.WHITE else if (dark) c1 else c3, Color.TRANSPARENT)
    private val tint = if (dark) 0x38000000 else 0x30000000

    override fun draw(c: Canvas) {
        val b = RectF(bounds)
        val w = b.width(); val h = b.height()
        if (w <= 0f) return
        val path = Path().apply { addRoundRect(b, rad, rad, Path.Direction.CW) }
        if (tonal) {
            bg.shader = null
            bg.color = (c2 and 0xFFFFFF) or tint
            c.drawPath(path, bg)
            bd.strokeWidth = maxOf(1f, w / 60f)
            bd.color = (c2 and 0xFFFFFF) or 0x66000000
            val hf = bd.strokeWidth / 2
            c.drawRoundRect(RectF(b.left + hf, b.top + hf, b.right - hf, b.bottom - hf), rad, rad, bd)
        } else {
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
            bd.color = 0x40FFFFFF
            val hf = bd.strokeWidth / 2
            c.drawRoundRect(RectF(b.left + hf, b.top + hf, b.right - hf, b.bottom - hf), rad, rad, bd)
        }
        val inset = (w * (if (tonal) .22f else .2f)).toInt()
        val off = maxOf(1, (w / 38f).toInt())
        val l = bounds.left + inset; val tp = bounds.top + inset; val r = bounds.right - inset; val bt = bounds.bottom - inset
        if (!tonal) { shadow.setBounds(l, tp + off, r, bt + off); shadow.draw(c) }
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

fun Context.applyTile(v: ImageView, t: String, sizeDp: Int, radDp: Int = sizeDp / 4, elev: Boolean = false, glossy: Boolean = false) {
    val g = GR[t] ?: GR["file"]!!
    val dark = T.cur(this).dark
    v.background = null
    v.setPadding(0, 0, 0, 0)
    v.scaleType = ImageView.ScaleType.FIT_XY
    v.clipToOutline = true
    v.outlineProvider = object : ViewOutlineProvider() {
        override fun getOutline(view: View, o: Outline) { o.setRoundRect(0, 0, view.width, view.height, dp(radDp).toFloat()) }
    }
    v.setImageDrawable(TileDrawable(t, Color.parseColor(g.first), Color.parseColor(g.second), Color.parseColor(g.third), dp(radDp).toFloat(), !glossy, dark))
    if (elev) {
        v.elevation = dp(7).toFloat()
        if (Build.VERSION.SDK_INT >= 28) {
            v.outlineSpotShadowColor = Color.parseColor(g.third)
            v.outlineAmbientShadowColor = Color.parseColor(g.second)
        }
    } else v.elevation = 0f
}

fun Context.iconTile(t: String, sizeDp: Int, radDp: Int = sizeDp / 4, elev: Boolean = false, glossy: Boolean = false): ImageView =
    ImageView(this).also { applyTile(it, t, sizeDp, radDp, elev, glossy) }

fun Context.glyph(t: String, fg: Int, hole: Int): ImageView = ImageView(this).apply { setImageDrawable(Glyph(t, fg, hole)) }

fun Context.glyphIcon(t: String, color: Int): Drawable {
    val s = dp(24)
    val b = Bitmap.createBitmap(s, s, Bitmap.Config.ARGB_8888)
    val g = Glyph(t, color, 0x00FFFFFF)
    g.setBounds(0, 0, s, s)
    g.draw(Canvas(b))
    return BitmapDrawable(resources, b)
}
