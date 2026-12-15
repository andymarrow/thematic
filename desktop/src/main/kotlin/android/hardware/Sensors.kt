package android.hardware

/** A Mac has no motion sensors: asking for one gives nothing, and nothing is ever reported. */
class Sensor private constructor() {
    companion object {
        const val TYPE_ACCELEROMETER = 1
        const val TYPE_GRAVITY = 9
        const val TYPE_LINEAR_ACCELERATION = 10
    }
}

class SensorEvent {
    @JvmField val values = FloatArray(3)
    @JvmField var sensor: Sensor? = null
    @JvmField var timestamp = 0L
}

interface SensorEventListener {
    fun onSensorChanged(event: SensorEvent)
    fun onAccuracyChanged(sensor: Sensor?, accuracy: Int)
}

class SensorManager private constructor() {
    fun getDefaultSensor(@Suppress("UNUSED_PARAMETER") type: Int): Sensor? = null
    fun registerListener(l: SensorEventListener?, s: Sensor?, rate: Int): Boolean = false
    fun unregisterListener(l: SensorEventListener?) {}
    companion object {
        const val SENSOR_DELAY_GAME = 1
        const val SENSOR_DELAY_UI = 2
        const val SENSOR_DELAY_NORMAL = 3
        const val GRAVITY_EARTH = 9.80665f
    }
}
