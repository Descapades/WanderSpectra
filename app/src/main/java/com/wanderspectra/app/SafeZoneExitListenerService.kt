package com.wanderspectra.app

import android.util.Log
import com.google.android.gms.wearable.MessageEvent
import com.google.android.gms.wearable.WearableListenerService
import com.google.firebase.auth.FirebaseAuth
import org.json.JSONObject

class SafeZoneExitListenerService : WearableListenerService() {

    companion object {
        private const val TAG = "SafeZoneExitListener"
        private const val SAFE_ZONE_EXIT_PATH = "/wanderspectra/safezone/exit"
        private const val SAFE_ZONE_REENTRY_PATH = "/wanderspectra/safezone/reentry"
        private const val INCIDENT_ROUTE_PATH = "/wanderspectra/incident/route"
        private const val LOW_BATTERY_PATH = "/wanderspectra/battery/low"
        private const val BATTERY_STATUS_PATH = "/wanderspectra/battery/status"
        private const val WEARABLE_STATUS_PATH = "/wanderspectra/status"
        private const val MAX_EVENT_AGE_MS = 5 * 60_000L
        private const val MAX_FUTURE_OFFSET_MS = 60_000L
        private const val LOW_BATTERY_THRESHOLD = 20
        private const val MAX_ROUTE_POINTS = 500
    }

