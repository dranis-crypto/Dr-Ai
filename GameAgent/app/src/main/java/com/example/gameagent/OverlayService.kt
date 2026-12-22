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
import android.view.View
import android.view.WindowManager
import android.widget.Button
import android.widget.LinearLayout
import android.widget.TextView
import android.widget.Toast

class OverlayService : Service() {

    companion object { @Volatile var running = false }

    private lateinit var wm: WindowManager
    private lateinit var root: LinearLayout
    private lateinit var params: WindowManager.LayoutParams
    private lateinit var status: TextView
    private lateinit var recBtn: Button
    private lateinit var playBtn: Button
    private lateinit var aiBtn: Button
    private lateinit var addBtn: Button
    private lateinit var recorder: Recorder
    private lateinit var player: Player
    private lateinit var agent: Agent
    private val main = Handler(Looper.getMainLooper())

    private val RED = Color.parseColor("#D32F2F")
    private val GREEN = Color.parseColor("#2E7D32")
    private val GRAY = Color.parseColor("#455A64")
    private val PURPLE = Color.parseColor("#6A1B9A")
    private val ORANGE = Color.parseColor("#EF6C00")

    override fun onBind(i: Intent?): IBinder? = null

    private fun refreshButtons() {
        playBtn.text = getString(if (player.running) R.string.stop else R.string.play)
        playBtn.background = Ui.bg(this, if (player.running) RED else GREEN, 10)
        aiBtn.text = getString(if (agent.running) R.string.ai_stop else R.string.ai_btn)
        aiBtn.background = Ui.bg(this, if (agent.running) RED else PURPLE, 10)
    }

    override fun onCreate() {
        super.onCreate()
        running = true
        wm = getSystemService(WINDOW_SERVICE) as WindowManager
        if (!Matcher.ensureInit()) toast(getString(R.string.opencv_fail))
        recorder = Recorder(this, wm)
        player = Player(this) { msg -> main.post { status.text = msg; refreshButtons() } }
        agent = Agent(this) { msg -> main.post { status.text = msg; refreshButtons() } }

        params = WindowManager.LayoutParams(
            Ui.dp(this, 150), WindowManager.LayoutParams.WRAP_CONTENT,
            WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY,
            WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE, PixelFormat.TRANSLUCENT
        ).apply { gravity = Gravity.TOP or Gravity.START; x = 0; y = 300 }

        root = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            layoutDirection = View.LAYOUT_DIRECTION_RTL
            background = Ui.bg(this@OverlayService, Color.argb(225, 16, 24, 32), 16)
            val p = Ui.dp(this@OverlayService, 8); setPadding(p, p, p, p)
        }
        root.addView(TextView(this).apply {
            text = getString(R.string.panel_title); setTextColor(Color.WHITE); textSize = 12f
            gravity = Gravity.CENTER
        })
        status = TextView(this).apply {
            text = getString(R.string.ready); setTextColor(Color.parseColor("#B0BEC5")); textSize = 11f
            gravity = Gravity.CENTER
            setPadding(0, Ui.dp(this@OverlayService, 4), 0, Ui.dp(this@OverlayService, 6))
        }
        root.addView(status)

        fun add(b: Button) = root.addView(b, LinearLayout.LayoutParams(-1, -2).apply { topMargin = Ui.dp(this@OverlayService, 4) })
        fun btn(t: String, c: Int, f: () -> Unit) = Ui.button(this, t, c, 12f, 7, f)

        aiBtn = btn(getString(R.string.ai_btn), PURPLE) { toggleAgent() }
        recBtn = btn(getString(R.string.rec), RED) { toggleRecord() }
        playBtn = btn(getString(R.string.play), GREEN) { togglePlay() }
        addBtn = btn(getString(R.string.add_step), ORANGE) { onAddStep() }
        addBtn.visibility = View.GONE
        add(aiBtn); add(recBtn); add(addBtn); add(playBtn)
        add(btn(getString(R.string.tap_test), GRAY) {
            val svc = TouchAccessibilityService.instance
            if (svc == null) toast(getString(R.string.enable_a11y_first))
            else { val m = resources.displayMetrics; svc.tap(m.widthPixels / 2f, m.heightPixels / 2f) }
        })
        add(btn(getString(R.string.screenshot), GRAY) {
            val f = ScreenCaptureService.saveLatest(this)
            toast(if (f != null) getString(R.string.shot_saved, f.name) else getString(R.string.no_frame))
        })
        add(btn(getString(R.string.close), GRAY) { stopSelf() })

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

    private fun ready(): Boolean {
        if (!ScreenCaptureService.running || !TouchAccessibilityService.isReady) {
            toast(getString(R.string.need_capture_a11y)); return false
        }
        return true
    }

    private fun toggleAgent() {
        if (agent.running) { agent.stop(); return }
        if (player.running) { toast(getString(R.string.stop_play_first)); return }
        if (recorder.active) { toast(getString(R.string.stop_rec_first)); return }
        if (!ready()) return
        val key = Prefs.apiKey(this); val task = Prefs.task(this)
        if (key.isBlank() || task.isBlank()) { toast(getString(R.string.no_key)); return }
        agent.start(task, key, Prefs.model(this))
        refreshButtons()
    }

    private fun toggleRecord() {
        if (!recorder.active) {
            if (player.running) { toast(getString(R.string.stop_play_first)); return }
            if (agent.running) { toast(getString(R.string.stop_ai_first)); return }
            if (!ready()) return
            recorder.start("default")
            recBtn.text = getString(R.string.finish_rec); status.text = getString(R.string.rec_active)
            addBtn.visibility = View.VISIBLE
        } else {
            val n = recorder.stop()
            recBtn.text = getString(R.string.rec)
            addBtn.visibility = View.GONE; addBtn.text = getString(R.string.add_step)
            status.text = if (n == 0) getString(R.string.no_steps) else getString(R.string.saved_steps, n)
        }
    }

    private fun onAddStep() {
        if (recorder.waiting) {            // second press = cancel
            recorder.cancelCapture()
            addBtn.text = getString(R.string.add_step); status.text = getString(R.string.rec_active)
            return
        }
        val ok = recorder.beginCapture { n ->
            addBtn.text = getString(R.string.add_step)
            status.text = getString(R.string.step_added, n)
        }
        if (ok) {
            wm.removeView(root); wm.addView(root, params)   // keep the panel above the capture layer
            addBtn.text = getString(R.string.cancel); status.text = getString(R.string.add_step_hint)
        }
    }

    private fun togglePlay() {
        if (player.running) { player.stop(); return }
        if (recorder.active) { toast(getString(R.string.stop_rec_first)); return }
        if (agent.running) { toast(getString(R.string.stop_ai_first)); return }
        if (!ready()) return
        player.start(Prefs.scenario(this), loop = true, maxMinutes = 30)
        refreshButtons()
    }

    private fun toast(s: String) = Toast.makeText(this, s, Toast.LENGTH_SHORT).show()

    override fun onDestroy() {
        running = false
        player.stop(); agent.stop()
        if (recorder.active) recorder.stop()
        wm.removeView(root)
        super.onDestroy()
    }
}
