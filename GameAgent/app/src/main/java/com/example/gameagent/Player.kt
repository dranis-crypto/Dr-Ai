package com.example.gameagent

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.os.VibrationEffect
import android.os.Vibrator
import java.io.File
import java.io.FileOutputStream
import java.util.concurrent.CountDownLatch
import java.util.concurrent.TimeUnit
import kotlin.random.Random

/**
 * Replays a scenario. Before each step it looks for the step's anchor patch on screen.
 * If it is not found in time and "blind" mode is on, it taps the recorded absolute coordinates
 * (stopping after 3 blind steps in a row). On failure it saves a screenshot (fail_stepN.png) and vibrates.
 */
class Player(private val ctx: Context, private val onStatus: (String) -> Unit) {

    @Volatile var running = false; private set
    @Volatile private var bestScore = 0.0

    fun stop() { running = false }

    fun start(name: String, loop: Boolean = true, maxMinutes: Int = 30) {
        if (running) return
        val steps = Scenarios.load(ctx, name)
        if (steps.isEmpty()) { onStatus(ctx.getString(R.string.no_scenario)); return }
        if (!Matcher.ensureInit()) { onStatus(ctx.getString(R.string.opencv_fail)); return }
        val blind = Prefs.blind(ctx)
        val dir = Scenarios.dir(ctx, name)
        running = true

        Thread {
            var failMsg: String? = null
            try {
                val anchors = steps.map { BitmapFactory.decodeFile(File(dir, it.anchor).path) }
                val endAt = System.currentTimeMillis() + maxMinutes * 60_000L
                var round = 0
                var blindRun = 0
                outer@ while (running && System.currentTimeMillis() < endAt) {
                    for ((i, s) in steps.withIndex()) {
                        if (!running) break@outer
                        onStatus(ctx.getString(R.string.round_step, round + 1, i + 1, steps.size))
                        val timeout = if (blind) (s.gapMs + 3000).coerceIn(4000L, 20000L)
                                      else maxOf(8000L, s.gapMs * 2 + 3000)
                        val found = waitFor(anchors[i], timeout)
                        val hit: Matcher.Hit
                        if (found != null) {
                            blindRun = 0; hit = found
                        } else if (blind && s.ax >= 0) {
                            blindRun++
                            if (blindRun >= 3) { failMsg = ctx.getString(R.string.too_many_blind); saveFail(i); break@outer }
                            onStatus(ctx.getString(R.string.step_blind, i + 1, bestScore))
                            hit = Matcher.Hit(s.ax - s.ox, s.ay - s.oy, 0.0)
                        } else {
                            failMsg = ctx.getString(R.string.step_not_found, i + 1, bestScore)
                            saveFail(i); break@outer
                        }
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

    private fun waitFor(anchor: Bitmap, timeoutMs: Long): Matcher.Hit? {
        bestScore = 0.0
        val end = System.currentTimeMillis() + timeoutMs
        while (running && System.currentTimeMillis() < end) {
            val frame = ScreenCaptureService.latest
            if (frame != null) {
                val h = Matcher.find(frame, anchor)
                if (Matcher.lastScore > bestScore) bestScore = Matcher.lastScore
                if (h != null) return h
            }
            Thread.sleep(300)
        }
        return null
    }

    private fun saveFail(i: Int) {
        try {
            val f = ScreenCaptureService.latest ?: return
            FileOutputStream(File(ctx.getExternalFilesDir(null), "fail_step${i + 1}.png")).use {
                f.compress(Bitmap.CompressFormat.PNG, 100, it)
            }
        } catch (e: Exception) {}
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
            (ctx.getSystemService(Context.VIBRATOR_SERVICE) as Vibrator)
                .vibrate(VibrationEffect.createOneShot(1000, 255))
        } catch (e: Exception) {}
    }
}
