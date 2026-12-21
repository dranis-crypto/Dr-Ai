package com.example.gameagent

import android.app.Service
import android.content.Intent
import android.graphics.Color
import android.graphics.PixelFormat
import android.os.Handler
import android.os.IBinder
import android.os.Looper
import android.view.Gravity
import android.view.MotionEvent
import android.view.WindowManager
import android.widget.Button
import android.widget.LinearLayout
import android.widget.TextView
import android.widget.Toast

class OverlayService : Service() {

    private lateinit var wm: WindowManager
    private lateinit var root: LinearLayout
    private lateinit var params: WindowManager.LayoutParams
    private lateinit var status: TextView
    private lateinit var recBtn: Button
    private lateinit var playBtn: Button
    private lateinit var recorder: Recorder
    private lateinit var player: Player
    private val main = Handler(Looper.getMainLooper())
    private val scenario = "default"

    override fun onBind(i: Intent?): IBinder? = null

    override fun onCreate() {
        super.onCreate()
        wm = getSystemService(WINDOW_SERVICE) as WindowManager
        if (!Matcher.ensureInit()) toast("OpenCV failed to load")
        recorder = Recorder(this, wm)
        player = Player(this) { msg ->
            main.post { status.text = msg; playBtn.text = if (player.running) "Stop" else "Play" }
        }

        params = WindowManager.LayoutParams(
            WindowManager.LayoutParams.WRAP_CONTENT, WindowManager.LayoutParams.WRAP_CONTENT,
            WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY,
            WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE, PixelFormat.TRANSLUCENT
        ).apply { gravity = Gravity.TOP or Gravity.START; x = 0; y = 300 }

        root = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setBackgroundColor(Color.argb(170, 20, 20, 20))
            setPadding(8, 8, 8, 8)
        }
        status = TextView(this).apply { text = "Ready"; setTextColor(Color.WHITE); textSize = 11f }
        root.addView(status)

        fun btn(t: String, onClick: () -> Unit) = Button(this).apply {
            text = t; textSize = 11f; setOnClickListener { onClick() }
        }

        recBtn = btn("Rec") { toggleRecord() }
        playBtn = btn("Play") { togglePlay() }
        root.addView(recBtn); root.addView(playBtn)
        root.addView(btn("Tap test") {
            val svc = TouchAccessibilityService.instance
            if (svc == null) toast("Enable the Accessibility service first")
            else { val m = resources.displayMetrics; svc.tap(m.widthPixels / 2f, m.heightPixels / 2f) }
        })
        root.addView(btn("Screenshot") {
            val f = ScreenCaptureService.saveLatest(this)
            toast(if (f != null) "Saved: ${f.name}" else "No frame yet. Start capture first")
        })
        root.addView(btn("Close") { stopSelf() })

        var sx = 0; var sy = 0; var tx = 0f; var ty = 0f
        root.setOnTouchListener { _, e ->
            when (e.action) {
                MotionEvent.ACTION_DOWN -> { sx = params.x; sy = params.y; tx = e.rawX; ty = e.rawY }
                MotionEvent.ACTION_MOVE -> {
                    params.x = sx + (e.rawX - tx).toInt(); params.y = sy + (e.rawY - ty).toInt()
                    wm.updateViewLayout(root, params)
                }
            }
            true
        }
        wm.addView(root, params)
    }

    private fun toggleRecord() {
        if (!recorder.active) {
            if (player.running) { toast("Stop playback first"); return }
            if (!ScreenCaptureService.running || !TouchAccessibilityService.isReady) {
                toast("Start capture + enable Accessibility first"); return
            }
            recorder.start(scenario)
            wm.removeView(root); wm.addView(root, params)
            recBtn.text = "Stop rec"; status.text = "REC: do your task now"
        } else {
            val n = recorder.stop()
            recBtn.text = "Rec"; status.text = "Saved $n steps"
        }
    }

    private fun togglePlay() {
        if (player.running) { player.stop(); return }
        if (recorder.active) { toast("Stop recording first"); return }
        if (!ScreenCaptureService.running || !TouchAccessibilityService.isReady) {
            toast("Start capture + enable Accessibility first"); return
        }
        playBtn.text = "Stop"
        player.start(scenario, loop = true, maxMinutes = 30)
    }

    private fun toast(s: String) = Toast.makeText(this, s, Toast.LENGTH_SHORT).show()

    override fun onDestroy() {
        player.stop()
        if (recorder.active) recorder.stop()
        wm.removeView(root)
        super.onDestroy()
    }
}
