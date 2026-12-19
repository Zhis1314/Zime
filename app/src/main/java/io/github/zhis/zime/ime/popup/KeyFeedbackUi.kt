/*
 * SPDX-FileCopyrightText: 2015 - 2026 Rime community
 * SPDX-License-Identifier: GPL-3.0-or-later
 */

package io.github.zhis.zime.ime.popup

import android.content.Context
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.Path
import android.graphics.Rect
import android.graphics.RectF
import android.widget.FrameLayout
import io.github.zhis.zime.data.theme.Theme
import io.github.zhis.zime.data.theme.ThemeScope
import io.github.zhis.zime.util.sp
import splitties.dimensions.dp
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt

/**
 * 26 键键盘的按键气泡：下方矩形罩住键帽，上方一条更宽的圆角矩形显示内容，
 * 两者之间用 cubicTo 内凹曲线融合。
 */
class KeyFeedbackUi(
    private val context: Context,
    private val scope: ThemeScope,
) {
    private val theme: Theme get() = scope.theme

    // 可调参数
    private val bodyInset = context.dp(2) // 下方矩形比键帽大多少
    private val headWidthFactor = 1.8f // 上条宽度 = 键帽宽 × 该系数
    private val headMinExtraWidth = context.dp(20) // 窄键上条至少宽出多少
    private val headMaxWidth = context.dp(100) // 上条宽度上限(空格等宽键)
    private val headMinHeight = context.dp(34) // 上条最小高度，实际取 max(它, 字号 × 1.5)
    private val headRadius = context.dp(10).toFloat() // 上条圆角
    private val filletRadius = context.dp(10).toFloat() // 融合曲线半径
    private val textHorizontalPadding = context.dp(10).toFloat() // 文字左右留白

    private var content = ""
    private var baseTextSize = 0f
    private var bodyWidth = 0f
    private var bodyHeight = 0f
    private var bodyLeft = 0f
    private var headWidth = 0f
    private var headLeft = 0f
    private var headHeight = 0f
    private var bodyRadius = 0f
    private var backColor = 0
    private var textColor = 0

    private val paint = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.FILL }
    private val textPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { textAlign = Paint.Align.CENTER }
    private val path = Path()
    private val rect = RectF()

    val root = object : FrameLayout(context) {
        init {
            // ViewGroup 默认跳过 onDraw，气泡的轮廓全靠自绘
            setWillNotDraw(false)
        }

        override fun onDraw(canvas: Canvas) {
            super.onDraw(canvas)
            if (backColor == 0) return
            paint.color = backColor
            buildPath()
            canvas.drawPath(path, paint)
            if (content.isEmpty()) return
            drawContent(canvas)
        }
    }

    private fun buildPath() {
        path.reset()
        val topRadius = min(headRadius, headHeight / 2f)
        val bodyRound = min(bodyRadius, bodyHeight / 2f)
        val bodyTop = headHeight
        val bodyRight = bodyLeft + bodyWidth
        val bodyBottom = bodyTop + bodyHeight

        // 上条不比下方宽时(空格等宽键)，两块矩形直接叠放
        if (headWidth <= bodyWidth) {
            path.addRoundRect(
                rect.apply { set(headLeft, 0f, headLeft + headWidth, bodyTop + bodyRound) },
                topRadius,
                topRadius,
                Path.Direction.CW,
            )
            path.addRoundRect(
                rect.apply { set(bodyLeft, bodyTop, bodyRight, bodyBottom) },
                bodyRound,
                bodyRound,
                Path.Direction.CW,
            )
            return
        }

        val fillet = min(
            min(filletRadius, headHeight / 3f),
            (headWidth - bodyWidth) / 2f - 1f,
        ).coerceAtLeast(0f)
        val headRight = headLeft + headWidth

        path.moveTo(headLeft + topRadius, 0f)
        path.lineTo(headRight - topRadius, 0f)
        // 上条右上圆角
        path.arcTo(
            rect.apply { set(headRight - 2 * topRadius, 0f, headRight, 2 * topRadius) },
            -90f,
            90f,
            false,
        )
        path.lineTo(headRight, bodyTop - fillet)
        // 上条右侧 → 下方右侧，两端切线竖直
        path.cubicTo(
            headRight,
            bodyTop + fillet / 3f,
            bodyRight,
            bodyTop - fillet / 3f,
            bodyRight,
            bodyTop + fillet,
        )
        // 下方右下圆角
        path.lineTo(bodyRight, bodyBottom - bodyRound)
        path.arcTo(
            rect.apply { set(bodyRight - 2 * bodyRound, bodyBottom - 2 * bodyRound, bodyRight, bodyBottom) },
            0f,
            90f,
            false,
        )
        path.lineTo(bodyLeft + bodyRound, bodyBottom)
        // 下方左下圆角
        path.arcTo(
            rect.apply { set(bodyLeft, bodyBottom - 2 * bodyRound, bodyLeft + 2 * bodyRound, bodyBottom) },
            90f,
            90f,
            false,
        )
        path.lineTo(bodyLeft, bodyTop + fillet)
        // 下方左侧 → 上条左边缘，镜像曲线
        path.cubicTo(
            bodyLeft,
            bodyTop - fillet / 3f,
            headLeft,
            bodyTop + fillet / 3f,
            headLeft,
            bodyTop - fillet,
        )
        path.lineTo(headLeft, topRadius)
        // 上条左上圆角
        path.arcTo(
            rect.apply { set(headLeft, 0f, headLeft + 2 * topRadius, 2 * topRadius) },
            180f,
            90f,
            false,
        )
        path.close()
    }

    private fun drawContent(canvas: Canvas) {
        textPaint.color = textColor
        textPaint.typeface = theme.fonts.popup
        val size = baseTextSize
        textPaint.textSize = size
        val available = (headWidth - textHorizontalPadding).coerceAtLeast(1f)
        val measured = textPaint.measureText(content)
        if (measured > available) {
            textPaint.textSize = size * available / measured
        }
        val centerY = headHeight / 2f - (textPaint.ascent() + textPaint.descent()) / 2f
        canvas.drawText(content, headLeft + headWidth / 2f, centerY, textPaint)
    }

    private fun headWidthFor(width: Float): Float =
        max(width * headWidthFactor, width + headMinExtraWidth).coerceAtMost(headMaxWidth.toFloat())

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

        bodyWidth = keyBounds.width() + bodyInset * 2f
        bodyHeight = keyBounds.height() + bodyInset * 2f
        bodyRadius = context.dp(keyRadius)
        headHeight = max(headMinHeight.toFloat(), baseTextSize * 1.5f)
        headWidth = headWidthFor(bodyWidth)

        val width = max(bodyWidth, headWidth).roundToInt()
        val height = headHeight + bodyHeight

        // 靠边的键把较宽的上条向内推，避免被屏幕边缘裁掉；下方矩形仍对准键帽
        val idealLeft = keyBounds.centerX() - width / 2f - rootBounds.left
        val left = idealLeft.coerceIn(0f, max(0f, rootBounds.width() - width.toFloat()))
        // 下方矩形以键帽为中心外扩 bodyInset，否则整体右移 bodyInset，上条右缘会被视图裁掉
        bodyLeft = keyBounds.left - bodyInset - rootBounds.left - left
        headLeft = bodyLeft + bodyWidth / 2f - headWidth / 2f
        root.invalidate()

        return FrameLayout.LayoutParams(width, height.roundToInt()).apply {
            leftMargin = left.roundToInt()
            topMargin = (keyBounds.top - bodyInset - headHeight - rootBounds.top).roundToInt()
        }
    }
}
