package com.example.depthclock.motion

import android.content.Context
import android.hardware.Sensor
import android.hardware.SensorEvent
import android.hardware.SensorEventListener
import android.hardware.SensorManager
import android.os.PowerManager
import android.view.Choreographer
import kotlin.math.abs
import kotlin.math.asin
import kotlin.math.exp
import kotlin.math.ln

class TiltController(ctx: Context, private val onTilt: (Float, Float) -> Unit) : SensorEventListener {
    private val appCtx = ctx.applicationContext
    private val sm = appCtx.getSystemService(Context.SENSOR_SERVICE) as SensorManager
    private val pm = appCtx.getSystemService(Context.POWER_SERVICE) as PowerManager
    private val sensor: Sensor? =
        sm.getDefaultSensor(Sensor.TYPE_GRAVITY) ?: sm.getDefaultSensor(Sensor.TYPE_ACCELEROMETER)
    private val choreographer = Choreographer.getInstance()

    var smooth = 0.5f
    var invert = false
    var rangeDegrees = 90f

    private var running = false
    private var animating = false
    private var rollF = 0f
    private var pitchF = 0f
    private var pitchBase = 0f
    private var pitchInit = false
    private var tx = 0f
    private var ty = 0f
    private var cx = 0f
    private var cy = 0f
    private var lastFrameNs = 0L

    private val frame = Choreographer.FrameCallback { frameTimeNs -> step(frameTimeNs) }

    fun start() {
        if (running || sensor == null || pm.isPowerSaveMode) return
        running = true
        pitchInit = false
        lastFrameNs = 0L
        sm.registerListener(this, sensor, 33_000)
    }

    fun stop() {
        running = false
        sm.unregisterListener(this)
        choreographer.removeFrameCallback(frame)
        animating = false
        pitchInit = false
        tx = 0f; ty = 0f; cx = 0f; cy = 0f
        lastFrameNs = 0L
    }

    override fun onAccuracyChanged(s: Sensor?, accuracy: Int) {}

    override fun onSensorChanged(e: SensorEvent) {
        val g = 9.81f
        val roll = Math.toDegrees(asin((e.values[0] / g).coerceIn(-1f, 1f)).toDouble()).toFloat()
        val pitch = Math.toDegrees(asin((e.values[1] / g).coerceIn(-1f, 1f)).toDouble()).toFloat()

        if (!pitchInit) {
            rollF = roll
            pitchF = pitch
            pitchBase = pitch
            pitchInit = true
        } else {
            rollF += (roll - rollF) * 0.25f
            pitchF += (pitch - pitchF) * 0.25f
            pitchBase += (pitchF - pitchBase) * 0.008f
        }

        val sgn = if (invert) -1f else 1f
        // Divide the selected physical tilt range evenly across side images.
        // At the default 90°, the last image is reached at a 90° roll.
        val range = rangeDegrees.coerceIn(10f, 90f)
        val magX = ((abs(rollF) - 0.5f) / (range - 0.5f)).coerceIn(0f, 1f)
        val nx = (if (rollF < 0f) -magX else magX) * sgn

        val relPitch = pitchF - pitchBase
        val magY = ((abs(relPitch) - 1.5f) / 18.5f).coerceIn(0f, 1f)
        val ny = (if (relPitch < 0f) -magY else magY) * sgn

        if (abs(nx - tx) > 0.004f || abs(ny - ty) > 0.004f) {
            tx = nx; ty = ny
            if (!animating) {
                animating = true
                choreographer.postFrameCallback(frame)
            }
        }
    }

    private fun step(frameTimeNs: Long) {
        val dt = if (lastFrameNs == 0L) {
            1f / 60f
        } else {
            ((frameTimeNs - lastFrameNs) / 1_000_000_000f).coerceIn(0.001f, 0.05f)
        }
        lastFrameNs = frameTimeNs
        val baseK = 0.30f - smooth.coerceIn(0f, 1f) * 0.26f
        val decay = exp(ln((1f - baseK).toDouble()) * dt.toDouble() * 60.0).toFloat()
        val k = (1f - decay)
            .coerceIn(0.02f, 0.75f)
        cx += (tx - cx) * k
        cy += (ty - cy) * k
        val done = abs(tx - cx) < 0.002f && abs(ty - cy) < 0.002f
        if (done) { cx = tx; cy = ty }
        onTilt(cx, cy)
        if (done || !running) animating = false else choreographer.postFrameCallback(frame)
    }
}
