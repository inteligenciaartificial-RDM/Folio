package com.ronndu.folio

import android.content.Intent
import android.graphics.Color
import android.graphics.drawable.GradientDrawable
import android.os.Bundle
import android.os.Environment
import android.os.Handler
import android.os.Looper
import android.provider.OpenableColumns
import android.text.InputType
import android.text.TextUtils
import android.net.Uri
import android.view.Gravity
import android.view.Menu
import android.view.MenuItem
import android.view.View
import android.view.ViewGroup
import android.widget.EditText
import android.widget.FrameLayout
import android.widget.LinearLayout
import android.widget.RadioButton
import android.widget.RadioGroup
import android.widget.ScrollView
import android.widget.TextView
import androidx.activity.OnBackPressedCallback
import androidx.activity.result.contract.ActivityResultContracts
import androidx.appcompat.app.AlertDialog
import androidx.appcompat.app.AppCompatActivity
import androidx.appcompat.widget.Toolbar
import androidx.core.content.FileProvider
import java.io.File
import java.io.FileOutputStream
import java.util.UUID
import java.util.concurrent.Executors

/** Remoto: servidores FTP, SFTP y WebDAV. */
class RemoteActivity : AppCompatActivity() {
    private lateinit var pal: Pal
    private lateinit var content: FrameLayout
    private val ui = Handler(Looper.getMainLooper())
    private val pool = Executors.newSingleThreadExecutor()
    private var servers = ArrayList<Server>()
    private var cur: Server? = null
    private var client: RemoteClient? = null
    private var path = "/"
    private var items: List<RItem> = emptyList()
    private var inServer = false
    private var busy: AlertDialog? = null
    private val M = ViewGroup.LayoutParams.MATCH_PARENT
    private val W = ViewGroup.LayoutParams.WRAP_CONTENT

    private val pickUpload = registerForActivityResult(ActivityResultContracts.GetMultipleContents()) { uris -> upload(uris) }

