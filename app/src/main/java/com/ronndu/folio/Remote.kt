package com.ronndu.folio

import android.content.Context
import com.jcraft.jsch.ChannelSftp
import com.jcraft.jsch.JSch
import com.jcraft.jsch.Session
import okhttp3.Credentials
import okhttp3.MediaType
import okhttp3.MediaType.Companion.toMediaTypeOrNull
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody
import okhttp3.RequestBody.Companion.toRequestBody
import okio.BufferedSink
import okio.source
import org.json.JSONArray
import org.json.JSONObject
import java.io.BufferedReader
import java.io.BufferedWriter
import java.io.IOException
import java.io.InputStream
import java.io.InputStreamReader
import java.io.OutputStream
import java.io.OutputStreamWriter
import java.net.InetSocketAddress
import java.net.Socket
import java.net.URLDecoder
import java.net.URLEncoder
import java.text.SimpleDateFormat
import java.util.Locale
import java.util.TimeZone
import java.util.concurrent.TimeUnit
import javax.xml.parsers.DocumentBuilderFactory

class Server(
    val id: String, var name: String, var proto: String, var host: String,
    var port: Int, var user: String, var pass: String, var path: String
) {
    fun label(): String = when (proto) { "ftp" -> "FTP"; "sftp" -> "SFTP"; else -> "WebDAV" }

    fun toJson(): JSONObject = JSONObject().put("id", id).put("name", name).put("proto", proto).put("host", host)
        .put("port", port).put("user", user).put("pass", pass).put("path", path)

    companion object {
        fun from(o: JSONObject) = Server(
            o.getString("id"), o.optString("name"), o.optString("proto", "ftp"), o.optString("host"),
            o.optInt("port", 21), o.optString("user"), o.optString("pass"), o.optString("path", "/")
        )
        fun defaultPort(proto: String) = when (proto) { "sftp" -> 22; "webdav" -> 443; else -> 21 }
    }
}

object ServerStore {
    fun load(c: Context): MutableList<Server> {
        val out = ArrayList<Server>()
        try {
            val a = JSONArray(c.sp().getString("servers", "[]"))
            for (i in 0 until a.length()) out.add(Server.from(a.getJSONObject(i)))
        } catch (e: Exception) { }
        return out
    }

    fun save(c: Context, l: List<Server>) {
        val a = JSONArray()
        l.forEach { a.put(it.toJson()) }
        c.sp().edit().putString("servers", a.toString()).apply()
    }
}

class RItem(val name: String, val isDir: Boolean, val size: Long, val time: Long)

abstract class RemoteClient {
    abstract fun list(path: String): List<RItem>
    abstract fun download(path: String, out: OutputStream)
    abstract fun upload(path: String, ins: InputStream, length: Long)
    abstract fun delete(path: String, isDir: Boolean)
    abstract fun mkdir(path: String)
    abstract fun rename(from: String, to: String)
    open fun close() {}
}

fun joinPath(a: String, b: String): String = if (a.endsWith("/")) a + b else "$a/$b"

fun parentPath(p: String): String {
    val t = p.trimEnd('/')
    val i = t.lastIndexOf('/')
    return if (i <= 0) "/" else t.substring(0, i)
}

fun makeClient(s: Server): RemoteClient = when (s.proto) {
    "sftp" -> SftpClient(s)
    "webdav" -> DavClient(s)
    else -> FtpClient(s)
}

// ======================= FTP =======================
class FtpClient(private val s: Server) : RemoteClient() {
    private var sock: Socket? = null
    private var inp: BufferedReader? = null
    private var outw: BufferedWriter? = null

    private fun reply(): Pair<Int, String> {
        var line = inp!!.readLine() ?: throw IOException("Conexión cerrada por el servidor")
        val code = line.take(3).toIntOrNull() ?: throw IOException(line)
        if (line.length > 3 && line[3] == '-') {
            while (true) {
                val l = inp!!.readLine() ?: break
                line += "\n" + l
                if (l.startsWith("$code ")) break
            }
        }
        return code to line
    }

