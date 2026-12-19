// SPDX-FileCopyrightText: 2024 Rime community
//
// SPDX-License-Identifier: GPL-3.0-or-later

package io.github.zhis.zime.ime.bar.ui

import android.content.Context
import android.view.View
import io.github.zhis.zime.R
import io.github.zhis.zime.data.theme.Theme
import io.github.zhis.zime.data.theme.ThemeScope
import io.github.zhis.zime.ime.core.KeyboardGlass
import splitties.dimensions.dp
import splitties.views.dsl.constraintlayout.before
import splitties.views.dsl.constraintlayout.centerVertically
import splitties.views.dsl.constraintlayout.constraintLayout
import splitties.views.dsl.constraintlayout.endOfParent
import splitties.views.dsl.constraintlayout.lParams
import splitties.views.dsl.constraintlayout.startOfParent
import splitties.views.dsl.core.Ui
import splitties.views.dsl.core.add

class CandidateUi(
    override val ctx: Context,
    private val scope: ThemeScope,
    private val compatView: View,
) : Ui {
    private val theme: Theme get() = scope.theme

    val unrollButton =
        ToolButton(ctx, R.drawable.ic_baseline_expand_more_24, scope).apply {
            visibility = View.INVISIBLE
        }

    // 顶部圆角裁掉了两侧的角，候选词需要内缩避免贴到圆弧上。
    private val cornerInset =
        if (KeyboardGlass.roundedTop) ctx.dp(KeyboardGlass.TOP_CORNER_RADIUS_DP / 2f).toInt() else 0

    override val root =
        ctx.constraintLayout {
            setPadding(cornerInset, 0, cornerInset, 0)
            add(
                unrollButton,
                lParams(dp(40)) {
                    centerVertically()
                    endOfParent()
                },
            )
            add(
                compatView,
                lParams {
                    centerVertically()
                    startOfParent(dp(theme.style.candidatePadding / 2))
                    before(unrollButton)
                },
            )
        }

    /** Restyles the candidate bar after a scheme switch. */
    fun refreshColors() {
        unrollButton.refreshColors()
    }
}
