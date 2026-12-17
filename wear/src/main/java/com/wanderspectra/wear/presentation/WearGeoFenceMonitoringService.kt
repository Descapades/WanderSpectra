package com.wanderspectra.wear.presentation

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.Service
import android.content.Context
import android.content.Intent
import android.location.Location
import android.os.BatteryManager
import android.os.Build
import android.os.Handler
import android.os.IBinder
import android.os.Looper
import android.util.Log
import androidx.core.app.NotificationCompat
import com.google.android.gms.wearable.Wearable
import com.wanderspectra.wear.location.WearLocationManager
import com.wanderspectra.wear.location.WearLocationPreferences
import org.json.JSONArray
import org.json.JSONObject

class WearGeofenceMonitoringService : Service() {

    companion object {
        private const val TAG = "WearGeofenceMonitor"
        private const val CHANNEL_ID = "geofence_monitoring"
        private const val NOTIFICATION_ID = 1001

        private const val DEFAULT_CHECK_INTERVAL_MS = 30_000L
        private const val SAFE_ZONE_CHECK_INTERVAL_MS = 10_000L
        private const val ELOPEMENT_CHECK_INTERVAL_MS = 5_000L

        private const val STATUS_PATH = "/wanderspectra/status"
        private const val SAFEZONE_EXIT_PATH = "/wanderspectra/safezone/exit"
        private const val SAFEZONE_REENTRY_PATH = "/wanderspectra/safezone/reentry"
        private const val INCIDENT_ROUTE_PATH = "/wanderspectra/incident/route"
    }

    private val handler = Handler(Looper.getMainLooper())
    private var isMonitoring = false
    private var locationRequestInProgress = false
    private var lastHandledExitTimestamp: Long? = null
    private var lastHandledReentryTimestamp: Long? = null
    private var isRouteTracking = false
    private var wasCaregiverElopementActive = false
    private var routeIncidentId: String? = null
    private var routeStartTimestamp: Long? = null
    private var lastRouteLocation: Location? = null
    private var routeDistanceMeters = 0.0
    private val routePoints = mutableListOf<Location>()
    private fun getCheckInterval(): Long {
        return when {
            WearSafetyStateRepository.isElopementDetected.value ->
                ELOPEMENT_CHECK_INTERVAL_MS

            WearSafetyStateRepository.activeSafeZone.value?.monitoringEnabled == true ->
                SAFE_ZONE_CHECK_INTERVAL_MS

            else -> DEFAULT_CHECK_INTERVAL_MS
        }
    }