    override fun onMessageReceived(messageEvent: MessageEvent) {
        super.onMessageReceived(messageEvent)

        if (messageEvent.path == WEARABLE_STATUS_PATH) {
            try {
                val payload = JSONObject(
                    String(messageEvent.data, Charsets.UTF_8)
                )

                val childId = payload.getString("childId")
                val batteryLevel = payload.getInt("batteryLevel")
                val latitude = payload.getDouble("latitude")
                val longitude = payload.getDouble("longitude")
                val timestamp = payload.getLong("timestamp")

                if (
                    childId.isBlank() ||
                    batteryLevel !in 0..100 ||
                    !areCoordinatesValid(latitude, longitude) ||
                    !isTimestampValid(timestamp)
                ) {
                    Log.w(TAG, "Wearable status rejected: invalid data")
                    return
                }

                val caregiverId = FirebaseAuth.getInstance().currentUser?.uid

                if (caregiverId == null) {
                    Log.w(TAG, "Wearable status rejected: no authenticated caregiver")
                    return
                }

                val repository = WearableRepository(applicationContext)

                repository.getWearable(
                    childId = childId,
                    onSuccess = { wearable ->
                        if (!isRegisteredWearable(wearable?.deviceId, messageEvent.sourceNodeId)) {
                            Log.w(
                                TAG,
                                "Wearable status rejected: unrecognized device"
                            )
                        } else {
                            repository.updateWearableLocation(
                                childId = childId,
                                latitude = latitude,
                                longitude = longitude,
                                timestamp = timestamp,
                                onSuccess = {},
                                onFailure = { exception ->
                                    Log.e(
                                        TAG,
                                        "Failed to save background wearable location",
                                        exception
                                    )
                                }
                            )

                            repository.updateWearableBattery(
                                childId = childId,
                                batteryLevel = batteryLevel,
                                onSuccess = {},
                                onFailure = { exception ->
                                    Log.e(
                                        TAG,
                                        "Failed to save background wearable battery",
                                        exception
                                    )
                                }
                            )
                        }
                    },
                    onFailure = { exception ->
                        Log.e(
                            TAG,
                            "Failed to validate wearable status",
                            exception
                        )
                    }
                )

            } catch (exception: Exception) {
                Log.e(TAG, "Invalid wearable status message", exception)
            }

            return
        }
        if (messageEvent.path == BATTERY_STATUS_PATH) {
            try {
                val payload = JSONObject(
                    String(messageEvent.data, Charsets.UTF_8)
                )

                val childId = payload.getString("childId")
                val batteryLevel = payload.getInt("batteryLevel")
                val timestamp = payload.getLong("timestamp")

                if (
                    childId.isBlank() ||
                    batteryLevel !in 0..100 ||
                    !isTimestampValid(timestamp)
                ) {
                    Log.w(TAG, "Periodic battery status rejected: invalid data")
                    return
                }

                if (FirebaseAuth.getInstance().currentUser == null) {
                    Log.w(TAG, "Periodic battery status rejected: no authenticated caregiver")
                    return
                }

                val repository = WearableRepository(applicationContext)

                repository.getWearable(
                    childId = childId,
                    onSuccess = { wearable ->
                        if (!isRegisteredWearable(wearable?.deviceId, messageEvent.sourceNodeId)) {
                            Log.w(TAG, "Periodic battery status rejected: unrecognized device")
                        } else {
                            repository.updateWearableBattery(
                                childId = childId,
                                batteryLevel = batteryLevel,
                                onSuccess = {
                                    if (batteryLevel > LOW_BATTERY_THRESHOLD) {
                                        CaregiverNotificationPreferences.setLowBatteryNotificationSent(
                                            applicationContext,
                                            childId,
                                            false
                                        )
                                    } else if (
                                        CaregiverNotificationPreferences.isLowBatteryAlertEnabled(
                                            applicationContext
                                        ) &&
                                        !CaregiverNotificationPreferences.hasLowBatteryNotificationBeenSent(
                                            applicationContext,
                                            childId
                                        )
                                    ) {
                                        val notificationSent =
                                            CaregiverNotificationManager.sendCaregiverNotification(
                                                context = applicationContext,
                                                title = "Wearable Low Battery",
                                                message = "Your child's wearable battery is at $batteryLevel%. Please charge the device."
                                            )

                                        if (notificationSent) {
                                            CaregiverNotificationPreferences.setLowBatteryNotificationSent(
                                                applicationContext,
                                                childId,
                                                true
                                            )

                                            Log.i(TAG, "Periodic low battery notification posted")
                                        }
                                    }
                                },
                                onFailure = { exception ->
                                    Log.e(TAG, "Failed to save periodic battery status", exception)
                                }
                            )
                        }
                    },
                    onFailure = { exception ->
                        Log.e(TAG, "Failed to validate periodic battery status", exception)
                    }
                )

            } catch (exception: Exception) {
                Log.e(TAG, "Invalid periodic battery status message", exception)
            }

            return
        }
        if (messageEvent.path == LOW_BATTERY_PATH) {
            try {
                val payload = JSONObject(
                    String(messageEvent.data, Charsets.UTF_8)
                )

                val childId = payload.getString("childId")
                val batteryLevel = payload.getInt("batteryLevel")
                val timestamp = payload.getLong("timestamp")

                if (
                    childId.isBlank() ||
                    batteryLevel !in 0..LOW_BATTERY_THRESHOLD ||
                    !isTimestampValid(timestamp)
                ) {
                    Log.w(TAG, "Low battery message rejected: invalid data")
                    return
                }

                if (FirebaseAuth.getInstance().currentUser == null) {
                    Log.w(TAG, "Low battery message rejected: no authenticated caregiver")
                    return
                }

                WearableRepository(applicationContext).getWearable(
                    childId = childId,
                    onSuccess = { wearable ->
                        if (!isRegisteredWearable(wearable?.deviceId, messageEvent.sourceNodeId)) {
                            Log.w(
                                TAG,
                                "Low battery message rejected: wearable does not match registered device"
                            )
                        } else {
                            if (
                                CaregiverNotificationPreferences.isLowBatteryAlertEnabled(
                                    applicationContext
                                ) &&
                                !CaregiverNotificationPreferences.hasLowBatteryNotificationBeenSent(
                                    applicationContext,
                                    childId
                                )
                            ) {
                                val notificationSent =
                                    CaregiverNotificationManager.sendCaregiverNotification(
                                        context = applicationContext,
                                        title = "Wearable Low Battery",
                                        message = "Your child's wearable battery is at $batteryLevel%. Please charge the device."
                                    )

                                if (notificationSent) {
                                    CaregiverNotificationPreferences.setLowBatteryNotificationSent(
                                        applicationContext,
                                        childId,
                                        true
                                    )

                                    Log.i(TAG, "Low battery notification posted")
                                } else {
                                    Log.w(TAG, "Low battery notification could not be posted")
                                }
                            }
                        }
                    },
                    onFailure = { exception ->
                        Log.e(
                            TAG,
                            "Failed to validate low battery wearable",
                            exception
                        )
                    }
                )
            } catch (exception: Exception) {
                Log.e(TAG, "Invalid low battery message", exception)
            }

            return
        }

        if (messageEvent.path != SAFE_ZONE_EXIT_PATH &&
            messageEvent.path != SAFE_ZONE_REENTRY_PATH &&
            messageEvent.path != INCIDENT_ROUTE_PATH
        ) return

        if (!PrivacyPreferences.isChildLocationEnabled(applicationContext)) {
            Log.d(TAG, "Location event ignored: child location sharing disabled")
            return
        }

        if (messageEvent.path == INCIDENT_ROUTE_PATH) {
            handleIncidentRoute(messageEvent)
            return
        }

        if (messageEvent.path == SAFE_ZONE_REENTRY_PATH) {
            handleSafeZoneReentry(messageEvent)
            return
        }

        try {
            val payload = JSONObject(
                String(messageEvent.data, Charsets.UTF_8)
            )

            val childId = payload.getString("childId")
            val safeZoneId = payload.getString("safeZoneId")
            val latitude = payload.getDouble("latitude")
            val longitude = payload.getDouble("longitude")
            val timestamp = payload.getLong("timestamp")

            if (
                childId.isBlank() ||
                safeZoneId.isBlank() ||
                !areCoordinatesValid(latitude, longitude) ||
                !isTimestampValid(timestamp)
            ) {
                Log.w(TAG, "Safe Zone exit rejected: invalid event data")
                return
            }

            val caregiverId = FirebaseAuth.getInstance().currentUser?.uid

            if (caregiverId == null) {
                Log.w(TAG, "Safe Zone exit rejected: no authenticated caregiver")
                return
            }

            val repository = WearableRepository(applicationContext)

            repository.getWearable(
                childId = childId,
                onSuccess = wearableCallback@{ wearable ->

                    if (!isRegisteredWearable(wearable?.deviceId, messageEvent.sourceNodeId)) {
                        Log.w(
                            TAG,
                            "Safe Zone exit rejected: wearable does not match registered device"
                        )
                        return@wearableCallback
                    }

                    Log.i(TAG, "Safe Zone exit validated against registered wearable")

                    SafeZoneRepository().getById(
                        safeZoneId
                    ) safeZoneCallback@{ safeZone ->
                        if (!PrivacyPreferences.isChildLocationEnabled(applicationContext)) {
                            return@safeZoneCallback
                        }
                        if (
                            safeZone == null ||
                            safeZone.childId != childId ||
                            !safeZone.monitoringEnabled
                        ) {
                            Log.w(
                                TAG,
                                "Safe Zone exit rejected: invalid Safe Zone"
                            )
                            return@safeZoneCallback
                        }

                        Log.i(TAG, "Safe Zone exit validated against registered Safe Zone")

                        WearConnectionManager.openWatchApp(
                            context = applicationContext,
                            nodeId = messageEvent.sourceNodeId
                        ) { success ->
                            if (success) {
                                Log.i(TAG, "Open on Watch request sent after Safe Zone exit")
                            } else {
                                Log.w(
                                    TAG,
                                    "Failed to send Open on Watch request after Safe Zone exit"
                                )
                            }
                        }

                        val incident = Incident(
                            childId = childId,
                            caregiverId = caregiverId,
                            status = "closed",
                            startTime = timestamp,
                            endTime = timestamp,
                            lastKnownLat = latitude,
                            lastKnownLng = longitude,
                            type = "SAFE_ZONE_EXIT",
                            safeZoneId = safeZoneId,
                            safeZoneName = safeZone.name
                        )


                        IncidentRepository().saveSafeZoneExitIncident(incident) { success, message ->
                            if (success) {
                                Log.i(TAG, "Safe Zone exit incident saved to Firestore")

                                if (CaregiverNotificationPreferences.isSafeZoneExitEnabled(
                                        applicationContext
                                    )
                                ) {
                                    val notificationSent =
                                        CaregiverNotificationManager.sendCaregiverNotification(
                                            context = applicationContext,
                                            title = "Safe Zone Exit Alert",
                                            message = "Your child's wearable has left ${safeZone.name}."
                                        )

                                    if (notificationSent) {
                                        Log.i(TAG, "Safe Zone exit notification posted")
                                    } else {
                                        Log.w(
                                            TAG,
                                            "Safe Zone exit notification could not be posted"
                                        )
                                    }
                                } else {
                                    Log.i(TAG, "Safe Zone exit notification disabled by caregiver")
                                }
                            } else {
                                Log.e(TAG, "Safe Zone exit incident save failed: $message")
                            }
                        }

                    }
                },
                onFailure = { exception ->
                    Log.e(
                        TAG,
                        "Failed to validate Safe Zone exit wearable",
                        exception
                    )
                }
            )

        } catch (exception: Exception) {
            Log.e(TAG, "Invalid Safe Zone exit message", exception)
        }
    }

