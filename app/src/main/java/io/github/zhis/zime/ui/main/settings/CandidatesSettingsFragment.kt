/*
 * SPDX-FileCopyrightText: 2015 - 2024 Rime community
 * SPDX-License-Identifier: GPL-3.0-or-later
 */

package io.github.zhis.zime.ui.main.settings

import io.github.zhis.zime.data.prefs.AppPrefs
import io.github.zhis.zime.data.prefs.PreferenceDelegateFragment

class CandidatesSettingsFragment : PreferenceDelegateFragment(AppPrefs.defaultInstance().candidates)
