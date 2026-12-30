package com.yagay.common.hosted

import android.app.Dialog
import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Matrix
import android.graphics.Paint
import android.graphics.Rect
import android.graphics.RectF
import android.graphics.drawable.BitmapDrawable
import android.graphics.drawable.Drawable
import android.net.Uri
import android.os.Handler
import android.os.Looper
import android.util.LruCache
import android.view.GestureDetector
import android.view.Gravity
import android.view.MotionEvent
import android.view.ScaleGestureDetector
import android.view.View
import android.view.ViewGroup
import android.widget.FrameLayout
import android.widget.ImageView
import android.widget.LinearLayout
import java.io.ByteArrayOutputStream
import java.io.File
import java.io.FileOutputStream
import java.net.HttpURLConnection
import java.net.URL
import java.security.MessageDigest
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.Executors
import java.util.function.Consumer

/** Lightweight asynchronous image loader with memory/disk cache, placeholders and fade-in. */
object YImageLoader {
    private const val DISK_QUOTA_BYTES = 128L * 1024 * 1024
    private const val DISK_MAX_AGE_MILLIS = 30L * 24 * 60 * 60 * 1000
    private val main = Handler(Looper.getMainLooper())
    private val executor = Executors.newFixedThreadPool(3)
    private val locks = ConcurrentHashMap<String, Any>()
    private val memory: LruCache<String, Bitmap> = object : LruCache<String, Bitmap>((Runtime.getRuntime().maxMemory() / 8 / 1024).toInt().coerceAtLeast(4096)) {
        override fun sizeOf(key: String, value: Bitmap): Int = value.byteCount / 1024
    }

    @JvmStatic
    fun load(
        view: ImageView,
        url: String,
        placeholder: Drawable? = null,
        error: Drawable? = null,
        crossFade: Boolean = true,
        maxSize: Int = 1024,
        callback: Consumer<Bitmap>? = null
    ) {
        val key = url.trim()
        if (key.isEmpty()) {
            view.setTag(com.yagay.common.ui.R.id.yc_hosted_image_tag, "")
            view.setImageDrawable(placeholder)
            return
        }
        val viewSize = if (view.width > 0 || view.height > 0) maxOf(view.width, view.height).coerceIn(128, maxSize) else maxSize
        val memKey = "$key@$viewSize"
        view.setTag(com.yagay.common.ui.R.id.yc_hosted_image_tag, key)
        memory.get(memKey)?.let {
            view.setImageBitmap(it)
            callback?.accept(it)
            return
        }
        if (placeholder != null) view.setImageDrawable(placeholder) else view.setImageDrawable(null)
        val context = view.context.applicationContext
        executor.execute {
            val bitmap = loadSync(context, key, viewSize)
            main.post {
                if (view.getTag(com.yagay.common.ui.R.id.yc_hosted_image_tag) != key) return@post
                if (bitmap != null) {
                    view.setImageBitmap(bitmap)
                    if (crossFade) {
                        view.alpha = 0f
                        view.animate().alpha(1f).setDuration(180).start()
                    } else view.alpha = 1f
                    callback?.accept(bitmap)
                } else {
                    if (error != null) view.setImageDrawable(error)
                }
            }
        }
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
    fun cachedCount(): Int = memory.size()
}

/** Application icon loader backed by PackageManager and a small memory cache. */
object YAppIconLoader {
    private val main = Handler(Looper.getMainLooper())
    private val executor = Executors.newFixedThreadPool(2)
    private val cache: LruCache<String, Bitmap> = LruCache(128)

    @JvmStatic
    fun load(view: ImageView, packageName: String, sizePx: Int = 96, fallbackIcon: String = "apps") {
        val key = "$packageName@$sizePx"
        view.setTag(com.yagay.common.ui.R.id.yc_hosted_icon_tag, key)
        val cached = cache.get(key)
        if (cached != null) {
            view.setImageBitmap(cached)
            return
        }
        view.setImageDrawable(com.yagay.common.ui.CommonIcons.drawable(fallbackIcon, view.context.getColor(android.R.color.darker_gray)))
        val context = view.context.applicationContext
        executor.execute {
            val bitmap = loadBitmap(context, packageName, sizePx)
            main.post {
                if (view.getTag(com.yagay.common.ui.R.id.yc_hosted_icon_tag) != key) return@post
                if (bitmap != null) {
                    cache.put(key, bitmap)
                    view.setImageBitmap(bitmap)
                }
            }
        }
    }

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

