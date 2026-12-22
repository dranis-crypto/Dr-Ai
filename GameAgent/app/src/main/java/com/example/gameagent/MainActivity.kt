package com.example.gameagent

import android.app.Activity
import android.content.Intent
import android.graphics.Color
import android.graphics.Typeface
import android.media.projection.MediaProjectionManager
import android.net.Uri
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.provider.Settings
import android.text.InputType
import android.view.Gravity
import android.view.View
import android.widget.*

class MainActivity : Activity() {

    private val REQ_CAPTURE = 100
    private val main = Handler(Looper.getMainLooper())
    private lateinit var stOverlay: TextView
    private lateinit var stA11y: TextView
    private lateinit var stCapture: TextView
    private lateinit var stPanel: TextView
    private lateinit var btnCapture: Button
    private lateinit var btnPanel: Button

    private val PRIMARY = Color.parseColor("#3F51B5")
    private val GREEN = Color.parseColor("#2E7D32")
    private val RED = Color.parseColor("#C62828")
    private val ORANGE = Color.parseColor("#EF6C00")

    override fun onCreate(b: Bundle?) {
        super.onCreate(b)
        requestPermissions(arrayOf(android.Manifest.permission.POST_NOTIFICATIONS), 1)

        val col = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            val p = Ui.dp(this@MainActivity, 18)
            setPadding(p, Ui.dp(this@MainActivity, 40), p, p)
        }
        col.addView(TextView(this).apply {
            text = getString(R.string.main_title); textSize = 28f
            setTypeface(null, Typeface.BOLD); setTextColor(Color.parseColor("#1A1C2C"))
        })
        col.addView(TextView(this).apply {
            text = getString(R.string.main_sub); textSize = 14f
            setTextColor(Color.parseColor("#666B7A"))
            setPadding(0, Ui.dp(this@MainActivity, 4), 0, Ui.dp(this@MainActivity, 16))
        })

        stOverlay = card(col, 1, R.string.step1_title, R.string.step1_desc, R.string.btn_allow, PRIMARY) {
            startActivity(Intent(Settings.ACTION_MANAGE_OVERLAY_PERMISSION, Uri.parse("package:$packageName")))
        }.first
        stA11y = card(col, 2, R.string.step2_title, R.string.step2_desc, R.string.btn_open_settings, PRIMARY) {
            startActivity(Intent(Settings.ACTION_ACCESSIBILITY_SETTINGS))
        }.first
        card(col, 3, R.string.step3_title, R.string.step3_desc, R.string.btn_start_capture, PRIMARY) {
            if (ScreenCaptureService.running) {
                stopService(Intent(this, ScreenCaptureService::class.java)); refreshSoon()
            } else {
                val mpm = getSystemService(MEDIA_PROJECTION_SERVICE) as MediaProjectionManager
                startActivityForResult(mpm.createScreenCaptureIntent(), REQ_CAPTURE)
            }
        }.also { stCapture = it.first; btnCapture = it.second }
        card(col, 4, R.string.step4_title, R.string.step4_desc, R.string.btn_show_panel, PRIMARY) {
            if (OverlayService.running) stopService(Intent(this, OverlayService::class.java))
            else if (Settings.canDrawOverlays(this)) startService(Intent(this, OverlayService::class.java))
            refreshSoon()
        }.also { stPanel = it.first; btnPanel = it.second }

