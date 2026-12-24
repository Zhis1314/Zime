/*
 * SPDX-FileCopyrightText: 2015 - 2026 Rime community
 * SPDX-License-Identifier: GPL-3.0-or-later
 */

package io.github.zhis.zime.ui.main.settings.userdict

import android.content.Context
import android.view.ViewGroup
import androidx.recyclerview.widget.RecyclerView
import io.github.zhis.zime.data.userdict.UserDictEntry
import splitties.resources.resolveThemeAttribute
import splitties.resources.styledColor
import splitties.views.dsl.core.Ui
import splitties.views.dsl.core.add
import splitties.views.dsl.core.lParams
import splitties.views.dsl.core.matchParent
import splitties.views.dsl.core.textView
import splitties.views.dsl.core.verticalLayout
import splitties.views.dsl.core.wrapContent
import splitties.views.setPaddingDp
import splitties.views.textAppearance

class UserDictEntryAdapter : RecyclerView.Adapter<UserDictEntryAdapter.ViewHolder>() {
    private var entries: List<UserDictEntry> = emptyList()

    fun submitList(list: List<UserDictEntry>) {
        entries = list
        notifyDataSetChanged()
    }

    class ViewHolder(
        val ui: EntryUi,
    ) : RecyclerView.ViewHolder(ui.root)

    class EntryUi(
        override val ctx: Context,
    ) : Ui {
        private val phraseText =
            textView {
                textAppearance = ctx.resolveThemeAttribute(android.R.attr.textAppearanceListItem)
            }

        private val detailText =
            textView {
                textSize = 12f
                setTextColor(ctx.styledColor(android.R.attr.textColorSecondary))
            }

        override val root =
            verticalLayout {
                layoutParams = ViewGroup.LayoutParams(matchParent, wrapContent)
                setPaddingDp(16, 8, 16, 8)
                add(phraseText, lParams(matchParent, wrapContent))
                add(detailText, lParams(matchParent, wrapContent))
            }

        fun bind(entry: UserDictEntry) {
            phraseText.text = entry.phrase
            detailText.text = "${entry.code}  ·  ${entry.commits}"
        }
    }

    override fun getItemCount() = entries.size

    override fun onCreateViewHolder(
        parent: ViewGroup,
        viewType: Int,
    ): ViewHolder = ViewHolder(EntryUi(parent.context))

    override fun onBindViewHolder(
        holder: ViewHolder,
        position: Int,
    ) {
        holder.ui.bind(entries[position])
    }
}
