package com.example.gameagent

import android.accessibilityservice.AccessibilityService
import android.accessibilityservice.GestureDescription
import android.graphics.Path
import android.view.accessibility.AccessibilityEvent
import kotlin.random.Random

class TouchAccessibilityService : AccessibilityService() {

    companion object {
        @Volatile var instance: TouchAccessibilityService? = null
        val isReady get() = instance != null
    }

    override fun onServiceConnected() { instance = this }
    override fun onUnbind(intent: android.content.Intent?): Boolean { instance = null; return super.onUnbind(intent) }
    override fun onAccessibilityEvent(event: AccessibilityEvent?) {}
    override fun onInterrupt() {}

    /** Tap at (x, y) with small random jitter in position and duration. */
    fun tap(x: Float, y: Float, jitter: Float = 4f, onDone: ((Boolean) -> Unit)? = null) {
        val jx = x + Random.nextFloat() * 2 * jitter - jitter
        val jy = y + Random.nextFloat() * 2 * jitter - jitter
        val path = Path().apply { moveTo(jx, jy) }
        dispatch(path, Random.nextLong(40, 90), onDone)
    }

    /** Swipe from (x1,y1) to (x2,y2) over durationMs. */
    fun swipe(x1: Float, y1: Float, x2: Float, y2: Float, durationMs: Long = 300, onDone: ((Boolean) -> Unit)? = null) {
        val path = Path().apply { moveTo(x1, y1); lineTo(x2, y2) }
        dispatch(path, durationMs, onDone)
    }

    private fun dispatch(path: Path, duration: Long, onDone: ((Boolean) -> Unit)?) {
        val gesture = GestureDescription.Builder()
            .addStroke(GestureDescription.StrokeDescription(path, 0, duration))
            .build()
        dispatchGesture(gesture, object : GestureResultCallback() {
            override fun onCompleted(g: GestureDescription?) { onDone?.invoke(true) }
            override fun onCancelled(g: GestureDescription?) { onDone?.invoke(false) }
        }, null)
    }
}