    private val monitoringRunnable = object : Runnable {
        override fun run() {
            if (!isMonitoring) return

            val activeIncidentId =
                WearSafetyStateRepository.activeCaregiverIncidentId

            if (isRouteTracking &&
                routeIncidentId != null &&
                routeIncidentId == activeIncidentId &&
                !WearSafetyStateRepository.isCaregiverElopementActive
            ) {
                finalizeCaregiverRoute()
            }
            if (!locationRequestInProgress) {
                locationRequestInProgress = true

                WearLocationManager.fetchLocation(
                    this@WearGeofenceMonitoringService
                ) { location ->

                    locationRequestInProgress = false

                    if (!isMonitoring) return@fetchLocation

                    if (location != null) {
                        Log.d(
                            TAG,
                            "GPS accuracy: ${location.accuracy} meters"
                        )
                        sendWearableStatus(
                            latitude = location.latitude,
                            longitude = location.longitude
                        )
                        val activeSafeZone = WearSafetyStateRepository.activeSafeZone.value

                        if (activeSafeZone?.monitoringEnabled == true) {
                            WearSafetyStateRepository.checkLocationAgainstSafeZone(
                                location.latitude,
                                location.longitude,
                                accuracyMeters = location.accuracy
                            )
                        }
                        val caregiverElopementActive =
                            WearSafetyStateRepository.isCaregiverElopementActive

                        if (caregiverElopementActive && !wasCaregiverElopementActive) {
                            startRouteTracking(
                                latitude = location.latitude,
                                longitude = location.longitude,
                                timestamp = System.currentTimeMillis(),
                                incidentId = WearSafetyStateRepository.activeCaregiverIncidentId
                            )
                        }

                        wasCaregiverElopementActive = caregiverElopementActive

                        if (isRouteTracking &&
                            WearSafetyStateRepository.isElopementDetected.value
                        ) {
                            val previousLocation = lastRouteLocation

                            if (previousLocation != null) {
                                val distance = WearSafetyStateRepository.calculateDistanceMeters(
                                    lat1 = previousLocation.latitude,
                                    lng1 = previousLocation.longitude,
                                    lat2 = location.latitude,
                                    lng2 = location.longitude
                                )

                                if (distance > 0f) {
                                    routeDistanceMeters += distance.toDouble()
                                }

                                lastRouteLocation = Location("route_point").apply {
                                    latitude = location.latitude
                                    longitude = location.longitude
                                    time = System.currentTimeMillis()
                                }

                                lastRouteLocation?.let { routePoint ->
                                    routePoints.add(Location(routePoint))
                                }
                            }
                        }
                        val exitEvent = WearSafetyStateRepository.safeZoneExitEvent.value
                        val safeZoneMonitoringEnabled =
                            WearSafetyStateRepository.activeSafeZone.value?.monitoringEnabled == true

                        if (safeZoneMonitoringEnabled &&
                            exitEvent != null &&
                            exitEvent.timestamp != lastHandledExitTimestamp
                        ) {
                            lastHandledExitTimestamp = exitEvent.timestamp

                            startRouteTracking(
                                latitude = exitEvent.latitude,
                                longitude = exitEvent.longitude,
                                timestamp = exitEvent.timestamp
                            )

                            Log.i(
                                TAG,
                                "SAFE_ZONE_EXIT: childId=${exitEvent.childId}, " +
                                        "safeZoneId=${exitEvent.safeZoneId}, " +
                                        "timestamp=${exitEvent.timestamp}"
                            )
                            sendSafeZoneExitEvent(exitEvent)
                        }
                        val reentryEvent =
                            WearSafetyStateRepository.safeZoneReentryEvent.value

                        if (safeZoneMonitoringEnabled &&
                            reentryEvent != null &&
                            reentryEvent.timestamp != lastHandledReentryTimestamp
                        ) {
                            lastHandledReentryTimestamp = reentryEvent.timestamp

                            if (caregiverElopementActive) {
                                return@fetchLocation
                            }

                            Log.i(
                                TAG,
                                "GPS route before re-entry: " +
                                        "points=${routePoints.size}, " +
                                        "distanceMeters=$routeDistanceMeters, " +
                                        "tracking=$isRouteTracking"
                            )
                            isRouteTracking = false

                            val finalRoutePoint = Location("safe_zone_reentry").apply {
                                latitude = reentryEvent.latitude
                                longitude = reentryEvent.longitude
                                time = reentryEvent.timestamp
                            }

                            val previousRoutePoint = lastRouteLocation

                            if (previousRoutePoint != null) {
                                val finalDistance = previousRoutePoint.distanceTo(finalRoutePoint)

                                if (finalDistance > 0f) {
                                    routeDistanceMeters += finalDistance.toDouble()
                                }
                            }

                            lastRouteLocation = finalRoutePoint
                            routePoints.add(Location(finalRoutePoint))

                            Log.i(
                                TAG,
                                "SAFE_ZONE_REENTRY: childId=${reentryEvent.childId}, " +
                                        "safeZoneId=${reentryEvent.safeZoneId}, " +
                                        "timestamp=${reentryEvent.timestamp}"
                            )
                            sendSafeZoneReentryEvent(reentryEvent)
                        }
                    } else {
                        Log.w(TAG, "Location unavailable. Will retry.")
                    }
                }
            }

            handler.postDelayed(this, getCheckInterval())
        }
    }

    override fun onCreate() {
        super.onCreate()

        WearSafetyStateRepository.restoreCaregiverElopementState(this)
        WearSafeZoneStorage.restore(this)
        createNotificationChannel()
    }

