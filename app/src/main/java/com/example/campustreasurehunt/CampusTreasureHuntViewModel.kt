package com.example.campustreasurehunt

import android.content.Context
import android.hardware.Sensor
import android.hardware.SensorEvent
import android.hardware.SensorEventListener
import android.hardware.SensorManager
import android.hardware.TriggerEvent
import android.hardware.TriggerEventListener
import android.location.Location
import androidx.lifecycle.ViewModel
import com.google.android.gms.location.FusedLocationProviderClient
import com.google.android.gms.location.LocationCallback
import com.google.android.gms.location.LocationResult
import com.google.android.gms.location.LocationServices
import com.google.android.gms.location.Priority
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.pow
import kotlin.math.sin
import kotlin.math.sqrt

class CampusTreasureHuntViewModel : ViewModel (), SensorEventListener {
    private val _uiState = MutableStateFlow(UiState())
    val uiState: StateFlow<UiState> = _uiState.asStateFlow()

    private var currentClueIndex = 0
    private var startTime = 0L

    private var updatedClues: List<Clue> = emptyList()

    // Location
    private var fusedLocationClient: FusedLocationProviderClient? = null
    private var currentLocation: Location? = null

    // Sensors
    private var sensorManager: SensorManager? = null
    private var accelerometer: Sensor? = null
    private var magnetometer: Sensor? = null
    private var accelerometerReading = FloatArray(3)
    private var magnetometerReading = FloatArray(3)

    data class UiState(
        val title: String = "",
        val rules: List<String> = emptyList(),
        val currentClue: Clue? = null,
        val isHuntActive: Boolean = false,
        val elapsedTime: Long = 0L,
        val showHint: Boolean = false,
        val compassDirection: String = "N",
        val isMoving: Boolean = false,
        val currentClueNumber: Int = 1
    )

    private val clues = listOf(
        Clue(
            clueText = "Valley Library clue text",
            hintText = "Valley Library hint",
            latitude = 44.565304,
            longitude = -123.275987,
            locationInfo = "Valley Library info",
            isFinal = false
        ),
        Clue(
            clueText = "Kelley Engineering clue text",
            hintText = "Kelley Engineering hint",
            latitude = 44.567192,
            longitude = -123.278657,
            locationInfo = "Kelley Engineering info",
            isFinal = true
        )
    )

    fun initializeData(context: Context) {
        val title = context.getString(R.string.hunt_title)
        val rules = context.resources.getStringArray(R.array.hunt_rules).toList()

        // Load clue text from strings
        val clue1 = clues[0].copy(
            clueText = context.getString(R.string.clue1_text),
            hintText = context.getString(R.string.clue1_hint),
            locationInfo = context.getString(R.string.clue1_info)
        )
        val clue2 = clues[1].copy(
            clueText = context.getString(R.string.clue2_text),
            hintText = context.getString(R.string.clue2_hint),
            locationInfo = context.getString(R.string.clue2_info)
        )

        updatedClues = listOf(clue1, clue2)

        _uiState.value = _uiState.value.copy(
            title = title,
            rules = rules,
            currentClue = updatedClues[0],
            currentClueNumber = 1
        )
    }

    fun initializeSensors(context: Context) {
        // Location
        fusedLocationClient = LocationServices.getFusedLocationProviderClient(context)
        val locationRequest = com.google.android.gms.location.LocationRequest.Builder(Priority.PRIORITY_HIGH_ACCURACY, 2000L).build()
        val locationCallback = object : LocationCallback() {
            override fun onLocationResult(result: LocationResult) {
                currentLocation = result.lastLocation
            }
        }

        try {
            fusedLocationClient?.requestLocationUpdates(locationRequest, locationCallback, null)
        } catch (e: SecurityException) {}

        // Sensors
        sensorManager = context.getSystemService(Context.SENSOR_SERVICE) as SensorManager
        accelerometer = sensorManager?.getDefaultSensor(Sensor.TYPE_ACCELEROMETER)
        magnetometer = sensorManager?.getDefaultSensor(Sensor.TYPE_MAGNETIC_FIELD)

        // Significant motion
        val motionSensor = sensorManager?.getDefaultSensor(Sensor.TYPE_SIGNIFICANT_MOTION)
        motionSensor?.let { sensor ->
            val triggerListener = object : TriggerEventListener() {
                override fun onTrigger(event: TriggerEvent?) {
                    _uiState.value = _uiState.value.copy(isMoving = true)
                }
            }
            sensorManager?.requestTriggerSensor(triggerListener, sensor)
        }
    }

