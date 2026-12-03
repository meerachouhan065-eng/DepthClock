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
import kotlin.math.atan2

/**
 * Gravity sensor se phone ka tilt padhta hai, smooth karta hai, aur (x, y) in [-1, 1] deta hai.
 * - Sirf start() ke baad sensor chalta hai (wallpaper visible / activity resumed).
 * - Animation tabhi chalti hai jab tilt badal raha ho; rukte hi band (battery).
 * - Resting pose dheere dheere recenter hota hai (haath mein ek taraf jhuka phone ho to bhi theek).
 * - Battery saver on ho to start nahi hota.
 * Main thread par hi banao aur use karo.
 */
class TiltController(ctx: Context, private val onTilt: (Float, Float) -> Unit) : SensorEventListener {
    private val appCtx = ctx.applicationContext
    private val sm = appCtx.getSystemService(Context.SENSOR_SERVICE) as SensorManager
    private val pm = appCtx.getSystemService(Context.POWER_SERVICE) as PowerManager
    private val sensor: Sensor? =
        sm.getDefaultSensor(Sensor.TYPE_GRAVITY) ?: sm.getDefaultSensor(Sensor.TYPE_ACCELEROMETER)
    private val choreographer = Choreographer.getInstance()

    var smooth = 0.5f       // 0..1, zyada = slow/smooth
    var invert = false

    private var running = false
    private var animating = false
    private var haveRef = false
    private var rollF = 0f
    private var pitchF = 0f
    private var refRoll = 0f
    private var refPitch = 0f
    private var tx = 0f
    private var ty = 0f
    private var cx = 0f
    private var cy = 0f

    private val frame = Choreographer.FrameCallback { step() }

    fun start() {
        if (running || sensor == null || pm.isPowerSaveMode) return
        running = true
        haveRef = false
        sm.registerListener(this, sensor, SensorManager.SENSOR_DELAY_GAME)
    }

    fun stop() {
        running = false
        sm.unregisterListener(this)
        choreographer.removeFrameCallback(frame)
        animating = false
        tx = 0f; ty = 0f; cx = 0f; cy = 0f
    }

    override fun onAccuracyChanged(s: Sensor?, accuracy: Int) {}

    override fun onSensorChanged(e: SensorEvent) {
        val g = 9.81f
        val x = e.values[0]
        val y = e.values[1]
        val z = e.values[2]
        val roll = Math.toDegrees(asin((x / g).coerceIn(-1f, 1f)).toDouble()).toFloat()
        val pitch = Math.toDegrees(atan2(z.toDouble(), y.toDouble())).toFloat()
        if (!haveRef) {
            refRoll = roll; refPitch = pitch; rollF = roll; pitchF = pitch
            haveRef = true
        }
        rollF += (roll - rollF) * 0.25f
        pitchF += (pitch - pitchF) * 0.25f
        refRoll += (rollF - refRoll) * 0.004f      // slow recenter
        refPitch += (pitchF - refPitch) * 0.004f
        val sgn = if (invert) -1f else 1f
        val nx = ((rollF - refRoll) / 20f).coerceIn(-1f, 1f) * sgn
        val ny = ((pitchF - refPitch) / 20f).coerceIn(-1f, 1f) * sgn
        if (abs(nx - tx) > 0.004f || abs(ny - ty) > 0.004f) {
            tx = nx; ty = ny
            if (!animating) {
                animating = true
                choreographer.postFrameCallback(frame)
            }
        }
    }

    private fun step() {
        val k = 0.30f - smooth.coerceIn(0f, 1f) * 0.26f
        cx += (tx - cx) * k
        cy += (ty - cy) * k
        val done = abs(tx - cx) < 0.002f && abs(ty - cy) < 0.002f
        if (done) { cx = tx; cy = ty }
        onTilt(cx, cy)
        if (done || !running) animating = false else choreographer.postFrameCallback(frame)
    }
}
