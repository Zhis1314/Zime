/*
 * SPDX-FileCopyrightText: 2015 - 2026 Rime community
 * SPDX-License-Identifier: GPL-3.0-or-later
 */

package io.github.zhis.zime.ime.popup

import android.content.Context
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.Rect
import android.widget.FrameLayout
import io.github.zhis.zime.data.theme.Theme
import io.github.zhis.zime.data.theme.ThemeScope
import io.github.zhis.zime.util.sp
import splitties.dimensions.dp
import kotlin.math.max
import kotlin.math.roundToInt

/**
 * 26 键键盘的按键气泡：键帽正上方一个比键帽更大的圆角矩形，
 * 按下时键帽本身另由 [io.github.zhis.zime.ime.keyboard.Key] 的高亮底色变化。
 */
class KeyFeedbackUi(
    private val context: Context,
    private val scope: ThemeScope,
) {
    private val theme: Theme get() = scope.theme

    private val widthFactor = 1.08f // 气泡宽度 = 键帽宽 × 该系数
    private val heightFactor = 1.12f // 气泡高度 = 键帽高 × 该系数
    private val bottomGap = context.dp(2) // 气泡与键帽顶边的间隙
    private val textHorizontalPadding = context.dp(8).toFloat()
    private val cornerFactor = 1.5f // 气泡圆角 = 键帽圆角 × 该系数

    private var content = ""
    private var baseTextSize = 0f
    private var backColor = 0
    private var textColor = 0
    private var cornerRadius = 0f

    private val paint = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.FILL }
    private val textPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { textAlign = Paint.Align.CENTER }

    val root = object : FrameLayout(context) {
        init {
            // ViewGroup 默认跳过 onDraw，气泡轮廓全靠自绘
            setWillNotDraw(false)
        }

        override fun onDraw(canvas: Canvas) {
            super.onDraw(canvas)
            if (backColor == 0) return
            paint.color = backColor
            val radius = cornerRadius.coerceAtMost(minOf(width, height) / 2f)
            canvas.drawRoundRect(0f, 0f, width.toFloat(), height.toFloat(), radius, radius, paint)
            if (content.isEmpty()) return
            drawContent(canvas)
        }
    }

    private fun drawContent(canvas: Canvas) {
        textPaint.color = textColor
        textPaint.typeface = theme.fonts.popup
        val size = baseTextSize
        textPaint.textSize = size
        val available = (root.width - textHorizontalPadding).coerceAtLeast(1f)
        val measured = textPaint.measureText(content)
        if (measured > available) {
            textPaint.textSize = size * available / measured
        }
        val centerY = root.height / 2f - (textPaint.ascent() + textPaint.descent()) / 2f
        canvas.drawText(content, root.width / 2f, centerY, textPaint)
    }

    fun bind(
        content: String,
        keyBounds: Rect,
        keyRadius: Float,
        backColor: Int,
        textColor: Int,
        rootBounds: Rect,
    ): FrameLayout.LayoutParams {
        this.content = content
        this.backColor = backColor
        this.textColor = textColor
        baseTextSize = context.sp(theme.style.popupTextSize)
        cornerRadius = context.dp(keyRadius * cornerFactor)

        val width = (keyBounds.width() * widthFactor).roundToInt()
        val height = (keyBounds.height() * heightFactor).roundToInt()

        // 靠边的键把气泡向内推，避免被屏幕边缘裁掉
        val idealLeft = keyBounds.centerX() - width / 2f - rootBounds.left
        val left = idealLeft.coerceIn(0f, max(0f, rootBounds.width() - width.toFloat()))
        root.invalidate()

        return FrameLayout.LayoutParams(width, height).apply {
            leftMargin = left.roundToInt()
            topMargin = keyBounds.top - bottomGap - height - rootBounds.top
        }
    }
}
