/*
 * SPDX-FileCopyrightText: 2015 - 2025 Rime community
 * SPDX-License-Identifier: GPL-3.0-or-later
 */

package io.github.zhis.zime.ime.core

import android.annotation.SuppressLint
import android.graphics.Outline
import android.graphics.Path
import android.graphics.Rect
import android.os.Build
import android.view.ContextThemeWrapper
import android.view.View
import android.view.ViewOutlineProvider
import android.view.ViewTreeObserver
import android.view.WindowInsets
import android.view.WindowManager
import android.view.inputmethod.EditorInfo
import android.view.inputmethod.InlineSuggestionsResponse
import android.widget.ImageView
import androidx.annotation.RequiresApi
import androidx.core.content.ContextCompat
import androidx.core.view.ViewCompat
import androidx.core.view.updateLayoutParams
import androidx.lifecycle.lifecycleScope
import io.github.zhis.zime.core.CompositionProto
import io.github.zhis.zime.core.RimeMessage
import io.github.zhis.zime.daemon.RimeConnection
import io.github.zhis.zime.data.prefs.AppPrefs
import io.github.zhis.zime.data.theme.Theme
import io.github.zhis.zime.data.theme.ThemeScope
import io.github.zhis.zime.ime.bar.InputBarDelegate
import io.github.zhis.zime.ime.broadcast.EnterKeyDisplayDelegate
import io.github.zhis.zime.ime.broadcast.InputBroadcastReceiver
import io.github.zhis.zime.ime.broadcast.InputBroadcaster
import io.github.zhis.zime.ime.candidates.compact.CompactCandidateDelegate
import io.github.zhis.zime.ime.candidates.popup.PopupCandidatesMode
import io.github.zhis.zime.ime.composition.PreeditDelegate
import io.github.zhis.zime.ime.keyboard.CommonKeyboardActionListener
import io.github.zhis.zime.ime.keyboard.FloatingKeyboardDelegate
import io.github.zhis.zime.ime.keyboard.FloatingKeyboardGeometry
import io.github.zhis.zime.ime.keyboard.KeyboardPage
import io.github.zhis.zime.ime.keyboard.KeyboardPrefs.isLandscapeMode
import io.github.zhis.zime.ime.page.InputHost
import io.github.zhis.zime.ime.page.InputNavigator
import io.github.zhis.zime.ime.page.InputPage
import io.github.zhis.zime.ime.page.InputPageFactory
import io.github.zhis.zime.ime.page.InputRoute
import io.github.zhis.zime.ime.page.TrimeInputPageFactory
import io.github.zhis.zime.ime.popup.PopupDelegate
import io.github.zhis.zime.ime.symbol.LiquidPage
import kotlinx.coroutines.Job
import kotlinx.coroutines.launch
import org.kodein.di.DI
import org.kodein.di.DIAware
import org.kodein.di.allInstances
import org.kodein.di.bindInstance
import org.kodein.di.bindSingleton
import org.kodein.di.instance
import splitties.dimensions.dp
import splitties.views.dsl.constraintlayout.above
import splitties.views.dsl.constraintlayout.below
import splitties.views.dsl.constraintlayout.bottomOfParent
import splitties.views.dsl.constraintlayout.centerHorizontally
import splitties.views.dsl.constraintlayout.centerInParent
import splitties.views.dsl.constraintlayout.constraintLayout
import splitties.views.dsl.constraintlayout.endOfParent
import splitties.views.dsl.constraintlayout.lParams
import splitties.views.dsl.constraintlayout.startOfParent
import splitties.views.dsl.constraintlayout.topOfParent
import splitties.views.dsl.core.add
import splitties.views.dsl.core.imageView
import splitties.views.dsl.core.matchParent
import splitties.views.dsl.core.view
import splitties.views.dsl.core.wrapContent
import splitties.views.imageDrawable

/**
 * Successor of the old InputRoot
 */