    private fun cmd(c: String): Pair<Int, String> {
        outw!!.write(c + "\r\n")
        outw!!.flush()
        return reply()
    }

    private fun connect() {
        val cur = sock
        if (cur != null && cur.isConnected && !cur.isClosed) return
        val sk = Socket()
        sk.connect(InetSocketAddress(s.host, s.port), 15000)
        sk.soTimeout = 30000
        sock = sk
        inp = BufferedReader(InputStreamReader(sk.getInputStream(), "UTF-8"))
        outw = BufferedWriter(OutputStreamWriter(sk.getOutputStream(), "UTF-8"))
        reply()
        var r = cmd("USER " + s.user.ifEmpty { "anonymous" })
        if (r.first == 331) r = cmd("PASS " + s.pass)
        if (r.first != 230) throw IOException("Acceso rechazado: " + r.second)
        cmd("OPTS UTF8 ON")
        cmd("TYPE I")
    }

    private fun reset() {
        try { sock?.close() } catch (e: Exception) { }
        sock = null
    }

    private fun pasv(): Socket {
        val r = cmd("PASV")
        if (r.first != 227) throw IOException("El servidor no admite modo pasivo: " + r.second)
        val m = Regex("(\\d+),(\\d+),(\\d+),(\\d+),(\\d+),(\\d+)").find(r.second) ?: throw IOException("Respuesta PASV inválida")
        val g = m.groupValues.drop(1).map { it.toInt() }
        val d = Socket()
        d.connect(InetSocketAddress(s.host, g[4] * 256 + g[5]), 15000)
        d.soTimeout = 30000
        return d
    }

    private fun dataLines(command: String): List<String>? {
        val d = pasv()
        val r = cmd(command)
        if (r.first != 150 && r.first != 125) { d.close(); return null }
        val lines = d.getInputStream().bufferedReader(Charsets.UTF_8).readLines()
        d.close()
        reply()
        return lines
    }

    private fun parseMod(v: String?): Long {
        if (v == null || v.length < 14) return 0L
        return try {
            val f = SimpleDateFormat("yyyyMMddHHmmss", Locale.US)
            f.timeZone = TimeZone.getTimeZone("UTC")
            f.parse(v.substring(0, 14))?.time ?: 0L
        } catch (e: Exception) { 0L }
    }

    private fun parseMlsd(lines: List<String>): List<RItem> {
        val out = ArrayList<RItem>()
        for (l in lines) {
            val i = l.indexOf(' ')
            if (i < 0) continue
            val facts = HashMap<String, String>()
            l.substring(0, i).split(";").forEach { f ->
                if (f.contains("=")) facts[f.substringBefore('=').lowercase()] = f.substringAfter('=')
            }
            val name = l.substring(i + 1)
            val type = (facts["type"] ?: "").lowercase()
            if (type == "cdir" || type == "pdir" || name == "." || name == "..") continue
            out.add(RItem(name, type == "dir", facts["size"]?.toLongOrNull() ?: 0L, parseMod(facts["modify"])))
        }
        return out
    }

    private fun parseList(lines: List<String>): List<RItem> {
        val re = Regex("^([\\-dl])[rwxsStT\\-]{9}\\s+\\d+\\s+\\S+\\s+\\S+\\s+(\\d+)\\s+(\\w{3}\\s+\\d+\\s+[\\d:]+)\\s+(.+)$")
        val out = ArrayList<RItem>()
        for (l in lines) {
            val m = re.find(l.trim()) ?: continue
            var name = m.groupValues[4]
            if (m.groupValues[1] == "l" && name.contains(" -> ")) name = name.substringBefore(" -> ")
            if (name == "." || name == "..") continue
            out.add(RItem(name, m.groupValues[1] != "-", m.groupValues[2].toLongOrNull() ?: 0L, 0L))
        }
        return out
    }

    @Synchronized
    override fun list(path: String): List<RItem> {
        try {
            connect()
            val ml = dataLines("MLSD $path")
            if (ml != null) return parseMlsd(ml)
            val l = dataLines("LIST $path") ?: throw IOException("No se pudo listar la carpeta")
            return parseList(l)
        } catch (e: IOException) { reset(); throw e }
    }

