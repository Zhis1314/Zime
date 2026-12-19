/*
 * SPDX-FileCopyrightText: 2015 - 2026 Rime community
 *
 * SPDX-License-Identifier: GPL-3.0-or-later
 */

package io.github.zhis.zime.core.data

import io.github.zhis.zime.R
import io.github.zhis.zime.data.prefs.PreferenceDelegateEnum

enum class DataStorageMode(override val stringRes: Int) : PreferenceDelegateEnum {
    EXTERNAL_SYNC(R.string.sync_from_external),
    APP_STORAGE(R.string.use_app_specific_storage),
}
