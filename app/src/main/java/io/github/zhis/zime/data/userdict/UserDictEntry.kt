/*
 * SPDX-FileCopyrightText: 2015 - 2026 Rime community
 * SPDX-License-Identifier: GPL-3.0-or-later
 */

package io.github.zhis.zime.data.userdict

data class UserDictEntry(
    val phrase: String,
    val code: String,
    val commits: Int,
)