    @JvmStatic
    fun clear() { cache.evictAll() }
}

/** Aspect-ratio aware hosted image view with rounded clipping and URL helper. */
class YHostedImageView @JvmOverloads constructor(
    context: Context,
    private val aspectWidth: Float = 0f,
    private val aspectHeight: Float = 0f
) : ImageView(context) {
    private var ratioW = aspectWidth
    private var ratioH = aspectHeight
    var cornerRadiusDp: Int = 12
        set(value) { field = value; clipToOutline = value > 0; outlineProvider = object : android.view.ViewOutlineProvider() {
            override fun getOutline(view: View, outline: android.graphics.Outline) {
                val radius = value * resources.displayMetrics.density
                outline.setRoundRect(0, 0, view.width, view.height, radius)
            }
        } }

    init {
        scaleType = ScaleType.CENTER_CROP
        clipToOutline = true
        outlineProvider = object : android.view.ViewOutlineProvider() {
            override fun getOutline(view: View, outline: android.graphics.Outline) {
                outline.setRoundRect(0, 0, view.width, view.height, cornerRadiusDp * resources.displayMetrics.density)
            }
        }
    }

    fun setAspectRatio(width: Float, height: Float) {
        ratioW = width
        ratioH = height
        requestLayout()
    }

    fun setImageUrl(url: String, placeholder: Drawable? = null, maxSize: Int = 1024) {
        YImageLoader.load(this, url, placeholder, null, true, maxSize)
    }

    override fun onMeasure(widthMeasureSpec: Int, heightMeasureSpec: Int) {
        if (ratioW > 0f && ratioH > 0f) {
            val width = MeasureSpec.getSize(widthMeasureSpec)
            val height = (width * ratioH / ratioW).toInt()
            super.onMeasure(widthMeasureSpec, MeasureSpec.makeMeasureSpec(height, MeasureSpec.EXACTLY))
        } else super.onMeasure(widthMeasureSpec, heightMeasureSpec)
    }
}

/** Pinch/double-tap zoomable image view used by the preview dialog. */
class YHostedZoomImageView(context: Context) : ImageView(context) {
    private val matrix = Matrix()
    private val scaleDetector = ScaleGestureDetector(context, object : ScaleGestureDetector.SimpleOnScaleGestureListener() {
        override fun onScale(detector: ScaleGestureDetector): Boolean {
            val factor = detector.scaleFactor.coerceIn(0.8f, 1.25f)
            matrix.postScale(factor, factor, detector.focusX, detector.focusY)
            imageMatrix = matrix
            return true
        }
    })
    private val gestureDetector = GestureDetector(context, object : GestureDetector.SimpleOnGestureListener() {
        override fun onDoubleTap(e: MotionEvent): Boolean {
            resetZoom()
            return true
        }
        override fun onScroll(e1: MotionEvent?, e2: MotionEvent, distanceX: Float, distanceY: Float): Boolean {
            matrix.postTranslate(-distanceX, -distanceY)
            imageMatrix = matrix
            return true
        }
    })

    init {
        scaleType = ScaleType.FIT_CENTER
        setBackgroundColor(Color.BLACK)
    }

    override fun onTouchEvent(event: MotionEvent): Boolean {
        scaleDetector.onTouchEvent(event)
        gestureDetector.onTouchEvent(event)
        return true
    }

    fun resetZoom() {
        matrix.reset()
        imageMatrix = matrix
    }
}

/** Full-screen image preview dialog with zoom and optional title. */
class YHostedImagePreview internal constructor(
    private val ui: YHostedUi,
    title: String,
    bitmap: Bitmap? = null,
    url: String? = null
) : Dialog(ui.theme.dialogContext()) {
    private val zoom = YHostedZoomImageView(ui.theme.context)
    private val titleView = ui.theme.label(title, 15, Color.WHITE, true)

    init {
        val root = FrameLayout(ui.theme.context).apply { setBackgroundColor(Color.BLACK) }
        root.addView(zoom, FrameLayout.LayoutParams(-1, -1))
        val top = LinearLayout(ui.theme.context).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            setPadding(ui.theme.dp(12), ui.theme.dp(8), ui.theme.dp(8), ui.theme.dp(8))
            addView(titleView, LinearLayout.LayoutParams(0, -2, 1f))
            addView(ui.theme.textAction(ui.hostedString(com.yagay.common.ui.R.string.yc_hosted_close), Color.WHITE) { dismiss() })
        }
        root.addView(top, FrameLayout.LayoutParams(-1, -2, Gravity.TOP))
        setContentView(root)
        window?.setLayout(context.resources.displayMetrics.widthPixels, context.resources.displayMetrics.heightPixels)
        if (bitmap != null) zoom.setImageBitmap(bitmap)
        if (!url.isNullOrBlank()) {
            YImageLoader.load(zoom, url, null, null, false, 2048)
        }
        zoom.setOnClickListener { dismiss() }
    }
}