    override fun onCreate(b: Bundle?) {
        super.onCreate(b)
        pal = T.cur(this)
        window.statusBarColor = pal.bar
        window.navigationBarColor = pal.bg
        val tb = Toolbar(this).apply { background = pal.barDrawable(); setTitleTextColor(Color.WHITE); elevation = dp(4).toFloat() }
        setSupportActionBar(tb)
        supportActionBar?.setDisplayHomeAsUpEnabled(true)
        content = FrameLayout(this)
        val root = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL; background = pal.bgDrawable()
            addView(tb, M, dp(56))
            addView(content, LinearLayout.LayoutParams(M, 0, 1f))
        }
        setContentView(root)
        onBackPressedDispatcher.addCallback(this, object : OnBackPressedCallback(true) {
            override fun handleOnBackPressed() { back() }
        })
        showServers()
    }

    override fun onSupportNavigateUp(): Boolean { back(); return true }

    override fun onDestroy() {
        super.onDestroy()
        val c = client
        if (c != null) pool.execute { try { c.close() } catch (e: Exception) { } }
    }

    private fun back() {
        if (!inServer) { finish(); return }
        val start = (cur?.path ?: "/").ifBlank { "/" }
        if (path.trimEnd('/') == start.trimEnd('/') || path == "/") showServers() else { path = parentPath(path); load() }
    }

    // ---------- helpers de UI ----------
    private fun line() = if (pal.dark) 0x1FFFFFFF else 0x1F000000

    private fun tv(t: String, size: Float, color: Int, bold: Boolean = false) = TextView(this).apply {
        text = t; textSize = size; setTextColor(color)
        if (bold) setTypeface(typeface, android.graphics.Typeface.BOLD)
    }

    private fun row(lead: View, title: String, sub: String, size: Int, go: () -> Unit, long: (() -> Unit)? = null): LinearLayout {
        val r = LinearLayout(this).apply {
            gravity = Gravity.CENTER_VERTICAL; setPadding(dp(16), dp(10), dp(16), dp(10)); setOnClickListener { go() }
        }
        if (long != null) r.setOnLongClickListener { long(); true }
        r.addView(lead, dp(size), dp(size))
        val c = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL; setPadding(dp(14), 0, 0, 0) }
        c.addView(tv(title, 16f, pal.tx).apply { maxLines = 1; ellipsize = TextUtils.TruncateAt.END })
        c.addView(tv(sub, 12f, pal.sub).apply { maxLines = 1; ellipsize = TextUtils.TruncateAt.END })
        r.addView(c, LinearLayout.LayoutParams(0, W, 1f))
        return r
    }

    private fun fab(go: () -> Unit): View = glyph("plus", Color.BLACK, pal.ac).apply {
        background = GradientDrawable().apply { shape = GradientDrawable.OVAL; setColor(pal.ac) }
        elevation = dp(8).toFloat(); setPadding(dp(16), dp(16), dp(16), dp(16)); setOnClickListener { go() }
    }

    private fun addFab(go: () -> Unit) {
        content.addView(fab(go), FrameLayout.LayoutParams(dp(58), dp(58)).apply { gravity = Gravity.END or Gravity.BOTTOM; setMargins(0, 0, dp(18), dp(18)) })
    }

    private fun gname(n: String) = catOf(n).ifEmpty { "file" }

    private fun working(msg: String) {
        busy?.dismiss()
        busy = AlertDialog.Builder(this).setMessage(msg).setCancelable(false).show()
    }

    private fun done() { busy?.dismiss(); busy = null }

    private fun fail(e: Throwable) {
        done()
        val m = e.message ?: e.javaClass.simpleName
        AlertDialog.Builder(this).setTitle("Error").setMessage(m).setPositiveButton("Cerrar", null).show()
    }

    // ---------- servidores ----------
    private fun showServers() {
        inServer = false
        val c = client
        if (c != null) pool.execute { try { c.close() } catch (e: Exception) { } }
        client = null; cur = null
        supportActionBar?.title = "Remoto"
        invalidateOptionsMenu()
        servers = ArrayList(ServerStore.load(this))
        content.removeAllViews()
        val col = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL; setPadding(0, dp(8), 0, dp(90)) }
        col.addView(tv("Conecta servidores FTP, SFTP o WebDAV (Nextcloud, Synology, Box, pCloud…). Toca + para añadir uno.", 13f, pal.sub).apply { setPadding(dp(16), dp(8), dp(16), dp(8)) })
        servers.forEach { s ->
            col.addView(row(iconTile("remote", 44, 13), s.name.ifBlank { s.host }, "${s.label()} · ${s.host}", 44,
                { openServer(s) },
                { choose(s.name.ifBlank { s.host }, listOf("Editar", "Eliminar")) { i ->
                    if (i == 0) editServer(s) else {
                        AlertDialog.Builder(this).setTitle("¿Eliminar este servidor?")
                            .setPositiveButton("Eliminar") { _, _ -> servers.remove(s); ServerStore.save(this, servers); showServers() }
                            .setNegativeButton("Cancelar", null).show()
                    }
                } }))
        }
        content.addView(ScrollView(this).apply { addView(col) }, M, M)
        addFab { editServer(null) }
    }

    private fun editServer(old: Server?) {
        val box = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL; setPadding(dp(20), dp(8), dp(20), dp(8)) }
        fun field(hint: String, value: String, type: Int = InputType.TYPE_CLASS_TEXT): EditText {
            val e = EditText(this).apply { setHint(hint); setText(value); inputType = type; setSingleLine() }
            box.addView(e)
            return e
        }
        val name = field("Nombre (opcional)", old?.name ?: "")
        val group = RadioGroup(this).apply { orientation = RadioGroup.HORIZONTAL }
        val protos = listOf("ftp" to "FTP", "sftp" to "SFTP", "webdav" to "WebDAV")
        val ids = HashMap<String, Int>()
        protos.forEach { (k, label) ->
            val rb = RadioButton(this).apply { text = label; id = View.generateViewId() }
            ids[k] = rb.id
            group.addView(rb)
        }
        box.addView(group)
        val host = field("Servidor (en WebDAV: la URL completa)", old?.host ?: "", InputType.TYPE_CLASS_TEXT or InputType.TYPE_TEXT_VARIATION_URI)
        val port = field("Puerto", (old?.port ?: 21).toString(), InputType.TYPE_CLASS_NUMBER)
        val user = field("Usuario", old?.user ?: "")
        val pass = field("Contraseña", old?.pass ?: "", InputType.TYPE_CLASS_TEXT or InputType.TYPE_TEXT_VARIATION_PASSWORD)
        val start = field("Carpeta inicial (opcional)", old?.path ?: "/")
        val cur0 = old?.proto ?: "ftp"
        group.check(ids[cur0]!!)
        var last = cur0
        group.setOnCheckedChangeListener { _, id ->
            val p = ids.entries.first { it.value == id }.key
            if (port.text.toString().toIntOrNull() == Server.defaultPort(last)) port.setText(Server.defaultPort(p).toString())
            last = p
        }
        AlertDialog.Builder(this).setTitle(if (old == null) "Añadir servidor" else "Editar servidor")
            .setView(ScrollView(this).apply { addView(box) })
            .setPositiveButton("Guardar") { _, _ ->
                val p = ids.entries.first { it.value == group.checkedRadioButtonId }.key
                val h = host.text.toString().trim()
                if (h.isEmpty()) { toast("Escribe el servidor"); return@setPositiveButton }
                val pt = port.text.toString().toIntOrNull() ?: Server.defaultPort(p)
                val s = old ?: Server(UUID.randomUUID().toString(), "", p, h, pt, "", "", "/")
                s.name = name.text.toString().trim(); s.proto = p; s.host = h; s.port = pt
                s.user = user.text.toString().trim(); s.pass = pass.text.toString(); s.path = start.text.toString().trim().ifEmpty { "/" }
                if (old == null) servers.add(s)
                ServerStore.save(this, servers)
                showServers()
            }
            .setNegativeButton("Cancelar", null).show()
    }

    private fun openServer(s: Server) {
        cur = s
        client = makeClient(s)
        inServer = true
        path = s.path.ifBlank { "/" }
        supportActionBar?.title = s.name.ifBlank { s.host }
        invalidateOptionsMenu()
        load()
    }

    // ---------- explorador remoto ----------
    private fun load() {
        val c = client ?: return
        val p = path
        content.removeAllViews()
        content.addView(tv("Conectando…", 15f, pal.sub).apply { gravity = Gravity.CENTER }, M, M)
        pool.execute {
            try {
                val l = c.list(p).sortedWith(compareByDescending<RItem> { it.isDir }.thenBy { it.name.lowercase() })
                ui.post { items = l; draw() }
            } catch (e: Throwable) {
                ui.post { drawError(e) }
            }
        }
    }

    private fun drawError(e: Throwable) {
        content.removeAllViews()
        val c = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL; gravity = Gravity.CENTER; setPadding(dp(28), 0, dp(28), 0) }
        c.addView(tv("No se pudo conectar", 18f, pal.tx, true))
        c.addView(tv(e.message ?: e.javaClass.simpleName, 14f, pal.sub).apply { gravity = Gravity.CENTER; setPadding(0, dp(10), 0, dp(18)) })
        c.addView(tv("Reintentar", 15f, Color.BLACK, true).apply {
            gravity = Gravity.CENTER; setPadding(dp(24), dp(12), dp(24), dp(12))
            background = GradientDrawable().apply { setColor(pal.ac); cornerRadius = dp(24).toFloat() }
            setOnClickListener { load() }
        })
        content.addView(c, M, M)
    }

    private fun draw() {
        content.removeAllViews()
        val col = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL; setPadding(0, 0, 0, dp(90)) }
        col.addView(tv(path, 12f, pal.sub).apply { setPadding(dp(16), dp(10), dp(16), dp(4)) })
        if (items.isEmpty()) col.addView(tv("Carpeta vacía", 15f, pal.sub).apply { gravity = Gravity.CENTER; setPadding(0, dp(60), 0, 0) })
        items.forEach { it0 ->
            val sub = if (it0.isDir) (if (it0.time > 0) dateStr(it0.time) else "Carpeta") else sizeStr(it0.size) + if (it0.time > 0) " · " + dateStr(it0.time) else ""
            col.addView(row(iconTile(if (it0.isDir) "folder" else gname(it0.name), 44, 13), it0.name, sub, 44,
                { if (it0.isDir) { path = joinPath(path, it0.name); load() } else openFile(it0) },
                { itemMenu(it0) }))
        }
        content.addView(ScrollView(this).apply { addView(col) }, M, M)
        addFab { choose("Subir o crear", listOf("Subir archivos del teléfono", "Nueva carpeta")) { i -> if (i == 0) pickUpload.launch("*/*") else newFolder() } }
    }

    private fun itemMenu(it0: RItem) {
        val opts = ArrayList<String>()
        if (!it0.isDir) { opts.add("Abrir"); opts.add("Descargar al teléfono") }
        opts.add("Renombrar"); opts.add("Eliminar")
        choose(it0.name, opts) { i ->
            when (opts[i]) {
                "Abrir" -> openFile(it0)
                "Descargar al teléfono" -> downloadFile(it0)
                "Renombrar" -> ask("Renombrar", it0.name) { n ->
                    if (n.isNotEmpty() && n != it0.name) runOp("Renombrando…") { client!!.rename(joinPath(path, it0.name), joinPath(path, n)) }
                }
                else -> AlertDialog.Builder(this).setTitle("¿Eliminar \"${it0.name}\"?")
                    .setPositiveButton("Eliminar") { _, _ -> runOp("Eliminando…") { client!!.delete(joinPath(path, it0.name), it0.isDir) } }
                    .setNegativeButton("Cancelar", null).show()
            }
        }
    }

    private fun runOp(msg: String, block: () -> Unit) {
        working(msg)
        pool.execute {
            try { block(); ui.post { done(); load() } } catch (e: Throwable) { ui.post { fail(e) } }
        }
    }

    private fun newFolder() {
        ask("Nueva carpeta", "Nueva carpeta") { n ->
            if (n.isNotEmpty()) runOp("Creando…") { client!!.mkdir(joinPath(path, n)) }
        }
    }

    private fun upload(uris: List<Uri>) {
        val c = client ?: return
        if (uris.isEmpty()) return
        val dir = path
        working("Subiendo ${uris.size} archivo(s)…")
        pool.execute {
            try {
                for (u in uris) {
                    var name = "archivo"; var size = -1L
                    contentResolver.query(u, null, null, null, null)?.use { q ->
                        if (q.moveToFirst()) {
                            val ni = q.getColumnIndex(OpenableColumns.DISPLAY_NAME)
                            val si = q.getColumnIndex(OpenableColumns.SIZE)
                            if (ni >= 0) name = q.getString(ni) ?: name
                            if (si >= 0 && !q.isNull(si)) size = q.getLong(si)
                        }
                    }
                    contentResolver.openInputStream(u)?.use { c.upload(joinPath(dir, name), it, size) }
                }
                ui.post { done(); toast("Subida completada"); load() }
            } catch (e: Throwable) { ui.post { fail(e) } }
        }
    }

    private fun downloadFile(it0: RItem) {
        val c = client ?: return
        val dir = File(Environment.getExternalStorageDirectory(), "Download/Folio").apply { mkdirs() }
        val dest = File(dir, Ops.uniq(Node(file = dir), it0.name))
        working("Descargando ${it0.name}…")
        pool.execute {
            try {
                FileOutputStream(dest).use { c.download(joinPath(path, it0.name), it) }
                ui.post { done(); toast("Guardado en Descargas/Folio/${dest.name}") }
            } catch (e: Throwable) { dest.delete(); ui.post { fail(e) } }
        }
    }

    private fun openFile(it0: RItem) {
        val c = client ?: return
        val dir = File(cacheDir, "remote").apply { mkdirs() }
        val dest = File(dir, it0.name)
        working("Descargando ${it0.name}…")
        pool.execute {
            try {
                FileOutputStream(dest).use { c.download(joinPath(path, it0.name), it) }
                ui.post { done(); openLocal(dest) }
            } catch (e: Throwable) { dest.delete(); ui.post { fail(e) } }
        }
    }

    private fun openLocal(f: File) {
        val cat = catOf(f.name)
        if (cat == "aud" || cat == "vid" || cat == "img") {
            val target = when (cat) { "img" -> ImageViewerActivity::class.java; else -> PlayerActivity::class.java }
            startActivity(Intent(this, target)
                .putExtra("uris", arrayOf(f.absolutePath)).putExtra("names", arrayOf(f.name))
                .putExtra("idx", 0).putExtra("video", cat == "vid"))
            return
        }
        val uri = FileProvider.getUriForFile(this, "$packageName.provider", f)
        val i = Intent(Intent.ACTION_VIEW).setDataAndType(uri, mimeOf(f.name)).addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
        try { startActivity(i) } catch (e: Exception) { toast("No hay ninguna app para abrir este archivo") }
    }

    // ---------- menú ----------
    override fun onCreateOptionsMenu(m: Menu): Boolean {
        m.add(0, 0, 0, "Actualizar")
        m.add(0, 1, 1, "Desconectar")
        return true
    }

    override fun onPrepareOptionsMenu(m: Menu): Boolean {
        m.findItem(0)?.isVisible = inServer
        m.findItem(1)?.isVisible = inServer
        return super.onPrepareOptionsMenu(m)
    }

    override fun onOptionsItemSelected(mi: MenuItem): Boolean {
        when (mi.itemId) {
            0 -> load()
            1 -> showServers()
            else -> return super.onOptionsItemSelected(mi)
        }
        return true
    }
}
