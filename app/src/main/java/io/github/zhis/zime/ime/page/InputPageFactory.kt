/*
 * SPDX-FileCopyrightText: 2015 - 2026 Rime community
 *
 * SPDX-License-Identifier: GPL-3.0-or-later
 */

package io.github.zhis.zime.ime.page

import io.github.zhis.zime.ime.candidates.unrolled.page.FlexboxUnrolledCandidatePage
import io.github.zhis.zime.ime.clipboard.ClipboardPage
import io.github.zhis.zime.ime.keyboard.KeyboardPage
import io.github.zhis.zime.ime.segments.SegmentsPage
import io.github.zhis.zime.ime.switches.SwitchOptionPage
import io.github.zhis.zime.ime.symbol.LiquidPage
import org.kodein.di.DI
import org.kodein.di.DIAware
import org.kodein.di.instance

/** Turns a route into a page. The only place that knows every concrete page. */
fun interface InputPageFactory {
    fun create(route: InputRoute): InputPage
}

class TrimeInputPageFactory(override val di: DI) :
    DIAware,
    InputPageFactory {
    private val keyboard: KeyboardPage by instance()
    private val liquid: LiquidPage by instance()

    override fun create(route: InputRoute): InputPage = when (route) {
        InputRoute.Keyboard -> keyboard
        InputRoute.Liquid -> liquid
        InputRoute.Switches -> SwitchOptionPage(di)
        is InputRoute.Clipboard -> ClipboardPage(di, route.tab)
        is InputRoute.Segments -> SegmentsPage(di, route.text, route.sensitive)
        InputRoute.Candidates -> FlexboxUnrolledCandidatePage(di)
    }
}
