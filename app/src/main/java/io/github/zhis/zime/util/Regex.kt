// SPDX-FileCopyrightText: 2024 Rime community
//
// SPDX-License-Identifier: GPL-3.0-or-later

package io.github.zhis.zime.util

fun String.removeRegexSet(regexSet: Set<Regex>): String = regexSet.fold(this) { text, regex -> text.replace(regex, String.EMPTY) }

fun String.matchesAny(regexSet: Set<Regex>): Boolean = regexSet.any { it.matches(this) }
