package com.ronndu.folio

import android.Manifest
import android.content.Intent
import android.content.res.ColorStateList
import android.graphics.Color
import android.graphics.Typeface
import android.graphics.drawable.GradientDrawable
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.os.Environment
import android.os.Handler
import android.os.Looper
import android.os.StatFs
import android.provider.OpenableColumns
import android.provider.Settings
import android.text.TextUtils
import android.view.Gravity
import android.view.Menu
import android.view.MenuItem
import android.view.View
import android.view.ViewGroup
import android.widget.GridLayout
import android.widget.LinearLayout
import android.widget.ProgressBar
import android.widget.ScrollView
import android.widget.TextView
import android.widget.FrameLayout
import androidx.activity.OnBackPressedCallback
import androidx.activity.result.contract.ActivityResultContracts
import androidx.appcompat.app.ActionBarDrawerToggle
import androidx.appcompat.app.AlertDialog
import androidx.appcompat.app.AppCompatActivity
import androidx.appcompat.widget.Toolbar
import androidx.core.content.FileProvider
import androidx.documentfile.provider.DocumentFile
import androidx.drawerlayout.widget.DrawerLayout
import androidx.recyclerview.widget.LinearLayoutManager
import androidx.recyclerview.widget.RecyclerView
import java.io.File
import java.util.concurrent.Executors

private const val M = ViewGroup.LayoutParams.MATCH_PARENT
private const val W = ViewGroup.LayoutParams.WRAP_CONTENT
private val COL = listOf("#9C5BD6", "#1AA395", "#D33333", "#3B82F6", "#6BBF3A", "#999999")

