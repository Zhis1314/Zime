/*
 * SPDX-FileCopyrightText: 2015 - 2026 Rime community
 * SPDX-License-Identifier: GPL-3.0-or-later
 */

package io.github.zhis.zime.ime.keyboard

import android.annotation.SuppressLint
import android.content.Context
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.PorterDuff
import android.graphics.PorterDuffColorFilter
import android.graphics.Rect
import android.graphics.drawable.GradientDrawable
import android.view.KeyEvent
import com.mikepenz.iconics.IconicsDrawable
import com.mikepenz.iconics.utils.sizeDp
import io.github.zhis.zime.R
import io.github.zhis.zime.data.theme.Theme
import io.github.zhis.zime.ime.core.KeyboardGlass
import io.github.zhis.zime.ime.core.TrimeInputMethodService
import io.github.zhis.zime.ime.popup.PopupAction
import io.github.zhis.zime.ime.popup.PopupDelegate
import io.github.zhis.zime.util.sp
import splitties.dimensions.dp
import kotlin.math.abs
import kotlin.math.roundToInt

@SuppressLint("ClickableViewAccessibility", "ViewConstructor")
class KeyView(
    context: Context,
    private val theme: Theme,
    private val key: Key,
    private val keyboard: Keyboard,
    private val keyboardView: KeyboardView,
    private val keyboardActionListener: KeyboardActionListener,
) : GestureFrame(context) {

    private val service: TrimeInputMethodService
        get() = keyboardView.service

    private val popup: PopupDelegate
        get() = keyboardView.popup

    private val deletedTextBuffer = ArrayDeque<String>()

    private val holdKeyboardId = key.longClick?.takeIf { it.isHoldKeyboard }?.select ?: ""
    private var holdKeyboardActive = false
    private val holdLocation = IntArray(2)

    private var touchpadActive = false

    private var keyPressed = false
    override fun isPressed(): Boolean = keyPressed

    private val textPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        textAlign = Paint.Align.CENTER
    }
    private val symbolPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        textAlign = Paint.Align.CENTER
    }

    private var cachedIcon: IconicsDrawable? = null
    private var cachedIconName: String? = null
    private val shiftIconNormal by lazy { context.getDrawable(R.drawable.ic_shift_normal)!! }
    private val shiftIconActive by lazy { context.getDrawable(R.drawable.ic_shift_active)!! }
    private val shiftIconLocked by lazy { context.getDrawable(R.drawable.ic_shift_locked)!! }

    private val cachedLocation = intArrayOf(0, 0)
    private val cachedBounds = Rect()

    private val labelFontMetrics = Paint.FontMetrics()
    private var labelMetricsSize = Float.NaN
    private val symbolFontMetrics = Paint.FontMetrics()
    private var symbolMetricsSize = Float.NaN
    private var cachedSymbolText: String? = null
    private var cachedSymbolLines: List<String> = emptyList()
    private var iconColorFilter: PorterDuffColorFilter? = null
    private var iconColorFilterColor = 0
    private var emojiColorFilter: PorterDuffColorFilter? = null
    private var emojiColorFilterColor = 0

    fun updateBounds() {
        val (x, y) = cachedLocation.also { getLocationInWindow(it) }
        cachedBounds.set(x + key.extraWidthLeft, y, x + width - key.extraWidthRight, y + height)
    }

    init {
        setWillNotDraw(false)
        isRepeatable = key.click?.isRepeatable ?: false
        isSlideCursor = key.click?.isSlideCursor ?: false
        isSlideDelete = key.click?.isSlideDelete ?: false
        hasLongPress = key.hasAction(KeyBehavior.LONG_CLICK)
        hasDouble = key.hasAction(KeyBehavior.DOUBLE_CLICK)
        hasLazyDouble = key.hasAction(KeyBehavior.LAZY_DOUBLE_CLICK)
        hasPopup = key.popup.isNotEmpty()

        onPress = {
            if (keyboard.firstPressedKeyIndex == -1) keyboard.firstPressedKeyIndex = id
            touchpadActive = false
            setPressedState(true)
            key.getCode(KeyBehavior.CLICK).let { keyboardActionListener.onPress(it) }
            showPopupPreview()
        }

        onRelease = { behavior, isFromLongPress ->
            if (touchpadActive) {
                touchpadActive = false
                invalidate()
                setPressedState(false)
                dismissPopupPreview()
            } else if (holdKeyboardActive) {
                holdKeyboardActive = false
                keyboardView.finishTemporaryKeyboard(commit = true)
                setPressedState(false)
                dismissPopupPreview()
            } else if (isFromLongPress) {
                if (hasPopup) {
                    val triggerAction = PopupAction.TriggerAction(id)
                    popup.listener.onPopupAction(triggerAction)
                    triggerAction.outAction?.let { action ->
                        keyboardActionListener.onAction(theme.resolveAction(action))
                        dismissPopupPreview()
                    }
                    setPressedState(false)
                } else if (isRepeatable) {
                    key.getAction(KeyBehavior.CLICK)?.let { processKeyAction(it, KeyBehavior.CLICK) }
                }
            } else {
                when (behavior) {
                    KeyBehavior.CLICK -> {
                        val pressedIdx = keyboard.firstPressedKeyIndex
                        val actionBehavior = if (pressedIdx != -1 && pressedIdx != id) KeyBehavior.COMBO else behavior
                        key.getAction(actionBehavior)?.let { processKeyAction(it, actionBehavior) }
                    }

                    KeyBehavior.DOUBLE_CLICK, KeyBehavior.LAZY_DOUBLE_CLICK,
                    KeyBehavior.SWIPE_UP, KeyBehavior.SWIPE_DOWN, KeyBehavior.SWIPE_LEFT, KeyBehavior.SWIPE_RIGHT,
                    ->
                        key.getAction(behavior)?.let { processKeyAction(it, behavior) }

                    else -> {}
                }

                setPressedState(false)
                dismissPopupPreview()
            }
            if (keyboard.firstPressedKeyIndex == id) keyboard.firstPressedKeyIndex = -1
        }

        onSwipe = { direction ->
            setPressedState(true)
            showPopupPreview(direction)
        }

        onSlide = { deltaX, deltaY, _, _ ->
            if (isSlideCursor && touchpadActive) {
                if (deltaX != 0) {
                    val action = theme.resolveAction(if (deltaX > 0) "Right" else "Left")
                    repeat(abs(deltaX)) { keyboardActionListener.onAction(action) }
                }
                if (deltaY != 0) {
                    val action = theme.resolveAction(if (deltaY > 0) "Down" else "Up")
                    repeat(abs(deltaY)) { keyboardActionListener.onAction(action) }
                }
            } else if (isSlideDelete) {
                val ic = service.currentInputConnection
                when {
                    deltaX < 0 -> {
                        val beforeText = ic.getTextBeforeCursor(1, 0) ?: ""
                        if (beforeText.isNotEmpty()) {
                            deletedTextBuffer.addFirst(beforeText.toString())
                            ic.deleteSurroundingText(1, 0)
                        }
                    }

                    deltaX > 0 -> {
                        if (deletedTextBuffer.isNotEmpty()) {
                            ic.commitText(deletedTextBuffer.removeFirst(), 1)
                        }
                    }
                }
            }
        }

        onLongClick = {
            if (isSlideCursor) {
                dismissPopupPreview()
                touchpadActive = true
                invalidate()
            } else if (holdKeyboardId.isNotEmpty()) {
                dismissPopupPreview()
                holdKeyboardActive = keyboardView.beginTemporaryKeyboard(holdKeyboardId)
            } else if (key.popup.isNotEmpty()) {
                dismissPopupPreview()
                showPopupKeyboard()
            } else if (hasLongPress) {
                key.getAction(KeyBehavior.LONG_CLICK)?.let {
                    processKeyAction(it, KeyBehavior.LONG_CLICK)
                    setPressedState(false)
                    dismissPopupPreview()
                }
            }
        }

        onMove = { x, y, isLongPress ->
            if (holdKeyboardActive) {
                if (isLongPress) {
                    getLocationInWindow(holdLocation)
                    keyboardView.updateTemporaryKeyboardSelection(holdLocation[0] + x, holdLocation[1] + y)
                }
            } else if (isLongPress && hasPopup) {
                popup.listener.onPopupAction(PopupAction.ChangeFocusAction(id, x, y))
            }
        }

        onCancel = {
            if (touchpadActive) {
                touchpadActive = false
                invalidate()
            }
            if (holdKeyboardActive) {
                holdKeyboardActive = false
                keyboardView.cancelTemporaryKeyboard()
            }
            deletedTextBuffer.clear()
            setPressedState(false)
            dismissPopupPreview()
        }
    }

    fun performClickAction() {
        key.getAction(KeyBehavior.CLICK)?.let { processKeyAction(it, KeyBehavior.CLICK) }
    }

    fun setPressedState(pressed: Boolean) {
        if (keyPressed != pressed) {
            keyPressed = pressed
            if (pressed) {
                key.onPressed()
            } else {
                key.onReleased()
            }
            invalidate()
        }
    }

    private fun processKeyAction(action: KeyAction, behavior: KeyBehavior) {
        if (action.isModifierKey) {
            keyboard.clickModifierKey(
                action.isShiftLock xor (behavior == KeyBehavior.LONG_CLICK),
                action.modifierKeyOnMask,
            )
            keyboardView.invalidateAllKeys()
            return
        }

        keyboardActionListener.onAction(action)

        val hookArrow = if (keyboardView.hookShiftArrow) {
            when (action.code) {
                in KeyEvent.KEYCODE_DPAD_UP..KeyEvent.KEYCODE_DPAD_RIGHT -> true
                KeyEvent.KEYCODE_MOVE_HOME, KeyEvent.KEYCODE_MOVE_END -> true
                else -> false
            }
        } else {
            false
        }

        if (!hookArrow) {
            if (keyboard.refreshModifier()) {
                keyboardView.invalidateAllKeys()
            }
        }
    }

    private fun showPopupKeyboard() {
        val popupKeys = key.popup
        if (popupKeys.isEmpty()) return

        popup.listener.onPopupAction(
            PopupAction.ShowKeyboardAction(id, popupKeys, popupBounds()),
        )
    }

    private fun showPopupPreview(behavior: KeyBehavior = KeyBehavior.CLICK) {
        // 26 键中英全键盘统一用按键气泡，不再走主题的 popup 提示
        if (keyboardView.showKeyFeedback) {
            showKeyFeedback(behavior)
            return
        }
        if (!keyboardView.popupOnKeyPress) return
        key.getPreviewText(behavior).takeIf { it.isNotEmpty() }?.let { previewText ->
            val context = if (previewText.isIconFont) {
                previewText
            } else {
                String(Character.toChars(previewText.codePointAt(0)))
            }
            popup.listener.onPopupAction(PopupAction.PreviewAction(id, context, popupBounds()))
        }
    }

    private fun showKeyFeedback(behavior: KeyBehavior) {
        if (behavior == KeyBehavior.CLICK) {
            // 功能键单击不弹气泡
            if (!key.isCharacterKey) {
                dismissKeyFeedback()
                return
            }
        } else if (!key.hasAction(behavior)) {
            // 没有绑定该滑动的功能键(或字符键)不弹
            return
        }
        val content = key.getPreviewText(behavior)
        if (content.isEmpty()) {
            if (behavior == KeyBehavior.CLICK) dismissKeyFeedback()
            return
        }
        popup.listener.onPopupAction(
            PopupAction.KeyFeedbackAction(
                viewId = id,
                content = content,
                bounds = popupBounds(),
                backColor = key.getBubbleBackColor(),
                textColor = key.getBubbleTextColor(),
                radius = key.roundCorner,
            ),
        )
    }

    /**
     * Refreshes the bounds instead of reusing the last popup position: moving
     * the floating card translates an ancestor without laying the keys out
     * again.
     */
    private fun popupBounds(): Rect {
        updateBounds()
        return cachedBounds
    }

    private fun dismissPopupPreview() {
        popup.listener.onPopupAction(
            PopupAction.DismissAction(id),
        )
        dismissKeyFeedback()
    }

    private fun dismissKeyFeedback() {
        popup.listener.onPopupAction(PopupAction.DismissKeyFeedbackAction)
    }

    override fun onMeasure(widthMeasureSpec: Int, heightMeasureSpec: Int) {
        val totalWidth = key.width + key.extraWidthLeft + key.extraWidthRight
        val desiredWidth = totalWidth + paddingLeft + paddingRight
        val desiredHeight = key.height + paddingTop + paddingBottom

        setMeasuredDimension(
            resolveSize(desiredWidth, widthMeasureSpec),
            resolveSize(desiredHeight, heightMeasureSpec),
        )
    }

    override fun onDraw(canvas: Canvas) {
        super.onDraw(canvas)

        drawBackground(canvas, key)
        if (touchpadActive) return

        val label = key.getLabel().let {
            if (it == "enter_labels") keyboardView.labelEnter else it
        }

        if (label.isNotEmpty()) {
            if (label == "⇧" && key.isShift) {
                drawShiftIcon(canvas)
            } else {
                drawLabel(canvas, label)
            }
        }

        val symbol = key.symbolLabel
        if (symbol.isNotEmpty()) {
            drawSymbol(canvas, symbol)
        }

        val hint = key.hint
        if (hint.isNotEmpty()) {
            drawSymbol(canvas, hint, isTop = false)
        }
    }

    private fun drawBackground(canvas: Canvas, k: Key) {
        val bg = k.getBackgroundDrawable()?.mutate() ?: return
        bg.alpha = (KeyboardGlass.keyAlpha.coerceIn(0f, 1f) * 255f).roundToInt()

        if (bg is GradientDrawable) {
            k.roundCorner.takeIf { it > 0f }?.let { bg.cornerRadius = dp(it) }
            k.keyBorder.takeIf { it > 0 }?.let { bg.setStroke(dp(it), k.getBorderColor()) }
        }

        bg.setBounds(
            paddingLeft,
            paddingTop,
            width - paddingRight,
            height - paddingBottom,
        )
        bg.draw(canvas)
    }

    private fun drawLabel(canvas: Canvas, label: String) {
        val textColor = key.getTextColor()
        val textSize = sp(key.keyTextSize.takeIf { it > 0 } ?: if (label.length > 1 && !label.isIconFont) keyboardView.keyLongTextSize else keyboardView.keyTextSize)

        if (label.isIconFont) {
            drawIcon(canvas, label, textSize.toInt(), textColor, key.keyTextOffsetX, key.keyTextOffsetY)
        } else {
            textPaint.apply {
                color = textColor
                colorFilter = if (label.hasEmoji()) emojiFilterFor(textColor) else null
                this.textSize = textSize
                typeface = theme.fonts.key
                isFakeBoldText = keyboardView.keyTextBold
                clearShadowLayer()
            }

            val centerX = (width - paddingLeft - paddingRight) / 2f + paddingLeft
            val centerY = (height - paddingTop - paddingBottom) / 2f + paddingTop
            if (labelMetricsSize != textSize) {
                textPaint.getFontMetrics(labelFontMetrics)
                labelMetricsSize = textSize
            }
            val adjustmentY = -(labelFontMetrics.ascent + labelFontMetrics.descent) / 2f

            canvas.drawText(label, centerX + sp(key.keyTextOffsetX), centerY + adjustmentY + sp(key.keyTextOffsetY), textPaint)
        }
    }

    private fun drawShiftIcon(canvas: Canvas) {
        val icon = when {
            key.isOn -> shiftIconLocked
            keyboard.isShifted -> shiftIconActive
            else -> shiftIconNormal
        }
        val textSize = sp(key.keyTextSize.takeIf { it > 0 } ?: keyboardView.keyTextSize)
        val size = textSize.roundToInt()
        val halfSize = size / 2f
        val centerX = (width - paddingLeft - paddingRight) / 2f + paddingLeft + sp(key.keyTextOffsetX)
        val centerY = (height - paddingTop - paddingBottom) / 2f + paddingTop + sp(key.keyTextOffsetY)
        icon.setTint(key.getTextColor())
        icon.setBounds(
            (centerX - halfSize).roundToInt(),
            (centerY - halfSize).roundToInt(),
            (centerX + halfSize).roundToInt(),
            (centerY + halfSize).roundToInt(),
        )
        icon.draw(canvas)
    }

    private fun drawIcon(
        canvas: Canvas,
        iconName: String,
        size: Int,
        color: Int,
        offsetX: Float = 0f,
        offsetY: Float = 0f,
        isTop: Boolean? = null,
    ) {
        val halfSize = size / 2

        val icon = if (cachedIconName == iconName) {
            cachedIcon!!
        } else {
            IconicsDrawable(context, iconName.toIconName()).apply {
                sizeDp = size
            }.also {
                cachedIcon = it
                cachedIconName = iconName
            }
        }

        if (iconColorFilterColor != color || iconColorFilter == null) {
            iconColorFilter = PorterDuffColorFilter(color, PorterDuff.Mode.SRC_IN)
            iconColorFilterColor = color
        }
        icon.colorFilter = iconColorFilter

        val centerX = (width - paddingLeft - paddingRight) / 2f + paddingLeft + sp(offsetX)

        val centerY = when (isTop) {
            true -> paddingTop + halfSize + sp(offsetY)
            false -> height - paddingBottom - size + sp(offsetY)
            null -> (height - paddingTop - paddingBottom) / 2f + paddingTop + sp(offsetY)
        }

        icon.setBounds(
            (centerX - halfSize).toInt(),
            (centerY - halfSize).toInt(),
            (centerX + halfSize).toInt(),
            (centerY + halfSize).toInt(),
        )
        icon.draw(canvas)
    }

    private fun drawSymbol(canvas: Canvas, text: String, isTop: Boolean = true) {
        if (isTop && keyboardView.hideKeySymbol) return
        if (!isTop && keyboardView.hideKeyHint) return

        val textColor = key.getSymbolColor()
        val textSize = sp(key.symbolTextSize.takeIf { it > 0f } ?: keyboardView.symbolTextSize)
        val offsetX = if (isTop) key.keySymbolOffsetX else key.keyHintOffsetX
        val offsetY = if (isTop) key.keySymbolOffsetY else key.keyHintOffsetY

        if (text.isIconFont) {
            drawIcon(canvas, text, textSize.toInt(), textColor, offsetX, offsetY, isTop)
        } else {
            symbolPaint.apply {
                color = textColor
                colorFilter = if (text.hasEmoji()) emojiFilterFor(textColor) else null
                this.textSize = textSize
                typeface = theme.fonts.symbol
                // 顶部符号居中，底部提示贴近右侧。
                textAlign = if (isTop) Paint.Align.CENTER else Paint.Align.RIGHT
            }

            if (cachedSymbolText != text) {
                cachedSymbolLines = text.split("\n")
                cachedSymbolText = text
            }
            val lines = cachedSymbolLines
            if (symbolMetricsSize != textSize) {
                symbolPaint.getFontMetrics(symbolFontMetrics)
                symbolMetricsSize = textSize
            }
            val fontMetrics = symbolFontMetrics
            val lineHeight = fontMetrics.descent - fontMetrics.ascent
            val totalHeight = lineHeight * lines.size

            val centerX = if (isTop) {
                (width - paddingLeft - paddingRight) / 2f + paddingLeft + sp(offsetX)
            } else {
                width - paddingRight + sp(offsetX)
            }
            val startY = if (isTop) {
                paddingTop - fontMetrics.top + sp(offsetY) - (totalHeight - lineHeight) / 2
            } else {
                height - paddingBottom - fontMetrics.bottom + sp(offsetY) - (totalHeight - lineHeight) / 2
            }

            for (i in lines.indices) {
                val lineY = startY + lineHeight * i
                canvas.drawText(lines[i], centerX, lineY, symbolPaint)
            }
        }
    }

    /** 彩色 emoji 不跟随 paint.color，用当前文字色的 SRC_IN 滤镜将其单色化。 */
    private fun emojiFilterFor(color: Int): PorterDuffColorFilter {
        if (emojiColorFilter == null || emojiColorFilterColor != color) {
            emojiColorFilterColor = color
            emojiColorFilter = PorterDuffColorFilter(color, PorterDuff.Mode.SRC_IN)
        }
        return emojiColorFilter!!
    }

    private fun String.hasEmoji(): Boolean {
        var i = 0
        while (i < length) {
            val cp = codePointAt(i)
            if (cp in 0x2600..0x27BF || cp in 0x1F000..0x1FAFF) return true
            i += Character.charCount(cp)
        }
        return false
    }
}
