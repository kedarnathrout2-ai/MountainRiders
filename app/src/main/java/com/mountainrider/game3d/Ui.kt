package com.mountainrider.game3d

import android.content.Context
import android.graphics.Color
import android.graphics.Typeface
import android.graphics.drawable.GradientDrawable
import android.view.Gravity
import android.view.MotionEvent
import android.view.View
import android.widget.LinearLayout
import android.widget.TextView

object Ui {
    val BG: Int = 0xFF0B1020.toInt()
    val PANEL: Int = 0xFF141C33.toInt()
    val BLUE: Int = 0xFF00B3FF.toInt()
    val ORANGE: Int = 0xFFFF8A1F.toInt()
    val TEXT: Int = 0xFFEAF2FF.toInt()
    val GREY: Int = 0xFF2A3554.toInt()

    fun dp(ctx: Context, v: Int): Int = (v * ctx.resources.displayMetrics.density + 0.5f).toInt()

    fun rounded(ctx: Context, color: Int, radiusDp: Int): GradientDrawable {
        val g = GradientDrawable()
        g.cornerRadius = dp(ctx, radiusDp).toFloat()
        g.setColor(color)
        return g
    }

    fun text(ctx: Context, s: String, size: Float, color: Int = TEXT, bold: Boolean = false): TextView {
        val tv = TextView(ctx)
        tv.text = s
        tv.textSize = size
        tv.setTextColor(color)
        if (bold) tv.setTypeface(null, Typeface.BOLD)
        return tv
    }

    fun button(ctx: Context, label: String, color: Int, onTap: () -> Unit): TextView {
        val tv = TextView(ctx)
        tv.text = label
        tv.textSize = 17f
        tv.setTextColor(Color.WHITE)
        tv.setTypeface(null, Typeface.BOLD)
        tv.gravity = Gravity.CENTER
        tv.background = rounded(ctx, color, 12)
        val pad = dp(ctx, 12)
        tv.setPadding(pad, pad, pad, pad)
        val lp = LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT)
        lp.setMargins(0, dp(ctx, 5), 0, dp(ctx, 5))
        tv.layoutParams = lp
        tv.setOnTouchListener { v: View, e: MotionEvent ->
            when (e.actionMasked) {
                MotionEvent.ACTION_DOWN -> v.animate().scaleX(0.95f).scaleY(0.95f).setDuration(60).start()
                MotionEvent.ACTION_UP, MotionEvent.ACTION_CANCEL -> v.animate().scaleX(1f).scaleY(1f).setDuration(90).start()
            }
            false
        }
        tv.setOnClickListener { onTap() }
        return tv
    }

    fun card(ctx: Context): LinearLayout {
        val l = LinearLayout(ctx)
        l.orientation = LinearLayout.VERTICAL
        l.background = rounded(ctx, PANEL, 14)
        val pad = dp(ctx, 12)
        l.setPadding(pad, pad, pad, pad)
        val lp = LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT)
        lp.setMargins(0, dp(ctx, 4), 0, dp(ctx, 4))
        l.layoutParams = lp
        return l
    }

    fun column(ctx: Context): LinearLayout {
        val l = LinearLayout(ctx)
        l.orientation = LinearLayout.VERTICAL
        return l
    }

    fun row(ctx: Context): LinearLayout {
        val l = LinearLayout(ctx)
        l.orientation = LinearLayout.HORIZONTAL
        return l
    }

    /** A row of equal buttons; the selected one is highlighted. */
    fun choice(ctx: Context, labels: List<String>, selected: Int, enabled: BooleanArray?, onPick: (Int) -> Unit): LinearLayout {
        val r = row(ctx)
        for (i in labels.indices) {
            val isSel = i == selected
            val b = button(ctx, labels[i], if (isSel) ORANGE else GREY) {
                if (enabled == null || enabled[i]) onPick(i)
            }
            val lp = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f)
            lp.setMargins(dp(ctx, 2), 0, dp(ctx, 2), 0)
            b.layoutParams = lp
            b.textSize = 14f
            r.addView(b)
        }
        return r
    }
}
