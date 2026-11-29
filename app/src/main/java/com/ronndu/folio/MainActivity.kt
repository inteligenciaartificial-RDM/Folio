package com.ronndu.folio

import android.Manifest
import android.app.AppOpsManager
import android.app.usage.StorageStatsManager
import android.content.Context
import android.content.Intent
import android.content.pm.ApplicationInfo
import android.content.res.ColorStateList
import android.graphics.Bitmap
import android.graphics.Color
import android.graphics.Typeface
import android.graphics.drawable.Drawable
import android.graphics.drawable.GradientDrawable
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.os.Environment
import android.os.Handler
import android.os.Looper
import android.os.Process
import android.os.StatFs
import android.os.storage.StorageManager
import android.provider.OpenableColumns
import android.provider.Settings
import android.text.TextUtils
import android.view.Gravity
import android.view.Menu
import android.view.MenuItem
import android.view.View
import android.view.ViewGroup
import android.widget.FrameLayout
import android.widget.GridLayout
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.ProgressBar
import android.widget.ScrollView
import android.widget.TextView
import androidx.activity.OnBackPressedCallback
import androidx.activity.result.contract.ActivityResultContracts
import androidx.appcompat.app.ActionBarDrawerToggle
import androidx.appcompat.app.AlertDialog
import androidx.appcompat.app.AppCompatActivity
import androidx.appcompat.widget.Toolbar
import androidx.core.content.FileProvider
import androidx.documentfile.provider.DocumentFile
import androidx.drawerlayout.widget.DrawerLayout
import androidx.recyclerview.widget.GridLayoutManager
import androidx.recyclerview.widget.LinearLayoutManager
import androidx.recyclerview.widget.RecyclerView
import java.io.File
import java.util.concurrent.Executors

private const val M = ViewGroup.LayoutParams.MATCH_PARENT
private const val W = ViewGroup.LayoutParams.WRAP_CONTENT
private val CATCOL = mapOf("img" to "#AB47BC", "aud" to "#26A69A", "vid" to "#EF5350", "doc" to "#42A5F5", "arc" to "#8D6E63", "other" to "#90A4AE")
private val CATNAME = mapOf("img" to "Imágenes", "aud" to "Audio", "vid" to "Videos", "doc" to "Documentos", "arc" to "Archivos", "other" to "Otros")
private val PROV = listOf(
    Pair("Google Drive", "com.google.android.apps.docs"),
    Pair("OneDrive", "com.microsoft.skydrive"),
    Pair("Dropbox", "com.dropbox.android"),
    Pair("MEGA", "mega.privacy.android.app"),
    Pair("Box", "com.box.android"),
    Pair("pCloud", "com.pcloud.pcloud")
)

class Tile(val g: String, val t: String, val s: String, val go: () -> Unit)
class VH(v: View, val ic: ImageView, val a: TextView, val b: TextView, val ck: TextView) : RecyclerView.ViewHolder(v)
class AppInfo(val label: String, val pkg: String, val size: Long, val ver: String, val icon: Drawable, val src: String, val inst: Long, val upd: Long)

class MainActivity : AppCompatActivity() {
    lateinit var pal: Pal
    lateinit var drawer: DrawerLayout
    lateinit var drawerPanel: LinearLayout
    lateinit var content: FrameLayout
    lateinit var bottom: LinearLayout
    lateinit var toolbar: Toolbar
    lateinit var toggle: ActionBarDrawerToggle

    private val pool = Executors.newCachedThreadPool()
    private val ui = Handler(Looper.getMainLooper())
    private val root: File = Environment.getExternalStorageDirectory()
    private var stack = ArrayList<Node>()
    private var listOverride: List<Node>? = null
    private var cur: List<Node> = emptyList()
    private var mode = "home"
    private var barTitle = "Folio"
    private var filter = ""
    private val sel = LinkedHashSet<String>()
    private var clip: List<Node> = emptyList()
    private var cut = false
    private var index: List<File> = emptyList()
    private var apps: List<AppInfo> = emptyList()
    private var drawerTab = 0
    private var gen = 0
    private var rv: RecyclerView? = null
    private var anaMore = false
    private var appStats: List<Pair<AppInfo, Long>>? = null
    private var statsBusy = false
    private var junk: List<File>? = null

    private val pickTree = registerForActivityResult(ActivityResultContracts.OpenDocumentTree()) { u ->
        if (u != null) {
            contentResolver.takePersistableUriPermission(u, Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_GRANT_WRITE_URI_PERMISSION)
            val s = sp().getStringSet("clouds", emptySet())!!.toMutableSet()
            s.add(u.toString())
            sp().edit().putStringSet("clouds", s).apply()
            toast("Nube conectada")
            showClouds(); buildDrawer()
        }
    }

    private val pickFiles = registerForActivityResult(ActivityResultContracts.GetMultipleContents()) { uris ->
        val d = stack.lastOrNull()
        if (d != null) {
            pool.execute {
                for (u in uris) {
                    try {
                        contentResolver.openInputStream(u)?.use { i ->
                            d.write(this, Ops.uniq(d, nameOf(u)))?.use { o -> i.copyTo(o) }
                        }
                    } catch (e: Exception) { }
                }
                ui.post { toast("Archivos subidos"); showBrowse() }
            }
        }
    }

    private fun nameOf(u: Uri): String =
        contentResolver.query(u, null, null, null, null)?.use { c ->
            if (c.moveToFirst()) {
                val i = c.getColumnIndex(OpenableColumns.DISPLAY_NAME)
                if (i >= 0) c.getString(i) else null
            } else null
        } ?: "archivo"

    // ---------- helpers de UI ----------
    private fun bg(color: Int, r: Int = 12) = GradientDrawable().apply { setColor(color); cornerRadius = dp(r).toFloat() }

    private fun tv(text: String, size: Float, color: Int, bold: Boolean = false) = TextView(this).apply {
        this.text = text; textSize = size; setTextColor(color)
        if (bold) setTypeface(typeface, Typeface.BOLD)
    }

    private fun setBar(t: String) { supportActionBar?.title = t }
    private fun gname(n: String) = catOf(n).ifEmpty { "file" }
    private fun setThumb(v: ImageView, b: Bitmap) { v.setPadding(0, 0, 0, 0); v.scaleType = ImageView.ScaleType.CENTER_CROP; v.setImageBitmap(b) }
    private fun ico(a: AppInfo): Drawable = a.icon.constantState?.newDrawable() ?: a.icon
    private fun installed(pkg: String) = try { packageManager.getPackageInfo(pkg, 0); true } catch (e: Exception) { false }

