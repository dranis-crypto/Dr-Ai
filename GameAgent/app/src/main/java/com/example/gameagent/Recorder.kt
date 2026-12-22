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
 * Step-by-step recording (does NOT touch your normal gameplay):
 *  1) start()        -> recording session begins, the game is fully controlled by you as usual.
 *  2) beginCapture() -> a transparent layer appears ONCE; the next touch/swipe you make on it is saved as a step
 *                       (it is NOT forwarded to the game), then the layer disappears immediately.
 *  3) you perform the real action yourself in the game, then repeat from 2.
 *  4) stop()         -> saves scenario.json (only if at least one step was added).
 */
class Recorder(private val ctx: Context, private val wm: WindowManager) {

    var active = false; private set
    var waiting = false; private set
    private var view: View? = null
    private val steps = mutableListOf<Step>()
    private var lastAt = 0L
    private lateinit var dir: File
    private lateinit var name: String
    private val PATCH = 96

    fun start(scenarioName: String) {
        name = scenarioName
        Prefs.setScenario(ctx, name)
        dir = Scenarios.dir(ctx, name).also { it.deleteRecursively(); it.mkdirs() }
        steps.clear(); lastAt = System.currentTimeMillis(); active = true; waiting = false
    }

    /** Shows the one-shot capture layer. [onAdded] is called (on the main thread) with the step count. */
    fun beginCapture(onAdded: (Int) -> Unit): Boolean {
        if (!active || waiting) return false
        if (ScreenCaptureService.latest == null) {
            Toast.makeText(ctx, ctx.getString(R.string.no_frame), Toast.LENGTH_SHORT).show(); return false
        }
        waiting = true
        val params = WindowManager.LayoutParams(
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
                MotionEvent.ACTION_UP -> {
                    addStep(x1, y1, e.rawX, e.rawY, System.currentTimeMillis() - t0, shot)
                    v.post { cancelCapture(); onAdded(steps.size) }
                }
            }
            true
        }
        view = v
        wm.addView(v, params)
        return true
    }

    fun cancelCapture() {
        view?.let { try { wm.removeView(it) } catch (e: Exception) {} }
        view = null; waiting = false
    }

    private fun addStep(x1: Float, y1: Float, x2: Float, y2: Float, dur: Long, shot: Bitmap?) {
        if (shot == null || shot.width < PATCH || shot.height < PATCH) return
        val isTap = hypot(x2 - x1, y2 - y1) < 30f
        val idx = steps.size + 1
        val left = (x1.toInt() - PATCH / 2).coerceIn(0, shot.width - PATCH)
        val top = (y1.toInt() - PATCH / 2).coerceIn(0, shot.height - PATCH)
        val patch = Bitmap.createBitmap(shot, left, top, PATCH, PATCH)
        val file = "a$idx.png"
        FileOutputStream(File(dir, file)).use { patch.compress(Bitmap.CompressFormat.PNG, 100, it) }
        val now = System.currentTimeMillis()
        steps.add(Step(
            if (isTap) "tap" else "swipe",
            x1.toInt() - (left + PATCH / 2), y1.toInt() - (top + PATCH / 2),
            (x2 - x1).toInt(), (y2 - y1).toInt(), dur.coerceAtLeast(50), now - lastAt, file,
            x1.toInt(), y1.toInt()
        ))
        lastAt = now
    }

    /** Ends the session. Returns the number of steps saved (0 = nothing saved). */
    fun stop(): Int {
        cancelCapture()
        active = false
        if (steps.isNotEmpty()) Scenarios.save(ctx, name, steps)
        return steps.size
    }
}