    override fun onStartCommand(
        intent: Intent?,
        flags: Int,
        startId: Int
    ): Int {
        if (!WearLocationPreferences.isLocationEnabled(this)) {
            Log.d(TAG, "Monitoring disabled by child location preference")
            stopMonitoring()
            return START_NOT_STICKY
        }

        startForeground(
            NOTIFICATION_ID,
            createNotification()
        )

        if (!isMonitoring) {
            lastHandledExitTimestamp =
                WearSafetyStateRepository.safeZoneExitEvent.value?.timestamp

            lastHandledReentryTimestamp =
                WearSafetyStateRepository.safeZoneReentryEvent.value?.timestamp
            isMonitoring = true
            handler.post(monitoringRunnable)
        }

        return START_STICKY
    }

    private fun getCaregiverNodeId(): String? {
        return getSharedPreferences(
            "wanderspectra_connection",
            Context.MODE_PRIVATE
        ).getString("caregiverNodeId", null)
    }

    private fun sendWearableStatus(latitude: Double, longitude: Double) {
        val caregiverNodeId = getCaregiverNodeId()
        val childId = getSharedPreferences(
            "wanderspectra_child",
            Context.MODE_PRIVATE
        ).getString("childId", null)

        if (caregiverNodeId.isNullOrBlank() || childId.isNullOrBlank()) {
            Log.w(
                TAG, "Cannot send wearable status: " +
                        "caregiverNodeIdMissing=${caregiverNodeId.isNullOrBlank()}, " +
                        "childIdMissing=${childId.isNullOrBlank()}"
            )
            return
        }

        val batteryManager = getSystemService(Context.BATTERY_SERVICE) as BatteryManager
        val batteryLevel = batteryManager.getIntProperty(
            BatteryManager.BATTERY_PROPERTY_CAPACITY
        )

        val payload = JSONObject().apply {
            put("childId", childId)
            put("batteryLevel", batteryLevel)
            put("latitude", latitude)
            put("longitude", longitude)
            put("timestamp", System.currentTimeMillis())
        }

        Wearable.getMessageClient(this)
            .sendMessage(
                caregiverNodeId,
                STATUS_PATH,
                payload.toString().toByteArray(Charsets.UTF_8)
            )
            .addOnSuccessListener {
                Log.d(TAG, "Wearable status message sent")
            }
            .addOnFailureListener { exception ->
                Log.e(TAG, "Failed to send wearable status", exception)
            }
    }

    private fun sendSafeZoneExitEvent(exitEvent: SafeZoneExitEvent) {
        val caregiverNodeId = getCaregiverNodeId()

        if (caregiverNodeId.isNullOrBlank()) {
            Log.w(TAG, "No caregiver phone saved. Cannot send Safe Zone exit.")
            return
        }

        val payload = JSONObject().apply {
            put("childId", exitEvent.childId)
            put("safeZoneId", exitEvent.safeZoneId)
            put("latitude", exitEvent.latitude)
            put("longitude", exitEvent.longitude)
            put("timestamp", exitEvent.timestamp)
        }

        Wearable.getMessageClient(this)
            .sendMessage(
                caregiverNodeId,
                SAFEZONE_EXIT_PATH,
                payload.toString().toByteArray(Charsets.UTF_8)
            )
            .addOnSuccessListener {
                Log.i(TAG, "Safe Zone exit message sent to caregiver phone")
            }
            .addOnFailureListener { exception ->
                Log.e(TAG, "Failed to send Safe Zone exit message", exception)
            }
    }

    private fun startRouteTracking(
        latitude: Double,
        longitude: Double,
        timestamp: Long,
        incidentId: String? = null
    ) {
        if (isRouteTracking) return

        isRouteTracking = true
        routeIncidentId = incidentId
        routeStartTimestamp = timestamp
        routeDistanceMeters = 0.0

        val startLocation = Location("route_start").apply {
            this.latitude = latitude
            this.longitude = longitude
            time = timestamp
        }

        lastRouteLocation = startLocation

        routePoints.clear()
        routePoints.add(Location(startLocation))
    }