class Tile(val e: String, val t: String, val s: String, val go: () -> Unit)
class VH(v: View, val ic: TextView, val a: TextView, val b: TextView, val ck: TextView) : RecyclerView.ViewHolder(v)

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
    private var drawerTab = 0
    private var gen = 0
    private var rv: RecyclerView? = null

    private val pickTree = registerForActivityResult(ActivityResultContracts.OpenDocumentTree()) { u ->
        if (u != null) {
            contentResolver.takePersistableUriPermission(u, Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_GRANT_WRITE_URI_PERMISSION)
            val s = sp().getStringSet("clouds", emptySet())!!.toMutableSet()
            s.add(u.toString())
            sp().edit().putStringSet("clouds", s).apply()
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

    private fun icon(c: String) = when (c) { "img" -> "🖼️"; "aud" -> "🎵"; "vid" -> "🎞️"; "doc" -> "📄"; "app" -> "🤖"; else -> "📎" }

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
        scan { if (mode == "home") showHome() }
        if (mode == "browse") showBrowse()
    }

    private fun back() {
        when {
            drawer.isDrawerOpen(Gravity.START) -> drawer.closeDrawers()
            sel.isNotEmpty() -> { sel.clear(); refreshBottom(); drawList() }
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
        c.addView(tv("📁", 56f, pal.tx))
        c.addView(tv("Folio necesita acceso a tus archivos para mostrarlos y administrarlos.", 16f, pal.tx).apply { gravity = Gravity.CENTER; setPadding(0, dp(12), 0, dp(20)) })
        c.addView(tv("Conceder acceso", 16f, Color.BLACK, true).apply {
            gravity = Gravity.CENTER; setPadding(dp(24), dp(12), dp(24), dp(12)); background = bg(pal.ac, 24)
            setOnClickListener { askPerm() }
        })
        content.addView(c, M, M)
    }

    private fun scan(done: () -> Unit) {
        pool.execute {
            val l = ArrayList<File>()
            try {
                root.walkTopDown().onEnter { !it.name.startsWith(".") && it.name != "Android" }.forEach { if (it.isFile) l.add(it) }
            } catch (e: Exception) { }
            ui.post { index = l; done() }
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
            Tile("💾", "Almacenamiento", "${sizeStr(used)} / ${sizeStr(tot)}") { goDir(root, "Almacenamiento") },
            Tile("⬇️", "Descargas", sub(index.filter { it.path.startsWith(dl.path) })) { goDir(dl, "Descargas") },
            Tile("📊", "Análisis", "${used * 100 / tot}% utilizado") { showAnalysis() },
            Tile("🖼️", "Imágenes", sub(cat("img"))) { showCat("img", "Imágenes") },
            Tile("🎵", "Audio", sub(cat("aud"))) { showCat("aud", "Audio") },
            Tile("🎞️", "Videos", sub(cat("vid"))) { showCat("vid", "Videos") },
            Tile("📄", "Documentos", sub(cat("doc"))) { showCat("doc", "Documentos") },
            Tile("🤖", "Aplicaciones", sub(cat("app"))) { showCat("app", "Aplicaciones") },
            Tile("🕒", "Nuevos archivos", sub(index.filter { it.lastModified() > week })) { showCat("new", "Nuevos archivos") },
            Tile("☁️", "Nube", "${sp().getStringSet("clouds", emptySet())!!.size} cuentas") { showClouds() },
            Tile("🖥️", "Remoto", "Próximamente") { toast("Remoto estará disponible en una próxima versión") },
            Tile("💻", "Acceso desde PC", "Próximamente") { toast("Acceso desde PC estará disponible en una próxima versión") }
        )
        val g = GridLayout(this).apply { columnCount = 3; setPadding(dp(8), dp(12), dp(8), dp(12)) }
        tiles.forEach { t ->
            val v = LinearLayout(this).apply {
                orientation = LinearLayout.VERTICAL; gravity = Gravity.CENTER_HORIZONTAL
                setPadding(dp(4), dp(10), dp(4), dp(10)); setOnClickListener { t.go() }
            }
            v.addView(tv(t.e, 30f, pal.tx).apply { gravity = Gravity.CENTER; background = bg(pal.card, 20) }, dp(68), dp(68))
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
        val cmp = when (sp().getInt("sort", 0)) {
            1 -> compareByDescending<Node> { it.time }
            2 -> compareByDescending<Node> { it.size }
            else -> compareBy<Node> { it.name.lowercase() }
        }
        return l.sortedWith(compareByDescending<Node> { it.isDir }.then(cmp))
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
            val s = if (ov != null) l else sorted(l)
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
            val r = RecyclerView(this).apply { layoutManager = LinearLayoutManager(this@MainActivity); adapter = Adp(shown) }
            rv = r
            col.addView(r, M, M)
        }
        content.addView(col, M, M)
        if (listOverride == null && stack.isNotEmpty()) {
            val fab = tv("＋", 28f, Color.BLACK, true).apply {
                gravity = Gravity.CENTER; background = bg(pal.ac, 30); setOnClickListener { fabMenu() }
            }
            content.addView(fab, FrameLayout.LayoutParams(dp(58), dp(58)).apply { gravity = Gravity.END or Gravity.BOTTOM; setMargins(0, 0, dp(18), dp(18)) })
        }
        refreshBottom()
    }

    inner class Adp(val d: List<Node>) : RecyclerView.Adapter<RecyclerView.ViewHolder>() {
        override fun getItemCount() = d.size
        override fun onCreateViewHolder(p: ViewGroup, t: Int): RecyclerView.ViewHolder {
            val row = LinearLayout(this@MainActivity).apply {
                gravity = Gravity.CENTER_VERTICAL; setPadding(dp(14), dp(10), dp(14), dp(10))
                layoutParams = RecyclerView.LayoutParams(M, W)
            }
            val ic = tv("", 22f, pal.tx).apply { gravity = Gravity.CENTER; background = bg(pal.card, 12) }
            row.addView(ic, dp(44), dp(44))
            val col = LinearLayout(this@MainActivity).apply { orientation = LinearLayout.VERTICAL; setPadding(dp(12), 0, dp(8), 0) }
            val a = tv("", 16f, pal.tx).apply { maxLines = 1; ellipsize = TextUtils.TruncateAt.END }
            val b = tv("", 12f, pal.sub)
            col.addView(a); col.addView(b)
            row.addView(col, LinearLayout.LayoutParams(0, W, 1f))
            val ck = tv("", 18f, pal.ac)
            row.addView(ck)
            return VH(row, ic, a, b, ck)
        }

        override fun onBindViewHolder(holder: RecyclerView.ViewHolder, pos: Int) {
            val n = d[pos]; val h = holder as VH
            h.a.text = n.name
            h.ic.text = if (n.isDir) "📁" else icon(catOf(n.name))
            h.b.text = if (n.isDir) dateStr(n.time) else "${sizeStr(n.size)} · ${dateStr(n.time)}"
            val s = sel.contains(n.key)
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

    private fun btn(label: String, go: () -> Unit) {
        bottom.addView(tv(label, 12f, Color.WHITE).apply {
            gravity = Gravity.CENTER; setPadding(0, dp(10), 0, dp(10)); setOnClickListener { go() }
        }, LinearLayout.LayoutParams(0, W, 1f))
    }

    private fun refreshBottom() {
        bottom.removeAllViews()
        if (sel.isNotEmpty()) {
            btn("📋\nCopiar") { doCopy(true) }
            btn("✂️\nMover") { doCopy(false) }
            btn("🗑️\nBorrar") { doDelete() }
            if (sel.size == 1) btn("✏️\nNombre") { doRename() }
            btn("⭐\nFavorito") { doFav() }
            if (sel.size == 1) btn("📤\nEnviar") { doShare() }
        } else if (clip.isNotEmpty() && stack.isNotEmpty() && listOverride == null) {
            btn("📥\nPegar aquí (${clip.size})") { doPaste() }
            btn("✖️\nCancelar") { clip = emptyList(); refreshBottom() }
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

    // ---------- nubes ----------
    private fun cloudLabel(u: String): String {
        val a = Uri.parse(u).authority ?: ""
        return when {
            a.contains("google") -> "Google Drive"
            a.contains("dropbox") -> "Dropbox"
            a.contains("skydrive") || a.contains("onedrive") || a.contains("microsoft") -> "OneDrive"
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

    private fun showClouds() {
        mode = "cloud"; sel.clear(); refreshBottom(); setBar("Nube"); content.removeAllViews()
        val col = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL; setPadding(dp(16), dp(16), dp(16), dp(16)) }
        col.addView(tv("Conecta Google Drive, OneDrive, Dropbox y otras nubes que tengas instaladas en el teléfono. Para pasar archivos: ábrelos, selecciónalos, pulsa Copiar, ve al destino y pulsa Pegar.", 14f, pal.sub))
        col.addView(tv("➕  Conectar una nube", 16f, Color.BLACK, true).apply {
            gravity = Gravity.CENTER; setPadding(dp(16), dp(12), dp(16), dp(12)); background = bg(pal.ac, 24)
            setOnClickListener { pickTree.launch(null) }
        }, LinearLayout.LayoutParams(M, W).apply { setMargins(0, dp(16), 0, dp(16)) })
        sp().getStringSet("clouds", emptySet())!!.forEach { u ->
            col.addView(drow("☁️", cloudLabel(u), "Mantén pulsado para desconectar") { openCloud(u) }.apply {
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
        content.addView(ScrollView(this).apply { addView(col) }, M, M)
    }

    // ---------- análisis ----------
    private fun showAnalysis() {
        mode = "analysis"; sel.clear(); refreshBottom(); setBar("Análisis de almacenamiento"); content.removeAllViews()
        val st = StatFs(root.path)
        val tot = st.totalBytes.coerceAtLeast(1)
        val used = tot - st.availableBytes
        val col = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL; setPadding(dp(16), dp(16), dp(16), dp(16)) }
        col.addView(tv("${sizeStr(used)} de ${sizeStr(tot)} (${used * 100 / tot}%)", 20f, pal.tx, true))
        val cats = listOf("img" to "Imágenes", "aud" to "Audio", "vid" to "Videos", "doc" to "Documentos", "app" to "Aplicaciones")
        val sums = cats.map { c -> index.filter { catOf(it.name) == c.first }.sumOf { it.length() } }
        val other = (used - sums.sum()).coerceAtLeast(0)
        val bar = LinearLayout(this).apply { background = bg(pal.card, 8) }
        (sums + other).forEachIndexed { i, v ->
            bar.addView(View(this).apply { setBackgroundColor(Color.parseColor(COL[i])) }, LinearLayout.LayoutParams(0, dp(18), v.toFloat().coerceAtLeast(1f)))
        }
        col.addView(bar, LinearLayout.LayoutParams(M, dp(18)).apply { setMargins(0, dp(14), 0, dp(10)) })
        (cats.map { it.second } + "Otros").forEachIndexed { i, n ->
            val r = LinearLayout(this).apply { gravity = Gravity.CENTER_VERTICAL; setPadding(0, dp(6), 0, dp(6)) }
            r.addView(View(this).apply { background = bg(Color.parseColor(COL[i]), 11) }, dp(14), dp(14))
            r.addView(tv("  $n", 15f, pal.tx), LinearLayout.LayoutParams(0, W, 1f))
            r.addView(tv(sizeStr((sums + other)[i]), 15f, pal.sub))
            col.addView(r)
        }
        col.addView(tv("Archivos más grandes", 16f, pal.ac, true).apply { setPadding(0, dp(18), 0, dp(6)) })
        index.sortedByDescending { it.length() }.take(10).forEach { f ->
            col.addView(drow(icon(catOf(f.name)), f.name, sizeStr(f.length())) { open(Node(file = f)) })
        }
        content.addView(ScrollView(this).apply { addView(col) }, M, M)
    }

    // ---------- menú lateral ----------
    private fun drow(e: String, t: String, s: String?, go: () -> Unit): LinearLayout {
        val r = LinearLayout(this).apply { gravity = Gravity.CENTER_VERTICAL; setPadding(dp(16), dp(12), dp(16), dp(12)); setOnClickListener { go() } }
        r.addView(tv(e, 24f, pal.tx))
        val c = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL; setPadding(dp(14), 0, 0, 0) }
        c.addView(tv(t, 16f, pal.tx).apply { maxLines = 1; ellipsize = TextUtils.TruncateAt.END })
        if (s != null) c.addView(tv(s, 12f, pal.sub))
        r.addView(c)
        return r
    }

    private fun buildDrawer() {
        drawerPanel.removeAllViews()
        val tabs = LinearLayout(this)
        listOf("📁", "⭐", "🕒").forEachIndexed { i, e ->
            tabs.addView(tv(e, 22f, pal.tx).apply {
                gravity = Gravity.CENTER; setPadding(0, dp(14), 0, dp(12))
                setBackgroundColor(if (i == drawerTab) (pal.ac and 0xFFFFFF) or 0x40000000 else Color.TRANSPARENT)
                setOnClickListener { drawerTab = i; buildDrawer() }
            }, LinearLayout.LayoutParams(0, W, 1f))
        }
        drawerPanel.addView(tabs)
        val col = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL }
        when (drawerTab) {
            0 -> {
                val st = StatFs(root.path)
                val tot = st.totalBytes.coerceAtLeast(1)
                val pct = ((tot - st.availableBytes) * 100 / tot).toInt()
                col.addView(drow("🏠", "Inicio", null) { drawer.closeDrawers(); showHome() })
                col.addView(drow("💾", "Almacenamiento principal", "$pct% utilizado") { goDir(root, "Almacenamiento") })
                col.addView(ProgressBar(this, null, android.R.attr.progressBarStyleHorizontal).apply {
                    max = 100; progress = pct; progressTintList = ColorStateList.valueOf(pal.ac)
                }, LinearLayout.LayoutParams(M, dp(6)).apply { setMargins(dp(16), 0, dp(16), dp(8)) })
                val tsize = trash().walkTopDown().filter { it.isFile }.sumOf { it.length() }
                col.addView(drow("🗑️", "Papelera de reciclaje", sizeStr(tsize)) { goDir(trash(), "Papelera") })
                col.addView(drow("⬇️", "Descargas", null) { goDir(File(root, "Download"), "Descargas") })
                col.addView(drow("🎵", "Música", "/Music") { goDir(File(root, "Music"), "Música") })
                sp().getStringSet("clouds", emptySet())!!.forEach { u -> col.addView(drow("☁️", cloudLabel(u), null) { openCloud(u) }) }
                col.addView(drow("➕", "Conectar nube", null) { drawer.closeDrawers(); pickTree.launch(null) })
            }
            1 -> sp().getStringSet("favs", emptySet())!!.map { File(it) }.filter { it.exists() }.forEach { f ->
                col.addView(drow(if (f.isDirectory) "📁" else icon(catOf(f.name)), f.name, f.parent) {
                    if (f.isDirectory) goDir(f, f.name) else { drawer.closeDrawers(); open(Node(file = f)) }
                })
            }
            else -> (sp().getString("recent", "") ?: "").split("\n").filter { it.isNotEmpty() }.map { File(it) }.filter { it.exists() }.forEach { f ->
                col.addView(drow(icon(catOf(f.name)), f.name, f.parent) { drawer.closeDrawers(); open(Node(file = f)) })
            }
        }
        drawerPanel.addView(ScrollView(this).apply { addView(col) }, LinearLayout.LayoutParams(M, 0, 1f))
        drawerPanel.addView(drow("⚙️", "Ajustes", null) { startActivity(Intent(this@MainActivity, SettingsActivity::class.java)) })
    }

    // ---------- menú superior ----------
    override fun onCreateOptionsMenu(m: Menu): Boolean {
        listOf("Buscar", "Ordenar", "Seleccionar todo", "Ajustes", "Acerca de Folio").forEachIndexed { i, t -> m.add(0, i, i, t) }
        return true
    }

    override fun onOptionsItemSelected(mi: MenuItem): Boolean {
        if (toggle.onOptionsItemSelected(mi)) return true
        when (mi.itemId) {
            0 -> ask("Buscar en esta carpeta", filter) { q -> filter = q; if (mode == "browse") drawList() }
            1 -> choose("Ordenar por", listOf("Nombre", "Fecha", "Tamaño")) { i -> sp().edit().putInt("sort", i).apply(); if (mode == "browse") showBrowse() }
            2 -> if (mode == "browse") { cur.forEach { sel.add(it.key) }; setBar("${sel.size} seleccionados"); rv?.adapter?.notifyDataSetChanged(); refreshBottom() }
            3 -> startActivity(Intent(this, SettingsActivity::class.java))
            4 -> about()
        }
        return true
    }
}
