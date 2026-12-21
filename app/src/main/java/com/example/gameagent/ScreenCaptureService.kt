package com.example.gameagent

import android.app.*
import android.content.Context
import android.content.Intent
import android.content.res.Configuration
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
import android.os.IBinder
import android.view.WindowManager
import java.io.File
import java.io.FileOutputStream

class ScreenCaptureService : Service() {

    companion object {
        const val EXTRA_CODE = "code"
        const val EXTRA_DATA = "data"
        @Volatile var latest: Bitmap? = null
        @Volatile var running = false

        fun saveLatest(ctx: Context): File? {
            val bmp = latest ?: return null
            val f = File(ctx.getExternalFilesDir(null), "shot_${System.currentTimeMillis()}.png")
            FileOutputStream(f).use { bmp.compress(Bitmap.CompressFormat.PNG, 100, it) }
            return f
        }
    }

    private var projection: MediaProjection? = null
    private var display: VirtualDisplay? = null
    private var reader: ImageReader? = null
    private var thread: HandlerThread? = null
    private lateinit var handler: Handler
    private var held: Image? = null
    private var scheduled = false
    private var w = 0
    private var h = 0
    private var dpi = 0

    override fun onBind(i: Intent?): IBinder? = null

    private val listener = ImageReader.OnImageAvailableListener { r ->
        val img = r.acquireLatestImage() ?: return@OnImageAvailableListener
        held?.close(); held = img
        if (!scheduled) {
            scheduled = true
            handler.postDelayed({
                scheduled = false
                val i = held; held = null
                if (i != null) try { convert(i) } finally { i.close() }
            }, 400)
        }
    }

    private fun convert(img: Image) {
        val plane = img.planes[0]
        val pixelStride = plane.pixelStride
        val rowPadding = plane.rowStride - pixelStride * w
        val tmp = Bitmap.createBitmap(w + rowPadding / pixelStride, h, Bitmap.Config.ARGB_8888)
        tmp.copyPixelsFromBuffer(plane.buffer)
        latest = Bitmap.createBitmap(tmp, 0, 0, w, h)
        tmp.recycle()
    }

    private fun screenSize(): Pair<Int, Int> =
        if (Build.VERSION.SDK_INT >= 30) {
            val b = getSystemService(WindowManager::class.java).maximumWindowMetrics.bounds
            b.width() to b.height()
        } else resources.displayMetrics.let { it.widthPixels to it.heightPixels }

    private fun rebuild() {
        val (nw, nh) = screenSize()
        if (reader != null && nw == w && nh == h) return
        w = nw; h = nh
        held?.close(); held = null
        val old = reader
        val nr = ImageReader.newInstance(w, h, PixelFormat.RGBA_8888, 3)
        nr.setOnImageAvailableListener(listener, handler)
        reader = nr
        if (display == null) {
            display = projection!!.createVirtualDisplay(
                "gameagent", w, h, dpi,
                DisplayManager.VIRTUAL_DISPLAY_FLAG_AUTO_MIRROR, nr.surface, null, handler
            )
        } else {
            display!!.resize(w, h, dpi)
            display!!.surface = nr.surface
        }
        old?.close()
    }

    override fun onConfigurationChanged(newConfig: Configuration) {
        super.onConfigurationChanged(newConfig)
        if (running) handler.post { rebuild() }
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        startForegroundNotification()
        val data: Intent? = if (Build.VERSION.SDK_INT >= 33) {
            intent?.getParcelableExtra(EXTRA_DATA, Intent::class.java)
        } else {
            @Suppress("DEPRECATION")
            intent?.getParcelableExtra(EXTRA_DATA)
        }
        if (data == null) { stopSelf(); return START_NOT_STICKY }

        val code = intent?.getIntExtra(EXTRA_CODE, 0) ?: 0
        val mpm = getSystemService(MEDIA_PROJECTION_SERVICE) as MediaProjectionManager
        projection = mpm.getMediaProjection(code, data)
        thread = HandlerThread("capture").also { it.start() }
        handler = Handler(thread!!.looper)
        dpi = resources.displayMetrics.densityDpi

        projection!!.registerCallback(object : MediaProjection.Callback() {
            override fun onStop() { stopSelf() }
        }, handler)

        running = true
        handler.post { rebuild() }
        return START_NOT_STICKY
    }

    private fun startForegroundNotification() {
        val ch = "capture"
        val nm = getSystemService(NotificationManager::class.java)
        nm.createNotificationChannel(NotificationChannel(ch, "Screen capture", NotificationManager.IMPORTANCE_LOW))
        val n = Notification.Builder(this, ch)
            .setContentTitle("GameAgent")
            .setContentText("Screen capture is active")
            .setSmallIcon(android.R.drawable.ic_menu_camera)
            .build()
        if (Build.VERSION.SDK_INT >= 29) {
            startForeground(1, n, android.content.pm.ServiceInfo.FOREGROUND_SERVICE_TYPE_MEDIA_PROJECTION)
        } else {
            startForeground(1, n)
        }
    }

    override fun onDestroy() {
        running = false
        try { held?.close() } catch (_: Exception) {}
        display?.release(); reader?.close(); projection?.stop(); thread?.quitSafely()
        latest = null
        super.onDestroy()
    }
}
