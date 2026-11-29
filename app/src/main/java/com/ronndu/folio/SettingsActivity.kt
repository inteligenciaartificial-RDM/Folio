package com.ronndu.folio

import android.content.res.ColorStateList
import android.graphics.Color
import android.graphics.Typeface
import android.os.Bundle
import android.view.Gravity
import android.view.ViewGroup
import android.widget.CheckBox
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.TextView
import androidx.appcompat.app.AppCompatActivity
import androidx.appcompat.widget.Toolbar
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

class SettingsActivity : AppCompatActivity() {
    private lateinit var pal: Pal
    private lateinit var box: LinearLayout
    private val M = ViewGroup.LayoutParams.MATCH_PARENT
    private val W = ViewGroup.LayoutParams.WRAP_CONTENT
    private val accNames = listOf("Predeterminado", "Rojo", "Naranja", "Ámbar", "Verde", "Turquesa", "Azul", "Morado", "Rosa", "Personalizado…")
    private val accHex = listOf("", "#FF2A35", "#FF7A1A", "#FFB300", "#3DDC84", "#1AA395", "#35A0FF", "#B57CFF", "#FF5FA2", "")

    override fun onCreate(b: Bundle?) {
        super.onCreate(b)
        pal = T.cur(this)
        window.statusBarColor = pal.bar
        window.navigationBarColor = pal.bg
        val tb = Toolbar(this).apply { setBackgroundColor(pal.bar); setTitleTextColor(Color.WHITE) }
        setSupportActionBar(tb)
        supportActionBar?.setDisplayHomeAsUpEnabled(true)
        supportActionBar?.title = "Ajustes"
        box = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL }
        val root = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL; setBackgroundColor(pal.bg)
            addView(tb, M, dp(56))
            addView(ScrollView(this@SettingsActivity).apply { addView(box) }, M, M)
        }
        setContentView(root)
        render()
    }

    override fun onSupportNavigateUp(): Boolean { finish(); return true }

    private fun head(t: String) {
        box.addView(TextView(this).apply {
            text = t; textSize = 14f; setTextColor(pal.ac); setTypeface(typeface, Typeface.BOLD)
            setPadding(dp(16), dp(22), dp(16), dp(6))
        })
    }

    private fun row(t: String, s: String?, go: () -> Unit) {
        val c = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL; setPadding(dp(16), dp(14), dp(16), dp(14)); setOnClickListener { go() }
        }
        c.addView(TextView(this).apply { text = t; textSize = 17f; setTextColor(pal.tx) })
        if (s != null) c.addView(TextView(this).apply { text = s; textSize = 13f; setTextColor(pal.sub) })
        box.addView(c)
    }

    private fun check(t: String, k: String, def: Boolean) {
        val r = LinearLayout(this).apply { gravity = Gravity.CENTER_VERTICAL; setPadding(dp(16), dp(10), dp(16), dp(10)) }
        val cb = CheckBox(this).apply {
            isChecked = sp().getBoolean(k, def); buttonTintList = ColorStateList.valueOf(pal.ac)
            setOnCheckedChangeListener { _, v -> sp().edit().putBoolean(k, v).apply() }
        }
        r.addView(TextView(this).apply { text = t; textSize = 17f; setTextColor(pal.tx) }, LinearLayout.LayoutParams(0, W, 1f))
        r.addView(cb)
        r.setOnClickListener { cb.toggle() }
        box.addView(r)
    }

    private fun render() {
        box.removeAllViews()
        head("Aspecto")
        row("Tema", T.list[sp().getInt("theme", 0).coerceIn(0, T.list.lastIndex)].name) {
            choose("Tema", T.list.map { it.name }) { i -> sp().edit().putInt("theme", i).apply(); recreate() }
        }
        row("Color de acento", if (sp().getInt("accent", 0) == 0) "Predeterminado del tema" else "Personalizado") {
            choose("Color de acento", accNames) { i ->
                if (i == accNames.lastIndex) {
                    ask("Color (#RRGGBB)", "#") { h ->
                        try { sp().edit().putInt("accent", Color.parseColor(h)).apply(); recreate() } catch (e: Exception) { toast("Color no válido") }
                    }
                } else {
                    sp().edit().putInt("accent", if (i == 0) 0 else Color.parseColor(accHex[i])).apply(); recreate()
                }
            }
        }
        head("Configuración avanzada")
        check("Mostrar archivos ocultos", "showHidden", false)
        check("Usar papelera de reciclaje", "trash", true)
        row("Unidad de tamaño de archivo", listOf("Automática", "kB", "MB", "GB")[sp().getInt("unit", 0)]) {
            choose("Unidad de tamaño", listOf("Automática", "kB", "MB", "GB")) { i -> sp().edit().putInt("unit", i).apply(); render() }
        }
        row("Formato de fecha", SimpleDateFormat(DATE_FMTS[sp().getInt("datefmt", 0)], Locale.getDefault()).format(Date())) {
            choose("Formato de fecha", DATE_FMTS.map { SimpleDateFormat(it, Locale.getDefault()).format(Date()) }) { i ->
                sp().edit().putInt("datefmt", i).apply(); render()
            }
        }
        head("Información")
        row("Acerca de Folio", "Versión ${versionName()}") { about() }
        row("Propietario", "RonnDu Corp.") { about() }
    }
}
