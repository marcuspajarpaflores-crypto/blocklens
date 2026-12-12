package com.blocklens.solver.capture

import android.annotation.SuppressLint
import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.graphics.PixelFormat
import android.hardware.display.DisplayManager
import android.hardware.display.VirtualDisplay
import android.media.Image
import android.media.ImageReader
import android.media.projection.MediaProjection
import android.media.projection.MediaProjectionManager
import android.os.Build
import android.os.Handler
import android.os.HandlerThread
import android.util.DisplayMetrics
import android.view.WindowManager

/**
 * Owns the MediaProjection and hands out screenshots on demand.
 *
 * A single VirtualDisplay mirrors the screen into an ImageReader. [grab] copies the
 * newest frame into a Bitmap. Nothing is recorded, stored or uploaded: frames are
 * read, reduced to 64 cell colours, and dropped.
 */
object ScreenCapture {

    @Volatile private var projection: MediaProjection? = null
    @Volatile private var reader: ImageReader? = null
    @Volatile private var display: VirtualDisplay? = null
    @Volatile private var width = 0
    @Volatile private var height = 0
    @Volatile private var density = 0

    private var thread: HandlerThread? = null
    private var handler: Handler? = null

    val isReady: Boolean get() = projection != null && reader != null

    /** Starts mirroring. Safe to call repeatedly. */
    @SuppressLint("WrongConstant")
    fun start(context: Context, resultCode: Int, data: Intent): Boolean {
        stop()
        val mgr = context.getSystemService(Context.MEDIA_PROJECTION_SERVICE) as MediaProjectionManager
        val proj = try {
            mgr.getMediaProjection(resultCode, data)
        } catch (t: Throwable) {
            null
        } ?: return false

        val wm = context.getSystemService(Context.WINDOW_SERVICE) as WindowManager
        val metrics = DisplayMetrics()
        @Suppress("DEPRECATION")
        wm.defaultDisplay.getRealMetrics(metrics)
        width = metrics.widthPixels
        height = metrics.heightPixels
        density = metrics.densityDpi

        val t = HandlerThread("blocklens-capture").also { it.start() }
        thread = t
        val h = Handler(t.looper)
        handler = h

        // Android 14+ requires a registered callback before the projection is used.
        try {
            proj.registerCallback(object : MediaProjection.Callback() {
                override fun onStop() {
                    stop()
                }
            }, h)
        } catch (_: Throwable) {
        }

        val r = ImageReader.newInstance(width, height, PixelFormat.RGBA_8888, 3)
        val d = proj.createVirtualDisplay(
            "blocklens",
            width,
            height,
            density,
            DisplayManager.VIRTUAL_DISPLAY_FLAG_AUTO_MIRROR,
            r.surface,
            null,
            h
        )
        projection = proj
        reader = r
        display = d
        return true
    }

    fun stop() {
        try { display?.release() } catch (_: Throwable) {}
        try { reader?.close() } catch (_: Throwable) {}
        try { projection?.stop() } catch (_: Throwable) {}
        display = null
        reader = null
        projection = null
        thread?.quitSafely()
        thread = null
        handler = null
    }

    /**
     * Copies the most recent frame into a new Bitmap, or null if no frame is ready.
     * The caller owns the bitmap and should recycle it.
     */
    fun grab(): Bitmap? {
        val r = reader ?: return null
        var image: Image? = null
        try {
            image = r.acquireLatestImage() ?: return null
            val plane = image.planes[0]
            val buffer = plane.buffer
            val pixelStride = plane.pixelStride
            val rowStride = plane.rowStride
            val rowPadding = rowStride - pixelStride * width

            val bmp = Bitmap.createBitmap(
                width + rowPadding / pixelStride,
                height,
                Bitmap.Config.ARGB_8888
            )
            bmp.copyPixelsFromBuffer(buffer)
            if (rowPadding == 0) return bmp
            val cropped = Bitmap.createBitmap(bmp, 0, 0, width, height)
            bmp.recycle()
            return cropped
        } catch (t: Throwable) {
            return null
        } finally {
            try { image?.close() } catch (_: Throwable) {}
        }
    }

    /** Screen size in pixels, or null before start. */
    fun screenSize(): Pair<Int, Int>? = if (width > 0) width to height else null
}
