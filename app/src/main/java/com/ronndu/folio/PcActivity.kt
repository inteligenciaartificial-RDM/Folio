package com.ronndu.folio

import android.graphics.Color
import android.graphics.Typeface
import android.graphics.drawable.GradientDrawable
import android.os.Bundle
import android.view.Gravity
import android.view.ViewGroup
import android.view.WindowManager
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.TextView
import androidx.appcompat.app.AppCompatActivity
import androidx.appcompat.widget.Toolbar

/** Acceso desde PC: servidor web local protegido con PIN. */
class PcActivity : AppCompatActivity() {
    private lateinit var pal: Pal
    private lateinit var box: LinearLayout
    private val M = ViewGroup.LayoutParams.MATCH_PARENT
    private val W = ViewGroup.LayoutParams.WRAP_CONTENT

    override fun onCreate(b: Bundle?) {
        super.onCreate(b)
        pal = T.cur(this)
        window.statusBarColor = pal.bar
        window.navigationBarColor = pal.bg
        window.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
        val tb = Toolbar(this).apply { background = pal.barDrawable(); setTitleTextColor(Color.WHITE); elevation = dp(4).toFloat() }
        setSupportActionBar(tb)
        supportActionBar?.setDisplayHomeAsUpEnabled(true)
        supportActionBar?.title = "Acceso desde PC"
        box = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL; setPadding(dp(16), dp(16), dp(16), dp(24)) }
        val root = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL; background = pal.bgDrawable()
            addView(tb, M, dp(56))
            addView(ScrollView(this@PcActivity).apply { addView(box) }, M, M)
        }
        setContentView(root)
        render()
    }

    override fun onSupportNavigateUp(): Boolean { finish(); return true }

    private fun tv(t: String, size: Float, color: Int, bold: Boolean = false) = TextView(this).apply {
        text = t; textSize = size; setTextColor(color)
        if (bold) setTypeface(typeface, Typeface.BOLD)
    }

    private fun render() {
        box.removeAllViews()
        val running = PcServer.server != null
        val line = if (pal.dark) 0x1FFFFFFF else 0x1F000000
        val hero = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL; setPadding(dp(22), dp(22), dp(22), dp(22))
            background = GradientDrawable(GradientDrawable.Orientation.TL_BR, intArrayOf(pal.bar, pal.bar2)).apply { cornerRadius = dp(26).toFloat() }
            elevation = dp(6).toFloat()
        }
        hero.addView(iconTile("pc", 56, 16, false, true), dp(56), dp(56))
        hero.addView(tv(if (running) "Servidor activo" else "Servidor detenido", 22f, Color.WHITE, true).apply { setPadding(0, dp(14), 0, 0) })
        hero.addView(tv(if (running) "Tu PC puede entrar a los archivos de este teléfono mientras estén en la misma red Wi-Fi." else "Inicia el servidor para ver, descargar y subir archivos desde el navegador de tu PC.", 14f, 0xCCFFFFFF.toInt()).apply { setPadding(0, dp(6), 0, 0) })
        box.addView(hero, LinearLayout.LayoutParams(M, W))

        if (running) {
            val card = LinearLayout(this).apply {
                orientation = LinearLayout.VERTICAL; setPadding(dp(20), dp(18), dp(20), dp(18))
                background = GradientDrawable().apply { setColor(pal.card); cornerRadius = dp(20).toFloat(); setStroke(dp(1), line) }
            }
            card.addView(tv("ABRE ESTA DIRECCIÓN EN TU PC", 12f, pal.sub, true).apply { letterSpacing = .08f })
            val ips = PcServer.ips()
            if (ips.isEmpty()) card.addView(tv("No hay red Wi-Fi activa. Conéctate a una red o activa el punto de acceso del teléfono.", 14f, pal.tx).apply { setPadding(0, dp(8), 0, 0) })
            ips.forEach { ip -> card.addView(tv("http://$ip:${PcServer.port}", 20f, pal.ac, true).apply { setTextIsSelectable(true); setPadding(0, dp(8), 0, 0) }) }
            card.addView(tv("PIN DE ACCESO", 12f, pal.sub, true).apply { letterSpacing = .08f; setPadding(0, dp(18), 0, 0) })
            card.addView(tv(PcServer.pin, 36f, pal.tx, true).apply { letterSpacing = .2f })
            box.addView(card, LinearLayout.LayoutParams(M, W).apply { topMargin = dp(16) })
        }

        box.addView(tv(if (running) "Detener servidor" else "Iniciar servidor", 16f, Color.BLACK, true).apply {
            gravity = Gravity.CENTER; setPadding(dp(24), dp(14), dp(24), dp(14))
            background = GradientDrawable().apply { setColor(pal.ac); cornerRadius = dp(26).toFloat() }
            setOnClickListener {
                if (PcServer.server != null) PcServer.stop() else {
                    val err = PcServer.start()
                    if (err != null) toast(err)
                }
                render()
            }
        }, LinearLayout.LayoutParams(M, W).apply { topMargin = dp(18) })

        box.addView(tv("Cómo funciona", 14f, pal.ac, true).apply { setPadding(dp(4), dp(24), 0, dp(6)) })
        box.addView(tv("1. Conecta el teléfono y el PC a la misma red Wi-Fi.\n2. Pulsa Iniciar servidor.\n3. Escribe la dirección en el navegador del PC e introduce el PIN.\n4. Navega, descarga archivos o carpetas (ZIP), sube archivos y crea o elimina carpetas.\n\nEl servidor funciona mientras Folio siga abierto en memoria. Solo accede quien tenga el PIN; detenlo cuando termines.", 14f, pal.sub))
    }
}
