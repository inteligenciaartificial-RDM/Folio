package com.ronndu.folio

import android.os.Environment
import java.io.BufferedInputStream
import java.io.BufferedOutputStream
import java.io.File
import java.io.FileInputStream
import java.io.FileOutputStream
import java.io.InputStream
import java.io.OutputStream
import java.net.Inet4Address
import java.net.NetworkInterface
import java.net.ServerSocket
import java.net.Socket
import java.net.URLDecoder
import java.net.URLEncoder
import java.security.SecureRandom
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.UUID
import java.util.concurrent.Executors
import java.util.zip.ZipEntry
import java.util.zip.ZipOutputStream

object PcServer {
    var server: WebServer? = null
    var pin: String = ""
    var port: Int = 8080

    /** Devuelve null si arrancó bien, o el mensaje de error. */
    fun start(): String? {
        if (server != null) return null
        val root = Environment.getExternalStorageDirectory()
        pin = String.format("%04d", SecureRandom().nextInt(10000))
        for (p in 8080..8090) {
            try {
                val s = WebServer(root, p, pin)
                s.start()
                server = s
                port = p
                return null
            } catch (e: Exception) { }
        }
        return "No se pudo abrir ningún puerto (8080-8090)"
    }

    fun stop() {
        server?.stop()
        server = null
    }

    fun ips(): List<String> {
        val out = ArrayList<String>()
        try {
            for (ni in NetworkInterface.getNetworkInterfaces()) {
                if (!ni.isUp || ni.isLoopback) continue
                for (a in ni.inetAddresses) {
                    if (a is Inet4Address && a.isSiteLocalAddress) out.add(a.hostAddress ?: continue)
                }
            }
        } catch (e: Exception) { }
        return out
    }
}

class WebServer(private val root: File, val port: Int, private val pin: String) {
    private var ss: ServerSocket? = null
    private val pool = Executors.newCachedThreadPool()
    private val token = UUID.randomUUID().toString().replace("-", "")
    private var fails = 0
    private var lockUntil = 0L
    private val html = "text/html; charset=utf-8"

    fun start() {
        val s = ServerSocket(port)
        ss = s
        Thread {
            while (!s.isClosed) {
                try {
                    val c = s.accept()
                    pool.execute { handle(c) }
                } catch (e: Exception) { break }
            }
        }.start()
    }

    fun stop() {
        try { ss?.close() } catch (e: Exception) { }
        pool.shutdownNow()
    }

    // ---------- utilidades ----------
    private fun esc(s: String) = s.replace("&", "&amp;").replace("<", "&lt;").replace(">", "&gt;").replace("\"", "&quot;")
    private fun enc(s: String) = URLEncoder.encode(s, "UTF-8").replace("+", "%20")

    private fun readLine(i: InputStream): String? {
        val sb = StringBuilder()
        while (true) {
            val b = i.read()
            if (b < 0) return if (sb.isEmpty()) null else sb.toString()
            if (b == '\n'.code) break
            if (b != '\r'.code) sb.append(b.toChar())
            if (sb.length > 8192) break
        }
        return sb.toString()
    }

    private fun parseQuery(s: String): Map<String, String> {
        val m = HashMap<String, String>()
        if (s.isEmpty()) return m
        for (part in s.split("&")) {
            val i = part.indexOf('=')
            val k = if (i >= 0) part.substring(0, i) else part
            val v = if (i >= 0) part.substring(i + 1) else ""
            try { m[URLDecoder.decode(k, "UTF-8")] = URLDecoder.decode(v, "UTF-8") } catch (e: Exception) { }
        }
        return m
    }

    private fun resolve(rel: String?): File? {
        val f = File(root, (rel ?: "").trimStart('/')).canonicalFile
        val cr = root.canonicalFile
        return if (f.path == cr.path || f.path.startsWith(cr.path + File.separator)) f else null
    }

    private fun relOf(f: File): String = f.canonicalPath.removePrefix(root.canonicalPath).trimStart('/')

    private fun send(out: OutputStream, code: Int, status: String, type: String, body: ByteArray, extra: String = "") {
        out.write(("HTTP/1.1 $code $status\r\nContent-Type: $type\r\nContent-Length: ${body.size}\r\nConnection: close\r\n$extra\r\n").toByteArray())
        out.write(body)
    }

    private fun copyN(i: InputStream, o: OutputStream, n: Long) {
        val buf = ByteArray(64 * 1024)
        var left = n
        while (left > 0) {
            val r = i.read(buf, 0, minOf(buf.size.toLong(), left).toInt())
            if (r < 0) break
            o.write(buf, 0, r)
            left -= r
        }
    }

