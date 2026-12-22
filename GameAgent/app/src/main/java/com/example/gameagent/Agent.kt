package com.example.gameagent

import android.content.Context
import android.graphics.Bitmap
import android.os.VibrationEffect
import android.os.Vibrator
import android.util.Base64
import org.json.JSONArray
import org.json.JSONObject
import java.io.ByteArrayOutputStream
import java.io.File
import java.io.FileOutputStream
import java.net.HttpURLConnection
import java.net.URL
import java.util.concurrent.CountDownLatch
import java.util.concurrent.TimeUnit
import kotlin.random.Random

/**
 * Autonomous mode: screenshot -> Claude (vision) -> one action -> execute -> repeat.
 * Every executed tap/swipe is also recorded as a Step (with an anchor patch). If the model says
 * "done", the trace is saved as scenario "auto" so it can be replayed locally by Player without the API.
 */
class Agent(private val ctx: Context, private val onStatus: (String) -> Unit) {

    @Volatile var running = false; private set
    fun stop() { running = false }

    private class ApiError(val code: Int, msg: String) : Exception(msg)
    private data class Act(val action: String, val x: Int, val y: Int, val x2: Int, val y2: Int, val reason: String)

    private val PATCH = 96
    private val SYSTEM = """You control an Android phone to complete a task inside a mobile game, using screenshots.
Each turn you get ONE screenshot and must choose exactly ONE next action by calling the tool "act".
- Coordinates are PIXELS inside the screenshot you see (its size is given in the message).
- tap: x,y. swipe: x,y -> x2,y2. wait: use for loading screens/animations/progress bars. 
- done: only when the whole task is clearly completed.
- stuck: if you cannot make progress, the screen is unexpected, another player/chat message/report/admin prompt appears, or anything asks for payment or real money. NEVER confirm purchases. Never type text.
Prefer the simplest direct action. Keep "reason" under 12 words."""

    fun start(task: String, apiKey: String, model: String, maxSteps: Int = 40) {
        if (running) return
        running = true
        Thread {
            var end: String? = null
            var ok = false
            val trace = mutableListOf<Step>()
            try {
                val dir = Scenarios.dir(ctx, "auto").also { it.deleteRecursively(); it.mkdirs() }
                val history = mutableListOf<String>()
                var lastAt = System.currentTimeMillis()
                var errors = 0
                var n = 0
                loop@ while (running && n < maxSteps) {
                    val frame = ScreenCaptureService.latest
                    if (frame == null) { Thread.sleep(500); continue }
                    onStatus(ctx.getString(R.string.agent_thinking))
                    val scale = minOf(1f, 1024f / maxOf(frame.width, frame.height))

                    val a: Act = try {
                        decide(frame, scale, task, history, apiKey, model)
                    } catch (e: Exception) {
                        val code = (e as? ApiError)?.code ?: 0
                        if (code == 401 || code == 403) { end = ctx.getString(R.string.bad_key); break@loop }
                        errors++
                        if (errors >= 3) { end = ctx.getString(R.string.net_error, e.message ?: ""); break@loop }
                        Thread.sleep(3000); continue@loop
                    }
                    errors = 0
                    if (!running) break
                    n++
                    onStatus(ctx.getString(R.string.agent_step, n, a.reason))

                    when (a.action) {
                        "done" -> { ok = true; break@loop }
                        "stuck" -> { end = ctx.getString(R.string.agent_stuck, a.reason); alert(); break@loop }
                        "wait" -> { history.add("$n. wait - ${a.reason}"); Thread.sleep(2500) }
                        "tap", "swipe" -> {
                            val svc = TouchAccessibilityService.instance
                            if (svc == null) { end = ctx.getString(R.string.enable_a11y_first); break@loop }
                            val sx = (a.x / scale).toInt().coerceIn(0, frame.width - 1)
                            val sy = (a.y / scale).toInt().coerceIn(0, frame.height - 1)
                            val ex = (a.x2 / scale).toInt().coerceIn(0, frame.width - 1)
                            val ey = (a.y2 / scale).toInt().coerceIn(0, frame.height - 1)
                            val isTap = a.action == "tap"

                            // Save anchor patch (from the screenshot the model saw) for later local replay.
                            if (frame.width >= PATCH && frame.height >= PATCH) {
                                val left = (sx - PATCH / 2).coerceIn(0, frame.width - PATCH)
                                val top = (sy - PATCH / 2).coerceIn(0, frame.height - PATCH)
                                val file = "a${trace.size + 1}.png"
                                FileOutputStream(File(dir, file)).use {
                                    Bitmap.createBitmap(frame, left, top, PATCH, PATCH).compress(Bitmap.CompressFormat.PNG, 100, it)
                                }
                                val now = System.currentTimeMillis()
                                trace.add(Step(if (isTap) "tap" else "swipe",
                                    sx - (left + PATCH / 2), sy - (top + PATCH / 2),
                                    if (isTap) 0 else ex - sx, if (isTap) 0 else ey - sy,
                                    if (isTap) 60 else 350, now - lastAt, file, sx, sy))
                                lastAt = now
                            }

                            val latch = CountDownLatch(1)
                            val cb = { _: Boolean -> latch.countDown() }
                            if (isTap) svc.tap(sx.toFloat(), sy.toFloat(), onDone = cb)
                            else svc.swipe(sx.toFloat(), sy.toFloat(), ex.toFloat(), ey.toFloat(), 350, cb)
                            latch.await(3, TimeUnit.SECONDS)
                            history.add(if (isTap) "$n. tap ($sx,$sy)(image px ${a.x},${a.y}) - ${a.reason}"
                                        else "$n. swipe (${a.x},${a.y})->(${a.x2},${a.y2}) - ${a.reason}")
                        }
                        else -> { history.add("$n. invalid action"); }
                    }
                    while (history.size > 8) history.removeAt(0)
                    Thread.sleep(Random.nextLong(1300, 2000)) // let the UI settle + a fresh frame arrive
                }
                if (!ok && end == null && running) end = ctx.getString(R.string.agent_max)
            } catch (e: Exception) {
                end = ctx.getString(R.string.net_error, e.message ?: "")
            } finally {
                running = false
                if (ok && trace.isNotEmpty()) {
                    Scenarios.save(ctx, "auto", trace)
                    Prefs.setScenario(ctx, "auto")
                    onStatus(ctx.getString(R.string.agent_done))
                } else onStatus(end ?: ctx.getString(R.string.agent_stopped))
            }
        }.start()
    }

