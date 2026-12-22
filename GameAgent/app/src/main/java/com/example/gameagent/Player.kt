package com.example.gameagent

import android.content.Context
import android.graphics.BitmapFactory
import android.os.VibrationEffect
import android.os.Vibrator
import java.util.concurrent.CountDownLatch
import java.util.concurrent.TimeUnit
import kotlin.random.Random

/**
 * Replays a scenario. Before every step it waits until the step's anchor patch is visible on screen
 * (this is also the verification of the previous step). If the anchor does not show up in time,
 * it stops and vibrates so you can take over.
 */
class Player(private val ctx: Context, private val onStatus: (String) -> Unit) {

    @Volatile var running = false; private set

    fun stop() { running = false }

    fun start(name: String, loop: Boolean = true, maxMinutes: Int = 30) {
        if (running) return
        val steps = Scenarios.load(ctx, name)
        if (steps.isEmpty()) { onStatus(ctx.getString(R.string.no_scenario)); return }
        if (!Matcher.ensureInit()) { onStatus(ctx.getString(R.string.opencv_fail)); return }
        val dir = Scenarios.dir(ctx, name)
        running = true

        Thread {
            var failMsg: String? = null
            try {
                val anchors = steps.map { BitmapFactory.decodeFile(java.io.File(dir, it.anchor).path) }
                val endAt = System.currentTimeMillis() + maxMinutes * 60_000L
                var round = 0
                outer@ while (running && System.currentTimeMillis() < endAt) {
                    for ((i, s) in steps.withIndex()) {
                        if (!running) break@outer
                        onStatus(ctx.getString(R.string.round_step, round + 1, i + 1, steps.size))
                        val timeout = maxOf(8000L, s.gapMs * 2 + 3000)
                        val hit = waitFor(i, anchors[i], timeout)
                        if (hit == null) { failMsg = ctx.getString(R.string.step_not_found, i + 1); break@outer }
                        Thread.sleep(Random.nextLong(150, 450))
                        if (!act(s, hit)) { failMsg = ctx.getString(R.string.gesture_failed); break@outer }
                        Thread.sleep(Random.nextLong(400, 900))
                    }
                    round++
                    if (!loop) break
                    Thread.sleep(Random.nextLong(1000, 3000))
                }
            } catch (e: Exception) {
                failMsg = ctx.getString(R.string.error_msg, e.message ?: "")
            } finally {
                running = false
                if (failMsg != null) { alert(); onStatus(failMsg) } else onStatus(ctx.getString(R.string.finished))
            }
        }.start()
    }

    private fun waitFor(i: Int, anchor: android.graphics.Bitmap, timeoutMs: Long): Matcher.Hit? {
        val end = System.currentTimeMillis() + timeoutMs
        while (running && System.currentTimeMillis() < end) {
            val frame = ScreenCaptureService.latest
            if (frame != null) Matcher.find(frame, anchor)?.let { return it }
            Thread.sleep(300)
        }
        return null
    }

    private fun act(s: Step, hit: Matcher.Hit): Boolean {
        val svc = TouchAccessibilityService.instance ?: return false
        val x = (hit.x + s.ox).toFloat(); val y = (hit.y + s.oy).toFloat()
        val latch = CountDownLatch(1)
        var ok = false
        val cb = { r: Boolean -> ok = r; latch.countDown() }
        if (s.type == "tap") svc.tap(x, y, onDone = cb)
        else {
            val j = { Random.nextInt(-6, 7).toFloat() }
            svc.swipe(x + j(), y + j(), x + s.dx + j(), y + s.dy + j(),
                (s.durationMs * Random.nextDouble(0.85, 1.2)).toLong().coerceAtLeast(100), cb)
        }
        latch.await(3, TimeUnit.SECONDS)
        return ok
    }

    private fun alert() {
        try {
            val v = ctx.getSystemService(Context.VIBRATOR_SERVICE) as Vibrator
            v.vibrate(VibrationEffect.createOneShot(1000, 255))
        } catch (e: Exception) {}
    }
}