    // ---------- conexión ----------
    private fun handle(c: Socket) {
        try {
            c.soTimeout = 60000
            val ins = BufferedInputStream(c.getInputStream())
            val out = BufferedOutputStream(c.getOutputStream())
            val first = readLine(ins) ?: return
            val parts = first.split(" ")
            if (parts.size < 2) return
            val headers = HashMap<String, String>()
            while (true) {
                val l = readLine(ins) ?: break
                if (l.isEmpty()) break
                val i = l.indexOf(':')
                if (i > 0) headers[l.substring(0, i).trim().lowercase()] = l.substring(i + 1).trim()
            }
            val target = parts[1]
            val q = target.indexOf('?')
            val path = if (q >= 0) target.substring(0, q) else target
            route(parts[0], path, parseQuery(if (q >= 0) target.substring(q + 1) else ""), headers, ins, out)
            out.flush()
        } catch (e: Exception) {
        } finally {
            try { c.close() } catch (e: Exception) { }
        }
    }

    private fun route(method: String, path: String, q: Map<String, String>, h: Map<String, String>, ins: InputStream, out: OutputStream) {
        if (path == "/login" && method == "POST") {
            val len = (h["content-length"]?.toIntOrNull() ?: 0).coerceIn(0, 1024)
            val buf = ByteArray(len)
            var off = 0
            while (off < len) { val r = ins.read(buf, off, len - off); if (r < 0) break; off += r }
            val form = parseQuery(String(buf, 0, off))
            val now = System.currentTimeMillis()
            if (now < lockUntil) { send(out, 429, "Too Many Requests", html, page("Bloqueado", "<p>Demasiados intentos. Espera un minuto.</p>")); return }
            if (form["pin"] == pin) {
                fails = 0
                send(out, 303, "See Other", "text/plain", ByteArray(0), "Location: /\r\nSet-Cookie: folio=$token; Path=/; HttpOnly\r\n")
                return
            }
            fails++
            if (fails >= 5) { lockUntil = now + 60000; fails = 0 }
            send(out, 200, "OK", html, loginPage("PIN incorrecto"))
            return
        }
        val authed = (h["cookie"] ?: "").split(";").any { it.trim() == "folio=$token" }
        if (!authed) { send(out, 200, "OK", html, loginPage(null)); return }

        val rel = q["p"] ?: ""
        val f = resolve(rel)
        if (f == null) { send(out, 403, "Forbidden", html, page("Prohibido", "<p>Ruta no permitida.</p>")); return }
        when (path) {
            "/" -> {
                if (!f.isDirectory) { send(out, 404, "Not Found", html, page("No encontrado", "<p>No existe.</p>")); return }
                send(out, 200, "OK", html, listing(f))
            }
            "/dl" -> {
                if (!f.isFile) { send(out, 404, "Not Found", html, page("No encontrado", "<p>No existe.</p>")); return }
                sendFile(out, f, h, q["inline"] == "1")
            }
            "/zip" -> {
                if (!f.isDirectory) { send(out, 404, "Not Found", html, page("No encontrado", "<p>No existe.</p>")); return }
                val name = (if (f.path == root.canonicalPath) "Almacenamiento" else f.name) + ".zip"
                out.write(("HTTP/1.1 200 OK\r\nContent-Type: application/zip\r\nContent-Disposition: attachment; filename*=UTF-8''" + enc(name) + "\r\nConnection: close\r\n\r\n").toByteArray())
                val z = ZipOutputStream(out)
                zipRec(z, f, "")
                z.finish()
            }
            "/up" -> {
                if (method != "PUT" || !f.isDirectory) { send(out, 400, "Bad Request", "text/plain", "error".toByteArray()); return }
                val n = File(q["n"] ?: "").name
                if (n.isEmpty()) { send(out, 400, "Bad Request", "text/plain", "nombre".toByteArray()); return }
                val len = h["content-length"]?.toLongOrNull() ?: 0L
                FileOutputStream(File(f, n)).use { copyN(ins, it, len) }
                send(out, 200, "OK", "text/plain", "ok".toByteArray())
            }
            "/mk" -> {
                val n = File(q["n"] ?: "").name
                if (method != "POST" || n.isEmpty() || !f.isDirectory) { send(out, 400, "Bad Request", "text/plain", "error".toByteArray()); return }
                File(f, n).mkdirs()
                send(out, 200, "OK", "text/plain", "ok".toByteArray())
            }
            "/rm" -> {
                if (method != "POST" || f.path == root.canonicalPath) { send(out, 400, "Bad Request", "text/plain", "error".toByteArray()); return }
                f.deleteRecursively()
                send(out, 200, "OK", "text/plain", "ok".toByteArray())
            }
            "/rn" -> {
                val n = File(q["n"] ?: "").name
                val par = f.parentFile
                if (method != "POST" || n.isEmpty() || par == null || f.path == root.canonicalPath || File(par, n).exists()) {
                    send(out, 400, "Bad Request", "text/plain", "error".toByteArray()); return
                }
                f.renameTo(File(par, n))
                send(out, 200, "OK", "text/plain", "ok".toByteArray())
            }
            else -> send(out, 404, "Not Found", html, page("No encontrado", "<p>No existe.</p>"))
        }
    }