    @Synchronized
    override fun download(path: String, out: OutputStream) {
        try {
            connect()
            val d = pasv()
            val r = cmd("RETR $path")
            if (r.first != 150 && r.first != 125) { d.close(); throw IOException(r.second) }
            d.getInputStream().use { it.copyTo(out) }
            d.close()
            reply()
        } catch (e: IOException) { reset(); throw e }
    }

    @Synchronized
    override fun upload(path: String, ins: InputStream, length: Long) {
        try {
            connect()
            val d = pasv()
            val r = cmd("STOR $path")
            if (r.first != 150 && r.first != 125) { d.close(); throw IOException(r.second) }
            d.getOutputStream().use { ins.copyTo(it) }
            d.close()
            reply()
        } catch (e: IOException) { reset(); throw e }
    }

    @Synchronized
    override fun delete(path: String, isDir: Boolean) {
        try {
            connect()
            val r = cmd((if (isDir) "RMD " else "DELE ") + path)
            if (r.first >= 400) throw IOException(r.second)
        } catch (e: IOException) { reset(); throw e }
    }

    @Synchronized
    override fun mkdir(path: String) {
        try {
            connect()
            val r = cmd("MKD $path")
            if (r.first >= 400) throw IOException(r.second)
        } catch (e: IOException) { reset(); throw e }
    }

    @Synchronized
    override fun rename(from: String, to: String) {
        try {
            connect()
            var r = cmd("RNFR $from")
            if (r.first != 350) throw IOException(r.second)
            r = cmd("RNTO $to")
            if (r.first >= 400) throw IOException(r.second)
        } catch (e: IOException) { reset(); throw e }
    }

    override fun close() {
        try { if (sock != null) cmd("QUIT") } catch (e: Exception) { }
        reset()
    }
}

// ======================= SFTP =======================
class SftpClient(private val s: Server) : RemoteClient() {
    private var session: Session? = null
    private var ch: ChannelSftp? = null

    @Synchronized
    private fun channel(): ChannelSftp {
        val c = ch
        if (c != null && c.isConnected) return c
        val se = JSch().getSession(s.user, s.host, s.port)
        se.setPassword(s.pass)
        se.setConfig("StrictHostKeyChecking", "no")
        se.connect(15000)
        val n = se.openChannel("sftp") as ChannelSftp
        n.connect(15000)
        session = se
        ch = n
        return n
    }

    @Suppress("UNCHECKED_CAST")
    override fun list(path: String): List<RItem> {
        val v = channel().ls(path) as java.util.Vector<ChannelSftp.LsEntry>
        val out = ArrayList<RItem>()
        for (e in v) {
            if (e.filename == "." || e.filename == "..") continue
            out.add(RItem(e.filename, e.attrs.isDir, e.attrs.size, e.attrs.mTime * 1000L))
        }
        return out
    }

    override fun download(path: String, out: OutputStream) { channel().get(path, out) }
    override fun upload(path: String, ins: InputStream, length: Long) { channel().put(ins, path) }
    override fun delete(path: String, isDir: Boolean) { if (isDir) channel().rmdir(path) else channel().rm(path) }
    override fun mkdir(path: String) { channel().mkdir(path) }
    override fun rename(from: String, to: String) { channel().rename(from, to) }

    override fun close() {
        try { ch?.disconnect() } catch (e: Exception) { }
        try { session?.disconnect() } catch (e: Exception) { }
        ch = null; session = null
    }
}

// ======================= WebDAV =======================
class DavClient(private val s: Server) : RemoteClient() {
    private val http = OkHttpClient.Builder()
        .connectTimeout(15, TimeUnit.SECONDS).readTimeout(60, TimeUnit.SECONDS).writeTimeout(60, TimeUnit.SECONDS)
        .followRedirects(true).build()
    private val base: String = s.host.trim().trimEnd('/').let { if (it.startsWith("http://") || it.startsWith("https://")) it else "https://$it" }
    private val auth: String? = if (s.user.isNotEmpty()) Credentials.basic(s.user, s.pass) else null

