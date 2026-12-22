package com.example.gameagent

import android.graphics.Bitmap
import org.opencv.android.OpenCVLoader
import org.opencv.android.Utils
import org.opencv.core.Core
import org.opencv.core.Mat
import org.opencv.imgproc.Imgproc

object Matcher {
    private const val SCALE = 0.5   // match at half resolution for speed
    private var ready = false
    @Volatile var lastScore = 0.0

    data class Hit(val x: Int, val y: Int, val score: Double)

    fun ensureInit(): Boolean {
        if (!ready) ready = OpenCVLoader.initLocal()
        return ready
    }

    /** Finds [tpl] in [screen]. Returns the CENTER of the best match in full-res coords, or null. */
    fun find(screen: Bitmap, tpl: Bitmap, threshold: Double = 0.75): Hit? {
        if (!ensureInit()) return null
        val sw = (screen.width * SCALE).toInt(); val sh = (screen.height * SCALE).toInt()
        val tw = (tpl.width * SCALE).toInt(); val th = (tpl.height * SCALE).toInt()
        if (tw < 4 || th < 4 || tw > sw || th > sh) return null

        val s = Bitmap.createScaledBitmap(screen, sw, sh, true)
        val t = Bitmap.createScaledBitmap(tpl, tw, th, true)
        val sm = Mat(); val tm = Mat(); val res = Mat()
        try {
            Utils.bitmapToMat(s, sm); Utils.bitmapToMat(t, tm)
            Imgproc.cvtColor(sm, sm, Imgproc.COLOR_RGBA2GRAY)
            Imgproc.cvtColor(tm, tm, Imgproc.COLOR_RGBA2GRAY)
            Imgproc.matchTemplate(sm, tm, res, Imgproc.TM_CCOEFF_NORMED)
            val mm = Core.minMaxLoc(res)
            lastScore = mm.maxVal
            if (mm.maxVal < threshold) return null
            return Hit(((mm.maxLoc.x + tw / 2.0) / SCALE).toInt(), ((mm.maxLoc.y + th / 2.0) / SCALE).toInt(), mm.maxVal)
        } finally {
            sm.release(); tm.release(); res.release()
            s.recycle(); t.recycle()
        }
    }
}
