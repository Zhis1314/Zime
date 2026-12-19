// SPDX-FileCopyrightText: 2015 - 2026 Rime community
//
// SPDX-License-Identifier: GPL-3.0-or-later

package io.github.zhis.zime.ime.core

import android.app.Dialog
import android.content.Context
import android.graphics.Color
import android.graphics.PixelFormat
import android.graphics.Rect
import android.graphics.drawable.GradientDrawable
import android.os.Build
import android.os.IBinder
import android.view.Gravity
import android.view.View
import android.view.ViewOutlineProvider
import android.view.Window
import android.view.WindowManager
import androidx.annotation.RequiresApi
import timber.log.Timber

/**
 * 键盘背后、和键盘等大的一块系统模糊面（安卓 12+）。
 *
 * 系统模糊按窗口算，直接给整屏透明的输入法窗口设半径会连键盘以外的画面一起糊掉。
 * 用 TYPE_APPLICATION_MEDIA 子窗口只覆盖键盘矩形，系统把它合成在输入法窗口之下，
 * 模糊只出现在键盘背后，键帽与文字仍由输入法自己画。
 */
/** 系统模糊子窗口的接口，便于输入法视图在低版本上不直接引用 API 31 类。 */
internal interface GlassBlurWindow {
    fun setRegion(bounds: Rect?)

    fun configure(
        enabled: Boolean,
        blurRadiusPx: Int,
        cornerRadiusPx: Float = 0f,
    )

    fun setVisible(value: Boolean)

    fun update(
        parent: View?,
        token: IBinder?,
    )

    fun dispose()
}

