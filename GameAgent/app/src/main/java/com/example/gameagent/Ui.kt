package com.example.gameagent

import android.content.Context
import android.graphics.Color
import android.graphics.drawable.GradientDrawable
import android.widget.Button

object Ui {
    fun dp(ctx: Context, v: Int) = (v * ctx.resources.displayMetrics.density).toInt()

    fun bg(ctx: Context, color: Int, radiusDp: Int) = GradientDrawable().apply {
        setColor(color); cornerRadius = dp(ctx, radiusDp).toFloat()
    }

    fun button(ctx: Context, text: String, color: Int, size: Float = 14f, vPad: Int = 11, onClick: () -> Unit) =
        Button(ctx).apply {
            this.text = text; isAllCaps = false; setTextColor(Color.WHITE); textSize = size
            background = bg(ctx, color, 12); stateListAnimator = null
            minHeight = 0; minimumHeight = 0; minWidth = 0; minimumWidth = 0
            setPadding(dp(ctx, 14), dp(ctx, vPad), dp(ctx, 14), dp(ctx, vPad))
            setOnClickListener { onClick() }
        }
}
