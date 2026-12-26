// SPDX-License-Identifier: MIT · RedSTAR_LSPosed / kit v1
package com.redstar.settings

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.viewModels
import androidx.compose.runtime.remember

/** A standalone entry uses exactly the same renderer and validated writes as RedSTAR. */
open class ModuleActivity : ComponentActivity() {
    private val model by viewModels<SettingsModel>()
    protected open fun extraAction(): Pair<String, () -> Unit>? = null

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        setContent {
            val module = remember { moduleInfo(applicationInfo) }
            val theme = model.page?.rows?.firstOrNull { it.key == THEME }?.value
                ?: getSharedPreferences("appearance", MODE_PRIVATE).getString("theme", null)
            DashboardTheme(window, theme) {
                ModulePanel(module, model, extra = extraAction())
            }
        }
    }
}