    fun startHunt() {
        startTime = System.currentTimeMillis()
        _uiState.value = _uiState.value.copy(isHuntActive = true)

        // Start sensors
        accelerometer?.let { sensorManager?.registerListener(this, it, SensorManager.SENSOR_DELAY_UI) }
        magnetometer?.let { sensorManager?.registerListener(this, it, SensorManager.SENSOR_DELAY_UI)}

        // Simple timer
        Thread {
            while (_uiState.value.isHuntActive) {
                val elapsed = System.currentTimeMillis() - startTime
                _uiState.value = _uiState.value.copy(elapsedTime = elapsed)
                Thread.sleep(1000)
            }
        }.start()
    }

    fun checkLocation(): Boolean {
        val clue = _uiState.value.currentClue ?: return false
        val location = currentLocation ?: return false

        val distance = calculateDistance(
            location.latitude, location.longitude,
            clue.latitude, clue.longitude
        )

        // Debug: You can temporarily add this to see what's happening
        println("DEBUG - Current: ${location.latitude}, ${location.longitude}")
        println("DEBUG - Target: ${clue.latitude}, ${clue.longitude}")
        println("DEBUG - Distance: $distance meters")
        return distance <= 10.0
    }

    private fun calculateDistance(lat1: Double, lon1: Double, lat2: Double, lon2: Double): Double {
        val dLat = Math.toRadians(lat2 - lat1)
        val dLon = Math.toRadians(lon2 - lon1)

        val a = sin(dLat / 2).pow(2) +
                cos(Math.toRadians(lat1)) * cos(Math.toRadians(lat2)) *
                sin(dLon / 2).pow(2)

        val c = 2 * atan2(sqrt(a), sqrt(1 - a))

        // Return distance in meters (convert from km)
        return 6371.0 * c * 1000
    }

    fun showHint() { _uiState.value = _uiState.value.copy(showHint = true) }
    fun hideHint() { _uiState.value = _uiState.value.copy(showHint = false) }

    fun nextClue() {
        currentClueIndex++
        if (currentClueIndex < updatedClues.size) {
            _uiState.value = _uiState.value.copy(currentClue = updatedClues[currentClueIndex],
                currentClueNumber = currentClueIndex ++)
        }
    }

    fun isCurrentClueFinal(): Boolean = _uiState.value.currentClue?.isFinal == true

    fun resetHunt() {
        currentClueIndex = 0
        _uiState.value = _uiState.value.copy(
            isHuntActive = false,
            elapsedTime = 0L,
            showHint = false,
            isMoving = false,
            currentClueNumber = 1,
            currentClue = if (updatedClues.isNotEmpty()) updatedClues[0] else null
        )
        sensorManager?.unregisterListener(this)
    }

    fun stopHunt() {
        _uiState.value = _uiState.value.copy(isHuntActive = false)
    }

    override fun onSensorChanged(event: SensorEvent) {
        when (event.sensor.type) {
            Sensor.TYPE_ACCELEROMETER -> System.arraycopy(event.values, 0, accelerometerReading, 0, 3)
            Sensor.TYPE_MAGNETIC_FIELD -> System.arraycopy(event.values, 0, magnetometerReading, 0, 3)
        }

        val rotationMatrix = FloatArray(9)
        val orientationAngles = FloatArray(3)

        if (SensorManager.getRotationMatrix(rotationMatrix, null, accelerometerReading, magnetometerReading)) {
            SensorManager.getOrientation(rotationMatrix, orientationAngles)
            val azimuth = Math.toDegrees(orientationAngles[0].toDouble()).toFloat()
            val direction = when (((azimuth + 360) % 360).toInt()) {
                in 0..44, in 316..360 -> "N"
                in 45..134 -> "E"
                in 135..224 -> "S"
                in 225..315 -> "W"
                else -> "N"
            }
            _uiState.value = _uiState.value.copy(compassDirection = direction)
        }
    }

    override fun onAccuracyChanged(sensor: Sensor?, accuracy: Int) {}

}