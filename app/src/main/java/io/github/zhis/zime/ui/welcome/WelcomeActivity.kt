/*
 * SPDX-FileCopyrightText: 2015 - 2026 Rime community
 * SPDX-License-Identifier: GPL-3.0-or-later
 */

package io.github.zhis.zime.ui.welcome

import android.os.Bundle
import android.os.SystemClock
import androidx.activity.enableEdgeToEdge
import androidx.appcompat.app.AppCompatActivity
import androidx.appcompat.app.AppCompatDelegate
import androidx.core.view.ViewCompat
import androidx.core.view.WindowInsetsCompat
import io.github.zhis.zime.data.prefs.AppPrefs
import io.github.zhis.zime.databinding.ActivityWelcomeBinding
import io.github.zhis.zime.ui.main.MainActivity
import io.github.zhis.zime.ui.setup.SetupActivity
import io.github.zhis.zime.util.startActivity

class WelcomeActivity : AppCompatActivity() {
    private var titleClickCount = 0
    private var lastTitleClickTime = 0L

    override fun onCreate(savedInstanceState: Bundle?) {
        val uiMode =
            when (AppPrefs.defaultInstance().advanced.uiMode.getValue()) {
                AppPrefs.Advanced.UiMode.AUTO -> AppCompatDelegate.MODE_NIGHT_FOLLOW_SYSTEM
                AppPrefs.Advanced.UiMode.LIGHT -> AppCompatDelegate.MODE_NIGHT_NO
                AppPrefs.Advanced.UiMode.DARK -> AppCompatDelegate.MODE_NIGHT_YES
            }
        AppCompatDelegate.setDefaultNightMode(uiMode)
        super.onCreate(savedInstanceState)
        if (SetupActivity.shouldShowUp()) {
            startActivity<SetupActivity>()
            finish()
            return
        }
        enableEdgeToEdge()
        val binding = ActivityWelcomeBinding.inflate(layoutInflater)
        ViewCompat.setOnApplyWindowInsetsListener(binding.root) { _, windowInsets ->
            val systemBars = windowInsets.getInsets(WindowInsetsCompat.Type.systemBars())
            binding.root.setPadding(systemBars.left, systemBars.top, systemBars.right, systemBars.bottom)
            windowInsets
        }
        setContentView(binding.root)
        binding.welcomeTitle.setOnClickListener {
            val now = SystemClock.elapsedRealtime()
            if (now - lastTitleClickTime > TITLE_CLICK_TIMEOUT) {
                titleClickCount = 0
            }
            lastTitleClickTime = now
            if (++titleClickCount >= TITLE_CLICK_COUNT) {
                titleClickCount = 0
                startActivity<MainActivity>()
            }
        }
    }

    companion object {
        private const val TITLE_CLICK_COUNT = 3
        private const val TITLE_CLICK_TIMEOUT = 1000L
    }
}
