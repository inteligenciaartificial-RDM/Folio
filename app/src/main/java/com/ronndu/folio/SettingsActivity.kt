package com.ronndu.folio

import android.app.Dialog
import android.content.res.ColorStateList
import android.graphics.Color
import android.graphics.Typeface
import android.graphics.drawable.ColorDrawable
import android.graphics.drawable.GradientDrawable
import android.os.Bundle
import android.view.Gravity
import android.view.View
import android.view.ViewGroup
import android.view.ViewOutlineProvider
import android.view.Window
import android.widget.CheckBox
import android.widget.FrameLayout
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
    private var sec: LinearLayout? = null
    private val M = ViewGroup.LayoutParams.MATCH_PARENT
    private val W = ViewGroup.LayoutParams.WRAP_CONTENT
    private val accNames = listOf("Predeterminado", "Rojo", "Naranja", "Ámbar", "Verde", "Turquesa", "Azul", "Morado", "Rosa", "Personalizado…")
    private val accHex = listOf("", "#FF2A35", "#FF7A1A", "#FFB300", "#3DDC84", "#1AA395", "#35A0FF", "#B57CFF", "#FF5FA2", "")

    override fun onCreate(b: Bundle?) {
        super.onCreate(b)
        pal = T.cur(this)
        window.statusBarColor = pal.bar
        window.navigationBarColor = pal.bg
        val tb = Toolbar(this).apply { background = pal.barDrawable(); setTitleTextColor(Color.WHITE); elevation = dp(4).toFloat() }
        setSupportActionBar(tb)
        supportActionBar?.setDisplayHomeAsUpEnabled(true)
        supportActionBar?.title = "Ajustes"
        box = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL; setPadding(0, 0, 0, dp(24)) }
        val root = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL; background = pal.bgDrawable()
            addView(tb, M, dp(56))
            addView(ScrollView(this@SettingsActivity).apply { addView(box) }, M, M)
        }
        setContentView(root)
        render()
    }

    override fun onSupportNavigateUp(): Boolean { finish(); return true }

    private fun line() = if (pal.dark) 0x1FFFFFFF else 0x1F000000

    private fun head(t: String) {
        box.addView(TextView(this).apply {
            text = t.uppercase(); textSize = 12f; setTextColor(pal.ac); setTypeface(typeface, Typeface.BOLD); letterSpacing = .08f
            setPadding(dp(24), dp(22), dp(16), dp(8))
        })
        val c = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            background = GradientDrawable().apply { setColor(pal.card); cornerRadius = dp(18).toFloat(); setStroke(dp(1), line()) }
        }
        box.addView(c, LinearLayout.LayoutParams(M, W).apply { setMargins(dp(12), 0, dp(12), 0) })
        sec = c
    }

    private fun row(t: String, s: String?, go: () -> Unit) {
        val c = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL; setPadding(dp(16), dp(14), dp(16), dp(14)); setOnClickListener { go() }
        }
        c.addView(TextView(this).apply { text = t; textSize = 16f; setTextColor(pal.tx) })
        if (s != null) c.addView(TextView(this).apply { text = s; textSize = 13f; setTextColor(pal.sub) })
        (sec ?: box).addView(c)
    }

    private fun check(t: String, k: String, def: Boolean) {
        val r = LinearLayout(this).apply { gravity = Gravity.CENTER_VERTICAL; setPadding(dp(16), dp(10), dp(16), dp(10)) }
        val cb = CheckBox(this).apply {
            isChecked = sp().getBoolean(k, def); buttonTintList = ColorStateList.valueOf(pal.ac)
            setOnCheckedChangeListener { _, v -> sp().edit().putBoolean(k, v).apply() }
        }
        r.addView(TextView(this).apply { text = t; textSize = 16f; setTextColor(pal.tx) }, LinearLayout.LayoutParams(0, W, 1f))
        r.addView(cb)
        r.setOnClickListener { cb.toggle() }
        (sec ?: box).addView(r)
    }

    private fun themeSheet() {
        val dlg = Dialog(this)
        dlg.requestWindowFeature(Window.FEATURE_NO_TITLE)
        val rad = dp(22).toFloat()
        val col = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL; setPadding(0, dp(14), 0, dp(16))
            background = GradientDrawable().apply { setColor(pal.card); cornerRadii = floatArrayOf(rad, rad, rad, rad, 0f, 0f, 0f, 0f) }
        }
        col.addView(TextView(this).apply {
            text = "Tema"; textSize = 18f; setTextColor(pal.tx); setTypeface(typeface, Typeface.BOLD); setPadding(dp(20), dp(2), dp(20), dp(4))
        })
        val current = sp().getInt("theme", 0)
        fun title(t: String) = col.addView(TextView(this).apply {
            text = t.uppercase(); textSize = 12f; setTextColor(pal.ac); setTypeface(typeface, Typeface.BOLD); letterSpacing = .08f
            setPadding(dp(20), dp(14), dp(20), dp(4))
        })
        T.list.forEachIndexed { i, p ->
            if (i == 0) title("Colores sólidos")
            if (i == T.FIRST_GRADIENT) title("Degradados")
            val r = LinearLayout(this).apply {
                gravity = Gravity.CENTER_VERTICAL; setPadding(dp(20), dp(8), dp(20), dp(8))
                setOnClickListener { sp().edit().putInt("theme", i).apply(); dlg.dismiss(); recreate() }
            }
            val sw = FrameLayout(this).apply {
                background = GradientDrawable(GradientDrawable.Orientation.TOP_BOTTOM, intArrayOf(p.bg, p.bg2)).apply {
                    cornerRadius = dp(10).toFloat(); setStroke(dp(1), 0x33888888)
                }
                clipToOutline = true; outlineProvider = ViewOutlineProvider.BACKGROUND
            }
            sw.addView(View(this).apply { background = GradientDrawable(GradientDrawable.Orientation.LEFT_RIGHT, intArrayOf(p.bar, p.bar2)) },
                FrameLayout.LayoutParams(M, dp(14)))
            sw.addView(View(this).apply { background = GradientDrawable().apply { shape = GradientDrawable.OVAL; setColor(p.ac) } },
                FrameLayout.LayoutParams(dp(12), dp(12), Gravity.BOTTOM or Gravity.END).apply { setMargins(0, 0, dp(8), dp(6)) })
            r.addView(sw, dp(76), dp(44))
            r.addView(TextView(this).apply { text = p.name; textSize = 16f; setTextColor(pal.tx); setPadding(dp(16), 0, 0, 0) }, LinearLayout.LayoutParams(0, W, 1f))
            if (i == current) r.addView(TextView(this).apply { text = "✔"; textSize = 18f; setTextColor(pal.ac) })
            col.addView(r)
        }
        dlg.setContentView(ScrollView(this).apply { addView(col) })
        dlg.window?.apply {
            setLayout(M, W); setGravity(Gravity.BOTTOM)
            setBackgroundDrawable(ColorDrawable(Color.TRANSPARENT)); setDimAmount(.5f)
        }
        dlg.show()
    }

    private fun render() {
        box.removeAllViews()
        sec = null
        head("Aspecto")
        row("Tema", T.list[sp().getInt("theme", 0).coerceIn(0, T.list.lastIndex)].name) { themeSheet() }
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