/** Crop/region selector drawing a movable rectangle over a fitted bitmap. */
class YHostedCropView(context: Context) : View(context) {
    private var bitmap: Bitmap? = null
    private val imageRect = RectF()
    private val crop = RectF()
    private val dimPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = 0x99000000.toInt() }
    private val borderPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = Color.WHITE; style = Paint.Style.STROKE; strokeWidth = 3f }
    private var dragging = false
    private var startX = 0f
    private var startY = 0f
    private var startCrop = RectF()

    fun setBitmap(value: Bitmap?) {
        bitmap = value
        requestLayout()
        invalidate()
    }

    override fun onSizeChanged(w: Int, h: Int, oldw: Int, oldh: Int) {
        super.onSizeChanged(w, h, oldw, oldh)
        fitImage()
    }

    private fun fitImage() {
        val source = bitmap ?: return
        val viewRatio = width.toFloat() / height.coerceAtLeast(1)
        val imageRatio = source.width.toFloat() / source.height.coerceAtLeast(1)
        if (imageRatio > viewRatio) {
            val h = width / imageRatio
            imageRect.set(0f, (height - h) / 2f, width.toFloat(), (height + h) / 2f)
        } else {
            val w = height * imageRatio
            imageRect.set((width - w) / 2f, 0f, (width + w) / 2f, height.toFloat())
        }
        if (crop.isEmpty) crop.set(imageRect)
        crop.intersect(imageRect)
    }

    override fun onDraw(canvas: Canvas) {
        super.onDraw(canvas)
        val source = bitmap ?: return
        canvas.drawBitmap(source, null, imageRect, null)
        canvas.drawRect(0f, 0f, width.toFloat(), crop.top, dimPaint)
        canvas.drawRect(0f, crop.bottom, width.toFloat(), height.toFloat(), dimPaint)
        canvas.drawRect(0f, crop.top, crop.left, crop.bottom, dimPaint)
        canvas.drawRect(crop.right, crop.top, width.toFloat(), crop.bottom, dimPaint)
        canvas.drawRect(crop, borderPaint)
        val handle = 14f * resources.displayMetrics.density
        canvas.drawCircle(crop.right, crop.bottom, handle, borderPaint)
    }

    override fun onTouchEvent(event: MotionEvent): Boolean {
        if (bitmap == null) return false
        when (event.actionMasked) {
            MotionEvent.ACTION_DOWN -> {
                val nearCorner = kotlin.math.abs(event.x - crop.right) < 48f && kotlin.math.abs(event.y - crop.bottom) < 48f
                dragging = nearCorner
                startX = event.x; startY = event.y; startCrop.set(crop)
                return true
            }
            MotionEvent.ACTION_MOVE -> {
                if (dragging) {
                    val dx = event.x - startX
                    val dy = event.y - startY
                    val newRight = (startCrop.right + dx).coerceIn(startCrop.left + 32f, imageRect.right)
                    val newBottom = (startCrop.bottom + dy).coerceIn(startCrop.top + 32f, imageRect.bottom)
                    crop.set(startCrop.left, startCrop.top, newRight, newBottom)
                    invalidate()
                }
                return true
            }
            MotionEvent.ACTION_UP, MotionEvent.ACTION_CANCEL -> { dragging = false; return true }
        }
        return super.onTouchEvent(event)
    }

    /** Crop rectangle in source bitmap pixels. */
    fun cropRect(): Rect {
        val source = bitmap ?: return Rect()
        if (imageRect.width() <= 0f || imageRect.height() <= 0f) return Rect()
        val scaleX = source.width / imageRect.width()
        val scaleY = source.height / imageRect.height()
        return Rect(
            ((crop.left - imageRect.left) * scaleX).toInt().coerceIn(0, source.width),
            ((crop.top - imageRect.top) * scaleY).toInt().coerceIn(0, source.height),
            ((crop.right - imageRect.left) * scaleX).toInt().coerceIn(0, source.width),
            ((crop.bottom - imageRect.top) * scaleY).toInt().coerceIn(0, source.height)
        )
    }

    fun croppedBitmap(): Bitmap? {
        val source = bitmap ?: return null
        val rect = cropRect()
        if (rect.width() <= 0 || rect.height() <= 0) return null
        return Bitmap.createBitmap(source, rect.left, rect.top, rect.width(), rect.height())
    }
}