    private fun zipRec(z: ZipOutputStream, f: File, prefix: String) {
        val name = if (prefix.isEmpty()) f.name else prefix + "/" + f.name
        if (f.isDirectory) {
            val kids = f.listFiles() ?: return
            if (kids.isEmpty()) { z.putNextEntry(ZipEntry("$name/")); z.closeEntry() }
            kids.forEach { zipRec(z, it, name) }
        } else {
            z.putNextEntry(ZipEntry(name))
            FileInputStream(f).use { it.copyTo(z) }
            z.closeEntry()
        }
    }

    private fun sendFile(out: OutputStream, f: File, h: Map<String, String>, inline: Boolean) {
        val len = f.length()
        var start = 0L
        var end = len - 1
        var partial = false
        val rg = h["range"]
        if (rg != null && rg.startsWith("bytes=")) {
            val ps = rg.substring(6).split("-")
            val s = ps[0].toLongOrNull()
            val e = ps.getOrNull(1)?.toLongOrNull()
            if (s != null) { start = s; end = e ?: (len - 1) } else if (e != null) { start = (len - e).coerceAtLeast(0); end = len - 1 }
            if (start in 0..end && end < len) partial = true else { start = 0; end = len - 1 }
        }
        val n = end - start + 1
        val sb = StringBuilder()
        sb.append(if (partial) "HTTP/1.1 206 Partial Content\r\n" else "HTTP/1.1 200 OK\r\n")
        sb.append("Content-Type: ").append(mimeOf(f.name)).append("\r\n")
        sb.append("Content-Length: ").append(n).append("\r\n")
        sb.append("Accept-Ranges: bytes\r\n")
        if (partial) sb.append("Content-Range: bytes $start-$end/$len\r\n")
        sb.append("Content-Disposition: ").append(if (inline) "inline" else "attachment").append("; filename*=UTF-8''").append(enc(f.name)).append("\r\n")
        sb.append("Connection: close\r\n\r\n")
        out.write(sb.toString().toByteArray())
        FileInputStream(f).use { fi ->
            var skip = start
            while (skip > 0) { val k = fi.skip(skip); if (k <= 0) break; skip -= k }
            copyN(fi, out, n)
        }
    }

    // ---------- páginas ----------
    private fun page(title: String, body: String): ByteArray = ("""<!doctype html><html lang="es"><head><meta charset="utf-8"><meta name="viewport" content="width=device-width,initial-scale=1"><title>$title</title><style>
body{margin:0;font:15px system-ui,sans-serif;background:#12121a;color:#eee}
header{background:linear-gradient(90deg,#6a11cb,#2575fc);padding:16px 20px;font-size:20px;font-weight:600}
main{max-width:980px;margin:0 auto;padding:16px}
a{color:#8ab4ff;text-decoration:none}
table{width:100%;border-collapse:collapse;background:#1b1b27;border-radius:12px;overflow:hidden}
td{padding:10px 12px;border-bottom:1px solid #2a2a3a}
.sz,.dt{color:#9aa;white-space:nowrap}
button,input[type=submit]{background:#2575fc;color:#fff;border:0;border-radius:8px;padding:8px 14px;font-size:14px;cursor:pointer}
.crumbs{margin:6px 0 14px}
.act span{margin-left:12px;cursor:pointer;color:#8ab4ff}
input[type=text],input[type=password],input[type=file]{padding:10px;border-radius:8px;border:1px solid #333;background:#1b1b27;color:#eee}
</style></head><body><header>Folio &middot; Acceso desde PC</header><main>$body</main></body></html>""").toByteArray()

    private fun loginPage(msg: String?): ByteArray = page("Acceso",
        "<h2>Introduce el PIN que aparece en tu teléfono</h2>" + (if (msg != null) "<p style='color:#ff8a80'>$msg</p>" else "") +
            "<form method=post action=/login><input type=password name=pin maxlength=8 autofocus> <input type=submit value=Entrar></form>")

