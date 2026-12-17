package com.wanderspectra.wear.presentation

import android.content.Context
import android.location.Location
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlin.math.abs
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.sin
import kotlin.math.sqrt

data class WearSafeZone(
    val id: String = "",
    val childId: String = "",
    val lat: Double = 0.0,
    val lng: Double = 0.0,
    val radiusFeet: Int = 500,
    val monitoringEnabled: Boolean = true
) {
    val radiusMeters: Float
        get() = radiusFeet * 0.3048f
}

data class SafeZoneExitEvent(
    val childId: String,
    val safeZoneId: String,
    val latitude: Double,
    val longitude: Double,
    val timestamp: Long
)

data class SafeZoneReentryEvent(
    val childId: String,
    val safeZoneId: String,
    val latitude: Double,
    val longitude: Double,
    val timestamp: Long
)

object WearSafetyStateRepository {

    private const val PREFS_NAME = "wear_safety_state"
    private const val KEY_CAREGIVER_ELOPEMENT = "caregiver_elopement_active"
    private const val KEY_CAREGIVER_INCIDENT_ID = "caregiver_incident_id"

    val isCaregiverElopementActive: Boolean
        get() = caregiverElopementActive

    private var caregiverIncidentId: String? = null

    val activeCaregiverIncidentId: String?
        get() = caregiverIncidentId

    private var caregiverElopementActive = false
    private var geofenceElopementDetected = false

    private val _isElopementDetected = MutableStateFlow(false)
    val isElopementDetected: StateFlow<Boolean> =
        _isElopementDetected.asStateFlow()

    private fun getSafetyPreferences(context: Context) =
        context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)

    fun restoreCaregiverElopementState(context: Context) {
        val preferences = getSafetyPreferences(context)

        caregiverElopementActive = preferences
            .getBoolean(KEY_CAREGIVER_ELOPEMENT, false)

        caregiverIncidentId = preferences
            .getString(KEY_CAREGIVER_INCIDENT_ID, null)

        updateElopementState()
    }

    private fun updateElopementState() {
        _isElopementDetected.value =
            caregiverElopementActive || geofenceElopementDetected
    }

    private val _isPlayingSound = MutableStateFlow(false)
    val isPlayingSound: StateFlow<Boolean> = _isPlayingSound.asStateFlow()

    private val _activeSafeZone = MutableStateFlow<WearSafeZone?>(null)
    val activeSafeZone: StateFlow<WearSafeZone?> = _activeSafeZone.asStateFlow()

    private var wasInsideSafeZone: Boolean? = null

    private val _safeZoneExitEvent = MutableStateFlow<SafeZoneExitEvent?>(null)
    val safeZoneExitEvent: StateFlow<SafeZoneExitEvent?> =
        _safeZoneExitEvent.asStateFlow()

    private val _safeZoneReentryEvent =
        MutableStateFlow<SafeZoneReentryEvent?>(null)

    val safeZoneReentryEvent: StateFlow<SafeZoneReentryEvent?> =
        _safeZoneReentryEvent.asStateFlow()

    fun setElopementDetected(
        context: Context,
        detected: Boolean,
        incidentId: String? = null
    ) {
        if (!detected &&
            incidentId != null &&
            incidentId != caregiverIncidentId
        ) {
            return
        }

        if (detected) {
            caregiverIncidentId = incidentId
        }

        caregiverElopementActive = detected

        getSafetyPreferences(context)
            .edit()
            .putBoolean(KEY_CAREGIVER_ELOPEMENT, detected)
            .putString(KEY_CAREGIVER_INCIDENT_ID, caregiverIncidentId)
            .apply()

        updateElopementState()
    }

    fun setPlayingSound(playing: Boolean) {
        _isPlayingSound.value = playing
    }

    private fun resetSafeZoneEvents() {
        wasInsideSafeZone = null
        _safeZoneExitEvent.value = null
        _safeZoneReentryEvent.value = null
    }

    private fun resetGeofenceElopementState() {
        geofenceElopementDetected = false
        updateElopementState()
    }

    fun updateActiveSafeZone(safeZone: WearSafeZone) {
        val previousZone = _activeSafeZone.value

        if (previousZone != safeZone) {
            resetSafeZoneEvents()
        }

        _activeSafeZone.value = safeZone

        if (!safeZone.monitoringEnabled) {
            wasInsideSafeZone = null
            resetGeofenceElopementState()
        }
    }

    fun clearActiveSafeZone() {
        _activeSafeZone.value = null
        resetGeofenceElopementState()
        resetSafeZoneEvents()
    }

    fun checkLocationAgainstSafeZone(
        latitude: Double,
        longitude: Double,
        accuracyMeters: Float = 0f
    ) {
        val safeZone = _activeSafeZone.value

        if (safeZone == null || !safeZone.monitoringEnabled) {
            resetGeofenceElopementState()
            wasInsideSafeZone = null
            return
        }

        val distanceMeters = calculateDistanceMeters(
            lat1 = latitude,
            lng1 = longitude,
            lat2 = safeZone.lat,
            lng2 = safeZone.lng
        )

        val isInside = distanceMeters <= safeZone.radiusMeters
        val accuracyIsValid = accuracyMeters > 0f && accuracyMeters.isFinite()

        if (accuracyIsValid) {
            val distanceFromBoundary =
                abs(distanceMeters - safeZone.radiusMeters)

            if (distanceFromBoundary <= accuracyMeters) {
                // GPS uncertainty overlaps the Safe Zone boundary.
                // Keep the previous state until a clearer reading arrives.
                return
            }
        }
        // Generate an exit event when the child transitions outside
        // or the first reliable location reading is outside the Safe Zone.
        if (wasInsideSafeZone != false && !isInside) {
            _safeZoneExitEvent.value = SafeZoneExitEvent(
                childId = safeZone.childId,
                safeZoneId = safeZone.id,
                latitude = latitude,
                longitude = longitude,
                timestamp = System.currentTimeMillis()
            )
        }

        // Detect an outside-to-inside Safe Zone transition.
        if (wasInsideSafeZone == false && isInside) {
            _safeZoneReentryEvent.value = SafeZoneReentryEvent(
                childId = safeZone.childId,
                safeZoneId = safeZone.id,
                latitude = latitude,
                longitude = longitude,
                timestamp = System.currentTimeMillis()
            )
        }

        wasInsideSafeZone = isInside

        // Update geofence state without overriding caregiver elopement.
        geofenceElopementDetected = !isInside
        updateElopementState()
    }

    fun calculateDistanceMeters(
        lat1: Double,
        lng1: Double,
        lat2: Double,
        lng2: Double
    ): Float {
        return try {
            val results = FloatArray(1)
            Location.distanceBetween(lat1, lng1, lat2, lng2, results)
            results[0]
        } catch (_: Throwable) {
            haversineDistanceMeters(lat1, lng1, lat2, lng2)
        }
    }

    private fun haversineDistanceMeters(
        lat1: Double,
        lng1: Double,
        lat2: Double,
        lng2: Double
    ): Float {
        val earthRadiusMeters = 6371000.0
        val dLat = Math.toRadians(lat2 - lat1)
        val dLng = Math.toRadians(lng2 - lng1)

        val a = sin(dLat / 2) * sin(dLat / 2) +
                cos(Math.toRadians(lat1)) * cos(Math.toRadians(lat2)) *
                sin(dLng / 2) * sin(dLng / 2)

        val c = 2 * atan2(sqrt(a), sqrt(1 - a))

        return (earthRadiusMeters * c).toFloat()
    }
}
