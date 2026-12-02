package com.coolapps.digital.alarm.clock.data.sensor

import android.content.Context
import android.hardware.Sensor
import android.hardware.SensorEvent
import android.hardware.SensorEventListener
import android.hardware.SensorManager
import android.os.SystemClock
import com.coolapps.digital.alarm.clock.domain.mission.AccelSample
import dagger.hilt.android.qualifiers.ApplicationContext
import jakarta.inject.Inject
import kotlinx.coroutines.channels.awaitClose
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.callbackFlow

fun interface ShakeSensorSource {
    fun accelerometerSamples(): Flow<AccelSample>?
}

class AndroidShakeSensorSource @Inject constructor(
    @ApplicationContext context: Context,
) : ShakeSensorSource {
    private val sensorManager = context.getSystemService(SensorManager::class.java)

    override fun accelerometerSamples(): Flow<AccelSample>? {
        val manager = sensorManager ?: return null
        val accelerometer = manager.getDefaultSensor(Sensor.TYPE_ACCELEROMETER) ?: return null
        return callbackFlow {
            val listener = object : SensorEventListener {
                override fun onSensorChanged(event: SensorEvent) {
                    trySend(
                        AccelSample(event.values[0], event.values[1], event.values[2], SystemClock.elapsedRealtime()),
                    )
                }

                override fun onAccuracyChanged(sensor: Sensor?, accuracy: Int) = Unit
            }
            if (!manager.registerListener(listener, accelerometer, SensorManager.SENSOR_DELAY_GAME)) {
                close()
                return@callbackFlow
            }
            awaitClose { manager.unregisterListener(listener) }
        }
    }
}
