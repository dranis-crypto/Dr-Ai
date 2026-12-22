package com.example.gameagent

import android.content.Context
import org.json.JSONArray
import org.json.JSONObject
import java.io.File

/**
 * One recorded action.
 * anchor = PNG patch (around the touch point) that must be visible before acting.
 * ox/oy  = touch point relative to the patch center (patch can be clamped at screen edges).
 * dx/dy  = swipe vector (0,0 for a tap).
 * gapMs  = time since the previous action when recorded (used to size the wait timeout).
 */
data class Step(
    val type: String, val ox: Int, val oy: Int, val dx: Int, val dy: Int,
    val durationMs: Long, val gapMs: Long, val anchor: String,
    val ax: Int = -1, val ay: Int = -1   // absolute touch point when recorded
)

object Scenarios {
    fun dir(ctx: Context, name: String) = File(ctx.getExternalFilesDir(null), "scenarios/$name")

    fun save(ctx: Context, name: String, steps: List<Step>) {
        val arr = JSONArray()
        steps.forEach {
            arr.put(JSONObject().put("type", it.type).put("ox", it.ox).put("oy", it.oy)
                .put("dx", it.dx).put("dy", it.dy).put("durationMs", it.durationMs)
                .put("gapMs", it.gapMs).put("anchor", it.anchor).put("ax", it.ax).put("ay", it.ay))
        }
        File(dir(ctx, name), "scenario.json").writeText(JSONObject().put("name", name).put("steps", arr).toString(2))
    }

    fun load(ctx: Context, name: String): List<Step> {
        val f = File(dir(ctx, name), "scenario.json")
        if (!f.exists()) return emptyList()
        val arr = JSONObject(f.readText()).getJSONArray("steps")
        return (0 until arr.length()).map {
            val o = arr.getJSONObject(it)
            Step(o.getString("type"), o.getInt("ox"), o.getInt("oy"), o.getInt("dx"), o.getInt("dy"),
                o.getLong("durationMs"), o.getLong("gapMs"), o.getString("anchor"),
                o.optInt("ax", -1), o.optInt("ay", -1))
        }
    }
}
