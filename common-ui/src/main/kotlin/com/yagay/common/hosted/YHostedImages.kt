package com.yagay.common.hosted

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Canvas
import android.net.Uri
import android.util.LruCache
import java.io.ByteArrayOutputStream
import java.io.File
import java.io.FileOutputStream
import java.net.HttpURLConnection
import java.net.URL
import java.security.MessageDigest
import java.util.concurrent.ConcurrentHashMap

/** Lightweight asynchronous image cache shared by Compose image components. */
object YImageLoader {
    private const val DISK_QUOTA_BYTES = 128L * 1024 * 1024
    private const val DISK_MAX_AGE_MILLIS = 30L * 24 * 60 * 60 * 1000
    private val locks = ConcurrentHashMap<String, Any>()
    private val memory: LruCache<String, Bitmap> = object : LruCache<String, Bitmap>((Runtime.getRuntime().maxMemory() / 8 / 1024).toInt().coerceAtLeast(4096)) {
        override fun sizeOf(key: String, value: Bitmap): Int = (value.byteCount / 1024).coerceAtLeast(1)
    }

    @JvmStatic
    fun loadSync(context: Context, url: String, maxSize: Int = 1024): Bitmap? {
        val memKey = "$url@$maxSize"
        memory.get(memKey)?.let { return it }
        val lock = locks.getOrPut(url) { Any() }
        try {
            synchronized(lock) {
                memory.get(memKey)?.let { return it }
                val disk = diskFile(context, url)
                val bytes = if (disk.isFile && disk.length() > 0) {
                    disk.setLastModified(System.currentTimeMillis())
                    disk.readBytes()
                } else download(context, url)?.also { data ->
                    try {
                        disk.parentFile?.mkdirs()
                        FileOutputStream(disk).use { it.write(data) }
                        pruneDisk(context)
                    } catch (_: Exception) {}
                }
                val bitmap = decode(bytes, maxSize) ?: return null
                memory.put(memKey, bitmap)
                return bitmap
            }
        } finally {
            locks.remove(url, lock)
        }
    }

    @JvmStatic
    fun fetchBytes(context: Context, url: String): ByteArray? = download(context, url)

    private fun download(context: Context, raw: String): ByteArray? {
        return try {
            if (raw.startsWith("content://") || raw.startsWith("android.resource://")) {
                context.contentResolver.openInputStream(Uri.parse(raw))?.use { it.readBytes() }
            } else if (raw.startsWith("file://")) {
                val file = File(Uri.parse(raw).path ?: return null)
                if (file.isFile) file.readBytes() else null
            } else {
                val connection = (URL(raw).openConnection() as HttpURLConnection).apply {
                    connectTimeout = 15000
                    readTimeout = 20000
                    instanceFollowRedirects = true
                    setRequestProperty("User-Agent", "YCommon-ImageLoader/1.0")
                }
                try {
                    if (connection.responseCode !in 200..299) return null
                    connection.inputStream.use { input ->
                        val out = ByteArrayOutputStream()
                        val buffer = ByteArray(65536)
                        var total = 0
                        var n: Int
                        while (input.read(buffer).also { n = it } != -1) {
                            total += n
                            if (total > 24 * 1024 * 1024) return null
                            out.write(buffer, 0, n)
                        }
                        out.toByteArray()
                    }
                } finally { connection.disconnect() }
            }
        } catch (_: Exception) { null }
    }

    private fun decode(data: ByteArray?, maxSize: Int): Bitmap? {
        if (data == null || data.isEmpty()) return null
        val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        BitmapFactory.decodeByteArray(data, 0, data.size, bounds)
        var sample = 1
        while (maxSize > 0 && maxOf(bounds.outWidth, bounds.outHeight) / sample > maxSize * 2) sample *= 2
        val options = BitmapFactory.Options().apply { inSampleSize = sample }
        return BitmapFactory.decodeByteArray(data, 0, data.size, options)
    }

    private fun diskFile(context: Context, key: String): File {
        val digest = MessageDigest.getInstance("SHA-256").digest(key.toByteArray())
        val name = digest.joinToString("") { "%02x".format(it) }
        return File(File(context.cacheDir, "ycommon-images"), name)
    }

    private fun pruneDisk(context: Context) {
        val dir = File(context.cacheDir, "ycommon-images")
        val files = dir.listFiles()?.filter { it.isFile }?.sortedBy { it.lastModified() } ?: return
        val now = System.currentTimeMillis()
        var total = 0L
        files.forEach { file ->
            if (now - file.lastModified() > DISK_MAX_AGE_MILLIS) file.delete() else total += file.length()
        }
        val survivors = dir.listFiles()?.filter { it.isFile }?.sortedBy { it.lastModified() } ?: return
        for (file in survivors) {
            if (total <= DISK_QUOTA_BYTES) break
            total -= file.length()
            file.delete()
        }
    }

    @JvmStatic
    fun clearMemory() { memory.evictAll() }

    @JvmStatic
    fun clearDisk(context: Context) {
        val dir = File(context.cacheDir, "ycommon-images")
        if (dir.isDirectory) dir.listFiles()?.forEach { it.delete() }
        memory.evictAll()
    }

    @JvmStatic
    fun cachedCount(): Int = memory.snapshot().size
}

/** Application icon loader backed by PackageManager. */
object YAppIconLoader {
    @JvmStatic
    fun loadBitmap(context: Context, packageName: String, sizePx: Int = 96): Bitmap? {
        val size = sizePx.coerceIn(24, 512)
        return try {
            val drawable = context.packageManager.getApplicationIcon(packageName)
            val bitmap = Bitmap.createBitmap(size, size, Bitmap.Config.ARGB_8888)
            val canvas = Canvas(bitmap)
            drawable.setBounds(0, 0, size, size)
            drawable.draw(canvas)
            bitmap
        } catch (_: Exception) { null }
    }
}
