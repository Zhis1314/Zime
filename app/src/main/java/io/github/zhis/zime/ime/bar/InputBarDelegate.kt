/*
 * SPDX-FileCopyrightText: 2015 - 2025 Rime community
 * SPDX-License-Identifier: GPL-3.0-or-later
 */

package io.github.zhis.zime.ime.bar

import android.os.Build
import android.util.Size
import android.view.ContextThemeWrapper
import android.view.View
import android.view.ViewGroup
import android.view.inputmethod.EditorInfo
import android.view.inputmethod.InlineSuggestion
import android.view.inputmethod.InlineSuggestionsResponse
import android.widget.ViewAnimator
import android.widget.inline.InlineContentView
import androidx.annotation.Keep
import androidx.annotation.RequiresApi
import androidx.lifecycle.lifecycleScope
import io.github.zhis.zime.R
import io.github.zhis.zime.core.Candidates
import io.github.zhis.zime.data.clip.ClipboardEntity
import io.github.zhis.zime.data.clip.ClipboardHelper
import io.github.zhis.zime.data.prefs.AppPrefs
import io.github.zhis.zime.data.theme.Theme
import io.github.zhis.zime.data.theme.ThemeScope
import io.github.zhis.zime.ime.bar.ui.AlwaysUi
import io.github.zhis.zime.ime.bar.ui.CandidateUi
import io.github.zhis.zime.ime.bar.ui.TabUi
import io.github.zhis.zime.ime.broadcast.InputBroadcastReceiver
import io.github.zhis.zime.ime.candidates.compact.CompactCandidateDelegate
import io.github.zhis.zime.ime.core.KeyboardGlass
import io.github.zhis.zime.ime.core.TrimeInputMethodService
import io.github.zhis.zime.ime.keyboard.CommonKeyboardActionListener
import io.github.zhis.zime.ime.keyboard.KeyBehavior
import io.github.zhis.zime.ime.page.InputNavigator
import io.github.zhis.zime.ime.page.InputPage
import io.github.zhis.zime.ime.page.InputRoute
import io.github.zhis.zime.ui.main.ClipEditActivity
import io.github.zhis.zime.util.AppUtils
import kotlinx.coroutines.Job
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.suspendCancellableCoroutine
import org.kodein.di.DI
import org.kodein.di.DIAware
import org.kodein.di.instance
import splitties.dimensions.dp
import splitties.views.dsl.core.add
import splitties.views.dsl.core.lParams
import splitties.views.dsl.core.matchParent
import java.util.concurrent.Executor
import kotlin.coroutines.resume
import kotlin.math.min