    private fun areCoordinatesValid(
        latitude: Double,
        longitude: Double
    ): Boolean {
        return latitude.isFinite() &&
                longitude.isFinite() &&
                latitude in -90.0..90.0 &&
                longitude in -180.0..180.0
    }

    private fun isRegisteredWearable(
        registeredDeviceId: String?,
        sourceNodeId: String
    ): Boolean {
        return !registeredDeviceId.isNullOrBlank() &&
                registeredDeviceId == sourceNodeId
    }

    private fun isTimestampValid(timestamp: Long): Boolean {
        val now = System.currentTimeMillis()

        return timestamp in
                (now - MAX_EVENT_AGE_MS)..(now + MAX_FUTURE_OFFSET_MS)
    }

    private fun parseRoutePoints(
        routeData: JSONObject?,
        endTimestamp: Long
    ): List<Map<String, Any>> {
        val routePoints = routeData?.optJSONArray("routePoints")
            ?: return emptyList()

        val validRoutePoints = mutableListOf<Map<String, Any>>()

        if (routePoints.length() > MAX_ROUTE_POINTS) {
            Log.w(TAG, "Route exceeds maximum supported point count")
            return emptyList()
        }

        for (i in 0 until routePoints.length()) {
            val point = routePoints.optJSONObject(i) ?: continue

            val latitude = point.optDouble("latitude", Double.NaN)
            val longitude = point.optDouble("longitude", Double.NaN)
            val timestamp = point.optLong("timestamp", -1L)

            if (
                areCoordinatesValid(latitude, longitude) &&
                timestamp > 0L &&
                timestamp <= endTimestamp
            ) {
                validRoutePoints.add(
                    mapOf(
                        "latitude" to latitude,
                        "longitude" to longitude,
                        "timestamp" to timestamp
                    )
                )
            }
        }

        return validRoutePoints
    }

