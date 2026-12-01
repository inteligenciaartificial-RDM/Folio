package com.ronndu.folio

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Canvas
import android.graphics.Matrix
import android.graphics.drawable.Drawable
import android.media.ExifInterface
import android.media.MediaMetadataRetriever
import android.os.Handler
import android.os.Looper
import android.util.LruCache
import java.util.concurrent.Executors

/** Miniaturas de imágenes, carátulas de audio, fotogramas de video e iconos de APK. */
object Thumbs {
    private val cache = object : LruCache<String, Bitmap>((Runtime.getRuntime().maxMemory() / 8 / 1024).toInt()) {
        override fun sizeOf(key: String, value: Bitmap): Int = value.byteCount / 1024
    }
    private val pool = Executors.newFixedThreadPool(3)
    private val ui = Handler(Looper.getMainLooper())

    private fun key(n: Node, px: Int) = n.key + "@" + px + "@" + n.time

    fun peek(n: Node, px: Int): Bitmap? = cache.get(key(n, px))

    /** done se ejecuta en el hilo principal; recibe null si no hay miniatura. */
    fun load(c: Context, n: Node, px: Int, done: (Bitmap?) -> Unit) {
        val k = key(n, px)
        pool.execute {
            val b = try { make(c, n, px) } catch (e: Throwable) { null }
            if (b != null) cache.put(k, b)
            ui.post { done(b) }
        }
    }

    private fun make(c: Context, n: Node, px: Int): Bitmap? = when (catOf(n.name)) {
        "img" -> decode(c, n, px)
        "vid" -> frame(c, n, px)
        "aud" -> art(c, n, px)
        "app" -> apk(c, n, px)
        else -> null
    }

    /** Busca cover.jpg, folder.jpg, etc. en la carpeta de una canción. */
    fun folderCover(dir: java.io.File?): Bitmap? {
        if (dir == null) return null
        val names = setOf("cover", "folder", "front", "albumart", "albumartsmall", "album", "artwork")
        val exts = setOf("jpg", "jpeg", "png", "webp")
        val f = dir.listFiles()?.firstOrNull { it.isFile && it.extension.lowercase() in exts && it.nameWithoutExtension.lowercase() in names } ?: return null
        val o = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        BitmapFactory.decodeFile(f.path, o)
        if (o.outWidth <= 0) return null
        var s = 1
        while (o.outWidth / s > 1200 || o.outHeight / s > 1200) s *= 2
        return BitmapFactory.decodeFile(f.path, BitmapFactory.Options().apply { inSampleSize = s })
    }

    fun rotate(b: Bitmap, path: String): Bitmap {
        val deg = try {
            when (ExifInterface(path).getAttributeInt(ExifInterface.TAG_ORIENTATION, 1)) { 6 -> 90f; 3 -> 180f; 8 -> 270f; else -> 0f }
        } catch (e: Exception) { 0f }
        if (deg == 0f) return b
        val m = Matrix().apply { postRotate(deg) }
        return Bitmap.createBitmap(b, 0, 0, b.width, b.height, m, true)
    }

    private fun square(b: Bitmap, px: Int): Bitmap {
        val s = minOf(b.width, b.height)
        val sq = Bitmap.createBitmap(b, (b.width - s) / 2, (b.height - s) / 2, s, s)
        return if (s > px) Bitmap.createScaledBitmap(sq, px, px, true) else sq
    }

    private fun decode(c: Context, n: Node, px: Int): Bitmap? {
        val o = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        n.read(c)?.use { BitmapFactory.decodeStream(it, null, o) }
        if (o.outWidth <= 0) return null
        var s = 1
        while (o.outWidth / (s * 2) >= px && o.outHeight / (s * 2) >= px) s *= 2
        val o2 = BitmapFactory.Options().apply { inSampleSize = s }
        var b = n.read(c)?.use { BitmapFactory.decodeStream(it, null, o2) } ?: return null
        val f = n.file
        if (f != null) b = rotate(b, f.path)
        return square(b, px)
    }

    private fun frame(c: Context, n: Node, px: Int): Bitmap? {
        val r = MediaMetadataRetriever()
        try {
            val f = n.file
            if (f != null) r.setDataSource(f.path) else r.setDataSource(c, n.doc!!.uri)
            val b = r.getFrameAtTime(1000000, MediaMetadataRetriever.OPTION_CLOSEST_SYNC) ?: r.getFrameAtTime(-1) ?: return null
            return playOverlay(square(b, px))
        } finally {
            r.release()
        }
    }

    private fun playOverlay(b: Bitmap): Bitmap {
        val m = b.copy(Bitmap.Config.ARGB_8888, true) ?: return b
        val c = Canvas(m)
        val w = m.width.toFloat(); val cx = w / 2; val cy = m.height / 2f; val r = w * .17f
        c.drawCircle(cx, cy, r, android.graphics.Paint(android.graphics.Paint.ANTI_ALIAS_FLAG).apply { color = 0x99000000.toInt() })
        val p = android.graphics.Path().apply { moveTo(cx - r * .3f, cy - r * .5f); lineTo(cx + r * .6f, cy); lineTo(cx - r * .3f, cy + r * .5f); close() }
        c.drawPath(p, android.graphics.Paint(android.graphics.Paint.ANTI_ALIAS_FLAG).apply { color = android.graphics.Color.WHITE })
        return m
    }

    private fun art(c: Context, n: Node, px: Int): Bitmap? {
        val r = MediaMetadataRetriever()
        try {
            val f = n.file
            if (f != null) r.setDataSource(f.path) else r.setDataSource(c, n.doc!!.uri)
            val d = r.embeddedPicture
            val b = (if (d != null) BitmapFactory.decodeByteArray(d, 0, d.size) else null) ?: folderCover(n.file?.parentFile) ?: return null
            return square(b, px)
        } finally {
            r.release()
        }
    }

    private fun apk(c: Context, n: Node, px: Int): Bitmap? {
        val f = n.file ?: return null
        val pm = c.packageManager
        val ai = pm.getPackageArchiveInfo(f.path, 0)?.applicationInfo ?: return null
        ai.sourceDir = f.path; ai.publicSourceDir = f.path
        val d: Drawable = ai.loadIcon(pm)
        val bmp = Bitmap.createBitmap(px, px, Bitmap.Config.ARGB_8888)
        d.setBounds(0, 0, px, px)
        d.draw(Canvas(bmp))
        return bmp
    }
}
