/*
 * SPDX-FileCopyrightText: 2015 - 2026 Rime community
 * SPDX-License-Identifier: GPL-3.0-or-later
 */

package io.github.zhis.zime.ui.main.settings.userdict

import android.content.Context
import android.text.InputType
import android.view.View
import androidx.core.view.isVisible
import androidx.core.widget.doAfterTextChanged
import io.github.zhis.zime.R
import io.github.zhis.zime.data.userdict.UserDictEntry
import splitties.resources.styledColor
import splitties.views.backgroundColor
import splitties.views.dsl.core.Ui
import splitties.views.dsl.core.add
import splitties.views.dsl.core.editText
import splitties.views.dsl.core.lParams
import splitties.views.dsl.core.matchParent
import splitties.views.dsl.core.textView
import splitties.views.dsl.core.verticalLayout
import splitties.views.dsl.core.wrapContent
import splitties.views.dsl.recyclerview.recyclerView
import splitties.views.gravityCenter
import splitties.views.recyclerview.verticalLayoutManager
import splitties.views.setPaddingDp

class UserDictEntriesUi(
    override val ctx: Context,
    private val entries: List<UserDictEntry>,
) : Ui {
    private val searchInput =
        editText {
            hint = ctx.getString(R.string.search)
            inputType = InputType.TYPE_CLASS_TEXT
            importantForAutofill = View.IMPORTANT_FOR_AUTOFILL_NO
            setSingleLine()
            setPaddingDp(16, 8, 16, 8)
        }

    private val adapter = UserDictEntryAdapter()

    private val emptyView =
        textView {
            gravity = gravityCenter
            setText(R.string.no_entries)
            setTextColor(styledColor(android.R.attr.textColorSecondary))
        }

    private val list =
        recyclerView {
            layoutManager = verticalLayoutManager()
            adapter = this@UserDictEntriesUi.adapter
            clipToPadding = false
        }

    override val root =
        verticalLayout {
            backgroundColor = styledColor(android.R.attr.colorBackground)
            add(searchInput, lParams(matchParent, wrapContent))
            add(list, lParams(matchParent, 0, weight = 1f))
            add(emptyView, lParams(matchParent, 0, weight = 1f))
        }

    init {
        searchInput.doAfterTextChanged { filter(it?.toString().orEmpty()) }
        filter("")
    }

    private fun filter(query: String) {
        val keyword = query.trim()
        val filtered =
            if (keyword.isEmpty()) {
                entries
            } else {
                entries.filter {
                    it.phrase.contains(keyword, ignoreCase = true) ||
                        it.code.contains(keyword, ignoreCase = true)
                }
            }
        adapter.submitList(filtered)
        emptyView.isVisible = filtered.isEmpty()
        list.isVisible = filtered.isNotEmpty()
    }
}
