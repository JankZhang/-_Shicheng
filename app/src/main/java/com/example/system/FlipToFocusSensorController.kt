package com.example.system

import android.content.Context
import android.hardware.Sensor
import android.hardware.SensorEvent
import android.hardware.SensorEventListener
import android.hardware.SensorManager
import android.media.AudioAttributes
import android.os.Build
import android.os.VibrationAttributes
import android.os.VibrationEffect
import android.os.Vibrator
import android.os.VibratorManager
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

/**
 * Hardware gravity/accelerometer listener for "Flip to Focus" (翻转手机即专注):
 * - Prefers Sensor.TYPE_GRAVITY (hardware sensor fusion immune to desk impact & vibration jitter),
 *   falling back to low-pass filtered Sensor.TYPE_ACCELEROMETER.
 * - Forgiving face-down threshold (gz < -6.4 m/s², ~49° cone) with wide hysteresis (exit at gz > -4.4 m/s²)
 *   so thick camera bumps, soft/sloped surfaces, and natural hand flips trigger reliably without false resets.
 * - Requires zero dangerous Android permissions; cleanly registers/unregisters with lifecycle.
 */
class FlipToFocusSensorController(context: Context) : SensorEventListener {
    private val appCtx = context.applicationContext
    private val sensorManager = appCtx.getSystemService(Context.SENSOR_SERVICE) as? SensorManager
    private val gravitySensor: Sensor? = sensorManager?.getDefaultSensor(Sensor.TYPE_GRAVITY)
    private val accelerometer: Sensor? = sensorManager?.getDefaultSensor(Sensor.TYPE_ACCELEROMETER)
    private val activeSensor: Sensor? = gravitySensor ?: accelerometer
    private val usingGravitySensor: Boolean = gravitySensor != null

    private val _isFaceDown = MutableStateFlow(false)
    val isFaceDown: StateFlow<Boolean> = _isFaceDown.asStateFlow()

    val isHardwareSupported: Boolean
        get() = activeSensor != null

    private var registered = false
    private var hasFilteredSample = false
    private var filteredZ = 0f

    fun start() {
        if (registered || activeSensor == null) return
        hasFilteredSample = false
        filteredZ = 0f
        registered = sensorManager?.registerListener(
            this,
            activeSensor,
            SensorManager.SENSOR_DELAY_NORMAL
        ) == true
    }

    fun stop() {
        if (!registered) return
        sensorManager?.unregisterListener(this)
        registered = false
        hasFilteredSample = false
        filteredZ = 0f
        _isFaceDown.value = false
    }

    override fun onSensorChanged(event: SensorEvent?) {
        val values = event?.values ?: return
        if (values.size < 3) return
        val rawZ = values[2]
        val gz = if (usingGravitySensor) {
            rawZ
        } else {
            // Low-pass filter isolates gravity from desk impacts, wrist tremor, and vibrator motor bounce
            if (!hasFilteredSample) {
                hasFilteredSample = true
                filteredZ = rawZ
            } else {
                filteredZ += 0.45f * (rawZ - filteredZ)
            }
            filteredZ
        }

        // Hysteresis prevents jitter near threshold and resists vibrator recoil on hard desks
        val currentlyDown = _isFaceDown.value
        val nextDown = if (currentlyDown) {
            gz < -4.4f
        } else {
            gz < -6.4f
        }
        if (nextDown != currentlyDown) {
            _isFaceDown.value = nextDown
        }
    }

    override fun onAccuracyChanged(sensor: Sensor?, accuracy: Int) = Unit

    /**
     * Distinct double-pulse vibration with USAGE_ALARM so it reliably fires when flipping
     * face-down to start, resume, or arm Flip-to-Focus even in quiet/no-haptics mode.
     */
    fun pulseFlipConfirm() {
        vibratePattern(
            timings = longArrayOf(0L, 140L, 85L, 190L),
            amplitudes = intArrayOf(0, 255, 0, 255)
        )
    }

    /** Crisp single-pulse confirmation when returning the phone face-down during lift grace. */
    fun pulseFlipResumeConfirm() {
        vibratePattern(
            timings = longArrayOf(0L, 125L),
            amplitudes = intArrayOf(0, 240)
        )
    }

    /** Single firm pulse when lifting the phone triggers auto-pause. */
    fun pulseFlipPause() {
        vibratePattern(
            timings = longArrayOf(0L, 170L),
            amplitudes = intArrayOf(0, 225)
        )
    }

    private fun vibratePattern(timings: LongArray, amplitudes: IntArray) {
        val vibrator: Vibrator = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            (appCtx.getSystemService(Context.VIBRATOR_MANAGER_SERVICE) as? VibratorManager)?.defaultVibrator
        } else {
            @Suppress("DEPRECATION")
            appCtx.getSystemService(Context.VIBRATOR_SERVICE) as? Vibrator
        } ?: return
        if (!vibrator.hasVibrator()) return

        runCatching { vibrator.cancel() }

        val fired = runCatching {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                val effect = if (vibrator.hasAmplitudeControl()) {
                    VibrationEffect.createWaveform(timings, amplitudes, -1)
                } else {
                    VibrationEffect.createWaveform(timings, -1)
                }
                val attrs = VibrationAttributes.Builder()
                    .setUsage(VibrationAttributes.USAGE_ALARM)
                    .build()
                vibrator.vibrate(effect, attrs)
            } else if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                val effect = if (vibrator.hasAmplitudeControl()) {
                    VibrationEffect.createWaveform(timings, amplitudes, -1)
                } else {
                    VibrationEffect.createWaveform(timings, -1)
                }
                val attrs = AudioAttributes.Builder()
                    .setUsage(AudioAttributes.USAGE_ALARM)
                    .setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION)
                    .build()
                @Suppress("DEPRECATION")
                vibrator.vibrate(effect, attrs)
            } else {
                @Suppress("DEPRECATION")
                vibrator.vibrate(timings, -1)
            }
            true
        }.getOrDefault(false)

        if (!fired) {
            runCatching {
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                    vibrator.vibrate(VibrationEffect.createWaveform(timings, -1))
                } else {
                    @Suppress("DEPRECATION")
                    vibrator.vibrate(timings, -1)
                }
            }
        }
    }
}
