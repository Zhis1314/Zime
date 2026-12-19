/*
 * SPDX-FileCopyrightText: 2015 - 2025 Rime community
 * SPDX-License-Identifier: GPL-3.0-or-later
 */

package io.github.zhis.zime.ime.bar.ui

import android.content.Context
import android.view.View
import android.widget.ViewAnimator
import androidx.constraintlayout.widget.ConstraintLayout
import io.github.zhis.zime.R
import io.github.zhis.zime.data.theme.Theme
import io.github.zhis.zime.data.theme.ThemeScope
import splitties.dimensions.dp
import splitties.views.dsl.constraintlayout.after
import splitties.views.dsl.constraintlayout.before
import splitties.views.dsl.constraintlayout.centerVertically
import splitties.views.dsl.constraintlayout.constraintLayout
import splitties.views.dsl.constraintlayout.endOfParent
import splitties.views.dsl.constraintlayout.lParams
import splitties.views.dsl.constraintlayout.matchConstraints
import splitties.views.dsl.constraintlayout.startOfParent
import splitties.views.dsl.core.Ui
import splitties.views.dsl.core.add
import splitties.views.dsl.core.lParams
import splitties.views.dsl.core.matchParent
import timber.log.Timber

class AlwaysUi(
    override val ctx: Context,
    private val scope: ThemeScope,
    private val onButtonClick: ((String) -> Unit)? = null,
) : Ui {
    private val theme: Theme get() = scope.theme

    enum class State {
        Toolbar,
        Clipboard,
        InlineSuggestion,
    }

    var currentState = State.Toolbar
        private set

    val clipboardUi = ClipboardSuggestionUi(ctx, scope)

    val inlineSuggestionsUi = InlineSuggestionsUi(ctx)

    // 保持 VISIBLE + 全透明：ViewGroup 只向 VISIBLE 子视图分发触摸，INVISIBLE 会丢失触发
    val hideKeyboardButton =
        ToolButton(ctx, R.drawable.ic_baseline_arrow_drop_down_24, scope).apply {
            alpha = 0f
        }

    val menuButton =
        ToolButton(ctx, R.drawable.ic_baseline_more_horiz_24, scope).apply {
            alpha = 0f
            setOnClickListener { onButtonClick?.invoke("") }
        }

    private val buttonSize = ctx.dp(theme.style.run { candidateViewHeight + commentHeight })

    private val animator =
        ViewAnimator(ctx).apply {
            add(View(ctx), lParams(matchParent, matchParent))
            add(clipboardUi.root, lParams(matchParent, matchParent))
            add(inlineSuggestionsUi.root, lParams(matchParent, matchParent))
        }

    override val root: ConstraintLayout = constraintLayout {
        add(
            menuButton,
            lParams(buttonSize, buttonSize) {
                startOfParent()
                centerVertically()
            },
        )
        add(
            hideKeyboardButton,
            lParams(buttonSize, buttonSize) {
                endOfParent()
                centerVertically()
            },
        )
        add(
            animator,
            lParams(matchConstraints, matchParent) {
                after(menuButton)
                before(hideKeyboardButton)
                centerVertically()
            },
        )
    }

    fun updateState(state: State) {
        Timber.d("Switch always ui to $state")
        animator.displayedChild = state.ordinal
        currentState = state
    }

    /** Restyles the toolbar area after a scheme switch. */
    fun refreshColors() {
        menuButton.refreshColors()
        hideKeyboardButton.refreshColors()
        clipboardUi.refreshColors()
    }
}