    private fun buildRoutePayload(): JSONObject {
        return JSONObject().apply {
            put("startTimestamp", routeStartTimestamp)
            put("distanceTraveledMeters", routeDistanceMeters)

            val pointsArray = JSONArray()

            routePoints.forEach { point ->
                pointsArray.put(
                    JSONObject().apply {
                        put("latitude", point.latitude)
                        put("longitude", point.longitude)
                        put("timestamp", point.time)
                    }
                )
            }

            put("routePoints", pointsArray)
        }
    }

    private fun finalizeCaregiverRoute() {
        val incidentId = routeIncidentId

        if (!isRouteTracking || incidentId.isNullOrBlank()) {
            return
        }

        isRouteTracking = false

        Log.i(
            TAG,
            "Finalizing caregiver incident route: " +
                    "points=${routePoints.size}, " +
                    "distanceMeters=$routeDistanceMeters"
        )

        sendIncidentRoute(incidentId)
    }

    private fun sendIncidentRoute(incidentId: String) {
        val caregiverNodeId = getCaregiverNodeId()

        val childId = getSharedPreferences(
            "wanderspectra_child",
            Context.MODE_PRIVATE
        ).getString("childId", null)

        if (caregiverNodeId.isNullOrBlank() ||
            childId.isNullOrBlank() ||
            incidentId.isBlank()
        ) {
            Log.w(TAG, "Cannot send incident route: missing identifiers")
            return
        }

        val payload = JSONObject().apply {
            put("incidentId", incidentId)
            put("childId", childId)
            put("timestamp", System.currentTimeMillis())
            put("routeData", buildRoutePayload())
        }

        Wearable.getMessageClient(this)
            .sendMessage(
                caregiverNodeId,
                INCIDENT_ROUTE_PATH,
                payload.toString().toByteArray(Charsets.UTF_8)
            )
            .addOnSuccessListener {
                Log.i(TAG, "Incident route message sent")
            }
            .addOnFailureListener { exception ->
                Log.e(TAG, "Failed to send incident route", exception)
            }
    }

    private fun sendSafeZoneReentryEvent(reentryEvent: SafeZoneReentryEvent) {
        val caregiverNodeId = getCaregiverNodeId()

        if (caregiverNodeId.isNullOrBlank()) {
            Log.w(TAG, "No caregiver phone saved. Cannot send Safe Zone re-entry.")
            return
        }

        val payload = JSONObject().apply {
            put("childId", reentryEvent.childId)
            put("safeZoneId", reentryEvent.safeZoneId)
            put("latitude", reentryEvent.latitude)
            put("longitude", reentryEvent.longitude)
            put("timestamp", reentryEvent.timestamp)
        }
        payload.put("routeData", buildRoutePayload())

        Wearable.getMessageClient(this)
            .sendMessage(
                caregiverNodeId,
                SAFEZONE_REENTRY_PATH,
                payload.toString().toByteArray(Charsets.UTF_8)
            )
            .addOnSuccessListener {
                Log.i(TAG, "Safe Zone re-entry message sent to caregiver phone")
            }
            .addOnFailureListener { exception ->
                Log.e(TAG, "Failed to send Safe Zone re-entry message", exception)
            }
    }

    private fun clearMonitoringCallbacks() {
        isMonitoring = false
        handler.removeCallbacks(monitoringRunnable)
    }

    private fun stopMonitoring() {
        clearMonitoringCallbacks()
        stopSelf()
    }

    override fun onDestroy() {
        clearMonitoringCallbacks()
        super.onDestroy()
    }

    override fun onBind(intent: Intent?): IBinder? = null

    private fun createNotificationChannel() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val channel = NotificationChannel(
                CHANNEL_ID,
                "Safe Zone Monitoring",
                NotificationManager.IMPORTANCE_LOW
            )

            getSystemService(NotificationManager::class.java)
                .createNotificationChannel(channel)
        }
    }

    private fun createNotification(): Notification {
        return NotificationCompat.Builder(this, CHANNEL_ID)
            .setContentTitle("WanderSpectra")
            .setContentText("Safe Zone monitoring is active")
            .setSmallIcon(android.R.drawable.ic_menu_mylocation)
            .setOngoing(true)
            .build()
    }
}