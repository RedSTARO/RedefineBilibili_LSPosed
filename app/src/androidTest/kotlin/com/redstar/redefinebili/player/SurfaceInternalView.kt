package com.bilibili.cron

import android.content.Context
import android.graphics.Color
import android.view.SurfaceHolder
import android.view.SurfaceView

// AndroidTest-only stand-in: a real platform surface with a solid test frame, no host code.
internal class SurfaceInternalView(context: Context) : SurfaceView(context), SurfaceHolder.Callback {
    init { holder.addCallback(this) }

    override fun surfaceCreated(holder: SurfaceHolder) = Unit
    override fun surfaceDestroyed(holder: SurfaceHolder) = Unit

    override fun surfaceChanged(holder: SurfaceHolder, format: Int, width: Int, height: Int) {
        val canvas = holder.lockCanvas() ?: return
        try { canvas.drawColor(Color.GREEN) } finally { holder.unlockCanvasAndPost(canvas) }
    }
}
