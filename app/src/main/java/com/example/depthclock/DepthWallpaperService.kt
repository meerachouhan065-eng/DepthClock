package com.example.depthclock

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.content.SharedPreferences
import android.graphics.Bitmap
import android.os.Handler
import android.os.Looper
import android.os.Build
import android.view.Choreographer
import android.service.wallpaper.WallpaperService
import android.view.SurfaceHolder
import com.example.depthclock.data.ClockCfg
import com.example.depthclock.data.Store
import com.example.depthclock.motion.TiltController
import com.example.depthclock.render.Scene
import java.util.Date

class DepthWallpaperService : WallpaperService() {

    private var activeEngine: ClockEngine? = null

    override fun onCreateEngine(): Engine = ClockEngine().also { activeEngine = it }

    override fun onTrimMemory(level: Int) {
        super.onTrimMemory(level)
        if (level >= android.content.ComponentCallbacks2.TRIM_MEMORY_BACKGROUND) {
            activeEngine?.trimCaches()
        }
    }

    inner class ClockEngine : Engine(), SharedPreferences.OnSharedPreferenceChangeListener {
        private val handler = Handler(Looper.getMainLooper())
        private val scene = Scene(applicationContext).also { it.onReady = { if (visible) drawFrame() } }
        private var bg: Bitmap? = null
        private var fg: Bitmap? = null
        private var cfg = ClockCfg()
        private var w = 0
        private var h = 0
        private var visible = false
        private var tiltX = 0f
        private var tiltY = 0f
        private var wakeProgress = 1f
        private var wakeStartNs = 0L
        private val choreographer = Choreographer.getInstance()
        private val wakeFrame: Choreographer.FrameCallback = object : Choreographer.FrameCallback {
            override fun doFrame(frameTimeNanos: Long) {
                if (!visible) return
                val now = System.nanoTime()
                wakeProgress = ((now - wakeStartNs) / 650_000_000f).coerceIn(0f, 1f)
                drawFrame()
                if (wakeProgress < 1f) choreographer.postFrameCallback(this)
            }
        }

        private val tilt = TiltController(applicationContext) { x, y ->
            tiltX = x
            tiltY = y
            if (visible) drawFrame()
        }

        private val timeReceiver = object : BroadcastReceiver() {
            override fun onReceive(context: Context?, intent: Intent?) {
                scene.invalidateClock()
                if (visible) drawFrame()
            }
        }
        private var timeReceiverRegistered = false

        // Minute boundary par redraw (continuous rendering nahi)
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
            val filter = IntentFilter().apply {
                addAction(Intent.ACTION_TIME_CHANGED)
                addAction(Intent.ACTION_TIMEZONE_CHANGED)
                addAction(Intent.ACTION_DATE_CHANGED)
            }
            if (Build.VERSION.SDK_INT >= 33) registerReceiver(timeReceiver, filter, Context.RECEIVER_NOT_EXPORTED)
            else registerReceiver(timeReceiver, filter)
            timeReceiverRegistered = true
            reload()
        }

        override fun onDestroy() {
            Store.prefs(applicationContext).unregisterOnSharedPreferenceChangeListener(this)
            if (timeReceiverRegistered) unregisterReceiver(timeReceiver)
            handler.removeCallbacksAndMessages(null)
            choreographer.removeFrameCallback(wakeFrame)
            tilt.stop()
            scene.releaseAll()
            bg?.let { if (!it.isRecycled) it.recycle() }
            fg?.let { if (!it.isRecycled) it.recycle() }
            bg = null
            fg = null
            if (activeEngine === this) activeEngine = null
            super.onDestroy()
        }

        fun trimCaches() {
            scene.trimCache()
        }

        private fun reload() {
            cfg = Store.load(applicationContext)
            Store.loadImages(applicationContext)?.let {
                bg?.let { old -> if (!old.isRecycled) old.recycle() }
                fg?.let { old -> if (!old.isRecycled) old.recycle() }
                bg = it.first; fg = it.second
            }
            scene.clearSides()
        }

        private fun applyTilt() {
            tilt.smooth = cfg.tiltSmooth
            tilt.invert = cfg.tiltInvert
            tilt.rangeDegrees = cfg.tiltRangeDegrees
            if (visible && cfg.tilt) {
                tilt.start()
            } else {
                tilt.stop()
                tiltX = 0f
                tiltY = 0f
            }
        }

        override fun onSharedPreferenceChanged(p: SharedPreferences?, key: String?) {
            if (key == "imgVer") reload() else cfg = Store.load(applicationContext)
            applyTilt()
            if (visible) drawFrame()
        }

        override fun onVisibilityChanged(v: Boolean) {
            visible = v
            handler.removeCallbacks(tick)
            applyTilt()
            if (v) {
                choreographer.removeFrameCallback(wakeFrame)
                val powerSaveMode =
                    (getSystemService(Context.POWER_SERVICE) as android.os.PowerManager).isPowerSaveMode
                if (powerSaveMode) {
                    wakeProgress = 1f
                    drawFrame()
                } else {
                    wakeProgress = 0f
                    wakeStartNs = System.nanoTime()
                    choreographer.postFrameCallback(wakeFrame)
                }
                val now = System.currentTimeMillis()
                handler.postDelayed(tick, 60_000L - (now % 60_000L) + 50L)
            } else {
                choreographer.removeFrameCallback(wakeFrame)
                wakeProgress = 1f
                scene.trimCache()
            }
        }

        override fun onSurfaceChanged(holder: SurfaceHolder, format: Int, width: Int, height: Int) {
            w = width; h = height
            drawFrame()
        }

        override fun onSurfaceRedrawNeeded(holder: SurfaceHolder) = drawFrame()

        private fun drawFrame() {
            if (w == 0 || h == 0) return
            val holder = surfaceHolder
            // Hardware canvas (smooth tilt ke liye); na mile to software
            val canvas = try { holder.lockHardwareCanvas() } catch (e: Exception) {
                try { holder.lockCanvas() } catch (e2: Exception) { null }
            } ?: return
            try {
                scene.draw(canvas, w, h, bg, fg, cfg, Date(), tiltX, tiltY, wakeProgress)
            } finally {
                holder.unlockCanvasAndPost(canvas)
            }
        }
    }
}
