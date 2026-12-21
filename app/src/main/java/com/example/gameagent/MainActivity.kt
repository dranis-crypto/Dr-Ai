package com.example.gameagent

import android.app.Activity
import android.content.Intent
import android.media.projection.MediaProjectionManager
import android.net.Uri
import android.os.Bundle
import android.provider.Settings
import android.widget.Button
import android.widget.LinearLayout
import android.widget.TextView

class MainActivity : Activity() {

    private val REQ_CAPTURE = 100
    private lateinit var status: TextView

    override fun onCreate(b: Bundle?) {
        super.onCreate(b)
        requestPermissions(arrayOf(android.Manifest.permission.POST_NOTIFICATIONS), 1)

        val col = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL; setPadding(48, 96, 48, 48) }
        status = TextView(this).apply { textSize = 15f }
        col.addView(status)

        fun add(t: String, a: () -> Unit) = col.addView(Button(this).apply { text = t; setOnClickListener { a() } })

        add("1) Allow overlay") {
            startActivity(Intent(Settings.ACTION_MANAGE_OVERLAY_PERMISSION, Uri.parse("package:$packageName")))
        }
        add("2) Enable Accessibility service") {
            startActivity(Intent(Settings.ACTION_ACCESSIBILITY_SETTINGS))
        }
        add("3) Start screen capture") {
            val mpm = getSystemService(MEDIA_PROJECTION_SERVICE) as MediaProjectionManager
            startActivityForResult(mpm.createScreenCaptureIntent(), REQ_CAPTURE)
        }
        add("4) Show floating panel") {
            if (Settings.canDrawOverlays(this)) startService(Intent(this, OverlayService::class.java))
        }
        add("Stop capture") { stopService(Intent(this, ScreenCaptureService::class.java)) }
        setContentView(col)
    }

    override fun onResume() {
        super.onResume()
        status.text = "Overlay: ${Settings.canDrawOverlays(this)}\n" +
            "Accessibility: ${TouchAccessibilityService.isReady}\n" +
            "Capture: ${ScreenCaptureService.running}"
    }

    override fun onActivityResult(req: Int, res: Int, data: Intent?) {
        super.onActivityResult(req, res, data)
        if (req == REQ_CAPTURE && res == RESULT_OK && data != null) {
            startForegroundService(Intent(this, ScreenCaptureService::class.java)
                .putExtra(ScreenCaptureService.EXTRA_CODE, res)
                .putExtra(ScreenCaptureService.EXTRA_DATA, data))
        }
    }
}
