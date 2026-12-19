// SPDX-FileCopyrightText: 2015 - 2026 Rime community
//
// SPDX-License-Identifier: GPL-3.0-or-later

package com.osfans.trime.ime.core

import android.content.Context
import android.graphics.drawable.Drawable
import android.os.Build
import android.view.WindowManager
import com.osfans.trime.data.theme.ThemeScope
import com.osfans.trime.util.ColorUtils
import kotlin.math.roundToInt

/**
 * 键盘顶部圆角与毛玻璃的共享状态。
 *
 * [InputView] 在配色/悬浮模式变化时调用 [refresh] 算出当前状态；
 * 候选栏、展开页与按键绘制只读这里的值，避免每一帧查系统设置。
 */
object KeyboardGlass {
    /** 键盘上沿圆角（与参考实现一致的 24dp）。 */
    const val TOP_CORNER_RADIUS_DP = 24f

    /** 模糊子窗口的圆角再大 8dp，让系统按矩形裁的模糊不溢出键盘圆角外侧。 */
    const val BLUR_CORNER_RADIUS_DP = 32f

    /** 键盘毛玻璃开关。 */
    const val ENABLED = true

    /** 背景模糊程度（dp）。 */
    const val BLUR_RADIUS_DP = 20f

    /** 背景不透明度（0..1）。 */
    const val BACKGROUND_OPACITY = 0.4f

    /** 键盘顶部圆角开关。 */
    const val ROUNDED_TOP = true

    @Volatile
    var backdropActive: Boolean = false
        private set

    @Volatile
    var backgroundAlpha: Float = 1f
        private set

    @Volatile
    var keyAlpha: Float = 1f
        private set

    @Volatile
    var blurRadiusPx: Int = 0
        private set

    @Volatile
    var blurCornerRadiusPx: Float = 0f
        private set

    @Volatile
    var roundedTop: Boolean = ROUNDED_TOP
        private set

    fun isSystemBlurEnabled(context: Context): Boolean {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.S) return false
        return runCatching {
            context.getSystemService(WindowManager::class.java)?.isCrossWindowBlurEnabled == true
        }.getOrDefault(false)
    }

    /** 更新共享状态；返回是否应显示键盘背后的系统模糊面。 */
    fun refresh(
        context: Context,
        scope: ThemeScope?,
        floating: Boolean,
    ): Boolean {
        val density = context.resources.displayMetrics.density
        val active = ENABLED && !floating && BLUR_RADIUS_DP > 0f && isSystemBlurEnabled(context)
        roundedTop = ROUNDED_TOP
        backdropActive = active
        backgroundAlpha = if (active) BACKGROUND_OPACITY else 1f
        keyAlpha = if (active) keyOpacityFor(scope) else 1f
        blurRadiusPx = if (active) (BLUR_RADIUS_DP * density).toInt() else 0
        blurCornerRadiusPx = if (ROUNDED_TOP) BLUR_CORNER_RADIUS_DP * density else 0f
        return active
    }

    /** 深色键帽压得更透、浅色键帽保持较实，与参考实现的深浅色默认值同义。 */
    private fun keyOpacityFor(scope: ThemeScope?): Float {
        val dark =
            runCatching {
                scope != null && ColorUtils.isContrastedDark(scope.colors.backColor)
            }.getOrDefault(false)
        return if (dark) 0.35f else 0.8f
    }

    /** 给背景 drawable 应用毛玻璃背板不透明度；关闭玻璃时为原样不透明。 */
    fun applyBackgroundAlpha(drawable: Drawable?): Drawable? =
        drawable?.mutate()?.also {
            it.alpha = (backgroundAlpha.coerceIn(0f, 1f) * 255f).roundToInt()
        }
}