    private fun decide(frame: Bitmap, scale: Float, task: String, history: List<String>, apiKey: String, model: String): Act {
        val sw = (frame.width * scale).toInt(); val sh = (frame.height * scale).toInt()
        val small = Bitmap.createScaledBitmap(frame, sw, sh, true)
        val bos = ByteArrayOutputStream()
        small.compress(Bitmap.CompressFormat.JPEG, 70, bos)
        if (small !== frame) small.recycle()
        val b64 = Base64.encodeToString(bos.toByteArray(), Base64.NO_WRAP)

        fun num() = JSONObject().put("type", "integer")
        val props = JSONObject()
            .put("action", JSONObject().put("type", "string").put("enum", JSONArray(listOf("tap", "swipe", "wait", "done", "stuck"))))
            .put("x", num()).put("y", num()).put("x2", num()).put("y2", num())
            .put("reason", JSONObject().put("type", "string"))
        val tool = JSONObject().put("name", "act")
            .put("description", "Perform the next single action on the phone screen.")
            .put("input_schema", JSONObject().put("type", "object").put("properties", props)
                .put("required", JSONArray(listOf("action", "reason"))))

        val text = "Screenshot size: ${sw}x${sh} pixels.\nTask: $task\n" +
            (if (history.isEmpty()) "No previous actions." else "Previous actions:\n" + history.joinToString("\n")) +
            "\nWhat is the next action?"
        val content = JSONArray()
            .put(JSONObject().put("type", "image").put("source",
                JSONObject().put("type", "base64").put("media_type", "image/jpeg").put("data", b64)))
            .put(JSONObject().put("type", "text").put("text", text))
        val body = JSONObject().put("model", model).put("max_tokens", 300).put("system", SYSTEM)
            .put("tools", JSONArray().put(tool))
            .put("tool_choice", JSONObject().put("type", "tool").put("name", "act"))
            .put("messages", JSONArray().put(JSONObject().put("role", "user").put("content", content)))

        val conn = (URL("https://api.anthropic.com/v1/messages").openConnection() as HttpURLConnection).apply {
            requestMethod = "POST"; connectTimeout = 15000; readTimeout = 40000; doOutput = true
            setRequestProperty("x-api-key", apiKey)
            setRequestProperty("anthropic-version", "2023-06-01")
            setRequestProperty("content-type", "application/json")
        }
        conn.outputStream.use { it.write(body.toString().toByteArray()) }
        val code = conn.responseCode
        val resp = (if (code in 200..299) conn.inputStream else conn.errorStream)?.bufferedReader()?.use { it.readText() } ?: ""
        if (code !in 200..299) {
            val msg = try { JSONObject(resp).getJSONObject("error").getString("message") } catch (e: Exception) { "HTTP $code" }
            throw ApiError(code, msg)
        }
        val arr = JSONObject(resp).getJSONArray("content")
        for (i in 0 until arr.length()) {
            val c = arr.getJSONObject(i)
            if (c.getString("type") == "tool_use") {
                val inp = c.getJSONObject("input")
                return Act(inp.optString("action", "stuck"), inp.optInt("x"), inp.optInt("y"),
                    inp.optInt("x2"), inp.optInt("y2"), inp.optString("reason", ""))
            }
        }
        throw ApiError(0, "no action")
    }

    private fun alert() {
        try {
            (ctx.getSystemService(Context.VIBRATOR_SERVICE) as Vibrator)
                .vibrate(VibrationEffect.createOneShot(1000, 255))
        } catch (e: Exception) {}
    }
}
