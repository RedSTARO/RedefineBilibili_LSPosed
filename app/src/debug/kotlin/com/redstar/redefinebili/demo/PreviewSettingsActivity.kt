package com.redstar.redefinebili.demo

import android.app.Activity
import android.content.Intent
import com.redstar.settings.ModuleActivity

class PreviewSettingsActivity : ModuleActivity() {
    override fun extraAction() = "打开本地预览" to {
        startActivity(Intent(this, DemoActivity::class.java))
    }
}

internal fun Activity.openModuleSettings() {
    startActivity(Intent(this, PreviewSettingsActivity::class.java))
}
