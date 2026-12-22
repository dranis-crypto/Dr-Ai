package com.example.gameagent

import android.content.Context
import android.graphics.Bitmap
import android.graphics.PixelFormat
import android.view.MotionEvent
import android.view.View
import android.view.WindowManager
import android.widget.Toast
import java.io.File
import java.io.FileOutputStream
import kotlin.math.hypot

/**
 * Android does not let an app observe touches meant for another app. So recording is "assisted":
 * a transparent full-screen layer catches your tap/swipe, saves (patch of the screen + gesture),
 * then re-injects the same gesture into the game through the Accessibility Service.
 * Limits: single-finger tap and swipe only (no multi-touch, no hold, no joystick).
 */
class Recorder(private val ctx: Context, private val wm: WindowManager) {

    var active = false; private set
    private var view: View? = null
    private lateinit var params: WindowManager.LayoutParams
    private val steps = mutableListOf<Step>()
    private var lastAt = 0L
    private lateinit var dir: File
    private lateinit var name: String
    private val PATCH = 140

    fun start(scenarioName: String) {
        name = scenarioName
        Prefs.setScenario(ctx, name)
        dir = Scenarios.dir(ctx, name).also { it.deleteRecursively(); it.mkdirs() }
        steps.clear(); lastAt = System.currentTimeMillis(); active = true

        params = WindowManager.LayoutParams(
            WindowManager.LayoutParams.MATCH_PARENT, WindowManager.LayoutParams.MATCH_PARENT,
            WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY,
            WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE or
                WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN or
                WindowManager.LayoutParams.FLAG_LAYOUT_NO_LIMITS,
            PixelFormat.TRANSLUCENT
        )
        val v = View(ctx)
        var x1 = 0f; var y1 = 0f; var t0 = 0L; var shot: Bitmap? = null
        v.setOnTouchListener { _, e ->
            when (e.actionMasked) {
                MotionEvent.ACTION_DOWN -> { x1 = e.rawX; y1 = e.rawY; t0 = System.currentTimeMillis(); shot = ScreenCaptureService.latest }
                MotionEvent.ACTION_UP -> onGesture(x1, y1, e.rawX, e.rawY, System.currentTimeMillis() - t0, shot)
            }
            true
        }
        view = v
        wm.addView(v, params)
    }

    private fun onGesture(x1: Float, y1: Float, x2: Float, y2: Float, dur: Long, shot: Bitmap?) {
        val svc = TouchAccessibilityService.instance
        if (svc == null || shot == null) {
            Toast.makeText(ctx, ctx.getString(R.string.need_a11y_capture), Toast.LENGTH_SHORT).show(); return
        }
        val isTap = hypot(x2 - x1, y2 - y1) < 30f
        val idx = steps.size + 1

        // Save the anchor patch around the touch point (clamped inside the screenshot).
        val left = (x1.toInt() - PATCH / 2).coerceIn(0, shot.width - PATCH)
        val top = (y1.toInt() - PATCH / 2).coerceIn(0, shot.height - PATCH)
        val patch = Bitmap.createBitmap(shot, left, top, PATCH, PATCH)
        val file = "a$idx.png"
        FileOutputStream(File(dir, file)).use { patch.compress(Bitmap.CompressFormat.PNG, 100, it) }

        val now = System.currentTimeMillis()
        steps.add(Step(
            if (isTap) "tap" else "swipe",
            x1.toInt() - (left + PATCH / 2), y1.toInt() - (top + PATCH / 2),
            (x2 - x1).toInt(), (y2 - y1).toInt(), dur.coerceAtLeast(50), now - lastAt, file
        ))
        lastAt = now

        // Forward the gesture to the game: make our layer untouchable, inject, restore.
        params.flags = params.flags or WindowManager.LayoutParams.FLAG_NOT_TOUCHABLE
        view?.let { wm.updateViewLayout(it, params) }
        val done: (Boolean) -> Unit = { _: Boolean ->
            params.flags = params.flags and WindowManager.LayoutParams.FLAG_NOT_TOUCHABLE.inv()
            view?.let { wm.updateViewLayout(it, params) }
            Unit
        }
        if (isTap) svc.tap(x1, y1, jitter = 0f, onDone = done)
        else svc.swipe(x1, y1, x2, y2, dur.coerceAtLeast(100), onDone = done)
    }

    /** Stops recording and saves scenario.json. Returns the number of steps. */
    fun stop(): Int {
        view?.let { wm.removeView(it) }; view = null
        active = false
        Scenarios.save(ctx, name, steps)
        return steps.size
    }
}