class InputBarDelegate(override val di: DI) :
    DIAware,
    InputBroadcastReceiver {
    private val context: ContextThemeWrapper by instance()
    private val service: TrimeInputMethodService by instance()
    private val scope: ThemeScope by instance()
    private val theme: Theme get() = scope.theme
    private val navigator: InputNavigator by instance()
    private val commonKeyboardActionListener: CommonKeyboardActionListener by instance()
    private val candidate: CompactCandidateDelegate by instance()

    val themedHeight = theme.style.run { candidateViewHeight + commentHeight }

    private val prefs = AppPrefs.defaultInstance()

    private val clipboardSuggestion by prefs.clipboard.clipboardSuggestion

    private val clipboardSuggestionTimeout by prefs.clipboard.clipboardSuggestionTimeout

    private val clipboardMaskSensitive by prefs.clipboard.clipboardMaskSensitive

    private var clipboardTimeoutJob: Job? = null

    private var isClipboardFresh: Boolean = false
    private var isInlineSuggestionPresent: Boolean = false

    @Keep
    private val onClipboardUpdateListener = ClipboardHelper.OnClipboardUpdateListener {
        if (!clipboardSuggestion) return@OnClipboardUpdateListener
        service.lifecycleScope.launch {
            if (it.text.isEmpty()) {
                isClipboardFresh = false
            } else {
                alwaysUi.clipboardUi.text.text = if (it.sensitive && clipboardMaskSensitive) {
                    ClipboardEntity.BULLET.repeat(min(42, it.text.length))
                } else {
                    it.text.take(42)
                }
                isClipboardFresh = true
                launchClipboardTimeoutJob()
            }
            evalAlwaysUiState()
        }
    }

    private fun launchClipboardTimeoutJob() {
        clipboardTimeoutJob?.cancel()
        val timeout = clipboardSuggestionTimeout * 1000L
        if (timeout < 0L) return
        clipboardTimeoutJob = service.lifecycleScope.launch {
            delay(timeout)
            isClipboardFresh = false
            clipboardTimeoutJob = null
            evalAlwaysUiState()
        }
    }

    private fun evalAlwaysUiState() {
        val newState =
            when {
                isClipboardFresh -> AlwaysUi.State.Clipboard
                isInlineSuggestionPresent -> AlwaysUi.State.InlineSuggestion
                else -> AlwaysUi.State.Toolbar
            }
        if (newState == alwaysUi.currentState) return
        alwaysUi.updateState(newState)
    }

    private val swipeDownHideKeyboardCallback: ((KeyBehavior) -> Unit) = { d ->
        if (d == KeyBehavior.SWIPE_DOWN) {
            service.requestHideSelf(0)
        }
    }

    private val alwaysUi: AlwaysUi by lazy {
        AlwaysUi(context, scope) { action ->
            // A touch that started on the toolbar can finish after candidates replace it.
            // ViewAnimator keeps that touch target even when its child becomes GONE.
            if (barStateMachine.currentState != InputBarStateMachine.State.Always) return@AlwaysUi
            if (action.isNotEmpty()) {
                commonKeyboardActionListener.listener.onAction(theme.resolveAction(action))
            } else {
                navigator.open(InputRoute.Clipboard())
            }
        }.apply {
            hideKeyboardButton.apply {
                setOnClickListener { service.requestHideSelf(0) }
                onSwipe = swipeDownHideKeyboardCallback
            }
            clipboardUi.suggestionView.apply {
                setOnClickListener {
                    val content = ClipboardHelper.lastEntity?.text
                    content?.let { service.commitText(it) }
                    dismissClipboardSuggestion()
                }
                setOnLongClickListener {
                    ClipboardHelper.lastEntity?.let {
                        AppUtils.launchClipEdit(context, it.id, ClipEditActivity.FROM_CLIPBOARD)
                    }
                    true
                }
            }
            clipboardUi.dismiss.setOnClickListener {
                dismissClipboardSuggestion()
            }
        }
    }

    private fun dismissClipboardSuggestion() {
        clipboardTimeoutJob?.cancel()
        clipboardTimeoutJob = null
        isClipboardFresh = false
        evalAlwaysUiState()
    }

    private val candidateUi by lazy {
        CandidateUi(context, scope, candidate.view).apply {
            unrollButton.apply {
                onSwipe = swipeDownHideKeyboardCallback
            }
        }
    }

    private val tabUi by lazy {
        TabUi(context, scope)
    }

    private val barStateMachine =
        InputBarStateMachine.new {
            switchUiByState(it)
        }

    private fun initUnrollButton() {
        candidateUi.unrollButton.setOnClickListener {
            navigator.open(InputRoute.Candidates)
        }
        candidateUi.unrollButton.setIcon(R.drawable.ic_baseline_expand_more_24)
    }

    init {
        initUnrollButton()
        candidate.onCanExpandChanged = { enabled ->
            candidateUi.unrollButton.visibility = if (enabled) View.VISIBLE else View.INVISIBLE
        }
    }

    override fun onCandidateListUpdate(data: Candidates.Bulk) {
        barStateMachine.push(
            InputBarStateMachine.TransitionEvent.CandidatesUpdated,
            InputBarStateMachine.BooleanKey.CandidateEmpty to data.candidates.isEmpty(),
        )
    }

    private fun switchUiByState(state: InputBarStateMachine.State) {
        val index = state.ordinal
        if (view.displayedChild == index) return
        val new = view.getChildAt(index)
        if (new != tabUi.root) {
            tabUi.setBackButtonOnClickListener { }
            tabUi.setTitle("")
            tabUi.removeExternal()
        }
        view.displayedChild = index
    }

    val view by lazy {
        ViewAnimator(context).apply {
            background =
                KeyboardGlass.applyBackgroundAlpha(
                    scope.decorDrawable(
                        "candidate_background",
                        "candidate_border_color",
                        dp(theme.style.candidateBorder),
                        dp(theme.style.candidateBorderRound),
                    ),
                )
            add(alwaysUi.root, lParams(matchParent, matchParent))
            add(candidateUi.root, lParams(matchParent, matchParent))
            add(tabUi.root, lParams(matchParent, matchParent))

            evalAlwaysUiState()
            ClipboardHelper.addOnUpdateListener(onClipboardUpdateListener)
        }
    }

    /** Restyles the bar after a scheme switch without rebuilding its views. */
    fun refreshColors() {
        view.background =
            KeyboardGlass.applyBackgroundAlpha(
                scope.decorDrawable(
                    "candidate_background",
                    "candidate_border_color",
                    context.dp(theme.style.candidateBorder),
                    context.dp(theme.style.candidateBorderRound),
                ),
            )
        alwaysUi.refreshColors()
        candidateUi.refreshColors()
        // the compact candidate rows live inside candidateUi and re-bind via the delegate
        candidate.refreshColors()
        tabUi.refreshColors()
    }

    override fun onStartInput(info: EditorInfo) {
        evalAlwaysUiState()
    }

    /**
     * Binds the bar to the page on screen. The host calls this after a page was
     * shown, so the bar no longer depends on broadcast event ordering.
     */
    fun bindPage(page: InputPage?) {
        // Whether the bar is shown at all is the host's decision; here only its
        // contents are bound, so both happen in the same layout pass.
        val spec = page?.takeIf { it.showsBar }?.barSpec()
        if (spec == null) {
            barStateMachine.push(InputBarStateMachine.TransitionEvent.PageHidden)
            return
        }
        // Another page with a bar may have left its extra view behind; the
        // state machine only clears it when the bar leaves the tab state.
        tabUi.removeExternal()
        tabUi.setTitle(spec.title)
        tabUi.setBackButtonOnClickListener { navigator.back() }
        spec.external?.let { tabUi.addExternal(it, spec.showTitle) }
        barStateMachine.push(InputBarStateMachine.TransitionEvent.PageWithBarShown)
    }

    private val suggestionSize by lazy {
        Size(ViewGroup.LayoutParams.WRAP_CONTENT, context.dp(themedHeight))
    }

    private val directExecutor by lazy {
        Executor { it.run() }
    }

    @RequiresApi(Build.VERSION_CODES.R)
    fun handleInlineSuggestions(response: InlineSuggestionsResponse): Boolean {
        val suggestions = response.inlineSuggestions
        if (suggestions.isEmpty()) {
            isInlineSuggestionPresent = false
            return true
        }
        var pinned: InlineSuggestion? = null
        val scrollable = mutableListOf<InlineSuggestion>()
        var extraPinnedCount = 0
        suggestions.forEach {
            if (it.info.isPinned) {
                if (pinned == null) {
                    pinned = it
                } else {
                    scrollable.add(extraPinnedCount++, it)
                }
            } else {
                scrollable.add(it)
            }
        }
        service.lifecycleScope.launch {
            alwaysUi.inlineSuggestionsUi.setPinnedView(
                pinned?.let { inflateInlineContentView(it) },
            )
        }
        service.lifecycleScope.launch {
            val views = scrollable.map { s ->
                service.lifecycleScope.async {
                    inflateInlineContentView(s)
                }
            }.awaitAll()
            alwaysUi.inlineSuggestionsUi.setScrollableViews(views)
        }
        isInlineSuggestionPresent = true
        evalAlwaysUiState()
        return true
    }

    @RequiresApi(Build.VERSION_CODES.R)
    private suspend fun inflateInlineContentView(suggestion: InlineSuggestion): InlineContentView? = suspendCancellableCoroutine { c ->
        // callback view might be null
        suggestion.inflate(context, suggestionSize, directExecutor) { v ->
            c.resume(v)
        }
    }
}
