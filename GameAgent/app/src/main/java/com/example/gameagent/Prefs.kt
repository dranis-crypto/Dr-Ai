package com.example.gameagent

import android.content.Context

/** Private app storage (visible only to this app). */
object Prefs {
    private fun sp(c: Context) = c.getSharedPreferences("agent", Context.MODE_PRIVATE)
    fun apiKey(c: Context) = sp(c).getString("key", "") ?: ""
    fun task(c: Context) = sp(c).getString("task", "") ?: ""
    fun model(c: Context) = sp(c).getString("model", "claude-sonnet-4-5") ?: "claude-sonnet-4-5"
    fun scenario(c: Context) = sp(c).getString("scenario", "default") ?: "default"
    fun setKeyAndTask(c: Context, key: String, task: String) =
        sp(c).edit().putString("key", key.trim()).putString("task", task.trim()).apply()
    fun blind(c: Context) = sp(c).getBoolean("blind", true)
    fun setBlind(c: Context, v: Boolean) = sp(c).edit().putBoolean("blind", v).apply()
    fun setScenario(c: Context, name: String) = sp(c).edit().putString("scenario", name).apply()
}
