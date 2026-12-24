/*
 * SPDX-FileCopyrightText: 2015 - 2026 Rime community
 * SPDX-License-Identifier: GPL-3.0-or-later
 */

package io.github.zhis.zime.ime.keyboard

import io.github.zhis.zime.ime.core.TrimeInputMethodService
import io.github.zhis.zime.ime.popup.PopupDelegate

/** Services a [KeyView] needs from the view that hosts it. */
interface KeyViewHost {
    val service: TrimeInputMethodService
    val popup: PopupDelegate
    val labelEnter: String
    val keyTextSize: Float
    val keyLongTextSize: Float
    val symbolTextSize: Float
    val popupOnKeyPress: Boolean
    val hookShiftArrow: Boolean
    val hideKeySymbol: Boolean
    val hideKeyHint: Boolean
    val keyTextBold: Boolean
    val showKeyFeedback: Boolean get() = false
    val touchpadActive: Boolean get() = false

    fun invalidateAllKeys()

    fun setTouchpadActive(active: Boolean) {}

    fun beginTemporaryKeyboard(target: String): Boolean = false

    fun updateTemporaryKeyboardSelection(
        windowX: Float,
        windowY: Float,
    ) {}

    fun finishTemporaryKeyboard(commit: Boolean) {}

    fun cancelTemporaryKeyboard() {}
}
