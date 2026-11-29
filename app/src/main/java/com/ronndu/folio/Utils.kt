package com.ronndu.folio

import android.content.Context
import android.graphics.Color
import android.widget.EditText
import android.widget.FrameLayout
import android.widget.Toast
import androidx.appcompat.app.AlertDialog
import androidx.core.content.pm.PackageInfoCompat
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

class Pal(val name: String, val bg: Int, val bar: Int, val card: Int, val tx: Int, val sub: Int, val ac: Int)

object T {
    private fun p(n: String, bg: String, bar: String, c: String, t: String, s: String, a: String) =
        Pal(n, Color.parseColor(bg), Color.parseColor(bar), Color.parseColor(c), Color.parseColor(t), Color.parseColor(s), Color.parseColor(a))

    val list = listOf(
        p("Claro", "#FAFAFA", "#222222", "#FFFFFF", "#1C1C1C", "#666666", "#00897B"),
        p("Oscuro", "#121212", "#1E1E1E", "#1F1F1F", "#EEEEEE", "#999999", "#4AA3FF"),
        p("Rojo y negro", "#0D0D0D", "#B3121B", "#1A1A1A", "#F3F3F3", "#AA8888", "#FF2A35"),
        p("Azul océano", "#0B1722", "#0E3A5C", "#12273A", "#E6F1FA", "#7FA4BF", "#35C0FF"),
        p("Verde y negro", "#0C1710", "#145A2C", "#13261A", "#E8F5EC", "#86AD92", "#3DDC84"),
        p("Morado", "#150F20", "#4A1F86", "#21173A", "#F0E9FB", "#A897C8", "#B57CFF"),
        p("Naranja y negro", "#111111", "#E8590C", "#1C1C1C", "#F5F5F5", "#AA9988", "#FF9A3D")
    )

    fun cur(c: Context): Pal {
        val s = c.sp()
        val b = list[s.getInt("theme", 0).coerceIn(0, list.lastIndex)]
        val a = s.getInt("accent", 0)
        return if (a != 0) Pal(b.name, b.bg, b.bar, b.card, b.tx, b.sub, a) else b
    }
}

val DATE_FMTS = listOf("dd MMM yyyy", "dd/MM/yyyy", "yyyy-MM-dd", "MM/dd/yyyy")

fun Context.dp(x: Int) = (x * resources.displayMetrics.density).toInt()
fun Context.toast(s: String) = Toast.makeText(this, s, Toast.LENGTH_SHORT).show()
fun Context.sp() = getSharedPreferences("folio", 0)

fun Context.ask(title: String, init: String = "", ok: (String) -> Unit) {
    val e = EditText(this).apply { setText(init); setSingleLine(); setSelection(init.length) }
    val box = FrameLayout(this).apply { setPadding(dp(20), dp(8), dp(20), 0); addView(e) }
    AlertDialog.Builder(this).setTitle(title).setView(box)
        .setPositiveButton("Aceptar") { _, _ -> ok(e.text.toString().trim()) }
        .setNegativeButton("Cancelar", null).show()
}

fun Context.choose(title: String, items: List<String>, pick: (Int) -> Unit) {
    AlertDialog.Builder(this).setTitle(title).setItems(items.toTypedArray()) { _, i -> pick(i) }.show()
}

fun Context.sizeStr(n: Long): String {
    val l = Locale.getDefault()
    fun f(d: Double, s: String) = String.format(l, "%.1f %s", d, s)
    return when (sp().getInt("unit", 0)) {
        1 -> f(n / 1024.0, "kB")
        2 -> f(n / 1048576.0, "MB")
        3 -> f(n / 1073741824.0, "GB")
        else -> when {
            n < 1024 -> "$n B"
            n < 1048576 -> f(n / 1024.0, "kB")
            n < 1073741824 -> f(n / 1048576.0, "MB")
            else -> f(n / 1073741824.0, "GB")
        }
    }
}

fun Context.dateStr(ms: Long): String =
    SimpleDateFormat(DATE_FMTS[sp().getInt("datefmt", 0)], Locale.getDefault()).format(Date(ms))

fun Context.dateTimeStr(ms: Long): String =
    dateStr(ms) + " " + SimpleDateFormat("HH:mm", Locale.getDefault()).format(Date(ms))

fun Context.versionName(): String = packageManager.getPackageInfo(packageName, 0).versionName ?: "?"

fun Context.about() {
    val pi = packageManager.getPackageInfo(packageName, 0)
    val code = PackageInfoCompat.getLongVersionCode(pi)
    AlertDialog.Builder(this).setTitle("Acerca de")
        .setMessage("Folio\n\nPropietario: RonnDu Corp.\nVersión: ${pi.versionName}\nCódigo de versión: $code")
        .setPositiveButton("Cerrar", null).show()
}