    private fun url(path: String): String =
        base + path.split("/").filter { it.isNotEmpty() }.joinToString("") { "/" + URLEncoder.encode(it, "UTF-8").replace("+", "%20") }

    private fun req(path: String): Request.Builder {
        val b = Request.Builder().url(url(path))
        if (auth != null) b.header("Authorization", auth)
        return b
    }

    private fun parseDate(v: String?): Long {
        if (v == null) return 0L
        return try { SimpleDateFormat("EEE, dd MMM yyyy HH:mm:ss zzz", Locale.US).parse(v)?.time ?: 0L } catch (e: Exception) { 0L }
    }

    override fun list(path: String): List<RItem> {
        val xml = "<?xml version=\"1.0\"?><d:propfind xmlns:d=\"DAV:\"><d:prop><d:resourcetype/><d:getcontentlength/><d:getlastmodified/></d:prop></d:propfind>"
        val body = xml.toRequestBody("application/xml".toMediaTypeOrNull())
        val call = http.newCall(req(path).method("PROPFIND", body).header("Depth", "1").build())
        return call.execute().use { resp ->
            if (resp.code != 207 && !resp.isSuccessful) throw IOException("HTTP " + resp.code)
            val stream = resp.body?.byteStream() ?: throw IOException("Respuesta vacía")
            val f = DocumentBuilderFactory.newInstance()
            f.isNamespaceAware = true
            val doc = f.newDocumentBuilder().parse(stream)
            val nodes = doc.getElementsByTagNameNS("DAV:", "response")
            val out = ArrayList<RItem>()
            for (i in 1 until nodes.length) {
                val e = nodes.item(i) as org.w3c.dom.Element
                val href = e.getElementsByTagNameNS("DAV:", "href").item(0)?.textContent ?: continue
                val dec = URLDecoder.decode(href.replace("+", "%2B"), "UTF-8")
                val name = dec.trimEnd('/').substringAfterLast('/')
                if (name.isEmpty()) continue
                val isDir = e.getElementsByTagNameNS("DAV:", "collection").length > 0
                val size = e.getElementsByTagNameNS("DAV:", "getcontentlength").item(0)?.textContent?.trim()?.toLongOrNull() ?: 0L
                val time = parseDate(e.getElementsByTagNameNS("DAV:", "getlastmodified").item(0)?.textContent)
                out.add(RItem(name, isDir, size, time))
            }
            out
        }
    }

    override fun download(path: String, out: OutputStream) {
        http.newCall(req(path).get().build()).execute().use { resp ->
            if (!resp.isSuccessful) throw IOException("HTTP " + resp.code)
            resp.body!!.byteStream().copyTo(out)
        }
    }

    override fun upload(path: String, ins: InputStream, length: Long) {
        val body = object : RequestBody() {
            override fun contentType(): MediaType? = null
            override fun contentLength(): Long = length
            override fun writeTo(sink: BufferedSink) { sink.writeAll(ins.source()) }
        }
        http.newCall(req(path).put(body).build()).execute().use { resp ->
            if (!resp.isSuccessful) throw IOException("HTTP " + resp.code)
        }
    }

    override fun delete(path: String, isDir: Boolean) {
        http.newCall(req(path).delete().build()).execute().use { resp ->
            if (!resp.isSuccessful) throw IOException("HTTP " + resp.code)
        }
    }

    override fun mkdir(path: String) {
        http.newCall(req(path).method("MKCOL", null).build()).execute().use { resp ->
            if (!resp.isSuccessful) throw IOException("HTTP " + resp.code)
        }
    }

    override fun rename(from: String, to: String) {
        http.newCall(req(from).method("MOVE", null).header("Destination", url(to)).header("Overwrite", "F").build()).execute().use { resp ->
            if (!resp.isSuccessful) throw IOException("HTTP " + resp.code)
        }
    }
}
