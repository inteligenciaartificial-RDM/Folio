package com.ronndu.folio

import android.content.Context
import android.graphics.Color
import android.graphics.drawable.Drawable
import android.graphics.drawable.GradientDrawable
import android.widget.EditText
import android.widget.FrameLayout
import android.widget.Toast
import androidx.appcompat.app.AlertDialog
import androidx.core.content.pm.PackageInfoCompat
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

class Pal(
    val name: String, val bg: Int, val bar: Int, val card: Int, val tx: Int, val sub: Int, val ac: Int,
    val bg2: Int = bg, val bar2: Int = bar
) {
    val dark: Boolean get() = androidx.core.graphics.ColorUtils.calculateLuminance(bg) < 0.45
    fun barDrawable(): Drawable = GradientDrawable(GradientDrawable.Orientation.LEFT_RIGHT, intArrayOf(bar, bar2))
    fun bgDrawable(): Drawable = GradientDrawable(GradientDrawable.Orientation.TOP_BOTTOM, intArrayOf(bg, bg2))
}

object T {
    private fun p(n: String, bg: String, bar: String, c: String, t: String, s: String, a: String, bg2: String = bg, bar2: String = bar) =
        Pal(n, Color.parseColor(bg), Color.parseColor(bar), Color.parseColor(c), Color.parseColor(t), Color.parseColor(s), Color.parseColor(a),
            Color.parseColor(bg2), Color.parseColor(bar2))

    /** Los 7 primeros son sólidos; desde el índice 7 son degradados. */
    val FIRST_GRADIENT = 7

    val list = listOf(
        p("Claro", "#FAFAFA", "#222222", "#FFFFFF", "#1C1C1C", "#666666", "#00897B"),
        p("Oscuro", "#121212", "#1E1E1E", "#1F1F1F", "#EEEEEE", "#999999", "#4AA3FF"),
        p("Rojo y negro", "#0D0D0D", "#B3121B", "#1A1A1A", "#F3F3F3", "#AA8888", "#FF2A35"),
        p("Azul océano", "#0B1722", "#0E3A5C", "#12273A", "#E6F1FA", "#7FA4BF", "#35C0FF"),
        p("Verde y negro", "#0C1710", "#145A2C", "#13261A", "#E8F5EC", "#86AD92", "#3DDC84"),
        p("Morado", "#150F20", "#4A1F86", "#21173A", "#F0E9FB", "#A897C8", "#B57CFF"),
        p("Naranja y negro", "#111111", "#E8590C", "#1C1C1C", "#F5F5F5", "#AA9988", "#FF9A3D"),
        p("Aurora", "#120C2C", "#6A11CB", "#1F1B45", "#F1EEFF", "#A9A5D6", "#9D8CFF", "#1B1F4B", "#2575FC"),
        p("Atardecer", "#1B0F18", "#FF512F", "#2A1823", "#FFF0F3", "#D9A6B8", "#FF7A59", "#2E1424", "#DD2476"),
        p("Océano profundo", "#061522", "#0072FF", "#0F2A40", "#E6F6FF", "#8FB7D1", "#4FC3F7", "#0B2F4A", "#00C6FF"),
        p("Esmeralda", "#07150F", "#0F9B8E", "#12281D", "#E9FFF3", "#8FC4A6", "#3DDC84", "#0C2D20", "#38EF7D"),
        p("Carmesí y negro", "#0A0A0A", "#7A0C12", "#1A1214", "#F6F1F1", "#B79A9C", "#FF3B3B", "#1E0B0E", "#E52D27"),
        p("Medianoche", "#0A0E1A", "#141E30", "#151D33", "#E8EEFF", "#93A3C9", "#6EA8FE", "#17203A", "#35527F"),
        p("Fuego", "#140A06", "#E52D12", "#26160D", "#FFF3E6", "#CFA886", "#FFB020", "#2A1409", "#F5AF19"),
        p("Grafito dorado", "#0F0F10", "#232323", "#1B1A17", "#F5F1E6", "#B5AD98", "#E5B93C", "#1D1B16", "#C9A227"),
        p("Lavanda (claro)", "#F7F4FF", "#7F7FD5", "#FFFFFF", "#221E3A", "#6F6A8F", "#6C63FF", "#E7E1FF", "#86A8E7"),
        p("Amanecer (claro)", "#FFF8F2", "#FF9966", "#FFFFFF", "#33201A", "#8C6A5E", "#F0504E", "#FFE6D9", "#FF5E62")
    )

    fun cur(c: Context): Pal {
        val s = c.sp()
        val b = list[s.getInt("theme", 0).coerceIn(0, list.lastIndex)]
        val a = s.getInt("accent", 0)
        return if (a != 0) Pal(b.name, b.bg, b.bar, b.card, b.tx, b.sub, a, b.bg2, b.bar2) else b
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
        .setMessage("Folio\n\nPropietario: RonnDu Corp.\nVersión: ${pi.versionName}\nCódigo de versión: $code\nCompilación: ${getString(R.string.build_run)}\n\nIconos: Material Design Icons (Pictogrammers), licencia Apache 2.0.")
        .setPositiveButton("Cerrar", null).show()
}
