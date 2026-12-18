/*
 * SPDX-FileCopyrightText: 2015 - 2026 Rime community
 *
 * SPDX-License-Identifier: GPL-3.0-or-later
 */

package com.osfans.trime.ime.switches

import android.view.View
import com.osfans.trime.R
import com.osfans.trime.data.theme.ThemeScope
import com.osfans.trime.ime.page.InputBarSpec
import com.osfans.trime.ime.page.InputNavigator
import com.osfans.trime.ime.page.InputPage
import com.osfans.trime.ime.page.InputRoute
import org.kodein.di.DI
import org.kodein.di.instance
import splitties.views.dsl.core.add
import splitties.views.dsl.recyclerview.recyclerView
import splitties.views.recyclerview.gridLayoutManager

class SwitchOptionPage(di: DI) : InputPage(di) {
    private val navigator: InputNavigator by instance()
    private val scope: ThemeScope by instance()

    override val route: InputRoute
        get() = InputRoute.Switches

    private val entries by lazy {
        listOf(
            SwitchOptionEntry(
                context.getString(R.string.clipboard),
                R.drawable.ic_clipboard_24,
            ),
        )
    }

    private val adapter: SwitchOptionAdapter by lazy {
        object : SwitchOptionAdapter() {
            override val scope: ThemeScope = this@SwitchOptionPage.scope

            override fun onItemClick(
                view: View,
                entry: SwitchOptionEntry,
            ) {
                navigator.open(InputRoute.Clipboard())
            }
        }
    }

    val view by lazy {
        context.recyclerView {
            layoutManager = gridLayoutManager(4)
            adapter = this@SwitchOptionPage.adapter
        }
    }

    private var viewCreated = false

    override fun contentView(): View {
        viewCreated = true
        return view
    }

    override fun refreshColors() {
        if (!viewCreated) return
        (view.adapter as? SwitchOptionAdapter)?.refreshColors()
    }

    override fun barSpec(): InputBarSpec = InputBarSpec()

    override fun onShown() {
        adapter.submitList(entries)
    }
}
