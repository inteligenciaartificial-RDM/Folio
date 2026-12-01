package com.ronndu.folio

import android.Manifest
import android.app.Dialog
import java.util.Calendar
import android.app.AppOpsManager
import android.app.usage.StorageStatsManager
import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.content.pm.ApplicationInfo
import android.content.res.ColorStateList
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.media.ExifInterface
import android.media.MediaMetadataRetriever
import androidx.core.graphics.ColorUtils
import android.graphics.Color
import android.graphics.Typeface
import android.graphics.drawable.ColorDrawable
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
import android.view.Window
import android.view.ViewGroup
import android.widget.CheckBox
import android.widget.FrameLayout
import android.widget.HorizontalScrollView
import android.widget.RadioButton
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
import androidx.core.content.pm.ShortcutInfoCompat
import androidx.core.content.pm.ShortcutManagerCompat
import androidx.core.graphics.drawable.IconCompat
import androidx.core.graphics.drawable.toBitmap
import androidx.core.content.ContextCompat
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

class Row(val node: Node?, val header: String?)
class Cfg(var view: Int = 0, var large: Boolean = false, var hide: Boolean = false, var sort: Int = 0, var group: Int = 0) {
    fun enc() = "$view,${if (large) 1 else 0},${if (hide) 1 else 0},$sort,$group"
    companion object {
        fun dec(s: String?): Cfg? {
            val p = s?.split(",") ?: return null
            if (p.size < 5) return null
            return try { Cfg(p[0].toInt(), p[1] == "1", p[2] == "1", p[3].toInt(), p[4].toInt()) } catch (e: Exception) { null }
        }
    }
}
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
    private var denied = false
    private var selUi = false
    private var pendingOpen: String? = null
    private var pkgKind = "data"
    private var pkgReq: Pair<String, String>? = null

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

    private val pickRestricted = registerForActivityResult(ActivityResultContracts.OpenDocumentTree()) { u ->
        if (u != null) {
            val s = u.toString()
            val k = when { s.endsWith("Android%2Fdata") -> "data"; s.endsWith("Android%2Fobb") -> "obb"; else -> null }
            if (k == null) toast("Elige exactamente la carpeta Android/data (o Android/obb)")
            else {
                contentResolver.takePersistableUriPermission(u, Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_GRANT_WRITE_URI_PERMISSION)
                sp().edit().putString("tree_$k", s).apply()
                enterRestricted(k)
            }
        }
    }

    private val pickPkg = registerForActivityResult(ActivityResultContracts.OpenDocumentTree()) { u ->
        val rq = pkgReq
        if (u != null && rq != null) {
            val s = u.toString()
            if (!s.endsWith("Android%2F${rq.first}%2F${rq.second}")) toast("Elige exactamente la carpeta de esa app")
            else {
                contentResolver.takePersistableUriPermission(u, Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_GRANT_WRITE_URI_PERMISSION)
                sp().edit().putString("tree_${rq.first}_${rq.second}", s).apply()
                openPkgFolder(rq.first, rq.second)
            }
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
        toolbar = Toolbar(this).apply { background = pal.barDrawable(); setTitleTextColor(Color.WHITE); elevation = dp(4).toFloat() }
        setSupportActionBar(toolbar)
        content = FrameLayout(this)
        bottom = LinearLayout(this).apply {
            background = GradientDrawable(GradientDrawable.Orientation.LEFT_RIGHT, intArrayOf(pal.bar, pal.bar2)).apply { cornerRadius = dp(22).toFloat() }
            elevation = dp(8).toFloat(); visibility = View.GONE
        }
        val main = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL; background = pal.bgDrawable()
            addView(toolbar, M, dp(56))
            addView(content, LinearLayout.LayoutParams(M, 0, 1f))
            addView(this@MainActivity.bottom, LinearLayout.LayoutParams(M, W).apply { setMargins(dp(12), dp(4), dp(12), dp(10)) })
        }
        drawerPanel = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL; background = pal.bgDrawable() }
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
        pendingOpen = intent?.getStringExtra("open_path")
        showHome()
    }

    override fun onNewIntent(i: Intent) {
        super.onNewIntent(i)
        setIntent(i)
        pendingOpen = i.getStringExtra("open_path")
        if (hasPerm()) handlePending()
    }

    private fun handlePending() {
        val p = pendingOpen ?: return
        pendingOpen = null
        val f = File(p)
        if (f.isDirectory) goDir(f, f.name) else if (f.exists()) open(Node(file = f))
    }

    override fun onResume() {
        super.onResume()
        val n = T.cur(this)
        if (n.bg != pal.bg || n.ac != pal.ac || n.bar != pal.bar) { recreate(); return }
        if (!hasPerm()) { mode = "perm"; showPerm(); return }
        if (mode == "perm") mode = "home"
        buildDrawer()
        handlePending()
        scan { if (mode == "home") showHome() else if (mode == "apps") showApps() else if (mode == "analysis") showAnalysis() }
        if (mode == "browse") showBrowse()
    }

    private fun back() {
        when {
            drawer.isDrawerOpen(Gravity.START) -> drawer.closeDrawers()
            sel.isNotEmpty() -> { sel.clear(); setBar(barTitle); refreshBottom(); rv?.adapter?.notifyDataSetChanged() }
            mode == "pkgs" -> showBrowse()
            mode == "browse" && listOverride == null && stack.size > 1 && Build.VERSION.SDK_INT >= 33 && stack.last().doc != null && stack[stack.size - 2].file != null -> {
                stack.removeAt(stack.size - 1); showPkgFolders(pkgKind)
            }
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
    private fun line(): Int = if (pal.dark) 0x1FFFFFFF else 0x1F000000

    private fun panel(): LinearLayout = LinearLayout(this).apply {
        orientation = LinearLayout.VERTICAL
        background = GradientDrawable().apply { setColor(pal.card); cornerRadius = dp(20).toFloat(); setStroke(dp(1), line()) }
    }

    private fun sectionTitle(t: String) = tv(t.uppercase(), 12f, pal.sub, true).apply {
        letterSpacing = .08f; setPadding(dp(6), dp(24), 0, dp(8))
    }

    private fun catCard(t: Tile): View {
        val c = LinearLayout(this).apply {
            gravity = Gravity.CENTER_VERTICAL; setPadding(dp(12), dp(12), dp(12), dp(12))
            background = GradientDrawable().apply { setColor(pal.card); cornerRadius = dp(18).toFloat(); setStroke(dp(1), line()) }
            setOnClickListener { t.go() }
        }
        c.addView(iconTile(t.g, 44, 13), dp(44), dp(44))
        val tx = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL; setPadding(dp(12), 0, 0, 0) }
        tx.addView(tv(t.t, 15f, pal.tx, true).apply { maxLines = 1; ellipsize = TextUtils.TruncateAt.END })
        tx.addView(tv(t.s, 12f, pal.sub).apply { maxLines = 1; ellipsize = TextUtils.TruncateAt.END })
        c.addView(tx, LinearLayout.LayoutParams(0, W, 1f))
        return c
    }

    private fun showHome() {
        mode = "home"; stack = ArrayList(); listOverride = null; sel.clear(); filter = ""
        refreshBottom(); barTitle = "Folio"; setBar(barTitle)
        val st = StatFs(root.path)
        val tot = st.totalBytes.coerceAtLeast(1)
        val free = st.availableBytes
        val used = tot - free
        val pct = (used * 100 / tot).toInt()
        val dl = File(root, "Download")
        fun sub(l: List<File>) = "${sizeStr(l.sumOf { it.length() })} · ${l.size}"
        fun cat(c: String) = index.filter { catOf(it.name) == c }
        val week = System.currentTimeMillis() - 7 * 86400000L
        val soft = 0xCCFFFFFF.toInt()
        val col = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL; setPadding(dp(16), dp(14), dp(16), dp(28)) }

        // Tarjeta principal de almacenamiento
        val hero = LinearLayout(this).apply {
            gravity = Gravity.CENTER_VERTICAL; setPadding(dp(22), dp(20), dp(22), dp(20))
            background = GradientDrawable(GradientDrawable.Orientation.TL_BR, intArrayOf(pal.bar, pal.bar2)).apply { cornerRadius = dp(26).toFloat() }
            elevation = dp(6).toFloat(); setOnClickListener { showAnalysis() }
        }
        val ht = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL }
        ht.addView(tv("Almacenamiento interno", 13f, soft))
        ht.addView(tv(sizeStr(used), 32f, Color.WHITE, true).apply { setPadding(0, dp(4), 0, 0) })
        ht.addView(tv("de ${sizeStr(tot)} · ${sizeStr(free)} libres", 13f, soft))
        ht.addView(tv("Ver análisis  ›", 13f, Color.WHITE, true).apply { setPadding(0, dp(10), 0, 0) })
        hero.addView(ht, LinearLayout.LayoutParams(0, W, 1f))
        hero.addView(RingView(this, pct), dp(92), dp(92))
        col.addView(hero, LinearLayout.LayoutParams(M, W))

        // Categorías
        col.addView(sectionTitle("Categorías"))
        val cats = listOf(
            Tile("img", "Imágenes", sub(cat("img"))) { showCat("img", "Imágenes") },
            Tile("vid", "Videos", sub(cat("vid"))) { showCat("vid", "Videos") },
            Tile("aud", "Audio", sub(cat("aud"))) { showCat("aud", "Audio") },
            Tile("doc", "Documentos", sub(cat("doc"))) { showCat("doc", "Documentos") },
            Tile("app", "Aplicaciones", "${sizeStr(apps.sumOf { it.size })} · ${apps.size}") { showApps() },
            Tile("download", "Descargas", sub(index.filter { it.path.startsWith(dl.path) })) { goDir(dl, "Descargas") },
            Tile("clock", "Nuevos archivos", sub(index.filter { it.lastModified() > week })) { showCat("new", "Nuevos archivos") },
            Tile("chart", "Análisis", "$pct% utilizado") { showAnalysis() }
        )
        for (r in cats.indices step 2) {
            val row = LinearLayout(this)
            for (k in 0..1) {
                row.addView(catCard(cats[r + k]), LinearLayout.LayoutParams(0, W, 1f).apply {
                    setMargins(if (k == 0) 0 else dp(5), dp(5), if (k == 0) dp(5) else 0, dp(5))
                })
            }
            col.addView(row)
        }

        // Recientes con miniaturas
        val recent = index.sortedByDescending { it.lastModified() }.take(12)
        if (recent.isNotEmpty()) {
            col.addView(sectionTitle("Recientes"))
            val hs = HorizontalScrollView(this).apply { isHorizontalScrollBarEnabled = false }
            val rr = LinearLayout(this)
            recent.forEach { f ->
                val n = Node(file = f)
                val item = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL; setPadding(0, 0, dp(10), 0); setOnClickListener { open(n) } }
                val ic = iconTile(gname(f.name), 92, 18)
                item.addView(ic, dp(92), dp(92))
                item.addView(tv(f.name, 11f, pal.sub).apply { maxLines = 1; ellipsize = TextUtils.TruncateAt.END; setPadding(0, dp(5), 0, 0) }, dp(92), W)
                val c = catOf(f.name)
                if (c == "img" || c == "vid" || c == "aud" || c == "app") {
                    val cached = Thumbs.peek(n, 320)
                    if (cached != null) setThumb(ic, cached)
                    else Thumbs.load(this, n, 320) { b -> if (b != null) setThumb(ic, b) }
                }
                rr.addView(item)
            }
            hs.addView(rr)
            col.addView(hs)
        }

        // Ubicaciones
        col.addView(sectionTitle("Ubicaciones"))
        val p = panel()
        fun loc(g: String, t: String, s: String, go: () -> Unit) { p.addView(drowV(iconTile(g, 40, 12), t, s, 40, go)) }
        loc("storage", "Almacenamiento interno", "${sizeStr(free)} libres de ${sizeStr(tot)}") { goDir(root, "Almacenamiento") }
        loc("cloud", "Nube", "${sp().getStringSet("clouds", emptySet())!!.size} cuentas conectadas") { showClouds() }
        loc("remote", "Remoto", "${ServerStore.load(this).size} servidores · FTP, SFTP, WebDAV") { startActivity(Intent(this, RemoteActivity::class.java)) }
        loc("pc", "Acceso desde PC", if (PcServer.server != null) "Servidor activo" else "Servidor web local por Wi-Fi") { startActivity(Intent(this, PcActivity::class.java)) }
        loc("trash", "Papelera", "Archivos eliminados") { goDir(trash(), "Papelera") }
        col.addView(p)

        content.removeAllViews()
        content.addView(ScrollView(this).apply { addView(col) }, M, M)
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
    private val sortLabels = listOf("Nombre (A-Z)", "Nombre (Z-A)", "Fecha (recientes primero)", "Fecha (antiguos primero)",
        "Tamaño (mayor primero)", "Tamaño (menor primero)", "Tipo (A-Z)", "Tipo (Z-A)")

    private fun vkey(): String = if (listOverride != null) "cat:$barTitle" else (stack.lastOrNull()?.key ?: barTitle)

    private fun cfg(): Cfg = Cfg.dec(sp().getString("v:" + vkey(), null)) ?: Cfg.dec(sp().getString("v:*", null)) ?: Cfg()

    private fun sorted(l: List<Node>, c: Cfg): List<Node> {
        val cmp: Comparator<Node> = when (c.sort) {
            1 -> compareByDescending<Node> { it.name.lowercase() }
            2 -> compareByDescending<Node> { it.time }
            3 -> compareBy<Node> { it.time }
            4 -> compareByDescending<Node> { it.size }
            5 -> compareBy<Node> { it.size }
            6 -> compareBy<Node> { it.name.substringAfterLast('.', "").lowercase() }.thenBy { it.name.lowercase() }
            7 -> compareByDescending<Node> { it.name.substringAfterLast('.', "").lowercase() }.thenByDescending { it.name.lowercase() }
            else -> compareBy<Node> { it.name.lowercase() }
        }
        return l.sortedWith(compareByDescending<Node> { it.isDir }.then(cmp))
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
        val c = cfg()
        setBar(if (sel.isEmpty()) barTitle else "${sel.size}/${cur.size}")
        refreshBottom()
        content.removeAllViews()
        content.addView(tv("Cargando…", 15f, pal.sub).apply { gravity = Gravity.CENTER }, M, W)
        pool.execute {
            val kids: List<Node>? = ov ?: st?.childrenOrNull()
            val l = (kids ?: emptyList()).filter { hidden || !it.name.startsWith(".") }
            val s = sorted(l, c)
            val dn = kids == null && st?.file != null
            ui.post { if (g == gen) { cur = s; denied = dn; drawList() } }
        }
    }

    private fun dateGroup(ms: Long): Pair<Int, String> {
        val now = Calendar.getInstance()
        val tc = Calendar.getInstance()
        tc.set(Calendar.HOUR_OF_DAY, 0); tc.set(Calendar.MINUTE, 0); tc.set(Calendar.SECOND, 0); tc.set(Calendar.MILLISECOND, 0)
        val today = tc.timeInMillis
        val d = Calendar.getInstance().apply { timeInMillis = ms }
        val sameYear = d.get(Calendar.YEAR) == now.get(Calendar.YEAR)
        return when {
            ms >= today -> 0 to "Hoy"
            ms >= today - 86400000L -> 1 to "Ayer"
            ms >= today - 6 * 86400000L -> 2 to "Esta semana"
            sameYear && d.get(Calendar.MONTH) == now.get(Calendar.MONTH) -> 3 to "Este mes"
            sameYear -> 4 to "Este año"
            else -> (10 + (9999 - d.get(Calendar.YEAR))) to d.get(Calendar.YEAR).toString()
        }
    }

    private fun typeGroup(n: Node): Pair<Int, String> =
        if (n.isDir) 0 to "Carpetas" else when (catOf(n.name)) {
            "img" -> 1 to "Imágenes"; "aud" -> 2 to "Audio"; "vid" -> 3 to "Videos"; "doc" -> 4 to "Documentos"
            "app" -> 5 to "Aplicaciones"; "arc" -> 6 to "Comprimidos"; else -> 7 to "Otros"
        }

    private fun buildRows(shown: List<Node>, c: Cfg): List<Row> {
        if (c.group == 0) return shown.map { Row(it, null) }
        val m = java.util.TreeMap<Int, Pair<String, MutableList<Node>>>()
        shown.forEach { n ->
            val (w, name) = if (c.group == 1) dateGroup(n.time) else typeGroup(n)
            m.getOrPut(w) { Pair(name, ArrayList<Node>()) }.second.add(n)
        }
        val out = ArrayList<Row>()
        val entries = if (c.group == 1 && c.sort == 3) m.descendingMap().values else m.values
        entries.forEach { (name, l) ->
            out.add(Row(null, "$name (${l.size})"))
            l.forEach { out.add(Row(it, null)) }
        }
        return out
    }

    private fun crumbs(): View {
        val sv = HorizontalScrollView(this).apply {
            isHorizontalScrollBarEnabled = false
            background = GradientDrawable().apply { setColor(pal.card); cornerRadius = dp(16).toFloat(); setStroke(dp(1), line()) }
        }
        val row = LinearLayout(this).apply { gravity = Gravity.CENTER_VERTICAL; setPadding(dp(12), dp(6), dp(12), dp(6)) }
        val home = glyph("home", pal.ac, pal.bg).apply { setOnClickListener { showHome() } }
        row.addView(home, dp(24), dp(24))
        stack.forEachIndexed { i, n ->
            row.addView(tv("  ›  ", 16f, pal.sub))
            val last = i == stack.lastIndex
            row.addView(tv(if (i == 0) barTitle else n.name, 14f, if (last) pal.tx else pal.ac, last).apply {
                setPadding(0, dp(6), 0, dp(6))
                setOnClickListener {
                    if (!last) { while (stack.size > i + 1) stack.removeAt(stack.size - 1); filter = ""; showBrowse() }
                }
            })
        }
        sv.addView(row)
        return sv
    }

    private fun drawList() {
        content.removeAllViews()
        val c = cfg()
        val shown = if (filter.isBlank()) cur else cur.filter { it.name.contains(filter, true) }
        val col = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL }
        if (listOverride == null && stack.isNotEmpty()) col.addView(crumbs(), LinearLayout.LayoutParams(M, W).apply { setMargins(dp(12), dp(8), dp(12), dp(4)) })
        else col.addView(tv("${shown.size} elementos", 12f, pal.sub).apply { setPadding(dp(14), dp(8), dp(14), dp(4)) })
        if (shown.isEmpty()) {
            val msg = if (denied) "Android protege esta carpeta y no permite mostrar su contenido." else "No hay archivos aquí"
            col.addView(tv(msg, 15f, pal.sub).apply { gravity = Gravity.CENTER; setPadding(dp(24), dp(60), dp(24), 0) }, M, W)
        } else {
            val rows = buildRows(shown, c)
            val span = if (c.large) 3 else 4
            val r = RecyclerView(this).apply {
                layoutManager = if (c.view == 1) GridLayoutManager(this@MainActivity, span).apply {
                    spanSizeLookup = object : GridLayoutManager.SpanSizeLookup() {
                        override fun getSpanSize(p: Int): Int = if (rows[p].header != null) span else 1
                    }
                } else LinearLayoutManager(this@MainActivity)
                adapter = Adp(rows, c)
                clipToPadding = false; setPadding(0, 0, 0, dp(80))
            }
            rv = r
            col.addView(r, LinearLayout.LayoutParams(M, 0, 1f))
            if (sel.size == 1) {
                val key = sel.first()
                val at = rows.indexOfFirst { it.node?.key == key }
                if (at >= 0) r.post { r.scrollToPosition(at) }
            }
        }
        content.addView(col, M, M)
        if (listOverride == null && stack.isNotEmpty()) {
            val fab = glyph("plus", Color.BLACK, pal.ac).apply {
                background = GradientDrawable(GradientDrawable.Orientation.TL_BR, intArrayOf(pal.ac, ColorUtils.blendARGB(pal.ac, pal.bar2, .35f))).apply { shape = GradientDrawable.OVAL }
                elevation = dp(8).toFloat()
                setPadding(dp(16), dp(16), dp(16), dp(16)); setOnClickListener { fabMenu() }
            }
            content.addView(fab, FrameLayout.LayoutParams(dp(58), dp(58)).apply { gravity = Gravity.END or Gravity.BOTTOM; setMargins(0, 0, dp(18), dp(18)) })
        }
        setBar(if (sel.isEmpty()) barTitle else "${sel.size}/${cur.size}")
        refreshBottom()
    }

    inner class Adp(val d: List<Row>, val c: Cfg) : RecyclerView.Adapter<RecyclerView.ViewHolder>() {
        private val vm = c.view
        override fun getItemCount() = d.size
        override fun getItemViewType(p: Int) = if (d[p].header != null) 0 else 1

        override fun onCreateViewHolder(p: ViewGroup, t: Int): RecyclerView.ViewHolder {
            val ctx = this@MainActivity
            if (t == 0) {
                val h = tv("", 13f, pal.ac, true).apply { setPadding(dp(16), dp(14), dp(16), dp(6)); layoutParams = RecyclerView.LayoutParams(M, W) }
                return object : RecyclerView.ViewHolder(h) {}
            }
            if (vm == 1) {
                val span = if (c.large) 3 else 4
                val w = resources.displayMetrics.widthPixels / span - dp(8)
                val ic = iconTile("file", 80, 14)
                val a = tv("", if (c.large) 12f else 11f, pal.tx).apply {
                    maxLines = 2; ellipsize = TextUtils.TruncateAt.END; gravity = Gravity.CENTER_HORIZONTAL; setPadding(0, dp(4), 0, 0)
                    visibility = if (c.hide) View.GONE else View.VISIBLE
                }
                val b = tv("", 10f, pal.sub).apply { gravity = Gravity.CENTER_HORIZONTAL; visibility = if (c.hide) View.GONE else View.VISIBLE }
                val ck = tv("", 18f, pal.ac)
                val inner = LinearLayout(ctx).apply { orientation = LinearLayout.VERTICAL; setPadding(dp(4), dp(4), dp(4), dp(4)) }
                inner.addView(ic, w, w); inner.addView(a, M, W); inner.addView(b, M, W)
                val fl = FrameLayout(ctx).apply { layoutParams = RecyclerView.LayoutParams(M, W) }
                fl.addView(inner, M, W)
                fl.addView(ck, FrameLayout.LayoutParams(W, W, Gravity.TOP or Gravity.END).apply { setMargins(0, dp(8), dp(10), 0) })
                return VH(fl, ic, a, b, ck)
            }
            val big = vm == 2
            val sz = if (big) (if (c.large) 84 else 64) else (if (c.large) 60 else 44)
            val row = LinearLayout(ctx).apply {
                gravity = Gravity.CENTER_VERTICAL
                setPadding(dp(14), dp(if (big) 12 else 8), dp(14), dp(if (big) 12 else 8))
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
            val row = d[pos]
            if (row.header != null) { (holder.itemView as TextView).text = row.header; return }
            val n = row.node!!
            val h = holder as VH
            val tile = if (n.isDir) "folder" else gname(n.name)
            h.a.text = n.name
            applyTile(h.ic, tile, 44, if (vm == 1) 12 else if (vm == 2) 16 else 11)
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
            val cat = catOf(n.name)
            if (!n.isDir && (cat == "img" || cat == "vid" || cat == "aud" || cat == "app")) {
                val px = if (vm == 0 && !c.large) 160 else 320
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

    // ---------- carpetas protegidas (Android/data, Android/obb) ----------
    private fun restrictedKey(f: File): String? = when (f.path) {
        File(root, "Android/data").path -> "data"
        File(root, "Android/obb").path -> "obb"
        else -> null
    }

    private fun enterRestricted(k: String) {
        val u = sp().getString("tree_$k", null)
        val ok = u != null && contentResolver.persistedUriPermissions.any { it.uri.toString() == u && it.isReadPermission }
        if (ok) {
            val d = DocumentFile.fromTreeUri(this, Uri.parse(u))
            if (d != null) { stack.add(Node(doc = d)); listOverride = null; filter = ""; showBrowse(); return }
        }
        if (Build.VERSION.SDK_INT >= 33) {
            showPkgFolders(k)
        } else {
            AlertDialog.Builder(this).setTitle("Permiso necesario")
                .setMessage("Android protege esta carpeta. En la pantalla siguiente pulsa \"Usar esta carpeta\" y luego \"Permitir\" para que Folio pueda abrirla.")
                .setPositiveButton("Continuar") { _, _ ->
                    pickRestricted.launch(Uri.parse("content://com.android.externalstorage.documents/document/primary%3AAndroid%2F$k"))
                }
                .setNegativeButton("Cancelar", null).show()
        }
    }

    private fun showPkgFolders(kind: String) {
        mode = "pkgs"; pkgKind = kind; sel.clear(); refreshBottom(); setBar("Android/$kind"); content.removeAllViews()
        content.addView(tv("Cargando…", 15f, pal.sub).apply { gravity = Gravity.CENTER }, M, W)
        pool.execute {
            val pm = packageManager
            val dir = File(root, "Android/$kind")
            val all = pm.getInstalledApplications(0)
            var list = all.filter { File(dir, it.packageName).exists() }
            if (list.isEmpty()) list = all
            val items = list.map { ai -> Triple(ai.packageName, pm.getApplicationLabel(ai).toString(), pm.getApplicationIcon(ai)) }.sortedBy { it.first }
            ui.post {
                if (mode != "pkgs") return@post
                content.removeAllViews()
                val col = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL; setPadding(0, dp(4), 0, dp(16)) }
                col.addView(tv("Android pide permiso por cada app. Toca una para abrir su carpeta.", 12f, pal.sub).apply { setPadding(dp(16), dp(8), dp(16), dp(8)) })
                items.forEach { (pkg, label, icon) ->
                    val granted = sp().getString("tree_${kind}_$pkg", null) != null
                    val sub = label + if (granted) " · acceso concedido" else ""
                    col.addView(drowV(ImageView(this).apply { setImageDrawable(icon) }, pkg, sub, 44) { openPkgFolder(kind, pkg) })
                }
                content.addView(ScrollView(this).apply { addView(col) }, M, M)
            }
        }
    }

    private fun openPkgFolder(kind: String, pkg: String) {
        val u = sp().getString("tree_${kind}_$pkg", null)
        val ok = u != null && contentResolver.persistedUriPermissions.any { it.uri.toString() == u && it.isReadPermission }
        if (ok) {
            val d = DocumentFile.fromTreeUri(this, Uri.parse(u))
            if (d != null) { stack.add(Node(doc = d)); listOverride = null; filter = ""; showBrowse(); return }
        }
        pkgReq = Pair(kind, pkg)
        AlertDialog.Builder(this).setTitle(pkg)
            .setMessage("Android pide permiso para cada app. En la pantalla siguiente pulsa \"Usar esta carpeta\" y luego \"Permitir\".")
            .setPositiveButton("Continuar") { _, _ ->
                pickPkg.launch(Uri.parse("content://com.android.externalstorage.documents/document/primary%3AAndroid%2F$kind%2F$pkg"))
            }
            .setNegativeButton("Cancelar", null).show()
    }

    // ---------- panel Vista y orden ----------
    private fun showViewPanel() {
        val k = vkey()
        var applyAll = !sp().contains("v:$k")
        val c = cfg()
        val dlg = Dialog(this)
        dlg.requestWindowFeature(Window.FEATURE_NO_TITLE)
        val rad = dp(18).toFloat()
        val col = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL; setPadding(0, dp(8), 0, dp(12))
            background = GradientDrawable().apply { setColor(pal.card); cornerRadii = floatArrayOf(rad, rad, rad, rad, 0f, 0f, 0f, 0f) }
        }
        fun save(resort: Boolean) {
            val e = sp().edit()
            if (applyAll) { e.putString("v:*", c.enc()); e.remove("v:$k") } else e.putString("v:$k", c.enc())
            e.apply()
            if (resort) showBrowse() else drawList()
        }
        lateinit var build: () -> Unit
        fun head(t: String) = col.addView(tv(t, 14f, pal.ac, true).apply { setPadding(dp(16), dp(14), dp(16), dp(6)) })
        fun check(t: String, v: Boolean, on: (Boolean) -> Unit) {
            val r = LinearLayout(this).apply { gravity = Gravity.CENTER_VERTICAL; setPadding(dp(16), dp(10), dp(16), dp(10)) }
            val cb = CheckBox(this).apply { isChecked = v; buttonTintList = ColorStateList.valueOf(pal.ac); setOnCheckedChangeListener { _, b -> on(b) } }
            r.addView(tv(t, 16f, pal.tx), LinearLayout.LayoutParams(0, W, 1f)); r.addView(cb)
            r.setOnClickListener { cb.toggle() }
            col.addView(r)
        }
        fun radios(items: List<Pair<View, Int>>, selected: Int, on: (Int) -> Unit) {
            val r = LinearLayout(this).apply { setPadding(dp(8), dp(4), dp(8), dp(4)) }
            items.forEachIndexed { i, lead ->
                val cell = LinearLayout(this).apply { gravity = Gravity.CENTER_VERTICAL; setPadding(dp(8), dp(6), dp(8), dp(6)); setOnClickListener { on(i) } }
                cell.addView(RadioButton(this).apply { isChecked = i == selected; buttonTintList = ColorStateList.valueOf(pal.ac); isClickable = false })
                if (lead.second > 0) cell.addView(lead.first, dp(lead.second), dp(lead.second)) else cell.addView(lead.first)
                r.addView(cell, LinearLayout.LayoutParams(0, W, 1f))
            }
            col.addView(r)
        }
        build = {
            col.removeAllViews()
            check("Aplicar a todas las carpetas", applyAll) { applyAll = it; save(false) }
            head("Ver")
            radios(listOf(glyph("list", pal.tx, pal.card) to 28, glyph("grid", pal.tx, pal.card) to 28, glyph("details", pal.tx, pal.card) to 28), c.view) { c.view = it; save(false); build() }
            radios(listOf(glyph("img", pal.tx, pal.card) to 20, glyph("img", pal.tx, pal.card) to 30), if (c.large) 1 else 0) { c.large = it == 1; save(false); build() }
            check("Ocultar nombre de archivo (cuadrícula)", c.hide) { c.hide = it; save(false) }
            head("Agrupar por")
            radios(listOf(tv("Ninguno", 15f, pal.tx) to -1, tv("Fecha", 15f, pal.tx) to -1, tv("Tipo", 15f, pal.tx) to -1), c.group) { c.group = it; save(false); build() }
            head("Ordenar")
            col.addView(tv(sortLabels[c.sort.coerceIn(0, 7)] + "  ▾", 17f, pal.tx).apply {
                setPadding(dp(16), dp(10), dp(16), dp(10))
                setOnClickListener { choose("Ordenar por", sortLabels) { i -> c.sort = i; save(true); build() } }
            })
            head("Otros")
            check("Mostrar archivos ocultos", sp().getBoolean("showHidden", false)) { sp().edit().putBoolean("showHidden", it).apply(); showBrowse() }
        }
        build()
        dlg.setContentView(ScrollView(this).apply { addView(col) })
        dlg.window?.apply {
            setLayout(M, W); setGravity(Gravity.BOTTOM)
            setBackgroundDrawable(ColorDrawable(Color.TRANSPARENT)); setDimAmount(.45f)
        }
        dlg.show()
    }

    private fun click(n: Node) {
        when {
            sel.isNotEmpty() -> toggleSel(n)
            n.isDir -> {
                val f = n.file
                val rk = if (f != null) restrictedKey(f) else null
                if (rk != null) enterRestricted(rk) else { val fromOv = listOverride != null; stack.add(n); listOverride = null; filter = ""; if (fromOv) barTitle = n.name; showBrowse() }
            }
            else -> open(n)
        }
    }

    private fun toggleSel(n: Node) {
        if (!sel.remove(n.key)) sel.add(n.key)
        setBar(if (sel.isEmpty()) barTitle else "${sel.size}/${cur.size}")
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
        val selecting = sel.isNotEmpty() && mode == "browse"
        if (selecting != selUi) {
            selUi = selecting
            if (selecting) {
                toggle.isDrawerIndicatorEnabled = false
                toggle.setHomeAsUpIndicator(glyphIcon("close", Color.WHITE))
                toggle.setToolbarNavigationClickListener { sel.clear(); setBar(barTitle); rv?.adapter?.notifyDataSetChanged(); refreshBottom() }
            } else {
                toggle.setHomeAsUpIndicator(null as Drawable?)
                toggle.isDrawerIndicatorEnabled = true
                toggle.syncState()
            }
            invalidateOptionsMenu()
        }
        bottom.removeAllViews()
        if (sel.isNotEmpty()) {
            if (inTrash()) btn("check", "Restaurar") { doRestore() }
            btn("copy", "Copiar") { doCopy(true) }
            btn("cut", "Mover") { doCopy(false) }
            if (sel.size == 1) btn("edit", "Renombrar") { doRename() }
            btn("trash", "Eliminar") { doDelete() }
            btn("more", "Ver más") { doMore() }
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
                        try {
                            if (n.file != null && useTrash) {
                                val tn = Ops.uniq(Node(file = trash()), n.name)
                                Ops.move(this, n, Node(file = trash()))
                                sp().edit().putString("orig:$tn", n.file.path).apply()
                            } else n.delete()
                        } catch (e: Exception) { }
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

    private fun doRestore() {
        val items = selNodes()
        if (items.isEmpty()) return
        toast("Restaurando…")
        pool.execute {
            var ok = 0
            for (n in items) {
                val f = n.file ?: continue
                val orig = sp().getString("orig:" + f.name, null)
                val dest = if (orig != null) (File(orig).parentFile ?: File(root, "Download/Restaurados")) else File(root, "Download/Restaurados")
                try {
                    dest.mkdirs()
                    Ops.move(this, n, Node(file = dest))
                    sp().edit().remove("orig:" + f.name).apply()
                    ok++
                } catch (e: Exception) { }
            }
            ui.post { sel.clear(); toast("Restaurados: $ok"); showBrowse() }
        }
    }

    private fun emptyTrash() {
        AlertDialog.Builder(this).setTitle("¿Vaciar la papelera?")
            .setMessage("Se eliminarán definitivamente todos los archivos de la papelera.")
            .setPositiveButton("Vaciar") { _, _ ->
                pool.execute {
                    trash().listFiles()?.forEach { try { it.deleteRecursively() } catch (e: Exception) { } }
                    val e = sp().edit()
                    sp().all.keys.filter { it.startsWith("orig:") }.forEach { e.remove(it) }
                    e.apply()
                    ui.post { sel.clear(); toast("Papelera vacía"); showBrowse() }
                }
            }.setNegativeButton("Cancelar", null).show()
    }

    private fun searchDialog() {
        val e = android.widget.EditText(this).apply { setText(filter); setSingleLine(); hint = "Nombre del archivo o carpeta" }
        val box = FrameLayout(this).apply { setPadding(dp(20), dp(8), dp(20), 0); addView(e) }
        val b = AlertDialog.Builder(this).setTitle("Buscar").setView(box)
            .setPositiveButton("En todo el almacenamiento") { _, _ -> globalSearch(e.text.toString().trim()) }
            .setNegativeButton("Cancelar", null)
        if (mode == "browse") b.setNeutralButton("En esta carpeta") { _, _ -> filter = e.text.toString().trim(); drawList() }
        b.show()
    }

    private fun globalSearch(q: String) {
        if (q.isEmpty()) return
        toast("Buscando…")
        val hidden = sp().getBoolean("showHidden", false)
        pool.execute {
            val found = try {
                root.walkTopDown().onEnter { it.name != "Android" && (hidden || !it.name.startsWith(".")) }
                    .filter { it.path != root.path && it.name.contains(q, true) }
                    .take(1000).map { Node(file = it) }.toList()
            } catch (e: Exception) { emptyList() }
            ui.post {
                drawer.closeDrawers()
                stack = ArrayList(); listOverride = found; sel.clear(); filter = ""
                barTitle = "Resultados: $q"
                showBrowse()
            }
        }
    }

    private fun uriOf(n: Node): Uri = n.file?.let { FileProvider.getUriForFile(this, "$packageName.provider", it) } ?: n.doc!!.uri

    private fun doShare() {
        val nodes = selNodes().filter { !it.isDir }
        if (nodes.isEmpty()) return toast("Solo se pueden enviar archivos")
        val uris = ArrayList<Uri>()
        nodes.forEach { uris.add(uriOf(it)) }
        val i = if (uris.size == 1) Intent(Intent.ACTION_SEND).setType(mimeOf(nodes[0].name)).putExtra(Intent.EXTRA_STREAM, uris[0])
        else Intent(Intent.ACTION_SEND_MULTIPLE).setType("*/*").putParcelableArrayListExtra(Intent.EXTRA_STREAM, uris)
        i.addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
        startActivity(Intent.createChooser(i, "Enviar"))
        sel.clear(); showBrowse()
    }

    private fun sheet(title: String?, fill: (LinearLayout, Dialog) -> Unit) {
        val dlg = Dialog(this)
        dlg.requestWindowFeature(Window.FEATURE_NO_TITLE)
        val rad = dp(22).toFloat()
        val col = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL; setPadding(0, dp(10), 0, dp(14))
            background = GradientDrawable().apply { setColor(pal.card); cornerRadii = floatArrayOf(rad, rad, rad, rad, 0f, 0f, 0f, 0f) }
        }
        col.addView(View(this).apply { background = bg(Color.argb(90, 128, 128, 128), 2) },
            LinearLayout.LayoutParams(dp(36), dp(4)).apply { gravity = Gravity.CENTER_HORIZONTAL; bottomMargin = dp(10) })
        if (title != null) col.addView(tv(title, 17f, pal.tx, true).apply {
            setPadding(dp(20), dp(2), dp(20), dp(10)); maxLines = 1; ellipsize = TextUtils.TruncateAt.END
        })
        fill(col, dlg)
        dlg.setContentView(ScrollView(this).apply { addView(col) })
        dlg.window?.apply {
            setLayout(M, W); setGravity(Gravity.BOTTOM)
            setBackgroundDrawable(ColorDrawable(Color.TRANSPARENT)); setDimAmount(.5f)
        }
        dlg.show()
    }

    private fun doMore() {
        val items = selNodes()
        if (items.isEmpty()) return
        val n = items.first()
        val single = items.size == 1
        val onDevice = items.all { it.file != null }
        class Act(val g: String, val t: String, val go: () -> Unit)
        val acts = ArrayList<Act>()
        acts.add(Act("info", "Propiedades") { showProps(items) })
        if (single && onDevice) acts.add(Act("folder", "Abrir ubicación del archivo") { openLocation(n) })
        if (items.any { !it.isDir }) acts.add(Act("share", "Compartir") { doShare() })
        if (onDevice) acts.add(Act("arc", "Comprimir (ZIP)") { doZip(items) })
        if (single && n.file != null && n.name.lowercase().endsWith(".zip")) acts.add(Act("arc", "Descomprimir aquí") { doUnzip(n) })
        if (single && !n.isDir) {
            acts.add(Act("file", "Abrir con…") { openWith(n, null) })
            acts.add(Act("file", "Abrir como…") { openAs(n) })
        }
        if (onDevice) {
            val favs = sp().getStringSet("favs", emptySet())!!
            acts.add(Act("star", if (items.all { favs.contains(it.key) }) "Quitar de favoritos" else "Añadir a favoritos") { doFav() })
            if (single) acts.add(Act("home", "Añadir a la pantalla de inicio") { pinShortcut(n) })
            acts.add(Act("other", if (items.all { it.name.startsWith(".") }) "Mostrar (quitar oculto)" else "Ocultar") { toggleHidden(items) })
            acts.add(Act("copy", "Copiar ruta") { copyPath(items) })
        }
        sheet(if (single) n.name else "${items.size} elementos") { col, dlg ->
            acts.forEach { a -> col.addView(drow(a.g, a.t, null) { dlg.dismiss(); a.go() }) }
        }
    }

    private fun openLocation(n: Node) {
        val f = n.file ?: return toast("Solo disponible para archivos del dispositivo")
        val p = f.parentFile ?: return
        drawer.closeDrawers()
        val chain = ArrayList<File>()
        var d: File? = p
        while (d != null && d.path.length >= root.path.length) {
            chain.add(0, d)
            if (d.path == root.path) break
            d = d.parentFile
        }
        if (chain.isEmpty() || chain[0].path != root.path) { goDir(p, p.name); sel.add(f.absolutePath); return }
        stack = ArrayList(chain.map { Node(file = it) })
        listOverride = null; filter = ""; barTitle = "Almacenamiento"
        sel.clear(); sel.add(f.absolutePath)
        showBrowse()
    }

    private fun dur(ms: Long): String {
        val s = ms / 1000
        return if (s >= 3600) String.format("%d:%02d:%02d", s / 3600, s % 3600 / 60, s % 60) else String.format("%d:%02d", s / 60, s % 60)
    }

    private fun typeName(n: Node): String {
        val e = n.name.substringAfterLast('.', "").uppercase()
        return when (catOf(n.name)) {
            "img" -> "Imagen $e"
            "vid" -> "Video $e"
            "aud" -> "Audio $e"
            "doc" -> "Documento $e"
            "app" -> "Aplicación Android (APK)"
            "arc" -> "Archivo comprimido $e"
            else -> if (e.isEmpty()) "Archivo" else "Archivo $e"
        }
    }

    private fun meta(n: Node): List<Pair<String, String>> {
        val out = ArrayList<Pair<String, String>>()
        try {
            when (catOf(n.name)) {
                "img" -> {
                    val o = BitmapFactory.Options().apply { inJustDecodeBounds = true }
                    n.read(this)?.use { BitmapFactory.decodeStream(it, null, o) }
                    if (o.outWidth > 0) out.add("Dimensiones" to "${o.outWidth} × ${o.outHeight} px (${String.format("%.1f", o.outWidth * o.outHeight / 1e6)} MP)")
                    val f = n.file
                    if (f != null) {
                        val ex = ExifInterface(f.path)
                        val mk = ex.getAttribute(ExifInterface.TAG_MAKE)
                        val md = ex.getAttribute(ExifInterface.TAG_MODEL)
                        if (mk != null || md != null) out.add("Cámara" to listOfNotNull(mk, md).joinToString(" "))
                        ex.getAttribute(ExifInterface.TAG_DATETIME)?.let { out.add("Fecha de captura" to it) }
                        ex.getAttribute(ExifInterface.TAG_F_NUMBER)?.let { out.add("Apertura" to "f/$it") }
                        ex.getAttribute(ExifInterface.TAG_EXPOSURE_TIME)?.let { out.add("Exposición" to "$it s") }
                        ex.getAttribute(ExifInterface.TAG_ISO_SPEED_RATINGS)?.let { out.add("ISO" to it) }
                        val ll = FloatArray(2)
                        if (ex.getLatLong(ll)) out.add("Ubicación GPS" to "${ll[0]}, ${ll[1]}")
                    }
                }
                "vid", "aud" -> {
                    val r = MediaMetadataRetriever()
                    try {
                        val f = n.file
                        if (f != null) r.setDataSource(f.path) else r.setDataSource(this, n.doc!!.uri)
                        fun k(key: Int): String? = r.extractMetadata(key)
                        k(MediaMetadataRetriever.METADATA_KEY_DURATION)?.toLongOrNull()?.let { out.add("Duración" to dur(it)) }
                        if (catOf(n.name) == "vid") {
                            var w = k(MediaMetadataRetriever.METADATA_KEY_VIDEO_WIDTH)?.toIntOrNull()
                            var h = k(MediaMetadataRetriever.METADATA_KEY_VIDEO_HEIGHT)?.toIntOrNull()
                            val rot = k(MediaMetadataRetriever.METADATA_KEY_VIDEO_ROTATION)?.toIntOrNull() ?: 0
                            if (w != null && h != null) {
                                if (rot == 90 || rot == 270) { val t = w; w = h; h = t }
                                out.add("Resolución" to "$w × $h px")
                            }
                            k(MediaMetadataRetriever.METADATA_KEY_CAPTURE_FRAMERATE)?.toFloatOrNull()?.let { out.add("Fotogramas" to String.format("%.0f fps", it)) }
                        }
                        k(MediaMetadataRetriever.METADATA_KEY_BITRATE)?.toLongOrNull()?.let { out.add("Tasa de bits" to "${it / 1000} kbps") }
                        k(MediaMetadataRetriever.METADATA_KEY_MIMETYPE)?.let { out.add("Formato" to it) }
                        k(MediaMetadataRetriever.METADATA_KEY_TITLE)?.let { out.add("Título" to it) }
                        k(MediaMetadataRetriever.METADATA_KEY_ARTIST)?.let { out.add("Artista" to it) }
                        k(MediaMetadataRetriever.METADATA_KEY_ALBUM)?.let { out.add("Álbum" to it) }
                        k(MediaMetadataRetriever.METADATA_KEY_GENRE)?.let { out.add("Género" to it) }
                        k(MediaMetadataRetriever.METADATA_KEY_YEAR)?.let { out.add("Año" to it) }
                        k(MediaMetadataRetriever.METADATA_KEY_DATE)?.let { out.add("Fecha" to it) }
                    } finally {
                        r.release()
                    }
                }
                "app" -> {
                    val f = n.file
                    if (f != null) {
                        val pi = packageManager.getPackageArchiveInfo(f.path, 0)
                        if (pi != null) { out.add("Paquete" to pi.packageName); out.add("Versión" to (pi.versionName ?: "")) }
                    }
                }
            }
        } catch (e: Exception) { }
        return out
    }

    private fun doZip(items: List<Node>) {
        val parent = items.first().file?.parentFile ?: return
        val base = if (items.size == 1) items[0].name.substringBeforeLast('.', items[0].name) else "Archivos"
        val out = File(parent, Ops.uniq(Node(file = parent), "$base.zip"))
        toast("Comprimiendo…")
        sel.clear()
        pool.execute {
            try {
                java.util.zip.ZipOutputStream(java.io.BufferedOutputStream(java.io.FileOutputStream(out))).use { z ->
                    fun add(f: File, path: String) {
                        if (f.isDirectory) {
                            val kids = f.listFiles() ?: return
                            if (kids.isEmpty()) { z.putNextEntry(java.util.zip.ZipEntry("$path/")); z.closeEntry() }
                            kids.forEach { add(it, "$path/${it.name}") }
                        } else {
                            z.putNextEntry(java.util.zip.ZipEntry(path))
                            f.inputStream().use { it.copyTo(z) }
                            z.closeEntry()
                        }
                    }
                    items.forEach { add(it.file!!, it.name) }
                }
                ui.post { toast("Creado ${out.name}"); showBrowse() }
            } catch (e: Exception) {
                out.delete()
                ui.post { toast("No se pudo comprimir"); showBrowse() }
            }
        }
    }

    private fun doUnzip(n: Node) {
        val f = n.file ?: return
        val par = f.parentFile ?: return
        val dest = File(par, Ops.uniq(Node(file = par), f.name.substringBeforeLast('.')))
        toast("Descomprimiendo…")
        sel.clear()
        pool.execute {
            try {
                dest.mkdirs()
                java.util.zip.ZipInputStream(java.io.BufferedInputStream(f.inputStream())).use { z ->
                    var e = z.nextEntry
                    while (e != null) {
                        val t = File(dest, e.name)
                        if (t.canonicalPath.startsWith(dest.canonicalPath + File.separator)) {
                            if (e.isDirectory) t.mkdirs() else {
                                t.parentFile?.mkdirs()
                                java.io.FileOutputStream(t).use { z.copyTo(it) }
                            }
                        }
                        e = z.nextEntry
                    }
                }
                ui.post { toast("Descomprimido en ${dest.name}"); showBrowse() }
            } catch (ex: Exception) {
                ui.post { toast("No se pudo descomprimir"); showBrowse() }
            }
        }
    }

    private fun showProps(items: List<Node>) {
        sheet(if (items.size == 1) "Propiedades" else "Propiedades (${items.size} elementos)") { col, dlg ->
            val body = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL; setPadding(dp(20), dp(4), dp(20), dp(8)) }
            body.addView(tv("Calculando…", 14f, pal.sub))
            col.addView(body)
            pool.execute {
                fun total(f: File): Pair<Long, Int> {
                    if (f.isDirectory) {
                        var s = 0L; var c = 0
                        f.listFiles()?.forEach { val (a, b) = total(it); s += a; c += b }
                        return s to c
                    }
                    return f.length() to 1
                }
                var size = 0L; var count = 0
                items.forEach { n ->
                    val f = n.file
                    if (f != null) { val (a, b) = total(f); size += a; count += b } else { size += n.size; count += 1 }
                }
                val rows = ArrayList<Pair<String, String>>()
                if (items.size == 1) {
                    val n = items[0]
                    val f = n.file
                    rows.add("Tipo" to (if (n.isDir) "Carpeta" else typeName(n)))
                    if (!n.isDir) rows.add("Tipo MIME" to mimeOf(n.name))
                    rows.add("Ubicación" to (f?.parent ?: n.doc?.uri?.toString() ?: ""))
                    rows.add("Tamaño" to "${sizeStr(size)} ($size bytes)")
                    if (n.isDir) rows.add("Contenido" to "$count archivos")
                    rows.add("Modificado" to dateTimeStr(n.time))
                    if (f != null) {
                        rows.add("Permisos" to listOfNotNull(if (f.canRead()) "lectura" else null, if (f.canWrite()) "escritura" else null).joinToString(" y "))
                        rows.add("Oculto" to (if (f.name.startsWith(".")) "Sí" else "No"))
                    }
                    rows.addAll(meta(n))
                } else {
                    rows.add("Elementos seleccionados" to "${items.size}")
                    rows.add("Archivos en total" to "$count")
                    rows.add("Tamaño total" to sizeStr(size))
                }
                ui.post { fillProps(body, dlg, items, rows) }
            }
        }
    }

    private fun fillProps(body: LinearLayout, dlg: Dialog, items: List<Node>, rows: List<Pair<String, String>>) {
        body.removeAllViews()
        if (items.size == 1) {
            val n = items[0]
            val head = LinearLayout(this).apply { gravity = Gravity.CENTER_VERTICAL; setPadding(0, 0, 0, dp(10)) }
            val ic = iconTile(if (n.isDir) "folder" else gname(n.name), 56, 16)
            head.addView(ic, dp(56), dp(56))
            val c = catOf(n.name)
            if (!n.isDir && (c == "img" || c == "vid" || c == "aud" || c == "app")) {
                val cached = Thumbs.peek(n, 320)
                if (cached != null) setThumb(ic, cached) else Thumbs.load(this, n, 320) { b -> if (b != null) setThumb(ic, b) }
            }
            head.addView(tv(n.name, 16f, pal.tx, true).apply { setPadding(dp(14), 0, 0, 0); maxLines = 3; ellipsize = TextUtils.TruncateAt.END }, LinearLayout.LayoutParams(0, W, 1f))
            body.addView(head)
        }
        rows.forEach { (k, v) ->
            body.addView(tv(k, 12f, pal.sub).apply { setPadding(0, dp(10), 0, 0) })
            body.addView(tv(v, 15f, pal.tx).apply { setTextIsSelectable(true) })
        }
        if (items.size == 1 && items[0].file != null) {
            val acts = LinearLayout(this).apply { setPadding(0, dp(18), 0, 0) }
            fun chip(t: String, go: () -> Unit) = acts.addView(tv(t, 13f, Color.BLACK, true).apply {
                gravity = Gravity.CENTER; setPadding(dp(14), dp(10), dp(14), dp(10)); background = bg(pal.ac, 18); setOnClickListener { go() }
            }, LinearLayout.LayoutParams(W, W).apply { rightMargin = dp(8) })
            chip("Abrir ubicación") { dlg.dismiss(); openLocation(items[0]) }
            chip("Copiar ruta") { dlg.dismiss(); copyPath(items) }
            body.addView(HorizontalScrollView(this).apply { addView(acts) })
        }
    }

    private fun openWith(n: Node, mime: String?) {
        val i = Intent(Intent.ACTION_VIEW).setDataAndType(uriOf(n), mime ?: mimeOf(n.name)).addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
        try { startActivity(Intent.createChooser(i, n.name)) } catch (e: Exception) { toast("No hay ninguna app para abrir este archivo") }
        sel.clear(); showBrowse()
    }

    private fun openAs(n: Node) {
        choose("Abrir como", listOf("Texto", "Imagen", "Audio", "Video", "Cualquier archivo")) { i ->
            openWith(n, listOf("text/plain", "image/*", "audio/*", "video/*", "*/*")[i])
        }
    }

    private fun pinShortcut(n: Node) {
        val f = n.file ?: return
        if (!ShortcutManagerCompat.isRequestPinShortcutSupported(this)) return toast("Tu launcher no permite crear accesos directos")
        val bmp = ContextCompat.getDrawable(this, R.drawable.ic_launcher)!!.toBitmap(144, 144)
        val info = ShortcutInfoCompat.Builder(this, "folio_" + f.path.hashCode())
            .setShortLabel(f.name)
            .setIcon(IconCompat.createWithBitmap(bmp))
            .setIntent(Intent(this, MainActivity::class.java).setAction(Intent.ACTION_VIEW).putExtra("open_path", f.path))
            .build()
        ShortcutManagerCompat.requestPinShortcut(this, info, null)
        sel.clear(); showBrowse()
    }

    private fun toggleHidden(items: List<Node>) {
        pool.execute {
            items.forEach { n ->
                val f = n.file ?: return@forEach
                val nn = if (n.name.startsWith(".")) n.name.trimStart('.') else "." + n.name
                if (nn.isNotEmpty() && !File(f.parentFile, nn).exists()) n.rename(nn)
            }
            ui.post { sel.clear(); toast("Hecho"); showBrowse() }
        }
    }

    private fun copyPath(items: List<Node>) {
        val txt = items.joinToString("\n") { it.file?.path ?: it.name }
        (getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager).setPrimaryClip(ClipData.newPlainText("ruta", txt))
        toast("Ruta copiada")
        sel.clear(); showBrowse()
    }

    private fun invertSel() {
        val all = cur.map { it.key }.toSet()
        val next = all - sel
        sel.clear(); sel.addAll(next)
        setBar("${sel.size}/${cur.size}"); rv?.adapter?.notifyDataSetChanged(); refreshBottom()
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

    private fun drow(g: String, t: String, s: String?, go: () -> Unit) = drowV(iconTile(g, 34, 10), t, s, 34, go)

    private fun buildDrawer() {
        drawerPanel.removeAllViews()
        val head = LinearLayout(this).apply {
            gravity = Gravity.CENTER_VERTICAL; setPadding(dp(18), dp(24), dp(18), dp(18)); background = pal.barDrawable()
        }
        head.addView(iconTile("folder", 46, 14, false, true), dp(46), dp(46))
        val htx = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL; setPadding(dp(14), 0, 0, 0) }
        htx.addView(tv("Folio", 20f, Color.WHITE, true))
        htx.addView(tv("RonnDu Corp. · v${versionName()}", 12f, 0xCCFFFFFF.toInt()))
        head.addView(htx)
        drawerPanel.addView(head)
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
                col.addView(drow("remote", "Remoto (FTP, SFTP, WebDAV)", null) { drawer.closeDrawers(); startActivity(Intent(this, RemoteActivity::class.java)) })
                col.addView(drow("pc", "Acceso desde PC", null) { drawer.closeDrawers(); startActivity(Intent(this, PcActivity::class.java)) })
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
        m.add(0, 0, 0, "Buscar").apply { icon = glyphIcon("search", Color.WHITE); setShowAsAction(MenuItem.SHOW_AS_ACTION_ALWAYS) }
        m.add(0, 1, 1, "Vista y orden").apply { icon = glyphIcon("tune", Color.WHITE); setShowAsAction(MenuItem.SHOW_AS_ACTION_ALWAYS) }
        m.add(0, 2, 2, "Seleccionar todo").apply { icon = glyphIcon("selectall", Color.WHITE) }
        m.add(0, 3, 3, "Invertir selección").apply { icon = glyphIcon("invert", Color.WHITE); setShowAsAction(MenuItem.SHOW_AS_ACTION_ALWAYS) }
        m.add(0, 4, 4, "Ajustes")
        m.add(0, 5, 5, "Acerca de Folio")
        m.add(0, 6, 6, "Propiedades").apply { icon = glyphIcon("info", Color.WHITE); setShowAsAction(MenuItem.SHOW_AS_ACTION_ALWAYS) }
        m.add(0, 7, 7, "Vaciar papelera")
        return true
    }

    override fun onPrepareOptionsMenu(m: Menu): Boolean {
        val s = sel.isNotEmpty() && mode == "browse"
        m.findItem(0)?.isVisible = !s
        m.findItem(1)?.isVisible = !s
        m.findItem(2)?.setShowAsAction(if (s) MenuItem.SHOW_AS_ACTION_ALWAYS else MenuItem.SHOW_AS_ACTION_NEVER)
        m.findItem(3)?.isVisible = s
        m.findItem(4)?.isVisible = !s
        m.findItem(5)?.isVisible = !s
        m.findItem(6)?.isVisible = s
        m.findItem(7)?.isVisible = !s && mode == "browse" && inTrash()
        return super.onPrepareOptionsMenu(m)
    }

    override fun onOptionsItemSelected(mi: MenuItem): Boolean {
        if (toggle.onOptionsItemSelected(mi)) return true
        when (mi.itemId) {
            0 -> searchDialog()
            1 -> if (mode == "apps") appSortDialog() else if (mode == "browse") showViewPanel()
            2 -> if (mode == "browse") { cur.forEach { sel.add(it.key) }; setBar("${sel.size}/${cur.size}"); rv?.adapter?.notifyDataSetChanged(); refreshBottom() }
            3 -> invertSel()
            4 -> startActivity(Intent(this, SettingsActivity::class.java))
            5 -> about()
            6 -> showProps(selNodes())
            7 -> emptyTrash()
        }
        return true
    }
}
