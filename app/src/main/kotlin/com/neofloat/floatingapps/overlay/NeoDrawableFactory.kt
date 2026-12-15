package com.neofloat.floatingapps.overlay

import android.content.Context
import android.content.res.ColorStateList
import android.graphics.Color
import android.graphics.drawable.GradientDrawable
import android.graphics.drawable.RippleDrawable
import android.view.Gravity
import android.view.View
import android.widget.FrameLayout
import com.neofloat.floatingapps.data.NeoColorsHex

object NeoDrawableFactory {

    fun dp(context: Context, value: Int): Int {
        return (value * context.resources.displayMetrics.density).toInt()
    }

    fun dpF(context: Context, value: Float): Float {
        return value * context.resources.displayMetrics.density
    }

    fun borderedBox(
        context: Context,
        fillColor: Int,
        strokeDp: Float = 2.5f,
        radiusDp: Float = 4f,
        strokeColor: Int = NeoColorsHex.INK,
    ): GradientDrawable {
        return GradientDrawable().apply {
            shape = GradientDrawable.RECTANGLE
            setColor(fillColor)
            setStroke(dpF(context, strokeDp).toInt().coerceAtLeast(2), strokeColor)
            cornerRadius = dpF(context, radiusDp)
        }
    }

    fun rippleBox(
        context: Context,
        fillColor: Int,
        strokeDp: Float = 2.5f,
        radiusDp: Float = 4f,
    ): RippleDrawable {
        val content = borderedBox(context, fillColor, strokeDp, radiusDp)
        val mask = GradientDrawable().apply {
            shape = GradientDrawable.RECTANGLE
            setColor(Color.BLACK)
            cornerRadius = dpF(context, radiusDp)
        }
        return RippleDrawable(
            ColorStateList.valueOf(0x33111111),
            content,
            mask,
        )
    }

    /** Membungkus View dengan shadow solid offset ala Neobrutalism. */
    fun wrapWithHardShadow(
        context: Context,
        content: View,
        shadowOffsetDp: Int = 5,
        radiusDp: Float = 4f,
    ): FrameLayout {
        val offsetPx = dp(context, shadowOffsetDp)
        val container = FrameLayout(context)

        val shadowView = View(context).apply {
            background = GradientDrawable().apply {
                shape = GradientDrawable.RECTANGLE
                setColor(NeoColorsHex.INK)
                cornerRadius = dpF(context, radiusDp)
            }
        }
        val shadowParams = FrameLayout.LayoutParams(
            FrameLayout.LayoutParams.MATCH_PARENT,
            FrameLayout.LayoutParams.MATCH_PARENT,
        ).apply {
            leftMargin = offsetPx
            topMargin = offsetPx
        }

        val contentParams = FrameLayout.LayoutParams(
            FrameLayout.LayoutParams.MATCH_PARENT,
            FrameLayout.LayoutParams.MATCH_PARENT,
            Gravity.TOP or Gravity.START,
        ).apply {
            rightMargin = offsetPx
            bottomMargin = offsetPx
        }

        container.addView(shadowView, shadowParams)
        container.addView(content, contentParams)
        return container
    }
}