@SuppressLint("ViewConstructor", "ClickableViewAccessibility")
class InputView(
    service: TrimeInputMethodService,
    rime: RimeConnection,
    scope: ThemeScope,
) : BaseInputView(service, rime, scope),
    DIAware {
    private val keyboardBackground =
        imageView {
            scaleType = ImageView.ScaleType.CENTER_CROP
        }
    private val placeholderListener = OnClickListener { }

    private val prefs = AppPrefs.defaultInstance()

    private var glassBlurWindow: GlassBlurWindow? = null
    private var blurAvailabilityListener: java.util.function.Consumer<Boolean>? = null

    private val globalLayoutListener = ViewTreeObserver.OnGlobalLayoutListener { updateGlassWindow() }

    @Suppress("DEPRECATION")
    private val keyboardTopOutlineProvider =
        object : ViewOutlineProvider() {
            override fun getOutline(
                view: View,
                outline: Outline,
            ) {
                val width = view.width
                val height = view.height
                if (!KeyboardGlass.roundedTop || floatingKeyboard.isActive || width <= 0 || height <= 0) {
                    outline.setRect(0, 0, width, height)
                    return
                }
                val radius =
                    (KeyboardGlass.TOP_CORNER_RADIUS_DP * resources.displayMetrics.density)
                        .coerceAtMost(minOf(width, height) / 2f)
                if (radius <= 0f) {
                    outline.setRect(0, 0, width, height)
                    return
                }
                val path =
                    Path().apply {
                        moveTo(0f, radius)
                        arcTo(0f, 0f, radius * 2f, radius * 2f, 180f, 90f, false)
                        lineTo(width - radius, 0f)
                        arcTo(width - radius * 2f, 0f, width.toFloat(), radius * 2f, -90f, 90f, false)
                        lineTo(width.toFloat(), height.toFloat())
                        lineTo(0f, height.toFloat())
                        close()
                    }
                outline.setConvexPath(path)
            }
        }

    private var dockedBottomInset = 0

    private val navBarBottomInset: Int
        get() = if (floatingKeyboard.isActive) floatingKeyboard.systemInsets.bottom else dockedBottomInset

    private val bottomPaddingSpace =
        view(::View) {
            isFocusable = false
            setOnClickListener(placeholderListener)
        }

    private val hideBarByPreference by prefs.keyboard.hideInputBar

    private var lastKeyboardHeightPx = 0

    /** The bar occupies the same height on every page, so the window never resizes on a switch. */
    private val barSlotHeightPx: Int
        get() {
            if (hideBarByPreference) return 0
            val base = dp(inputBar.themedHeight)
            return if (floatingKeyboard.isActive) floatingKeyboard.scaledPx(base) else base
        }

    private fun syncHostHeight() {
        if (lastKeyboardHeightPx <= 0) return
        pageHost.setTotalHeight(lastKeyboardHeightPx + barSlotHeightPx)
    }

    private val updateWindowViewHeightJob: Job

    override val di = DI {
        bindInstance<InputView> { this@InputView }
        bindInstance<ContextThemeWrapper> { themedContext }
        bindInstance<ThemeScope> { scope }
        bindInstance<Theme> { scope.theme }
        bindInstance<TrimeInputMethodService> { service }
        bindInstance<RimeConnection> { rime }
        bindSingleton { InputBroadcaster() }
        bindSingleton { FloatingKeyboardDelegate(di) }
        bindSingleton { PopupDelegate(di) }
        bindSingleton { EnterKeyDisplayDelegate(di) }
        bindSingleton { PreeditDelegate(di) }
        bindSingleton { CommonKeyboardActionListener(di) }
        bindSingleton { InputHost(di) }
        bindSingleton<InputPageFactory> { TrimeInputPageFactory(di) }
        bindSingleton { InputNavigator(di) }
        bindSingleton { InputBarDelegate(di) }
        bindSingleton { CompactCandidateDelegate(di) }
        bindSingleton { KeyboardPage(di) }
        bindSingleton { LiquidPage(di) }
    }

    private val broadcaster: InputBroadcaster by instance()
    private val floatingKeyboard: FloatingKeyboardDelegate by instance()
    private val popup: PopupDelegate by instance()
    private val enterKeyDisplay: EnterKeyDisplayDelegate by instance()
    private val preedit: PreeditDelegate by instance()
    private val pageHost: InputHost by instance()
    private val navigator: InputNavigator by instance()
    private val inputBar: InputBarDelegate by instance()
    private val keyboardPage: KeyboardPage by instance()
    private val liquidPage: LiquidPage by instance()

    private val candidatesMode by AppPrefs.defaultInstance().candidates.mode

    private val keyboardSidePadding = theme.style.keyboardPadding
    private val keyboardSidePaddingLandscape = theme.style.keyboardPaddingLand
    private val keyboardBottomPadding = theme.style.keyboardPaddingBottom
    private val keyboardBottomPaddingLandscape = theme.style.keyboardPaddingLandBottom

    private val keyboardSidePaddingPx: Int
        get() {
            // The floating card uses the portrait padding and zooms with it.
            val value =
                if (!floatingKeyboard.isActive && context.isLandscapeMode()) {
                    keyboardSidePaddingLandscape
                } else {
                    keyboardSidePadding
                }
            val base = dp(value)
            return if (floatingKeyboard.isActive) floatingKeyboard.scaledPx(base) else base
        }

    private var lastAppearanceState = Triple(false, false, false)

    private var lastKeyboardWidth = 0
    private var lastKeyboardHeight = 0

    private fun broadcastKeyAppearanceUpdate() {
        val composing = rime.run { statusCached.isComposing }
        val hasMenu = rime.run { hasMenu }
        val paging = rime.run { paging }
        val current = Triple(composing, hasMenu, paging)
        if (current != lastAppearanceState) {
            lastAppearanceState = current
            broadcaster.onKeyAppearanceUpdate(current.first, current.second, current.third)
        }
    }

    private val keyboardBottomPaddingPx: Int
        get() {
            // The floating card uses the portrait padding and zooms with it.
            val value =
                if (!floatingKeyboard.isActive && context.isLandscapeMode()) {
                    keyboardBottomPaddingLandscape
                } else {
                    keyboardBottomPadding
                }
            val base = dp(value)
            return if (floatingKeyboard.isActive) floatingKeyboard.scaledPx(base) else base
        }

    /** The floating card's chrome height at 100%, before the key area. */
    private val floatingBaseFixedHeightPx: Int
        get() = dp(FloatingKeyboardGeometry.DRAG_HANDLE_HEIGHT_DP) +
            // The limit is computed against the card at 100%, so the bar enters
            // it unscaled; `barSlotHeightPx` follows the current scale.
            (if (hideBarByPreference) 0 else dp(inputBar.themedHeight)) +
            dp(keyboardBottomPadding)

    val keyboardView: View
    private var keyboardViewReady = false

    /** Restyles colors after a scheme switch without rebuilding the view tree. */
    fun refreshColors() {
        updateGlassState()
        applyGlassAlpha()
        refreshKeyboardBackground()
        floatingKeyboard.refreshColors()
        popup.refreshColors()
        inputBar.refreshColors()
        preedit.refreshColors()
        // Restyles every page that has a view, including the ones cached below
        // the current route; a page built later picks up the new scheme itself.
        pageHost.refreshColors()
        keyboardPage.refreshColors()
        applyKeyboardShape()
        updateGlassWindow()
    }

    /** Samples `keyboard_background` for the current keyboard size. */
    private fun refreshKeyboardBackground() {
        val width = keyboardView.width
        val height = keyboardView.height
        if (width <= 0 || height <= 0) return
        keyboardBackground.imageDrawable = scope.drawable("keyboard_background", width, height)
        keyboardBackground.alpha = KeyboardGlass.backgroundAlpha
    }

    private fun updateGlassState() {
        KeyboardGlass.refresh(context, scope, floatingKeyboard.isActive)
    }

    private fun applyGlassAlpha() {
        keyboardBackground.alpha = KeyboardGlass.backgroundAlpha
    }

    /** Re-reads glass preferences and restyles the layers drawn over the blur. */
    private fun refreshGlass() {
        if (!keyboardViewReady) return
        updateGlassState()
        applyGlassAlpha()
        inputBar.refreshColors()
        pageHost.refreshColors()
        keyboardPage.refreshColors()
        applyKeyboardShape()
        updateGlassWindow()
    }

    /** Top corners are clipped only while docked; the floating card owns its own outline. */
    private fun applyKeyboardShape() {
        if (!keyboardViewReady || floatingKeyboard.isActive) return
        val rounded = KeyboardGlass.roundedTop
        keyboardView.clipToOutline = rounded
        keyboardView.outlineProvider = if (rounded) keyboardTopOutlineProvider else null
        keyboardView.invalidateOutline()
    }

    /** Keeps the system blur window under the docked keyboard rectangle. */
    private fun updateGlassWindow() {
        if (!keyboardViewReady || Build.VERSION.SDK_INT < Build.VERSION_CODES.S) return
        val active = KeyboardGlass.backdropActive && !floatingKeyboard.isActive
        if (!active || visibility != VISIBLE || !isShown || keyboardView.width <= 0 || keyboardView.height <= 0) {
            glassBlurWindow?.setVisible(false)
            return
        }
        val win = runCatching { service.window.window }.getOrNull() ?: return
        val parent = win.decorView
        val token = parent.windowToken ?: return
        val blurWindow = glassBlurWindow ?: ImeGlassBlurWindow(context).also { glassBlurWindow = it }
        blurWindow.configure(true, KeyboardGlass.blurRadiusPx, KeyboardGlass.blurCornerRadiusPx)
        val location = IntArray(2)
        keyboardView.getLocationInWindow(location)
        blurWindow.setRegion(
            Rect(
                location[0],
                location[1],
                location[0] + keyboardView.width,
                location[1] + keyboardView.height,
            ),
        )
        blurWindow.setVisible(true)
        blurWindow.update(parent, token)
    }

    private fun setupBlurAvailabilityListener() {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.S || blurAvailabilityListener != null) return
        runCatching {
            val manager = context.getSystemService(WindowManager::class.java) ?: return
            val listener =
                java.util.function.Consumer<Boolean> {
                    ContextCompat.getMainExecutor(context).execute { refreshGlass() }
                }
            blurAvailabilityListener = listener
            manager.addCrossWindowBlurEnabledListener(ContextCompat.getMainExecutor(context), listener)
        }
    }

    private fun removeBlurAvailabilityListener() {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.S) return
        val listener = blurAvailabilityListener ?: return
        blurAvailabilityListener = null
        runCatching {
            context.getSystemService(WindowManager::class.java)
                ?.removeCrossWindowBlurEnabledListener(listener)
        }
    }

    /** Releases the built keyboards that are not currently shown. */
    fun trimMemory() {
        keyboardPage.trimCache()
    }

    init {
        floatingKeyboard.initialize()

        // MUST call before any operation. Pages manage their own subscription:
        // the host registers them when they are created.
        val receivers: List<InputBroadcastReceiver> by allInstances()
        receivers.filterNot { it is InputPage }
            .forEach { broadcaster.addReceiver(it) }

        pageHost.onPageChanged = { page ->
            inputBar.bindPage(page)
            floatingKeyboard.onPageChanged(page)
            syncHostHeight()
        }
        pageHost.barEnabled = !hideBarByPreference
        // Show the keyboard first: building the bar evaluates the theme's
        // toolbar actions, which read `KeyboardPage.currentKeyboard`, and that
        // is only set once the keyboard page builds its view.
        navigator.start()
        pageHost.setBar(inputBar.view, dp(inputBar.themedHeight))

        keyboardView =
            constraintLayout {
                isMotionEventSplittingEnabled = true
                add(
                    keyboardBackground,
                    lParams(matchParent, matchParent) {
                        centerInParent()
                    },
                )
                add(
                    floatingKeyboard.dragHandle,
                    lParams(matchParent, floatingKeyboard.dragHandleHeight) {
                        topOfParent()
                        centerHorizontally()
                    },
                )
                add(
                    floatingKeyboard.preeditHost,
                    lParams(matchParent, wrapContent) {
                        below(floatingKeyboard.dragHandle)
                        centerHorizontally()
                    },
                )
                add(
                    pageHost.view,
                    lParams {
                        startOfParent()
                        endOfParent()
                        below(floatingKeyboard.preeditHost)
                        above(bottomPaddingSpace)
                    },
                )
                add(
                    bottomPaddingSpace,
                    lParams {
                        startOfParent()
                        endOfParent()
                        bottomOfParent()
                    },
                )
                add(
                    floatingKeyboard.heightLimitHint,
                    lParams(wrapContent, wrapContent) {
                        below(floatingKeyboard.dragHandle)
                        centerHorizontally()
                    },
                )
                add(
                    floatingKeyboard.resizeHandle,
                    lParams(
                        floatingKeyboard.resizeHandleSize,
                        floatingKeyboard.resizeHandleSize,
                    ) {
                        // In the top control row, so it never covers a key.
                        endOfParent()
                        topOfParent()
                        marginEnd = floatingKeyboard.cardContentPadding
                    },
                )
            }
        keyboardViewReady = true

        // The background can only be sampled once the keyboard has a size, which
        // rotation and height changes alter.
        keyboardView.addOnLayoutChangeListener { v, _, _, _, _, _, _, _, _ ->
            if (v.width != lastKeyboardWidth || v.height != lastKeyboardHeight) {
                lastKeyboardWidth = v.width
                lastKeyboardHeight = v.height
                refreshKeyboardBackground()
            }
            updateGlassWindow()
        }

        updateGlassState()
        applyGlassAlpha()

        updateWindowViewHeightJob =
            service.lifecycleScope.launch {
                keyboardPage.currentKeyboardHeight.collect {
                    lastKeyboardHeightPx = it
                    syncHostHeight()
                }
            }

        add(
            preedit.ui.root,
            lParams(wrapContent, wrapContent) {
                above(keyboardView)
                startOfParent()
            },
        )

        add(
            keyboardView,
            lParams(matchParent, wrapContent) {
                centerHorizontally()
                bottomOfParent()
            },
        )

        floatingKeyboard.attach(this, keyboardView) { updateKeyboardSize() }
        floatingKeyboard.setOnFloatingScaleChanged { applyFloatingChrome() }

        // Must run after keyboardView has layout params; it may reset the
        // floating geometry of the card.
        updateKeyboardSize()
        // The page area's height is dynamic and must survive the layout params
        // set when adding the host to this view.
        syncHostHeight()

        add(
            popup.root,
            lParams(matchParent, matchParent) {
                centerInParent()
            },
        )
    }

    val isFloatingKeyboardActive: Boolean
        get() = floatingKeyboard.isActive

    fun getFloatingKeyboardBounds(out: Rect): Boolean = floatingKeyboard.getBounds(out)

    /** Re-applies the floating mode after the persisted preference changed. */
    fun updateFloatingMode() = floatingKeyboard.updateFloatingMode()

    /** Moves the keyboard into a floating window or back. */
    fun setFloatingMode(floating: Boolean) = floatingKeyboard.setFloatingMode(floating)

    override fun onAttachedToWindow() {
        super.onAttachedToWindow()
        keyboardView.viewTreeObserver.addOnGlobalLayoutListener(globalLayoutListener)
        setupBlurAvailabilityListener()
        refreshGlass()
    }

    override fun onVisibilityChanged(
        changedView: View,
        visibility: Int,
    ) {
        super.onVisibilityChanged(changedView, visibility)
        if (changedView === this && keyboardViewReady) {
            updateGlassWindow()
        }
    }

    override fun onWindowVisibilityChanged(visibility: Int) {
        super.onWindowVisibilityChanged(visibility)
        if (keyboardViewReady) updateGlassWindow()
    }

    override fun onSizeChanged(
        w: Int,
        h: Int,
        oldw: Int,
        oldh: Int,
    ) {
        super.onSizeChanged(w, h, oldw, oldh)
        floatingKeyboard.onSizeChanged(w, h, oldw, oldh)
    }

    private fun updateBottomPaddingMargin() {
        bottomPaddingSpace.updateLayoutParams<LayoutParams> {
            // The floating card is lifted above the navigation bar by its own
            // bottom margin; the docked keyboard reserves the inset here.
            bottomMargin = if (floatingKeyboard.isActive) 0 else navBarBottomInset
        }
    }

    /** Scales the bar and paddings; the keys are rebuilt after the gesture. */
    private fun applyFloatingChrome() {
        floatingKeyboard.applyChromeScale()
        floatingKeyboard.setBaseFixedCardHeight(floatingBaseFixedHeightPx)
        val inputBarHeight = barSlotHeightPx
        pageHost.setBarHeight(inputBarHeight)
        bottomPaddingSpace.updateLayoutParams {
            height = keyboardBottomPaddingPx
        }
        updateBottomPaddingMargin()
        val sidePadding = keyboardSidePaddingPx
        // The page content is inset by the side padding; the bar keeps its own
        // padding so its background still spans the full width.
        pageHost.setContentPadding(sidePadding, sidePadding)
        preedit.ui.root.setPadding(sidePadding, 0, sidePadding, 0)
        inputBar.view.setPadding(sidePadding, 0, sidePadding, 0)
        syncHostHeight()
    }

    private fun updateKeyboardSize() {
        floatingKeyboard.updatePreeditParent()
        applyFloatingChrome()
        floatingKeyboard.applyFloatingCollapsedState()
        if (floatingKeyboard.isActive) {
            floatingKeyboard.applyFloatingGeometry()
        } else {
            floatingKeyboard.resetFloatingGeometry()
        }
        refreshGlass()
    }

    override fun onApplyWindowInsets(insets: WindowInsets): WindowInsets {
        dockedBottomInset = getNavBarBottomInset(insets)
        floatingKeyboard.onApplyWindowInsets(insets, dockedBottomInset)
        updateBottomPaddingMargin()
        return insets
    }

    fun startInput(
        info: EditorInfo,
        restarting: Boolean = false,
    ) {
        updateEnterKeyLabel(info)
        broadcaster.onStartInput(info)
        if (!restarting) {
            navigator.resetTo(InputRoute.Keyboard)
        }
        // A manual landscape dock only lasts while the card is visible.
        floatingKeyboard.onInputViewShown()
        updateGlassWindow()
    }

    /**
     * The system back key collapses the expanded candidates instead of hiding
     * the whole input method. Other pages keep the old behaviour.
     */
    fun handleBackPressed(): Boolean = if (navigator.currentRoute is InputRoute.Candidates) navigator.back() else false

    /** Forgets a manual landscape dock once the input view is hidden. */
    fun onInputViewHidden() {
        floatingKeyboard.onInputViewHidden()
        glassBlurWindow?.setVisible(false)
    }

    fun updateEnterKeyLabel(info: EditorInfo) {
        enterKeyDisplay.updateLabelOnEditorInfo(info)
    }

    override fun handleRimeMessage(it: RimeMessage<*>) {
        when (it) {
            is RimeMessage.SchemaMessage -> {
                broadcaster.onRimeSchemaUpdated(it.data)

                navigator.resetTo(InputRoute.Keyboard)
            }

            is RimeMessage.OptionMessage -> {
                broadcaster.onRimeOptionUpdated(it.data)

                if (it.data.option == "_liquid_keyboard") {
                    ContextCompat.getMainExecutor(service).execute {
                        navigator.open(InputRoute.Liquid)
                        liquidPage.setDataByIndex(0)
                    }
                }
            }

            is RimeMessage.CompositionMessage -> {
                val data = if (candidatesMode == PopupCandidatesMode.ALWAYS_SHOW) {
                    CompositionProto()
                } else {
                    it.data
                }
                broadcaster.onCompositionUpdate(data)
            }

            is RimeMessage.BulkCandidatesMessage -> {
                broadcaster.onCandidateListUpdate(it.data)
            }

            else -> {}
        }
        broadcastKeyAppearanceUpdate()
    }

    fun updateSelection(
        start: Int,
        end: Int,
    ) {
        broadcaster.onSelectionUpdate(start, end)
    }

    @RequiresApi(Build.VERSION_CODES.R)
    fun handleInlineSuggestions(response: InlineSuggestionsResponse): Boolean = inputBar.handleInlineSuggestions(response)

    override fun onDetachedFromWindow() {
        ViewCompat.setOnApplyWindowInsetsListener(this, null)
        // cancel the notification job and clear all broadcast receivers,
        // implies that InputView should not be attached again after detached.
        updateWindowViewHeightJob.cancel()
        keyboardView.viewTreeObserver.removeOnGlobalLayoutListener(globalLayoutListener)
        removeBlurAvailabilityListener()
        glassBlurWindow?.dispose()
        glassBlurWindow = null
        navigator.disposeAll()
        popup.root.removeAllViews()
        broadcaster.clear()
        // A drag or resize may be interrupted by the window going away; the
        // next layout must not treat the card as still being changed.
        floatingKeyboard.onDetachedFromWindow()
        super.onDetachedFromWindow()
    }
}
