/*
 * SPDX-FileCopyrightText: 2015 - 2025 Rime community
 * SPDX-License-Identifier: GPL-3.0-or-later
 */

package io.github.zhis.zime.ime.broadcast

import android.view.inputmethod.EditorInfo
import io.github.zhis.zime.core.Candidates
import io.github.zhis.zime.core.CompositionProto
import io.github.zhis.zime.core.RimeMessage
import io.github.zhis.zime.core.SchemaItem
import io.github.zhis.zime.core.StatusProto

interface InputBroadcastReceiver {
    fun onStartInput(info: EditorInfo) {}

    fun onSelectionUpdate(start: Int, end: Int) {}

    fun onRimeSchemaUpdated(schema: SchemaItem) {}

    fun onRimeOptionUpdated(value: RimeMessage.OptionMessage.Data) {}

    fun onCandidateListUpdate(data: Candidates.Bulk) {}

    fun onCompositionUpdate(data: CompositionProto) {}

    fun onKeyAppearanceUpdate(composing: Boolean, menu: Boolean, paging: Boolean) {}

    fun onInputStatusUpdate(value: StatusProto) {}

    fun onEnterKeyLabelUpdate(label: String) {}
}
