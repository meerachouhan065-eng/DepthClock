package com.example.depthclock

import android.content.SharedPreferences
import android.graphics.Bitmap
import android.os.Handler
import android.os.Looper
import android.service.wallpaper.WallpaperService
import android.view.SurfaceHolder
import com.example.depthclock.data.ClockCfg
import com.example.depthclock.data.Store
import com.example.depthclock.render.FrameCompositor

class DepthWallpaperService : WallpaperService() {

    override fun onCreateEngine(): Engine = ClockEngine()

    inner class ClockEngine : Engine(), SharedPreferences.OnSharedPreferenceChangeListener {
        private val handler = Handler(Looper.getMainLooper())
        private val compositor = FrameCompositor(applicationContext)
        private var bg: Bitmap? = null
        private var fg: Bitmap? = null
        private var cfg = ClockCfg()
        private var w = 0
        private var h = 0
        private var visible = false

        // Minute boundary par redraw (continuous rendering nahi, battery bachti hai)
        private val tick = object : Runnable {
            override fun run() {
                drawFrame()
                if (visible) {
                    val now = System.currentTimeMillis()
                    handler.postDelayed(this, 60_000L - (now % 60_000L) + 50L)
                }
            }
        }

        override fun onCreate(surfaceHolder: SurfaceHolder) {
            super.onCreate(surfaceHolder)
            Store.prefs(applicationContext).registerOnSharedPreferenceChangeListener(this)
            reload()
        }

        override fun onDestroy() {
            Store.prefs(applicationContext).unregisterOnSharedPreferenceChangeListener(this)
            handler.removeCallbacksAndMessages(null)
            super.onDestroy()
        }

        private fun reload() {
            cfg = Store.load(applicationContext)
            Store.loadImages(applicationContext)?.let { bg = it.first; fg = it.second }
        }

        override fun onSharedPreferenceChanged(p: SharedPreferences?, key: String?) {
            if (key == "imgVer") reload() else cfg = Store.load(applicationContext)
            if (visible) drawFrame()
        }

        override fun onVisibilityChanged(v: Boolean) {
            visible = v
            handler.removeCallbacks(tick)
            if (v) tick.run()
        }

        override fun onSurfaceChanged(holder: SurfaceHolder, format: Int, width: Int, height: Int) {
            w = width; h = height
            drawFrame()
        }

        override fun onSurfaceRedrawNeeded(holder: SurfaceHolder) = drawFrame()

        private fun drawFrame() {
            if (w == 0 || h == 0) return
            val holder = surfaceHolder
            val canvas = try { holder.lockCanvas() } catch (e: Exception) { null } ?: return
            try {
                compositor.draw(canvas, w, h, bg, fg, cfg)
            } finally {
                holder.unlockCanvasAndPost(canvas)
            }
        }
    }
}
