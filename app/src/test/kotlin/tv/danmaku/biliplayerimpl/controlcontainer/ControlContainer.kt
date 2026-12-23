package tv.danmaku.biliplayerimpl.controlcontainer

import android.content.Context
import android.view.View
import android.widget.FrameLayout

// Test doubles for the three getters used by the host adapter. Never included in the APK.
class ControlContainer(context: Context) : FrameLayout(context) {
    var currentControlContainerConfig: Config? = null
}

class Config(val screenModeType: Mode, val instance: View?)

enum class Mode { THUMB, LANDSCAPE_FULLSCREEN, VERTICAL_FULLSCREEN, MINI }