@Suppress("DEPRECATION")
@RequiresApi(Build.VERSION_CODES.S)
internal class ImeGlassBlurWindow(
    private val context: Context,
    private val role: String = "keyboard",
) : GlassBlurWindow {
    private var dialog: Dialog? = null
    private var background: GradientDrawable? = null
    private var region: Rect? = null
    private var blurRadiusPx = 0
    private var cornerRadiusPx = 0f
    private var enabled = false
    private var visible = false
    private var appliedRegion: Rect? = null
    private var appliedBlurRadius = -1
    private var appliedCornerRadius = -1f

    override fun setRegion(bounds: Rect?) {
        val next = bounds?.takeUnless { it.isEmpty }?.let(::Rect)
        if (region == next) return
        region = next
        refresh()
    }

    /** 开关、模糊半径（px）、圆角（px）。 */
    override fun configure(
        enabled: Boolean,
        blurRadiusPx: Int,
        cornerRadiusPx: Float,
    ) {
        val radius = blurRadiusPx.coerceAtLeast(0)
        val corner = cornerRadiusPx.takeIf { it.isFinite() }?.coerceAtLeast(0f) ?: 0f
        if (this.enabled == enabled && this.blurRadiusPx == radius && this.cornerRadiusPx == corner) return
        this.enabled = enabled
        this.blurRadiusPx = radius
        this.cornerRadiusPx = corner
        refresh()
    }

    /** 键盘是否在屏上：收起时撤掉模糊窗口。 */
    override fun setVisible(value: Boolean) {
        if (visible == value) return
        visible = value
        refresh()
    }

    /** 交给输入法窗口的父视图与 token；窗口重建后重新绑定。 */
    override fun update(
        parent: View?,
        token: IBinder?,
    ) {
        if (!enabled || !visible || blurRadiusPx <= 0 || region == null || parent == null ||
            !parent.isAttachedToWindow || token == null
        ) {
            removeWindow()
            return
        }
        try {
            val current = dialog ?: createWindow(parent, token).also { dialog = it }
            updateWindow(current.window ?: return)
            if (!current.isShowing) current.show()
        } catch (t: RuntimeException) {
            Timber.w(t, "键盘模糊窗口不可用，退回透明背板")
            removeWindow()
        }
    }

    override fun dispose() {
        removeWindow()
    }

    private fun refresh() {
        if (!enabled || !visible) removeWindow() else dialog?.window?.let { updateWindow(it) }
    }

    private fun createWindow(
        parent: View,
        token: IBinder,
    ): Dialog {
        val windowContext = parent.display?.let(context::createDisplayContext) ?: context
        val child = Dialog(windowContext, android.R.style.Theme_InputMethod)
        child.setCancelable(false)
        child.setCanceledOnTouchOutside(false)
        val window = checkNotNull(child.window)
        window.requestFeature(Window.FEATURE_NO_TITLE)
        background = GradientDrawable().apply {
            shape = GradientDrawable.RECTANGLE
            setColor(Color.TRANSPARENT)
        }
        window.setBackgroundDrawable(background)
        window.setDecorFitsSystemWindows(false)
        window.setDimAmount(0f)
        window.statusBarColor = Color.TRANSPARENT
        window.navigationBarColor = Color.TRANSPARENT
        window.isStatusBarContrastEnforced = false
        window.isNavigationBarContrastEnforced = false
        window.attributes = window.attributes.apply {
            type = WindowManager.LayoutParams.TYPE_APPLICATION_MEDIA
            this.token = token
            gravity = Gravity.TOP or Gravity.LEFT
            flags = (
                flags or WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE or
                    WindowManager.LayoutParams.FLAG_NOT_TOUCHABLE or
                    WindowManager.LayoutParams.FLAG_HARDWARE_ACCELERATED
                ) and
                (
                    WindowManager.LayoutParams.FLAG_DIM_BEHIND or
                        WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN
                    ).inv()
            format = PixelFormat.TRANSLUCENT
            windowAnimations = 0
            softInputMode = WindowManager.LayoutParams.SOFT_INPUT_STATE_UNCHANGED or
                WindowManager.LayoutParams.SOFT_INPUT_ADJUST_NOTHING
            layoutInDisplayCutoutMode =
                WindowManager.LayoutParams.LAYOUT_IN_DISPLAY_CUTOUT_MODE_ALWAYS
            setFitInsetsTypes(0)
            setTitle("Zime keyboard blur: $role")
        }
        window.decorView.setPadding(0, 0, 0, 0)
        window.decorView.importantForAccessibility = View.IMPORTANT_FOR_ACCESSIBILITY_NO_HIDE_DESCENDANTS
        // 明确告知合成层把模糊裁到窗口轮廓内，避免厂商系统模糊溢出窗口边界
        window.decorView.outlineProvider = ViewOutlineProvider.BACKGROUND
        window.decorView.clipToOutline = true
        window.setContentView(View(windowContext))
        window.setWindowAnimations(0)
        return child
    }

    private fun updateWindow(window: Window) {
        val bounds = region ?: return
        if (appliedRegion != bounds) {
            window.attributes = window.attributes.apply {
                x = bounds.left
                y = bounds.top
                width = bounds.width()
                height = bounds.height()
            }
            appliedRegion = Rect(bounds)
        }
        val corner = cornerRadiusPx.coerceAtMost(minOf(bounds.width(), bounds.height()) / 2f)
        if (appliedCornerRadius != corner) {
            background?.cornerRadius = corner
            // 重新触发 outline 计算，让 clipToOutline 裁剪区域随圆角更新
            window.decorView.invalidateOutline()
            appliedCornerRadius = corner
        }
        if (appliedBlurRadius != blurRadiusPx) {
            window.setBackgroundBlurRadius(blurRadiusPx)
            appliedBlurRadius = blurRadiusPx
        }
    }

    private fun removeWindow() {
        val previous = dialog
        dialog = null
        background = null
        appliedRegion = null
        appliedBlurRadius = -1
        appliedCornerRadius = -1f
        if (previous != null) {
            runCatching { previous.window?.setBackgroundBlurRadius(0) }
            runCatching { previous.dismiss() }
        }
    }
}