        // Playback settings card
        val setCard = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            background = Ui.bg(this@MainActivity, Color.WHITE, 16)
            val p = Ui.dp(this@MainActivity, 16); setPadding(p, p, p, p)
            elevation = Ui.dp(this@MainActivity, 2).toFloat()
        }
        setCard.addView(Switch(this).apply {
            text = getString(R.string.setting_blind); textSize = 14f
            isChecked = Prefs.blind(this@MainActivity)
            setOnCheckedChangeListener { _, c -> Prefs.setBlind(this@MainActivity, c) }
        })
        setCard.addView(TextView(this).apply {
            text = getString(R.string.setting_blind_desc); textSize = 12f
            setTextColor(Color.parseColor("#666B7A"))
            setPadding(0, Ui.dp(this@MainActivity, 6), 0, 0)
        })
        col.addView(setCard, LinearLayout.LayoutParams(-1, -2).apply { bottomMargin = Ui.dp(this@MainActivity, 12) })

        // AI (autonomous mode) card
        val ai = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            background = Ui.bg(this@MainActivity, Color.WHITE, 16)
            val p = Ui.dp(this@MainActivity, 16); setPadding(p, p, p, p)
            elevation = Ui.dp(this@MainActivity, 2).toFloat()
        }
        ai.addView(TextView(this).apply {
            text = getString(R.string.ai_title); textSize = 16f
            setTypeface(null, Typeface.BOLD); setTextColor(Color.parseColor("#1A1C2C"))
        })
        ai.addView(TextView(this).apply {
            text = getString(R.string.ai_desc); textSize = 13f; setTextColor(Color.parseColor("#666B7A"))
            setPadding(0, Ui.dp(this@MainActivity, 6), 0, Ui.dp(this@MainActivity, 10))
        })
        val keyEt = EditText(this).apply {
            hint = getString(R.string.api_key_hint); setSingleLine()
            inputType = InputType.TYPE_CLASS_TEXT or InputType.TYPE_TEXT_VARIATION_PASSWORD
            setText(Prefs.apiKey(this@MainActivity))
        }
        val taskEt = EditText(this).apply {
            hint = getString(R.string.task_hint); minLines = 2
            inputType = InputType.TYPE_CLASS_TEXT or InputType.TYPE_TEXT_FLAG_MULTI_LINE
            setText(Prefs.task(this@MainActivity))
        }
        ai.addView(keyEt); ai.addView(taskEt)
        ai.addView(Ui.button(this, getString(R.string.btn_save), GREEN) {
            Prefs.setKeyAndTask(this, keyEt.text.toString(), taskEt.text.toString())
            Toast.makeText(this, getString(R.string.saved), Toast.LENGTH_SHORT).show()
        }, LinearLayout.LayoutParams(-1, -2).apply { topMargin = Ui.dp(this@MainActivity, 10) })
        col.addView(ai, LinearLayout.LayoutParams(-1, -2).apply { bottomMargin = Ui.dp(this@MainActivity, 12) })

        // Help card for the "restricted setting" problem
        val help = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            background = Ui.bg(this@MainActivity, Color.parseColor("#FFF3E0"), 16)
            val p = Ui.dp(this@MainActivity, 16); setPadding(p, p, p, p)
        }
        help.addView(TextView(this).apply {
            text = getString(R.string.help_title); textSize = 15f
            setTypeface(null, Typeface.BOLD); setTextColor(ORANGE)
        })
        help.addView(TextView(this).apply {
            text = getString(R.string.help_desc); textSize = 13f
            setTextColor(Color.parseColor("#5D4037"))
            setPadding(0, Ui.dp(this@MainActivity, 6), 0, Ui.dp(this@MainActivity, 10))
        })
        help.addView(Ui.button(this, getString(R.string.btn_app_info), ORANGE) {
            startActivity(Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, Uri.parse("package:$packageName")))
        })
        col.addView(help, LinearLayout.LayoutParams(-1, -2))

        setContentView(ScrollView(this).apply {
            setBackgroundColor(Color.parseColor("#F4F6FA"))
            layoutDirection = View.LAYOUT_DIRECTION_RTL
            addView(col)
        })
    }

    /** Builds one numbered card. Returns (status text, action button). */
    private fun card(parent: LinearLayout, n: Int, title: Int, desc: Int, btn: Int, color: Int, onClick: () -> Unit)
        : Pair<TextView, Button> {
        val ctx = this
        val c = LinearLayout(ctx).apply {
            orientation = LinearLayout.VERTICAL
            background = Ui.bg(ctx, Color.WHITE, 16)
            val p = Ui.dp(ctx, 16); setPadding(p, p, p, p)
            elevation = Ui.dp(ctx, 2).toFloat()
        }
        val row = LinearLayout(ctx).apply { gravity = Gravity.CENTER_VERTICAL }
        row.addView(TextView(ctx).apply {
            text = n.toString(); setTextColor(Color.WHITE); gravity = Gravity.CENTER
            textSize = 14f; setTypeface(null, Typeface.BOLD)
            background = Ui.bg(ctx, PRIMARY, 14)
            layoutParams = LinearLayout.LayoutParams(Ui.dp(ctx, 28), Ui.dp(ctx, 28))
        })
        row.addView(TextView(ctx).apply {
            text = getString(title); textSize = 16f; setTypeface(null, Typeface.BOLD)
            setTextColor(Color.parseColor("#1A1C2C"))
            layoutParams = LinearLayout.LayoutParams(0, -2, 1f).apply { marginStart = Ui.dp(ctx, 10) }
        })
        val st = TextView(ctx).apply { textSize = 13f; setTypeface(null, Typeface.BOLD) }
        row.addView(st)
        c.addView(row)
        c.addView(TextView(ctx).apply {
            text = getString(desc); textSize = 13f; setTextColor(Color.parseColor("#666B7A"))
            setPadding(0, Ui.dp(ctx, 8), 0, Ui.dp(ctx, 12))
        })
        val b = Ui.button(ctx, getString(btn), color) { onClick() }
        c.addView(b, LinearLayout.LayoutParams(-1, -2))
        parent.addView(c, LinearLayout.LayoutParams(-1, -2).apply { bottomMargin = Ui.dp(ctx, 12) })
        return st to b
    }

    private fun set(tv: TextView, ok: Boolean) {
        tv.text = getString(if (ok) R.string.on else R.string.off)
        tv.setTextColor(if (ok) GREEN else RED)
    }

    private fun refreshSoon() = main.postDelayed({ refresh() }, 700)

    private fun refresh() {
        set(stOverlay, Settings.canDrawOverlays(this))
        set(stA11y, TouchAccessibilityService.isReady)
        set(stCapture, ScreenCaptureService.running)
        set(stPanel, OverlayService.running)
        btnCapture.text = getString(if (ScreenCaptureService.running) R.string.btn_stop_capture else R.string.btn_start_capture)
        btnPanel.text = getString(if (OverlayService.running) R.string.btn_hide_panel else R.string.btn_show_panel)
    }

    override fun onResume() { super.onResume(); refresh() }

    override fun onActivityResult(req: Int, res: Int, data: Intent?) {
        super.onActivityResult(req, res, data)
        if (req == REQ_CAPTURE && res == RESULT_OK && data != null) {
            startForegroundService(Intent(this, ScreenCaptureService::class.java)
                .putExtra(ScreenCaptureService.EXTRA_CODE, res)
                .putExtra(ScreenCaptureService.EXTRA_DATA, data))
            refreshSoon()
        }
    }
}
