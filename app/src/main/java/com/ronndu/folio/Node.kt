package com.ronndu.folio

import android.content.Context
import android.webkit.MimeTypeMap
import androidx.documentfile.provider.DocumentFile
import java.io.File
import java.io.FileInputStream
import java.io.FileOutputStream
import java.io.InputStream
import java.io.OutputStream

fun mimeOf(name: String): String =
    MimeTypeMap.getSingleton().getMimeTypeFromExtension(name.substringAfterLast('.', "").lowercase()) ?: "application/octet-stream"

fun catOf(name: String): String = when (name.substringAfterLast('.', "").lowercase()) {
    "jpg", "jpeg", "png", "gif", "webp", "bmp", "heic" -> "img"
    "mp3", "m4a", "wav", "ogg", "flac", "aac", "opus" -> "aud"
    "mp4", "mkv", "avi", "mov", "webm", "3gp" -> "vid"
    "pdf", "doc", "docx", "txt", "xls", "xlsx", "ppt", "pptx", "csv", "md", "odt", "rtf" -> "doc"
    "apk" -> "app"
    "zip", "rar", "7z", "tar", "gz" -> "arc"
    else -> ""
}

/** Un archivo o carpeta, ya sea del dispositivo (File) o de una nube (DocumentFile). */
class Node(val file: File? = null, val doc: DocumentFile? = null) {
    val name: String get() = file?.name ?: doc?.name ?: "?"
    val isDir: Boolean get() = file?.isDirectory ?: doc?.isDirectory ?: false
    val size: Long get() = file?.length() ?: doc?.length() ?: 0L
    val time: Long get() = file?.lastModified() ?: doc?.lastModified() ?: 0L
    val key: String get() = file?.absolutePath ?: doc!!.uri.toString()

    /** null = Android no permite leer esta carpeta. */
    fun childrenOrNull(): List<Node>? =
        if (file != null) file.listFiles()?.map { Node(file = it) } else doc?.listFiles()?.map { Node(doc = it) }

    fun children(): List<Node> = childrenOrNull() ?: emptyList()

    fun has(n: String): Boolean = if (file != null) File(file, n).exists() else doc?.findFile(n) != null

    fun mkdir(n: String): Node? =
        if (file != null) File(file, n).let { it.mkdirs(); Node(file = it) }
        else doc?.createDirectory(n)?.let { Node(doc = it) }

    fun write(c: Context, n: String): OutputStream? =
        if (file != null) FileOutputStream(File(file, n))
        else doc?.createFile(mimeOf(n), n)?.let { c.contentResolver.openOutputStream(it.uri) }

    fun read(c: Context): InputStream? =
        if (file != null) FileInputStream(file) else c.contentResolver.openInputStream(doc!!.uri)

    fun delete(): Boolean = file?.deleteRecursively() ?: doc?.delete() ?: false
    fun rename(n: String): Boolean = file?.let { it.renameTo(File(it.parentFile, n)) } ?: doc?.renameTo(n) ?: false
}

object Ops {
    fun uniq(d: Node, n: String): String {
        if (!d.has(n)) return n
        val b = n.substringBeforeLast('.', n)
        val e = if (n.contains('.')) "." + n.substringAfterLast('.') else ""
        var i = 1
        while (d.has("$b ($i)$e")) i++
        return "$b ($i)$e"
    }

    fun copy(c: Context, s: Node, d: Node) {
        if (s.isDir) {
            val nd = d.mkdir(uniq(d, s.name)) ?: return
            s.children().forEach { copy(c, it, nd) }
        } else {
            val ins = s.read(c) ?: return
            val out = d.write(c, uniq(d, s.name))
            if (out == null) { ins.close(); return }
            ins.use { i -> out.use { o -> i.copyTo(o) } }
        }
    }

    fun move(c: Context, s: Node, d: Node) {
        if (s.file != null && d.file != null) {
            if (s.file.renameTo(File(d.file, uniq(d, s.name)))) return
        }
        copy(c, s, d)
        s.delete()
    }
}