    private fun handleIncidentRoute(messageEvent: MessageEvent) {
        try {
            val payload = JSONObject(
                String(messageEvent.data, Charsets.UTF_8)
            )

            val incidentId = payload.getString("incidentId")
            val childId = payload.getString("childId")
            val timestamp = payload.getLong("timestamp")

            if (
                incidentId.isBlank() ||
                incidentId.contains("/") ||
                childId.isBlank() ||
                timestamp <= 0L ||
                timestamp > System.currentTimeMillis() + MAX_FUTURE_OFFSET_MS
            ) {
                Log.w(TAG, "Incident route rejected: invalid message data")
                return
            }

            val validRoutePoints = parseRoutePoints(
                routeData = payload.optJSONObject("routeData"),
                endTimestamp = timestamp
            )

            if (validRoutePoints.isEmpty()) {
                Log.w(TAG, "Incident route contains no valid GPS points")
                return
            }

            val caregiverId = FirebaseAuth.getInstance().currentUser?.uid

            if (caregiverId == null) {
                Log.w(TAG, "Incident route rejected: no authenticated caregiver")
                return
            }

            WearableRepository(applicationContext).getWearable(
                childId = childId,
                onSuccess = wearableCallback@{ wearable ->

                    if (!isRegisteredWearable(
                            wearable?.deviceId,
                            messageEvent.sourceNodeId
                        )
                    ) {
                        Log.w(TAG, "Incident route rejected: unrecognized wearable")
                        return@wearableCallback
                    }

                    if (
                        FirebaseAuth.getInstance().currentUser?.uid != caregiverId ||
                        !PrivacyPreferences.isChildLocationEnabled(applicationContext)
                    ) {
                        return@wearableCallback
                    }

                    IncidentRepository().saveIncidentRoute(
                        incidentId = incidentId,
                        caregiverId = caregiverId,
                        childId = childId,
                        routePoints = validRoutePoints
                    ) { success, message ->
                        if (success) {
                            Log.i(TAG, "Incident route saved: $message")
                        } else {
                            Log.e(TAG, "Incident route save failed: $message")
                        }
                    }
                },
                onFailure = { exception ->
                    Log.e(TAG, "Failed to validate incident route wearable", exception)
                }
            )

        } catch (exception: Exception) {
            Log.e(TAG, "Invalid incident route message", exception)
        }
    }

