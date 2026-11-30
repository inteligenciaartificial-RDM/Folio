package com.ronndu.folio

import android.content.Context
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.RectF
import android.graphics.Typeface
import android.view.View

/** Anillo de progreso para la tarjeta de almacenamiento. */
class RingView(ctx: Context, private val pct: Int) : View(ctx) {
    private val track = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.STROKE; color = 0x40FFFFFF; strokeCap = Paint.Cap.ROUND }
    private val arc = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.STROKE; color = Color.WHITE; strokeCap = Paint.Cap.ROUND }
    private val txt = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = Color.WHITE; textAlign = Paint.Align.CENTER; typeface = Typeface.DEFAULT_BOLD }

    override fun onDraw(c: Canvas) {
        val w = width.toFloat()
        val sw = w * .11f
        track.strokeWidth = sw; arc.strokeWidth = sw; txt.textSize = w * .26f
        val r = RectF(sw / 2, sw / 2, w - sw / 2, w - sw / 2)
        c.drawArc(r, 0f, 360f, false, track)
        c.drawArc(r, -90f, 360f * pct / 100f, false, arc)
        c.drawText("$pct%", w / 2, w / 2 + txt.textSize * .35f, txt)
    }
}