    // ---------- ciclo de vida ----------
    override fun onCreate(b: Bundle?) {
        super.onCreate(b)
        pal = T.cur(this)
        window.statusBarColor = pal.bar
        window.navigationBarColor = pal.bg
        toolbar = Toolbar(this).apply { setBackgroundColor(pal.bar); setTitleTextColor(Color.WHITE) }
        setSupportActionBar(toolbar)
        content = FrameLayout(this)
        bottom = LinearLayout(this).apply { setBackgroundColor(pal.bar); visibility = View.GONE }
        val main = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL; setBackgroundColor(pal.bg)
            addView(toolbar, M, dp(56))
            addView(content, LinearLayout.LayoutParams(M, 0, 1f))
            addView(this@MainActivity.bottom, M, W)
        }
        drawerPanel = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL; setBackgroundColor(pal.bg) }
        drawer = DrawerLayout(this)
        drawer.addView(main, DrawerLayout.LayoutParams(M, M))
        drawer.addView(drawerPanel, DrawerLayout.LayoutParams(dp(300), M).apply { gravity = Gravity.START })
        setContentView(drawer)
        toggle = ActionBarDrawerToggle(this, drawer, toolbar, R.string.abrir, R.string.cerrar)
        drawer.addDrawerListener(toggle)
        drawer.addDrawerListener(object : DrawerLayout.SimpleDrawerListener() {
            override fun onDrawerOpened(v: View) { buildDrawer() }
        })
        toggle.syncState()
        onBackPressedDispatcher.addCallback(this, object : OnBackPressedCallback(true) {
            override fun handleOnBackPressed() { back() }
        })
        showHome()
    }

    override fun onResume() {
        super.onResume()
        val n = T.cur(this)
        if (n.bg != pal.bg || n.ac != pal.ac || n.bar != pal.bar) { recreate(); return }
        if (!hasPerm()) { mode = "perm"; showPerm(); return }
        if (mode == "perm") mode = "home"
        buildDrawer()
        scan { if (mode == "home") showHome() else if (mode == "apps") showApps() else if (mode == "analysis") showAnalysis() }
        if (mode == "browse") showBrowse()
    }

    private fun back() {
        when {
            drawer.isDrawerOpen(Gravity.START) -> drawer.closeDrawers()
            sel.isNotEmpty() -> { sel.clear(); setBar(barTitle); refreshBottom(); rv?.adapter?.notifyDataSetChanged() }
            mode == "browse" && stack.size > 1 && listOverride == null -> { stack.removeAt(stack.size - 1); filter = ""; showBrowse() }
            mode != "home" -> showHome()
            else -> finish()
        }
    }

    // ---------- permisos e índice ----------
    private fun hasPerm() = if (Build.VERSION.SDK_INT >= 30) Environment.isExternalStorageManager()
    else checkSelfPermission(Manifest.permission.READ_EXTERNAL_STORAGE) == android.content.pm.PackageManager.PERMISSION_GRANTED

    private fun askPerm() {
        if (Build.VERSION.SDK_INT >= 30)
            startActivity(Intent(Settings.ACTION_MANAGE_APP_ALL_FILES_ACCESS_PERMISSION, Uri.parse("package:$packageName")))
        else requestPermissions(arrayOf(Manifest.permission.READ_EXTERNAL_STORAGE, Manifest.permission.WRITE_EXTERNAL_STORAGE), 1)
    }

    private fun showPerm() {
        content.removeAllViews(); setBar("Folio"); refreshBottom()
        val c = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL; gravity = Gravity.CENTER; setPadding(dp(30), 0, dp(30), 0) }
        c.addView(iconTile("folder", 96, 28), dp(96), dp(96))
        c.addView(tv("Folio necesita acceso a tus archivos para mostrarlos y administrarlos.", 16f, pal.tx).apply { gravity = Gravity.CENTER; setPadding(0, dp(18), 0, dp(20)) })
        c.addView(tv("Conceder acceso", 16f, Color.BLACK, true).apply {
            gravity = Gravity.CENTER; setPadding(dp(24), dp(12), dp(24), dp(12)); background = bg(pal.ac, 24)
            setOnClickListener { askPerm() }
        })
        content.addView(c, M, M)
    }

    private fun loadApps(): List<AppInfo> {
        val pm = packageManager
        return pm.getInstalledApplications(0)
            .filter { (it.flags and ApplicationInfo.FLAG_SYSTEM) == 0 || (it.flags and ApplicationInfo.FLAG_UPDATED_SYSTEM_APP) != 0 }
            .map { ai ->
                val sz = File(ai.sourceDir).length() + (ai.splitSourceDirs?.sumOf { File(it).length() } ?: 0L)
                val pi = try { pm.getPackageInfo(ai.packageName, 0) } catch (e: Exception) { null }
                AppInfo(pm.getApplicationLabel(ai).toString(), ai.packageName, sz, pi?.versionName ?: "", pm.getApplicationIcon(ai), ai.sourceDir, pi?.firstInstallTime ?: 0L, pi?.lastUpdateTime ?: 0L)
            }
            .sortedBy { it.label.lowercase() }
    }

    private fun scan(done: () -> Unit) {
        pool.execute {
            val l = ArrayList<File>()
            try {
                root.walkTopDown().onEnter { !it.name.startsWith(".") && it.name != "Android" }.forEach { if (it.isFile) l.add(it) }
            } catch (e: Exception) { }
            val ap = try { loadApps() } catch (e: Exception) { emptyList() }
            ui.post { index = l; apps = ap; done() }
        }
    }

    // ---------- inicio ----------
    private fun showHome() {
        mode = "home"; stack = ArrayList(); listOverride = null; sel.clear(); filter = ""
        refreshBottom(); barTitle = "Folio"; setBar(barTitle)
        val st = StatFs(root.path)
        val tot = st.totalBytes.coerceAtLeast(1)
        val used = tot - st.availableBytes
        val dl = File(root, "Download")
        fun sub(l: List<File>) = "${sizeStr(l.sumOf { it.length() })} (${l.size})"
        fun cat(c: String) = index.filter { catOf(it.name) == c }
        val week = System.currentTimeMillis() - 7 * 86400000L
        val tiles = listOf(
            Tile("storage", "Almacenamiento", "${sizeStr(used)} / ${sizeStr(tot)}") { goDir(root, "Almacenamiento") },
            Tile("download", "Descargas", sub(index.filter { it.path.startsWith(dl.path) })) { goDir(dl, "Descargas") },
            Tile("chart", "Análisis", "${used * 100 / tot}% utilizado") { showAnalysis() },
            Tile("img", "Imágenes", sub(cat("img"))) { showCat("img", "Imágenes") },
            Tile("aud", "Audio", sub(cat("aud"))) { showCat("aud", "Audio") },
            Tile("vid", "Videos", sub(cat("vid"))) { showCat("vid", "Videos") },
            Tile("doc", "Documentos", sub(cat("doc"))) { showCat("doc", "Documentos") },
            Tile("app", "Aplicaciones", "${sizeStr(apps.sumOf { it.size })} (${apps.size})") { showApps() },
            Tile("clock", "Nuevos archivos", sub(index.filter { it.lastModified() > week })) { showCat("new", "Nuevos archivos") },
            Tile("cloud", "Nube", "${sp().getStringSet("clouds", emptySet())!!.size} cuentas") { showClouds() },
            Tile("remote", "Remoto", "Próximamente") { toast("Remoto estará disponible en una próxima versión") },
            Tile("pc", "Acceso desde PC", "Próximamente") { toast("Acceso desde PC estará disponible en una próxima versión") }
        )
        val g = GridLayout(this).apply { columnCount = 3; setPadding(dp(8), dp(12), dp(8), dp(12)) }
        tiles.forEach { t ->
            val v = LinearLayout(this).apply {
                orientation = LinearLayout.VERTICAL; gravity = Gravity.CENTER_HORIZONTAL
                setPadding(dp(4), dp(10), dp(4), dp(10)); setOnClickListener { t.go() }
            }
            v.addView(iconTile(t.g, 68, 20), dp(68), dp(68))
            v.addView(tv(t.t, 14f, pal.tx).apply { maxLines = 1; ellipsize = TextUtils.TruncateAt.END; setPadding(0, dp(6), 0, 0) })
            v.addView(tv(t.s, 11f, pal.sub).apply { maxLines = 1; ellipsize = TextUtils.TruncateAt.END })
            g.addView(v, GridLayout.LayoutParams(GridLayout.spec(GridLayout.UNDEFINED), GridLayout.spec(GridLayout.UNDEFINED, 1f)).apply { width = 0 })
        }
        content.removeAllViews()
        content.addView(ScrollView(this).apply { addView(g) }, M, M)
    }

    private fun goDir(f: File, t: String) {
        drawer.closeDrawers()
        if (!f.exists()) f.mkdirs()
        stack = arrayListOf(Node(file = f)); listOverride = null; filter = ""; sel.clear(); barTitle = t
        showBrowse()
    }

    private fun showCat(c: String, t: String) {
        val week = System.currentTimeMillis() - 7 * 86400000L
        val l = index.filter { if (c == "new") it.lastModified() > week else catOf(it.name) == c }
        stack = ArrayList(); listOverride = l.map { Node(file = it) }.sortedByDescending { it.time }
        sel.clear(); filter = ""; barTitle = t; showBrowse()
    }

    // ---------- explorador ----------
    private fun sorted(l: List<Node>): List<Node> {
        val cmp: Comparator<Node> = when (sp().getInt("sort", 0)) {
            1 -> compareByDescending<Node> { it.name.lowercase() }
            2 -> compareByDescending<Node> { it.time }
            3 -> compareBy<Node> { it.time }
            4 -> compareByDescending<Node> { it.size }
            5 -> compareBy<Node> { it.size }
            6 -> compareBy<Node> { it.name.substringAfterLast('.', "").lowercase() }.thenBy { it.name.lowercase() }
            else -> compareBy<Node> { it.name.lowercase() }
        }
        return l.sortedWith(compareByDescending<Node> { it.isDir }.then(cmp))
    }

    private fun fileSortDialog() {
        choose("Ordenar por", listOf("Nombre (A-Z)", "Nombre (Z-A)", "Fecha (recientes primero)", "Fecha (antiguos primero)", "Tamaño (mayor primero)", "Tamaño (menor primero)", "Tipo")) { i ->
            sp().edit().putInt("sort", i).apply(); if (mode == "browse") showBrowse()
        }
    }

    private fun appSortDialog() {
        choose("Ordenar aplicaciones por", listOf("Nombre (A-Z)", "Nombre (Z-A)", "Tamaño (mayor primero)", "Tamaño (menor primero)", "Fecha de instalación", "Última actualización")) { i ->
            sp().edit().putInt("appsort", i).apply(); showApps()
        }
    }

    private fun showBrowse() {
        mode = "browse"; gen++
        val g = gen
        val st = stack.lastOrNull()
        val ov = listOverride
        val hidden = sp().getBoolean("showHidden", false)
        setBar(if (sel.isEmpty()) barTitle else "${sel.size} seleccionados")
        refreshBottom()
        content.removeAllViews()
        content.addView(tv("Cargando…", 15f, pal.sub).apply { gravity = Gravity.CENTER }, M, M)
        pool.execute {
            val l = (ov ?: st?.children() ?: emptyList()).filter { hidden || !it.name.startsWith(".") }
            val s = sorted(l)
            ui.post { if (g == gen) { cur = s; drawList() } }
        }
    }

    private fun pathText(): String {
        if (listOverride != null || stack.isEmpty()) return ""
        val f = stack.first().file
        return if (f != null) (stack.last().file?.path ?: "").removePrefix(root.path).ifEmpty { "/" }
        else stack.joinToString(" › ") { it.name }
    }

    private fun drawList() {
        content.removeAllViews()
        val shown = if (filter.isBlank()) cur else cur.filter { it.name.contains(filter, true) }
        val col = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL }
        col.addView(tv(pathText(), 12f, pal.sub).apply { setPadding(dp(14), dp(8), dp(14), dp(4)) })
        if (shown.isEmpty()) {
            col.addView(tv("No hay archivos aquí", 15f, pal.sub).apply { gravity = Gravity.CENTER; setPadding(0, dp(60), 0, 0) }, M, W)
        } else {
            val vm = sp().getInt("view", 0)
            val r = RecyclerView(this).apply {
                layoutManager = if (vm == 1) GridLayoutManager(this@MainActivity, 3) else LinearLayoutManager(this@MainActivity)
                adapter = Adp(shown, vm)
                clipToPadding = false; setPadding(0, 0, 0, dp(80))
            }
            rv = r
            col.addView(r, LinearLayout.LayoutParams(M, 0, 1f))
        }
        content.addView(col, M, M)
        if (listOverride == null && stack.isNotEmpty()) {
            val fab = glyph("plus", Color.BLACK, pal.ac).apply {
                background = bg(pal.ac, 30); setPadding(dp(16), dp(16), dp(16), dp(16)); setOnClickListener { fabMenu() }
            }
            content.addView(fab, FrameLayout.LayoutParams(dp(58), dp(58)).apply { gravity = Gravity.END or Gravity.BOTTOM; setMargins(0, 0, dp(18), dp(18)) })
        }
        refreshBottom()
    }

    inner class Adp(val d: List<Node>, val vm: Int) : RecyclerView.Adapter<RecyclerView.ViewHolder>() {
        override fun getItemCount() = d.size
        override fun onCreateViewHolder(p: ViewGroup, t: Int): RecyclerView.ViewHolder {
            val ctx = this@MainActivity
            if (vm == 1) {
                val w = resources.displayMetrics.widthPixels / 3 - dp(12)
                val ic = iconTile("file", 80, 14)
                val a = tv("", 12f, pal.tx).apply { maxLines = 2; ellipsize = TextUtils.TruncateAt.END; gravity = Gravity.CENTER_HORIZONTAL; setPadding(0, dp(4), 0, 0) }
                val b = tv("", 10f, pal.sub).apply { gravity = Gravity.CENTER_HORIZONTAL }
                val ck = tv("", 18f, pal.ac)
                val inner = LinearLayout(ctx).apply { orientation = LinearLayout.VERTICAL; setPadding(dp(6), dp(6), dp(6), dp(6)) }
                inner.addView(ic, w, w); inner.addView(a, M, W); inner.addView(b, M, W)
                val fl = FrameLayout(ctx).apply { layoutParams = RecyclerView.LayoutParams(M, W) }
                fl.addView(inner, M, W)
                fl.addView(ck, FrameLayout.LayoutParams(W, W, Gravity.TOP or Gravity.END).apply { setMargins(0, dp(10), dp(12), 0) })
                return VH(fl, ic, a, b, ck)
            }
            val big = vm == 2
            val sz = if (big) 64 else 44
            val row = LinearLayout(ctx).apply {
                gravity = Gravity.CENTER_VERTICAL
                setPadding(dp(14), dp(if (big) 12 else 10), dp(14), dp(if (big) 12 else 10))
                layoutParams = RecyclerView.LayoutParams(M, W)
            }
            val ic = iconTile("file", sz)
            row.addView(ic, dp(sz), dp(sz))
            val col = LinearLayout(ctx).apply { orientation = LinearLayout.VERTICAL; setPadding(dp(12), 0, dp(8), 0) }
            val a = tv("", 16f, pal.tx).apply { maxLines = if (big) 2 else 1; ellipsize = TextUtils.TruncateAt.END }
            val b = tv("", 12f, pal.sub)
            col.addView(a); col.addView(b)
            row.addView(col, LinearLayout.LayoutParams(0, W, 1f))
            val ck = tv("", 18f, pal.ac)
            row.addView(ck)
            return VH(row, ic, a, b, ck)
        }

        override fun onBindViewHolder(holder: RecyclerView.ViewHolder, pos: Int) {
            val n = d[pos]; val h = holder as VH
            val tile = if (n.isDir) "folder" else gname(n.name)
            h.a.text = n.name
            when (vm) {
                1 -> applyTile(h.ic, tile, 80, 14)
                2 -> applyTile(h.ic, tile, 64, 16)
                else -> applyTile(h.ic, tile, 44, 11)
            }
            val ext = n.name.substringAfterLast('.', "").uppercase()
            h.b.text = when (vm) {
                1 -> if (n.isDir) "Carpeta" else sizeStr(n.size)
                2 -> {
                    val l1 = if (n.isDir) (if (n.file != null) "Carpeta · ${n.file.list()?.size ?: 0} elementos" else "Carpeta")
                    else "${sizeStr(n.size)} · ${ext.ifEmpty { "Archivo" }}"
                    val l3 = if (listOverride != null || filter.isNotBlank()) "\n" + (n.file?.parent ?: "") else ""
                    "$l1\n${dateTimeStr(n.time)}$l3"
                }
                else -> if (n.isDir) dateStr(n.time) else "${sizeStr(n.size)} · ${dateStr(n.time)}"
            }
            val key = n.key
            h.ic.tag = key
            val c = catOf(n.name)
            if (!n.isDir && (c == "img" || c == "vid" || c == "aud" || c == "app")) {
                val px = if (vm == 0) 160 else 320
                val cached = Thumbs.peek(n, px)
                if (cached != null) setThumb(h.ic, cached)
                else Thumbs.load(this@MainActivity, n, px) { bmp -> if (bmp != null && h.ic.tag == key) setThumb(h.ic, bmp) }
            }
            val s = sel.contains(key)
            h.itemView.setBackgroundColor(if (s) (pal.ac and 0xFFFFFF) or 0x40000000 else Color.TRANSPARENT)
            h.ck.text = if (sel.isNotEmpty()) (if (s) "✔" else "○") else ""
            h.itemView.setOnClickListener { click(n) }
            h.itemView.setOnLongClickListener { toggleSel(n); true }
        }
    }

    private fun click(n: Node) {
        when {
            sel.isNotEmpty() -> toggleSel(n)
            n.isDir -> { stack.add(n); listOverride = null; filter = ""; showBrowse() }
            else -> open(n)
        }
    }

    private fun toggleSel(n: Node) {
        if (!sel.remove(n.key)) sel.add(n.key)
        setBar(if (sel.isEmpty()) barTitle else "${sel.size} seleccionados")
        rv?.adapter?.notifyDataSetChanged()
        refreshBottom()
    }

    private fun selNodes() = cur.filter { sel.contains(it.key) }

    private fun btn(g: String, label: String, go: () -> Unit) {
        val v = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL; gravity = Gravity.CENTER; setPadding(0, dp(8), 0, dp(8)); setOnClickListener { go() }
        }
        v.addView(glyph(g, Color.WHITE, pal.bar), dp(22), dp(22))
        v.addView(tv(label, 11f, Color.WHITE).apply { gravity = Gravity.CENTER; maxLines = 1 })
        bottom.addView(v, LinearLayout.LayoutParams(0, W, 1f))
    }

    private fun refreshBottom() {
        bottom.removeAllViews()
        if (sel.isNotEmpty()) {
            btn("copy", "Copiar") { doCopy(true) }
            btn("cut", "Mover") { doCopy(false) }
            btn("trash", "Borrar") { doDelete() }
            if (sel.size == 1) btn("edit", "Nombre") { doRename() }
            btn("star", "Favorito") { doFav() }
            if (sel.size == 1) btn("share", "Enviar") { doShare() }
        } else if (clip.isNotEmpty() && stack.isNotEmpty() && listOverride == null) {
            btn("check", "Pegar aquí (${clip.size})") { doPaste() }
            btn("plus", "Cancelar") { clip = emptyList(); refreshBottom() }
        }
        bottom.visibility = if (bottom.childCount > 0) View.VISIBLE else View.GONE
    }

    // ---------- acciones ----------
    private fun doCopy(copy: Boolean) {
        clip = selNodes(); cut = !copy; sel.clear()
        toast("${clip.size} elemento(s) listos. Abre el destino (carpeta o nube) y pulsa Pegar")
        setBar(barTitle); rv?.adapter?.notifyDataSetChanged(); refreshBottom()
    }

    private fun doPaste() {
        val d = stack.lastOrNull() ?: return
        val items = clip; val mv = cut
        toast("Transfiriendo…")
        pool.execute {
            var err = 0
            for (s in items) {
                try {
                    if (s.isDir && s.file != null && d.file != null && d.file.canonicalPath.startsWith(s.file.canonicalPath + File.separator)) { err++; continue }
                    if (mv) Ops.move(this, s, d) else Ops.copy(this, s, d)
                } catch (e: Exception) { err++ }
            }
            ui.post {
                if (mv) clip = emptyList()
                toast(if (err == 0) "Listo" else "Terminado con $err error(es)")
                showBrowse()
            }
        }
    }

    private fun inTrash() = stack.firstOrNull()?.file?.name == ".folio_trash"
    private fun trash() = File(root, ".folio_trash").apply { mkdirs() }

    private fun doDelete() {
        val items = selNodes()
        AlertDialog.Builder(this).setTitle("¿Eliminar ${items.size} elemento(s)?")
            .setPositiveButton("Eliminar") { _, _ ->
                val useTrash = sp().getBoolean("trash", true) && !inTrash()
                pool.execute {
                    for (n in items) {
                        try { if (n.file != null && useTrash) Ops.move(this, n, Node(file = trash())) else n.delete() } catch (e: Exception) { }
                    }
                    ui.post { sel.clear(); showBrowse() }
                }
            }.setNegativeButton("Cancelar", null).show()
    }

    private fun doRename() {
        val n = selNodes().firstOrNull() ?: return
        ask("Renombrar", n.name) { nn ->
            if (nn.isNotEmpty()) pool.execute { n.rename(nn); ui.post { sel.clear(); showBrowse() } }
        }
    }

    private fun doFav() {
        val s = sp().getStringSet("favs", emptySet())!!.toMutableSet()
        selNodes().filter { it.file != null }.forEach { if (!s.remove(it.key)) s.add(it.key) }
        sp().edit().putStringSet("favs", s).apply()
        sel.clear(); toast("Favoritos actualizados"); showBrowse(); buildDrawer()
    }

    private fun doShare() {
        val n = selNodes().firstOrNull() ?: return
        if (n.isDir) return toast("Solo se pueden enviar archivos")
        val uri = n.file?.let { FileProvider.getUriForFile(this, "$packageName.provider", it) } ?: n.doc!!.uri
        val i = Intent(Intent.ACTION_SEND).setType(mimeOf(n.name)).putExtra(Intent.EXTRA_STREAM, uri).addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
        startActivity(Intent.createChooser(i, "Enviar"))
        sel.clear(); showBrowse()
    }

    private fun open(n: Node) {
        n.file?.let { f ->
            val r = (sp().getString("recent", "") ?: "").split("\n").filter { it.isNotEmpty() && it != f.path }
            sp().edit().putString("recent", (listOf(f.path) + r).take(30).joinToString("\n")).apply()
        }
        val c = catOf(n.name)
        if (c == "aud" || c == "vid" || c == "img") {
            val list = (if (cur.any { it.key == n.key }) cur else listOf(n)).filter { !it.isDir && catOf(it.name) == c }
            val i = list.indexOfFirst { it.key == n.key }.coerceAtLeast(0)
            val target = if (c == "img") ImageViewerActivity::class.java else PlayerActivity::class.java
            startActivity(Intent(this, target)
                .putExtra("uris", list.map { it.key }.toTypedArray())
                .putExtra("names", list.map { it.name }.toTypedArray())
                .putExtra("idx", i).putExtra("video", c == "vid"))
            return
        }
        val uri = n.file?.let { FileProvider.getUriForFile(this, "$packageName.provider", it) } ?: n.doc!!.uri
        val i = Intent(Intent.ACTION_VIEW).setDataAndType(uri, mimeOf(n.name)).addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
        try { startActivity(i) } catch (e: Exception) { toast("No hay ninguna app para abrir este archivo") }
    }

    private fun fabMenu() {
        choose("Crear o subir", listOf("Nueva carpeta", "Nuevo archivo de texto", "Subir archivos del teléfono")) { i ->
            val d = stack.lastOrNull() ?: return@choose
            when (i) {
                0 -> ask("Nombre de la carpeta", "Nueva carpeta") { n ->
                    if (n.isNotEmpty()) pool.execute { d.mkdir(n); ui.post { showBrowse() } }
                }
                1 -> ask("Nombre del archivo", "nota.txt") { n ->
                    if (n.isNotEmpty()) ask("Contenido") { txt ->
                        pool.execute { d.write(this, Ops.uniq(d, n))?.use { it.write(txt.toByteArray()) }; ui.post { showBrowse() } }
                    }
                }
                else -> pickFiles.launch("*/*")
            }
        }
    }

    // ---------- aplicaciones ----------
    private fun showApps() {
        mode = "apps"; sel.clear(); refreshBottom(); setBar("Aplicaciones"); content.removeAllViews()
        val so = sp().getInt("appsort", 0).coerceIn(0, 5)
        val list = when (so) {
            1 -> apps.sortedByDescending { it.label.lowercase() }
            2 -> apps.sortedByDescending { it.size }
            3 -> apps.sortedBy { it.size }
            4 -> apps.sortedByDescending { it.inst }
            5 -> apps.sortedByDescending { it.upd }
            else -> apps.sortedBy { it.label.lowercase() }
        }
        val sn = listOf("nombre (A-Z)", "nombre (Z-A)", "tamaño (mayor primero)", "tamaño (menor primero)", "fecha de instalación", "última actualización")[so]
        val col = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL; setPadding(0, dp(8), 0, dp(16)) }
        val head = LinearLayout(this).apply { gravity = Gravity.CENTER_VERTICAL; setPadding(dp(16), dp(10), dp(16), dp(6)) }
        head.addView(tv("Instaladas (${apps.size}) · $sn", 13f, pal.ac, true), LinearLayout.LayoutParams(0, W, 1f))
        head.addView(tv("ORDENAR", 13f, pal.tx, true).apply { setPadding(dp(12), dp(8), 0, dp(8)); setOnClickListener { appSortDialog() } })
        col.addView(head)
        list.forEach { a ->
            val lead = ImageView(this).apply { setImageDrawable(ico(a)) }
            val extra = when (so) { 4 -> " · ${dateStr(a.inst)}"; 5 -> " · ${dateStr(a.upd)}"; else -> "" }
            col.addView(drowV(lead, a.label, "${a.ver} · ${sizeStr(a.size)}$extra", 44) { appDialog(a) })
        }
        val apks = index.filter { catOf(it.name) == "app" }
        if (apks.isNotEmpty()) {
            col.addView(tv("Archivos APK (${apks.size})", 14f, pal.ac, true).apply { setPadding(dp(16), dp(18), dp(16), dp(6)) })
            apks.forEach { f -> col.addView(drowV(iconTile("app", 44), f.name, sizeStr(f.length()), 44) { open(Node(file = f)) }) }
        }
        content.addView(ScrollView(this).apply { addView(col) }, M, M)
    }

    private fun appDialog(a: AppInfo) {
        choose(a.label, listOf("Abrir", "Información de la app", "Desinstalar", "Guardar copia del APK", "Compartir APK")) { i ->
            when (i) {
                0 -> packageManager.getLaunchIntentForPackage(a.pkg)?.let { startActivity(it) } ?: toast("Esta app no se puede abrir")
                1 -> startActivity(Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, Uri.parse("package:${a.pkg}")))
                2 -> startActivity(Intent(Intent.ACTION_DELETE, Uri.parse("package:${a.pkg}")))
                3 -> pool.execute {
                    try {
                        val dir = File(root, "Download").apply { mkdirs() }
                        val out = File(dir, "${a.label}_${a.ver}.apk")
                        File(a.src).copyTo(out, true)
                        ui.post { toast("Guardado en Descargas: ${out.name}") }
                    } catch (e: Exception) { ui.post { toast("No se pudo copiar el APK") } }
                }
                else -> try {
                    val uri = FileProvider.getUriForFile(this, "$packageName.provider", File(a.src))
                    startActivity(Intent.createChooser(Intent(Intent.ACTION_SEND).setType("application/vnd.android.package-archive")
                        .putExtra(Intent.EXTRA_STREAM, uri).addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION), "Compartir APK"))
                } catch (e: Exception) { toast("No se pudo compartir el APK") }
            }
        }
    }

    // ---------- nubes ----------
    private fun cloudLabel(u: String): String {
        val a = Uri.parse(u).authority ?: ""
        return when {
            a.contains("google") -> "Google Drive"
            a.contains("dropbox") -> "Dropbox"
            a.contains("skydrive") || a.contains("onedrive") || a.contains("microsoft") -> "OneDrive"
            a.contains("mega") -> "MEGA"
            a.contains("box") -> "Box"
            a.contains("pcloud") -> "pCloud"
            a.contains("externalstorage") -> "Almacenamiento externo"
            else -> DocumentFile.fromTreeUri(this, Uri.parse(u))?.name ?: "Nube"
        }
    }

    private fun openCloud(u: String) {
        val d = DocumentFile.fromTreeUri(this, Uri.parse(u)) ?: return toast("No se puede abrir esta nube")
        drawer.closeDrawers()
        stack = arrayListOf(Node(doc = d)); listOverride = null; filter = ""; sel.clear(); barTitle = cloudLabel(u)
        showBrowse()
    }

    private fun connect(name: String, pkg: String?) {
        if (pkg != null && !installed(pkg)) {
            try { startActivity(Intent(Intent.ACTION_VIEW, Uri.parse("market://details?id=$pkg"))) }
            catch (e: Exception) { startActivity(Intent(Intent.ACTION_VIEW, Uri.parse("https://play.google.com/store/apps/details?id=$pkg"))) }
            return
        }
        AlertDialog.Builder(this).setTitle("Conectar $name")
            .setMessage("En la pantalla siguiente abre el menú lateral del selector, elige \"$name\", entra en la carpeta que quieras (o la raíz) y pulsa \"Usar esta carpeta\".")
            .setPositiveButton("Continuar") { _, _ -> pickTree.launch(null) }
            .setNegativeButton("Cancelar", null).show()
    }

    private fun showClouds() {
        mode = "cloud"; sel.clear(); refreshBottom(); setBar("Nube"); content.removeAllViews()
        val col = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL; setPadding(0, dp(8), 0, dp(24)) }
        col.addView(tv("Para pasar archivos: abre una nube, selecciona, pulsa Copiar, ve al destino (dispositivo u otra nube) y pulsa Pegar.", 13f, pal.sub).apply { setPadding(dp(16), dp(8), dp(16), dp(8)) })
        val conn = sp().getStringSet("clouds", emptySet())!!
        if (conn.isNotEmpty()) {
            col.addView(tv("Cuentas conectadas", 14f, pal.ac, true).apply { setPadding(dp(16), dp(10), dp(16), dp(4)) })
            conn.forEach { u ->
                col.addView(drowV(iconTile("cloud", 40), cloudLabel(u), "Mantén pulsado para desconectar", 40) { openCloud(u) }.apply {
                    setOnLongClickListener {
                        AlertDialog.Builder(this@MainActivity).setTitle("¿Desconectar ${cloudLabel(u)}?")
                            .setPositiveButton("Desconectar") { _, _ ->
                                val s = sp().getStringSet("clouds", emptySet())!!.toMutableSet(); s.remove(u)
                                sp().edit().putStringSet("clouds", s).apply(); showClouds(); buildDrawer()
                            }.setNegativeButton("Cancelar", null).show()
                        true
                    }
                })
            }
        }
        col.addView(tv("Servicios", 14f, pal.ac, true).apply { setPadding(dp(16), dp(18), dp(16), dp(4)) })
        PROV.forEach { (name, pkg) ->
            val ok = installed(pkg)
            col.addView(drowV(iconTile("cloud", 40), name, if (ok) "Instalada · toca para conectar" else "No instalada · toca para instalar", 40) { connect(name, pkg) })
        }
        col.addView(drowV(iconTile("other", 40), "Otra ubicación", "Cualquier proveedor de documentos del sistema", 40) { connect("otra ubicación", null) })
        content.addView(ScrollView(this).apply { addView(col) }, M, M)
    }

    // ---------- análisis ----------
    private fun card(): LinearLayout = LinearLayout(this).apply {
        orientation = LinearLayout.VERTICAL; setPadding(dp(16), dp(14), dp(16), dp(14)); background = bg(pal.card, 10)
    }

    private fun cardLp() = LinearLayout.LayoutParams(M, W).apply { setMargins(dp(10), dp(8), dp(10), 0) }

    private fun hasUsage(): Boolean {
        val o = getSystemService(Context.APP_OPS_SERVICE) as AppOpsManager
        return o.checkOpNoThrow(AppOpsManager.OPSTR_GET_USAGE_STATS, Process.myUid(), packageName) == AppOpsManager.MODE_ALLOWED
    }

    private fun computeStats(): List<Pair<AppInfo, Long>> {
        if (Build.VERSION.SDK_INT < 26) return emptyList()
        val ss = getSystemService(StorageStatsManager::class.java)
        return apps.mapNotNull { a ->
            try {
                val s = ss.queryStatsForPackage(StorageManager.UUID_DEFAULT, a.pkg, Process.myUserHandle())
                a to (s.appBytes + s.dataBytes + s.cacheBytes)
            } catch (e: Exception) { null }
        }.sortedByDescending { it.second }
    }

    private fun findJunk(): List<File> {
        val names = setOf(".thumbnails", "thumbnails", ".cache", "cache", ".tmp", "temp", "tmp")
        val out = ArrayList<File>()
        try {
            root.walkTopDown().onEnter { it.name != "Android" && it.name != ".folio_trash" }.forEach {
                if (it.isFile) {
                    val e = it.extension.lowercase()
                    if ((it.parentFile?.name ?: "").lowercase() in names || e == "tmp" || e == "temp" || e == "log") out.add(it)
                }
            }
        } catch (e: Exception) { }
        return out
    }

    private fun showAnalysis() {
        mode = "analysis"; sel.clear(); refreshBottom(); setBar("Análisis de almacenamiento"); content.removeAllViews()
        val st = StatFs(root.path)
        val tot = st.totalBytes.coerceAtLeast(1)
        val free = st.availableBytes
        val used = tot - free
        val pct = (used * 100 / tot).toInt()
        val col = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL; setPadding(0, 0, 0, dp(16)) }

        // Tarjeta 1: almacenamiento
        val c1 = card()
        val head = LinearLayout(this).apply { gravity = Gravity.CENTER_VERTICAL }
        head.addView(tv("Almacenamiento", 20f, pal.tx, true), LinearLayout.LayoutParams(0, W, 1f))
        head.addView(tv("${sizeStr(free)} disponible", 15f, pal.ac))
        c1.addView(head)
        c1.addView(tv("$pct%", 40f, pal.tx, true).apply { gravity = Gravity.CENTER }, LinearLayout.LayoutParams(M, W).apply { setMargins(0, dp(10), 0, dp(6)) })
        c1.addView(ProgressBar(this, null, android.R.attr.progressBarStyleHorizontal).apply {
            max = 100; progress = pct; progressTintList = ColorStateList.valueOf(pal.ac); progressBackgroundTintList = ColorStateList.valueOf(pal.bg)
        }, LinearLayout.LayoutParams(M, dp(8)).apply { setMargins(0, 0, 0, dp(14)) })
        val keys = listOf("img", "aud", "vid", "doc", "arc", "other")
        val sums = keys.take(5).map { k -> index.filter { catOf(it.name) == k }.sumOf { it.length() } }
        val all = sums + (used - sums.sum()).coerceAtLeast(0)
        for (r in 0 until 3) {
            val row = LinearLayout(this).apply { setPadding(0, dp(6), 0, dp(6)) }
            for (k in 0..1) {
                val i = r * 2 + k
                val cell = LinearLayout(this).apply { gravity = Gravity.CENTER_VERTICAL; setPadding(dp(4), 0, dp(8), 0) }
                cell.addView(glyph(keys[i], Color.parseColor(CATCOL[keys[i]]!!), pal.card), dp(22), dp(22))
                cell.addView(tv("  ${CATNAME[keys[i]]}", 15f, pal.tx).apply { maxLines = 1 }, LinearLayout.LayoutParams(0, W, 1f))
                cell.addView(tv(sizeStr(all[i]), 13f, pal.sub))
                row.addView(cell, LinearLayout.LayoutParams(0, W, 1f))
            }
            c1.addView(row)
        }
        c1.addView(tv(if (anaMore) "VER MENOS" else "VER MÁS", 14f, pal.tx, true).apply {
            gravity = Gravity.CENTER; setPadding(0, dp(12), 0, dp(4)); setOnClickListener { anaMore = !anaMore; showAnalysis() }
        }, M, W)
        if (anaMore) index.sortedByDescending { it.length() }.take(10).forEach { f ->
            c1.addView(drowV(iconTile(gname(f.name), 36), f.name, sizeStr(f.length()), 36) { open(Node(file = f)) })
        }
        col.addView(c1, cardLp())

        // Tarjeta 2: aplicaciones
        val c2 = card()
        c2.addView(tv("Aplicaciones", 20f, pal.tx, true))
        c2.addView(tv("${apps.size} instaladas · ${sizeStr(apps.sumOf { it.size })} en APK", 14f, pal.sub).apply { setPadding(0, dp(8), 0, dp(8)) })
        if (hasUsage()) {
            val s2 = appStats
            if (s2 == null) {
                c2.addView(tv("Calculando…", 14f, pal.sub))
                if (!statsBusy) {
                    statsBusy = true
                    pool.execute { val r = computeStats(); ui.post { appStats = r; statsBusy = false; if (mode == "analysis") showAnalysis() } }
                }
            } else {
                c2.addView(tv("Total con datos y caché: ${sizeStr(s2.sumOf { it.second })}", 14f, pal.ac, true).apply { setPadding(0, 0, 0, dp(6)) })
                s2.take(8).forEach { (a, sz) ->
                    c2.addView(drowV(ImageView(this).apply { setImageDrawable(ico(a)) }, a.label, sizeStr(sz), 36) { appDialog(a) })
                }
            }
        } else {
            c2.addView(tv("Permite el acceso de uso para ver cuánto espacio ocupa cada aplicación.", 14f, pal.sub))
            c2.addView(tv("PERMITIR ACCESO AL USO", 14f, pal.tx, true).apply {
                gravity = Gravity.CENTER; setPadding(0, dp(14), 0, dp(4))
                setOnClickListener { startActivity(Intent(Settings.ACTION_USAGE_ACCESS_SETTINGS)) }
            }, M, W)
        }
        c2.addView(tv("VER TODAS", 14f, pal.tx, true).apply {
            gravity = Gravity.CENTER; setPadding(0, dp(12), 0, dp(4)); setOnClickListener { showApps() }
        }, M, W)
        col.addView(c2, cardLp())

        // Tarjeta 3: caché
        val c3 = card()
        c3.addView(tv("Archivos caché", 20f, pal.tx, true))
        c3.addView(tv("Archivos temporales, miniaturas y registros guardados en tu almacenamiento.", 14f, pal.sub).apply { setPadding(0, dp(8), 0, dp(8)) })
        val jt = tv("Calculando…", 15f, pal.ac, true)
        c3.addView(jt)
        fun fill(l: List<File>) { jt.text = "${sizeStr(l.sumOf { it.length() })} · ${l.size} archivos" }
        val cached = junk
        if (cached != null) fill(cached) else pool.execute { val l = findJunk(); ui.post { junk = l; fill(l) } }
        c3.addView(tv("BORRAR", 14f, pal.ac, true).apply {
            gravity = Gravity.CENTER; setPadding(0, dp(14), 0, dp(4))
            setOnClickListener {
                val l = junk ?: return@setOnClickListener
                AlertDialog.Builder(this@MainActivity).setTitle("¿Borrar ${l.size} archivos temporales?")
                    .setPositiveButton("Borrar") { _, _ ->
                        pool.execute {
                            l.forEach { try { it.delete() } catch (e: Exception) { } }
                            ui.post { junk = null; toast("Caché eliminada"); showAnalysis() }
                        }
                    }.setNegativeButton("Cancelar", null).show()
            }
        }, M, W)
        col.addView(c3, cardLp())
        content.addView(ScrollView(this).apply { addView(col) }, M, M)
    }

    // ---------- menú lateral ----------
    private fun drowV(lead: View, t: String, s: String?, size: Int = 26, go: () -> Unit): LinearLayout {
        val r = LinearLayout(this).apply { gravity = Gravity.CENTER_VERTICAL; setPadding(dp(16), dp(10), dp(16), dp(10)); setOnClickListener { go() } }
        r.addView(lead, dp(size), dp(size))
        val c = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL; setPadding(dp(14), 0, 0, 0) }
        c.addView(tv(t, 16f, pal.tx).apply { maxLines = 1; ellipsize = TextUtils.TruncateAt.END })
        if (s != null) c.addView(tv(s, 12f, pal.sub).apply { maxLines = 1; ellipsize = TextUtils.TruncateAt.END })
        r.addView(c, LinearLayout.LayoutParams(0, W, 1f))
        return r
    }

    private fun drow(g: String, t: String, s: String?, go: () -> Unit) = drowV(glyph(g, pal.ac, pal.bg), t, s, 26, go)

    private fun buildDrawer() {
        drawerPanel.removeAllViews()
        val tabs = LinearLayout(this)
        listOf("folder", "star", "clock").forEachIndexed { i, g ->
            val cell = LinearLayout(this).apply {
                gravity = Gravity.CENTER; setPadding(0, dp(14), 0, dp(12))
                setBackgroundColor(if (i == drawerTab) (pal.ac and 0xFFFFFF) or 0x40000000 else Color.TRANSPARENT)
                setOnClickListener { drawerTab = i; buildDrawer() }
            }
            cell.addView(glyph(g, if (i == drawerTab) pal.ac else pal.sub, pal.bg), dp(24), dp(24))
            tabs.addView(cell, LinearLayout.LayoutParams(0, W, 1f))
        }
        drawerPanel.addView(tabs)
        val col = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL }
        when (drawerTab) {
            0 -> {
                val st = StatFs(root.path)
                val tot = st.totalBytes.coerceAtLeast(1)
                val pct = ((tot - st.availableBytes) * 100 / tot).toInt()
                col.addView(drow("home", "Inicio", null) { drawer.closeDrawers(); showHome() })
                col.addView(drow("storage", "Almacenamiento principal", "$pct% utilizado") { goDir(root, "Almacenamiento") })
                col.addView(ProgressBar(this, null, android.R.attr.progressBarStyleHorizontal).apply {
                    max = 100; progress = pct; progressTintList = ColorStateList.valueOf(pal.ac)
                }, LinearLayout.LayoutParams(M, dp(6)).apply { setMargins(dp(16), 0, dp(16), dp(8)) })
                val tsize = trash().walkTopDown().filter { it.isFile }.sumOf { it.length() }
                col.addView(drow("trash", "Papelera de reciclaje", sizeStr(tsize)) { goDir(trash(), "Papelera") })
                col.addView(drow("download", "Descargas", null) { goDir(File(root, "Download"), "Descargas") })
                col.addView(drow("aud", "Música", "/Music") { goDir(File(root, "Music"), "Música") })
                col.addView(drow("app", "Aplicaciones", "${apps.size} instaladas") { drawer.closeDrawers(); showApps() })
                sp().getStringSet("clouds", emptySet())!!.forEach { u -> col.addView(drow("cloud", cloudLabel(u), null) { openCloud(u) }) }
                col.addView(drow("plus", "Conectar nube", null) { drawer.closeDrawers(); showClouds() })
            }
            1 -> sp().getStringSet("favs", emptySet())!!.map { File(it) }.filter { it.exists() }.forEach { f ->
                col.addView(drowV(iconTile(if (f.isDirectory) "folder" else gname(f.name), 36), f.name, f.parent, 36) {
                    if (f.isDirectory) goDir(f, f.name) else { drawer.closeDrawers(); open(Node(file = f)) }
                })
            }
            else -> (sp().getString("recent", "") ?: "").split("\n").filter { it.isNotEmpty() }.map { File(it) }.filter { it.exists() }.forEach { f ->
                col.addView(drowV(iconTile(gname(f.name), 36), f.name, f.parent, 36) { drawer.closeDrawers(); open(Node(file = f)) })
            }
        }
        drawerPanel.addView(ScrollView(this).apply { addView(col) }, LinearLayout.LayoutParams(M, 0, 1f))
        drawerPanel.addView(drow("gear", "Ajustes", null) { startActivity(Intent(this@MainActivity, SettingsActivity::class.java)) })
    }

    // ---------- menú superior ----------
    override fun onCreateOptionsMenu(m: Menu): Boolean {
        listOf("Buscar", "Ordenar", "Vista", "Seleccionar todo", "Ajustes", "Acerca de Folio").forEachIndexed { i, t -> m.add(0, i, i, t) }
        return true
    }

    override fun onOptionsItemSelected(mi: MenuItem): Boolean {
        if (toggle.onOptionsItemSelected(mi)) return true
        when (mi.itemId) {
            0 -> ask("Buscar en esta carpeta", filter) { q -> filter = q; if (mode == "browse") drawList() }
            1 -> if (mode == "apps") appSortDialog() else fileSortDialog()
            2 -> choose("Vista", listOf("Lista", "Cuadrícula", "Detalles")) { i -> sp().edit().putInt("view", i).apply(); if (mode == "browse") drawList() }
            3 -> if (mode == "browse") { cur.forEach { sel.add(it.key) }; setBar("${sel.size} seleccionados"); rv?.adapter?.notifyDataSetChanged(); refreshBottom() }
            4 -> startActivity(Intent(this, SettingsActivity::class.java))
            5 -> about()
        }
        return true
    }
}