    private fun handleSafeZoneReentry(messageEvent: MessageEvent) {
        try {
            val payload = JSONObject(
                String(messageEvent.data, Charsets.UTF_8)
            )

            val childId = payload.getString("childId")
            val safeZoneId = payload.getString("safeZoneId")
            val latitude = payload.getDouble("latitude")
            val longitude = payload.getDouble("longitude")
            val timestamp = payload.getLong("timestamp")
            val routeData = payload.optJSONObject("routeData")
            val validRoutePoints = parseRoutePoints(
                routeData = routeData,
                endTimestamp = timestamp
            )

            if (
                childId.isBlank() ||
                safeZoneId.isBlank() ||
                !areCoordinatesValid(latitude, longitude) ||
                !isTimestampValid(timestamp)
            ) {
                Log.w(TAG, "Safe Zone re-entry rejected: invalid event data")
                return
            }

            Log.i(TAG, "Safe Zone re-entry payload validated")

            val caregiverId = FirebaseAuth.getInstance().currentUser?.uid

            if (caregiverId == null) {
                Log.w(
                    TAG,
                    "Safe Zone re-entry rejected: no authenticated caregiver"
                )
                return
            }

            WearableRepository(applicationContext).getWearable(
                childId = childId,
                onSuccess = wearableCallback@{ wearable ->

                    if (!isRegisteredWearable(wearable?.deviceId, messageEvent.sourceNodeId)) {
                        Log.w(
                            TAG,
                            "Safe Zone re-entry rejected: wearable does not match registered device"
                        )
                        return@wearableCallback
                    }

                    Log.i(
                        TAG,
                        "Safe Zone re-entry validated against registered wearable"
                    )

                    SafeZoneRepository().getById(
                        safeZoneId
                    ) safeZoneCallback@{ safeZone ->
                        if (!PrivacyPreferences.isChildLocationEnabled(applicationContext)) {
                            return@safeZoneCallback
                        }
                        if (
                            safeZone == null ||
                            safeZone.childId != childId ||
                            !safeZone.monitoringEnabled
                        ) {
                            Log.w(
                                TAG,
                                "Safe Zone re-entry rejected: invalid Safe Zone"
                            )
                            return@safeZoneCallback
                        }

                        Log.i(
                            TAG,
                            "Safe Zone re-entry validated against registered Safe Zone"
                        )

                        IncidentRepository().closeSafeZoneExitOnReentry(
                            caregiverId = caregiverId,
                            childId = childId,
                            safeZoneId = safeZoneId,
                            reentryTimestamp = timestamp,
                            reentryLatitude = latitude,
                            reentryLongitude = longitude,
                            routePoints = validRoutePoints,
                        ) { success, message ->

                            if (success) {
                                Log.i(TAG, "Safe Zone re-entry processed: $message")
                            } else {
                                Log.w(TAG, "Safe Zone re-entry could not close incident: $message")
                            }
                        }
                    }
                },
                onFailure = { exception ->
                    Log.e(
                        TAG,
                        "Failed to validate Safe Zone re-entry wearable",
                        exception
                    )
                }
            )

        } catch (exception: Exception) {
            Log.e(TAG, "Invalid Safe Zone re-entry message", exception)
        }
    }
}