    private val script = """<script>
function P(){return document.getElementById('cur').dataset.p}
function up(){var fs=document.getElementById('f').files;if(!fs.length)return;var i=0;var st=document.getElementById('st');
function next(){if(i>=fs.length){location.reload();return}var f=fs[i];var x=new XMLHttpRequest();
x.open('PUT','/up?p='+encodeURIComponent(P())+'&n='+encodeURIComponent(f.name));
x.upload.onprogress=function(e){if(e.lengthComputable)st.textContent=f.name+' '+Math.round(e.loaded*100/e.total)+'%'};
x.onload=function(){i++;next()};x.onerror=function(){st.textContent='Error al subir'};x.send(f)}next()}
function mk(){var n=prompt('Nombre de la carpeta');if(!n)return;fetch('/mk?p='+encodeURIComponent(P())+'&n='+encodeURIComponent(n),{method:'POST'}).then(function(){location.reload()})}
function rm(el){if(!confirm('Eliminar '+el.dataset.n+'?'))return;fetch('/rm?p='+encodeURIComponent(el.dataset.p),{method:'POST'}).then(function(){location.reload()})}
function rn(el){var n=prompt('Nuevo nombre',el.dataset.n);if(!n)return;fetch('/rn?p='+encodeURIComponent(el.dataset.p)+'&n='+encodeURIComponent(n),{method:'POST'}).then(function(){location.reload()})}
</script>"""

    private fun listing(dir: File): ByteArray {
        val rel = relOf(dir)
        val sb = StringBuilder()
        sb.append("<div id=cur data-p=\"").append(esc(rel)).append("\"></div><div class=crumbs><a href=\"/\">Inicio</a>")
        var acc = ""
        rel.split("/").filter { it.isNotEmpty() }.forEach { seg ->
            acc = if (acc.isEmpty()) seg else "$acc/$seg"
            sb.append(" / <a href=\"/?p=").append(enc(acc)).append("\">").append(esc(seg)).append("</a>")
        }
        sb.append("</div><p><input type=file id=f multiple> <button onclick=\"up()\">Subir aquí</button> <button onclick=\"mk()\">Nueva carpeta</button> ")
        sb.append("<a href=\"/zip?p=").append(enc(rel)).append("\">Descargar carpeta (ZIP)</a> <span id=st></span></p><table>")
        val kids = (dir.listFiles() ?: emptyArray()).filter { !it.name.startsWith(".") }
            .sortedWith(compareByDescending<File> { it.isDirectory }.thenBy { it.name.lowercase() })
        val df = SimpleDateFormat("dd/MM/yyyy HH:mm", Locale.getDefault())
        for (k in kids) {
            val kr = relOf(k)
            sb.append("<tr><td>")
            if (k.isDirectory) sb.append("&#128193; <a href=\"/?p=").append(enc(kr)).append("\">").append(esc(k.name)).append("</a>")
            else sb.append("&#128196; <a href=\"/dl?inline=1&p=").append(enc(kr)).append("\">").append(esc(k.name)).append("</a>")
            sb.append("</td><td class=sz>").append(if (k.isDirectory) "" else humanSize(k.length())).append("</td><td class=dt>")
            sb.append(df.format(Date(k.lastModified()))).append("</td><td class=act>")
            if (k.isFile) sb.append("<a href=\"/dl?p=").append(enc(kr)).append("\">Descargar</a>")
            sb.append("<span data-p=\"").append(esc(kr)).append("\" data-n=\"").append(esc(k.name)).append("\" onclick=\"rn(this)\">Renombrar</span>")
            sb.append("<span data-p=\"").append(esc(kr)).append("\" data-n=\"").append(esc(k.name)).append("\" onclick=\"rm(this)\">Eliminar</span>")
            sb.append("</td></tr>")
        }
        if (kids.isEmpty()) sb.append("<tr><td>Carpeta vacía</td></tr>")
        sb.append("</table>").append(script)
        return page(if (rel.isEmpty()) "Inicio" else esc(rel), sb.toString())
    }

    private fun humanSize(n: Long): String = when {
        n < 1024 -> "$n B"
        n < 1048576 -> String.format(Locale.US, "%.1f kB", n / 1024.0)
        n < 1073741824 -> String.format(Locale.US, "%.1f MB", n / 1048576.0)
        else -> String.format(Locale.US, "%.2f GB", n / 1073741824.0)
    }
}
