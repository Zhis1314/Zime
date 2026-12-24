/*
 * SPDX-FileCopyrightText: 2015 - 2026 Rime community
 * SPDX-License-Identifier: GPL-3.0-or-later
 */

package io.github.zhis.zime.ui.main.settings.userdict

import android.view.View
import androidx.navigation.fragment.findNavController
import androidx.navigation.toRoute
import io.github.zhis.zime.data.userdict.UserDictManager
import io.github.zhis.zime.ui.main.NavigationRoute
import io.github.zhis.zime.ui.main.settings.ProgressFragment
import io.github.zhis.zime.util.toast

class UserDictEntriesFragment : ProgressFragment() {
    private val args: NavigationRoute.UserDictEntries by lazy {
        requireNotNull(findNavController().currentBackStackEntry).toRoute()
    }

    override fun onStart() {
        super.onStart()
        viewModel.setToolbarTitle(args.dictName)
    }

    override suspend fun initialize(): View {
        val dictName = args.dictName
        val entries =
            rime.runOnReady {
                UserDictManager.loadUserDictEntries(this, dictName)
            }.getOrElse {
                requireContext().toast(it)
                emptyList()
            }
        return UserDictEntriesUi(requireContext(), entries).root
    }
}
