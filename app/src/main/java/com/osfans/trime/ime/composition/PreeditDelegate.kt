/*
 * SPDX-FileCopyrightText: 2015 - 2025 Rime community
 *
 * SPDX-License-Identifier: GPL-3.0-or-later
 */

package com.osfans.trime.ime.composition

import android.view.ContextThemeWrapper
import android.view.View
import com.osfans.trime.core.CompositionProto
import com.osfans.trime.daemon.RimeConnection
import com.osfans.trime.daemon.launchOnReady
import com.osfans.trime.data.theme.Theme
import com.osfans.trime.data.theme.ThemeScope
import com.osfans.trime.ime.broadcast.InputBroadcastReceiver
import com.osfans.trime.ime.core.TouchEventReceiverWindow
import org.kodein.di.DI
import org.kodein.di.DIAware
import org.kodein.di.instance
import splitties.dimensions.dp
import splitties.views.horizontalPadding

class PreeditDelegate(override val di: DI) :
    DIAware,
    InputBroadcastReceiver {

    private val context: ContextThemeWrapper by instance()
    private val scope: ThemeScope by instance()
    private val rime: RimeConnection by instance()

    private val theme: Theme
        get() = scope.theme

    val ui =
        PreeditUi(
            context,
            scope,
            setupPreeditView = {
                horizontalPadding = dp(theme.preedit.horizontalPadding)
            },
            onMoveCursor = { pos -> rime.launchOnReady { it.moveCursorPos(pos) } },
        ).apply {
            root.alpha = theme.preedit.alpha
            root.visibility = View.INVISIBLE
        }

    /** Restyles the text after a scheme switch. */
    fun refreshColors() {
        ui.refreshColors()
    }

    private val touchEventReceiverWindow = TouchEventReceiverWindow(ui.root)

    /**
     * Re-anchors the preedit touch receiver after the view has been moved,
     * for example while dragging the floating keyboard.
     */
    fun updateTouchWindowPosition() {
        if (ui.root.isShown && ui.root.visibility == View.VISIBLE) {
            touchEventReceiverWindow.show()
        }
    }

    override fun onCompositionUpdate(data: CompositionProto) {
        ui.update(data)
        ui.root.visibility = if (ui.visible) View.VISIBLE else View.INVISIBLE
        if (data.length > 0) {
            // 等候选栏状态切换完成后再定位触摸接收窗口
            ui.root.post {
                if (ui.root.isShown && ui.root.visibility == View.VISIBLE) {
                    touchEventReceiverWindow.show()
                } else {
                    touchEventReceiverWindow.dismiss()
                }
            }
        } else {
            touchEventReceiverWindow.dismiss()
        }
    }
}
