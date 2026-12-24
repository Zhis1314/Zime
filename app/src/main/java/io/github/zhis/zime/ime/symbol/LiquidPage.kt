/*
 * SPDX-FileCopyrightText: 2015 - 2026 Rime community
 * SPDX-License-Identifier: GPL-3.0-or-later
 */

package io.github.zhis.zime.ime.symbol

import android.view.View
import androidx.core.content.ContextCompat
import com.google.android.flexbox.FlexDirection
import com.google.android.flexbox.FlexWrap
import com.google.android.flexbox.FlexboxLayoutManager
import io.github.zhis.zime.daemon.RimeConnection
import io.github.zhis.zime.daemon.launchOnReady
import io.github.zhis.zime.data.SymbolHistory
import io.github.zhis.zime.data.theme.ThemeScope
import io.github.zhis.zime.data.theme.model.LiquidKeyboard
import io.github.zhis.zime.ime.broadcast.EnterKeyDisplayDelegate
import io.github.zhis.zime.ime.broadcast.InputBroadcastReceiver
import io.github.zhis.zime.ime.core.TrimeInputMethodService
import io.github.zhis.zime.ime.keyboard.CommonKeyboardActionListener
import io.github.zhis.zime.ime.page.InputBarSpec
import io.github.zhis.zime.ime.page.InputNavigator
import io.github.zhis.zime.ime.page.InputPage
import io.github.zhis.zime.ime.page.InputRoute
import io.github.zhis.zime.ime.page.PageRetention
import io.github.zhis.zime.ime.popup.PopupDelegate
import org.kodein.di.DI
import org.kodein.di.instance

class LiquidPage(di: DI) :
    InputPage(di),
    InputBroadcastReceiver {
    private val service: TrimeInputMethodService by instance()
    private val rime: RimeConnection by instance()
    private val scope: ThemeScope by instance()
    private val navigator: InputNavigator by instance()
    private val commonKeyboardActionListener: CommonKeyboardActionListener by instance()
    private val popup: PopupDelegate by instance()
    private val enterKeyDisplay: EnterKeyDisplayDelegate by instance()

    private lateinit var liquidLayout: LiquidLayout
    private val symbolHistory = SymbolHistory(180)
    var currentDataType: LiquidKeyboard.DataType = LiquidKeyboard.DataType.SINGLE
        private set

    private val adapter by lazy {
        LiquidAdapter(scope) {
            when (currentDataType) {
                LiquidKeyboard.DataType.SYMBOL -> triggerSymbolInput(this.altText)

                LiquidKeyboard.DataType.TABS -> {
                    val realPosition = scope.theme.liquidKeyboard.getTagList()
                        .indexOfFirst { it.label == this.text }
                    setDataByIndex(realPosition)
                }

                else -> {
                    service.commitText(this.text)
                    if (currentDataType != LiquidKeyboard.DataType.HISTORY) {
                        symbolHistory.insert(this.text)
                        symbolHistory.save()
                    }
                }
            }
        }
    }

    private val mainLayoutManager by lazy {
        FlexboxLayoutManager(context).apply {
            flexDirection = FlexDirection.ROW
            flexWrap = FlexWrap.WRAP
        }
    }

    override val route: InputRoute
        get() = InputRoute.Liquid

    override val retention: PageRetention
        get() = PageRetention.Retained

    override fun contentView(): View = LiquidLayout(context, scope, commonKeyboardActionListener, service, popup, enterKeyDisplay).apply {
        liquidLayout = this
        tabsUi.apply {
            setTags(scope.theme.liquidKeyboard.getTagList())
            setOnTabClickListener { i ->
                setDataByIndex(i)
            }
        }
        recyclerView.apply {
            layoutManager = mainLayoutManager
            this.adapter = this@LiquidPage.adapter
        }
    }

    override fun barSpec(): InputBarSpec = InputBarSpec(
        showTitle = false,
        external = liquidLayout.tabsUi.root,
    )

    override fun onShown() {
        // The page is retained, so its fixed keys may be stale from a previous
        // editor's enter-key action.
        if (::liquidLayout.isInitialized) liquidLayout.invalidateAllKeys()
    }

    override fun onHidden() {
        // Fixed-key previews live in the shared popup delegate. Drop them now
        // so a main-keyboard key with the same index can't reuse that entry.
        popup.dismissAll()
    }

    override fun onEnterKeyLabelUpdate(label: String) {
        if (::liquidLayout.isInitialized) liquidLayout.invalidateAllKeys()
    }

    override fun refreshColors() {
        if (::liquidLayout.isInitialized) liquidLayout.refreshColors()
    }

    fun setDataByIndex(i: Int) {
        val tag = scope.theme.liquidKeyboard.getTagList()[i]
        currentDataType = tag.type
        liquidLayout.tabsUi.activateTab(i)
        when (tag.type) {
            LiquidKeyboard.DataType.HISTORY -> {
                symbolHistory.load()
                submitData(symbolHistory.toOrderedList().map { LiquidKeyboard.KeyItem(it) })
            }

            else -> {
                val data = scope.theme.liquidKeyboard.getDataByIndex(i)
                submitData(data)
            }
        }
    }

    private fun submitData(data: List<LiquidKeyboard.KeyItem>) {
        adapter.submitList(data)
    }

    private fun triggerSymbolInput(symbol: String) {
        rime.launchOnReady {
            val (isAsciiMode, isAsciiPunch) = it.statusCached.run { isAsciiMode to isAsciiPunct }
            if (isAsciiMode) it.setRuntimeOption("ascii_mode", false)
            if (isAsciiPunch) it.setRuntimeOption("ascii_punct", false)
            it.clearComposition()
            it.simulateKeySequence(symbol)
            if (isAsciiPunch) it.setRuntimeOption("ascii_punct", true)
            ContextCompat.getMainExecutor(service).execute {
                navigator.resetTo(InputRoute.Keyboard)
            }
        }
    }
}
