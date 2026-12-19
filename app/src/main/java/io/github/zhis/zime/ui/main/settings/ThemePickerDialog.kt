// SPDX-FileCopyrightText: 2024 Rime community
//
// SPDX-License-Identifier: GPL-3.0-or-later

package io.github.zhis.zime.ui.main.settings

import android.app.AlertDialog
import android.content.Context
import android.widget.Toast
import androidx.lifecycle.LifecycleCoroutineScope
import io.github.zhis.zime.R
import io.github.zhis.zime.core.data.UserDataManager
import io.github.zhis.zime.data.theme.ThemeManager
import io.github.zhis.zime.util.toast
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

object ThemePickerDialog {
    suspend fun build(
        scope: LifecycleCoroutineScope,
        context: Context,
        afterConfirm: (suspend () -> Unit)? = null,
    ): AlertDialog {
        val allThemes =
            withContext(Dispatchers.IO) {
                ThemeManager.getAllThemes()
            }
        val selectedTheme by ThemeManager.prefs.selectedTheme
        val selectedIndex = allThemes.indexOfFirst { it.configId == selectedTheme }
        return AlertDialog
            .Builder(context)
            .apply {
                setTitle(R.string.selected_theme)
                if (allThemes.isEmpty()) {
                    setMessage(R.string.no_theme_to_select)
                } else {
                    setSingleChoiceItems(
                        allThemes.map { it.name }.toTypedArray(),
                        selectedIndex,
                    ) { dialog, which ->
                        scope.launch {
                            afterConfirm?.invoke()
                            val newItem = allThemes[which]
                            UserDataManager.sync()
                            val resolvedThemeId = ThemeManager.selectTheme(newItem.configId)
                            dialog.dismiss()
                            if (resolvedThemeId != newItem.configId) {
                                // Chosen theme unavailable: report the one actually in effect.
                                val fallbackName =
                                    allThemes.firstOrNull { it.configId == resolvedThemeId }?.name
                                        ?: resolvedThemeId
                                context.toast(
                                    context.getString(
                                        R.string.theme_unavailable_fallback,
                                        newItem.name,
                                        fallbackName,
                                    ),
                                    Toast.LENGTH_LONG,
                                )
                            }
                        }
                    }
                }
                setNegativeButton(android.R.string.cancel, null)
            }.create()
    }
}
