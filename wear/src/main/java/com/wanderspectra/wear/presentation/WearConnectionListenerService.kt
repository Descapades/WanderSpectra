package com.wanderspectra.wear.presentation

import android.content.Context
import android.content.Intent
import android.media.AudioAttributes
import android.media.MediaPlayer
import android.os.BatteryManager
import android.os.Build
import android.os.VibrationEffect
import android.os.Vibrator
import android.os.VibratorManager
import android.util.Log
import com.google.android.gms.wearable.DataEvent
import com.google.android.gms.wearable.DataEventBuffer
import com.google.android.gms.wearable.DataMapItem
import com.google.android.gms.wearable.MessageEvent
import com.google.android.gms.wearable.Wearable
import com.google.android.gms.wearable.WearableListenerService
import com.wanderspectra.wear.R
import com.wanderspectra.wear.location.WearLocationManager
import com.wanderspectra.wear.location.WearLocationPreferences
import org.json.JSONObject

class WearConnectionListenerService : WearableListenerService() {

    companion object {
        private const val TAG = "WearConnection"
        private const val CONNECT_PATH = "/wanderspectra/connect"
        private const val CONNECTED_PATH = "/wanderspectra/connected"
        private const val LOCATION_PATH = "/wanderspectra/location"
        private const val LOCATION_RESPONSE_PATH = "/wanderspectra/location_response"
        private const val LOCATION_PRIVACY_PATH = "/wanderspectra/location/privacy"
        private const val LOCATION_PRIVACY_RESPONSE_PATH = "/wanderspectra/location/privacy_response"
        private const val PLAY_SOUND_PATH = "/wanderspectra/play_sound"
        private const val STOP_SOUND_PATH = "/wanderspectra/stop_sound"
        private const val ELOPEMENT_PATH = "/wanderspectra/elopement"
        private const val SAFEZONE_PATH = "/wanderspectra/safezone"
        private const val SAFEZONE_DELETE_PATH = "/wanderspectra/safezone/delete"
        private const val OPEN_APP_PATH = "/wanderspectra/open_app"
        private var alarmPlayer: MediaPlayer? = null
        private var alarmVibrator: Vibrator? = null
        private val alarmLock = Any()
    }

    private fun getBatteryLevel(): Int {
        val batteryManager = getSystemService(BATTERY_SERVICE) as BatteryManager
        val capacity = batteryManager.getIntProperty(BatteryManager.BATTERY_PROPERTY_CAPACITY)
        return if (capacity in 0..100) capacity else -1
    }

    override fun onCreate() {
        super.onCreate()
        WearSafeZoneStorage.restore(this)

        Wearable.getDataClient(this)
            .getDataItems()
            .addOnSuccessListener { dataItems ->
                try {
                    for (item in dataItems) {
                        if (item.uri.path != "/wanderspectra/safezone/state") {
                            continue
                        }

                        val dataMap = DataMapItem.fromDataItem(item).dataMap
                        val deleted = dataMap.getBoolean("deleted", false)
                        val zoneId = dataMap.getString("zoneId") ?: ""
                        val activeZone = WearSafetyStateRepository.activeSafeZone.value

                        if (
                            deleted &&
                            zoneId.isNotBlank() &&
                            activeZone?.id == zoneId
                        ) {
                            val cleared = WearSafeZoneStorage.clear(this)

                            if (cleared) {
                                WearSafetyStateRepository.clearActiveSafeZone()
                            }
                        }
                    }
                } catch (e: Exception) {
                    Log.e(TAG, "Failed to check saved Safe Zone state", e)
                } finally {
                    dataItems.release()
                }
            }
            .addOnFailureListener { exception ->
                Log.e(TAG, "Failed to retrieve Safe Zone Data Layer state", exception)
            }
    }

    override fun onDataChanged(dataEvents: DataEventBuffer) {
        for (event in dataEvents) {
            if (event.type != DataEvent.TYPE_CHANGED) continue

            val item = event.dataItem

            if (item.uri.path == "/wanderspectra/safezone/state") {
                val dataMap = DataMapItem.fromDataItem(item).dataMap
                val deleted = dataMap.getBoolean("deleted", false)
                val zoneId = dataMap.getString("zoneId") ?: ""

                if (deleted) {
                    val activeZone = WearSafetyStateRepository.activeSafeZone.value

                    if (zoneId.isBlank() || activeZone?.id != zoneId) {
                        Log.w(TAG, "Ignoring deletion for a different Safe Zone")
                    } else {
                        val cleared = WearSafeZoneStorage.clear(this)

                        if (cleared) {
                            WearSafetyStateRepository.clearActiveSafeZone()
                        } else {
                            Log.e(TAG, "Failed to clear synchronized Safe Zone")
                        }
                    }
                }
            }
        }
    }

    override fun onMessageReceived(messageEvent: MessageEvent) {
        super.onMessageReceived(messageEvent)
        Log.i(TAG, "Wear OS message received: ${messageEvent.path}")
        if (messageEvent.path == CONNECT_PATH) {
            getSharedPreferences(
                "wanderspectra_connection",
                Context.MODE_PRIVATE
            ).edit()
                .putString("caregiverNodeId", messageEvent.sourceNodeId)
                .apply()

            Log.i(TAG, "Caregiver phone node ID saved")
        }
        when (messageEvent.path) {
            CONNECT_PATH, LOCATION_PATH -> {
                if (messageEvent.path == CONNECT_PATH) {
                    try {
                        val json = JSONObject(
                            messageEvent.data.toString(Charsets.UTF_8)
                        )

                        val childName = json.optString("childName", "").trim()

                        val childId = json.optString("childId", "").trim()

                        if (childId.isNotBlank()) {
                            getSharedPreferences(
                                "wanderspectra_child",
                                Context.MODE_PRIVATE
                            ).edit()
                                .putString("childId", childId)
                                .apply()

                            Log.i(TAG, "Connected child ID saved")
                        }

                        if (childName.isNotBlank()) {
                            getSharedPreferences(
                                "wanderspectra_child",
                                Context.MODE_PRIVATE
                            ).edit()
                                .putString("childName", childName)
                                .apply()
                        }
                    } catch (e: Exception) {
                        Log.e(TAG, "Failed to read child name", e)
                    }
                }

                if (messageEvent.path == LOCATION_PATH ||
                    messageEvent.path == CONNECT_PATH
                ) {
                    val caregiverNodeId = getSharedPreferences(
                        "wanderspectra_connection",
                        Context.MODE_PRIVATE
                    ).getString("caregiverNodeId", null)

                    if (caregiverNodeId != messageEvent.sourceNodeId) {
                        Log.w(TAG, "Ignoring unauthorized location request")
                        return
                    }

                    try {
                        val request = JSONObject(
                            messageEvent.data.toString(Charsets.UTF_8)
                        )

                        if (request.has("locationPrivacyEnabled")) {
                            val enabled = request.getBoolean("locationPrivacyEnabled")
                            val currentEnabled =
                                WearLocationPreferences.isLocationEnabled(this)

                            if (enabled != currentEnabled &&
                                (enabled || !WearSafetyStateRepository.isElopementDetected.value)
                            ) {
                                if (WearLocationPreferences.setLocationEnabled(this, enabled)) {
                                    Log.d(TAG, "Location privacy synchronized: enabled=$enabled")
                                    val serviceIntent = Intent(
                                        this,
                                        WearGeofenceMonitoringService::class.java
                                    )

                                    if (!enabled) {
                                        stopService(serviceIntent)
                                    } else if (WearLocationManager.hasLocationPermission(this)) {
                                        try {
                                            androidx.core.content.ContextCompat
                                                .startForegroundService(this, serviceIntent)
                                        } catch (e: Exception) {
                                            Log.e(TAG, "Unable to restart monitoring", e)
                                        }
                                    }
                                }
                            }
                        }
                    } catch (e: Exception) {
                        Log.w(TAG, "Unable to synchronize location privacy", e)
                    }
                }

                val batteryLevel = getBatteryLevel()

                val includeLocation = try {
                    JSONObject(
                        messageEvent.data.toString(Charsets.UTF_8)
                    ).optBoolean("includeLocation", true)
                } catch (_: Exception) {
                    true
                }

                if (!includeLocation ||
                    !WearLocationPreferences.isLocationEnabled(this)
                ) {
                    val responseJson = JSONObject().apply {
                        put("batteryLevel", batteryLevel)
                        put("latitude", JSONObject.NULL)
                        put("longitude", JSONObject.NULL)
                        put("accuracy", 0.0)
                        put("timestamp", 0L)
                    }

                    val responsePath =
                        if (messageEvent.path == LOCATION_PATH) {
                            LOCATION_RESPONSE_PATH
                        } else {
                            CONNECTED_PATH
                        }

                    Wearable.getMessageClient(this)
                        .sendMessage(
                            messageEvent.sourceNodeId,
                            responsePath,
                            responseJson.toString().toByteArray(Charsets.UTF_8)
                        )
                        .addOnFailureListener { exception ->
                            Log.e(TAG, "Failed to send battery-only response", exception)
                        }

                    return
                }

                WearLocationManager.fetchLocation(this) { locationData ->
                    val activeSafeZone =
                        WearSafetyStateRepository.activeSafeZone.value

                    if (locationData != null && activeSafeZone?.monitoringEnabled == true) {
                        WearSafetyStateRepository.checkLocationAgainstSafeZone(
                            locationData.latitude,
                            locationData.longitude,
                            accuracyMeters = locationData.accuracy
                        )
                    }

                    val responseJson = JSONObject().apply {
                        put("batteryLevel", batteryLevel)
                        if (locationData != null) {
                            put("latitude", locationData.latitude)
                            put("longitude", locationData.longitude)
                            put("accuracy", locationData.accuracy.toDouble())
                            put("timestamp", locationData.timestamp)
                        } else {
                            put("latitude", JSONObject.NULL)
                            put("longitude", JSONObject.NULL)
                            put("accuracy", 0.0)
                            put("timestamp", System.currentTimeMillis())
                        }
                    }

                    val responseData = responseJson.toString().toByteArray(Charsets.UTF_8)
                    val responsePath =
                        if (messageEvent.path == LOCATION_PATH) LOCATION_RESPONSE_PATH else CONNECTED_PATH

                    Wearable.getMessageClient(this)
                        .sendMessage(
                            messageEvent.sourceNodeId,
                            responsePath,
                            responseData
                        )
                        .addOnFailureListener { exception ->
                            Log.e(TAG, "Failed to send response to caregiver app", exception)
                        }
                }
            }

            LOCATION_PRIVACY_PATH -> {
                handleLocationPrivacyRequest(messageEvent)
            }

            OPEN_APP_PATH -> {
                val intent = Intent(this, MainActivity::class.java).apply {
                    addFlags(
                        Intent.FLAG_ACTIVITY_NEW_TASK or
                                Intent.FLAG_ACTIVITY_SINGLE_TOP or
                                Intent.FLAG_ACTIVITY_CLEAR_TOP
                    )
                }

                try {
                    startActivity(intent)
                    Log.i(TAG, "Open on Watch request received")
                } catch (e: Exception) {
                    Log.e(TAG, "Unable to open WanderSpectra on watch", e)
                }
            }

            PLAY_SOUND_PATH -> {
                playWearableSound(this)
            }

            STOP_SOUND_PATH -> {
                stopWearableAlarm()
            }

            ELOPEMENT_PATH -> {
                val payload = messageEvent.data.toString(Charsets.UTF_8).lowercase()
                val isElopement =
                    payload.contains("true") || payload.contains("start") || payload.contains("exited") || payload.contains(
                        "elopement"
                    )
                WearSafetyStateRepository.setElopementDetected(isElopement)
            }

            SAFEZONE_DELETE_PATH -> {
                try {
                    val payload = messageEvent.data.toString(Charsets.UTF_8)
                    val zoneId = JSONObject(payload).optString("id", "")

                    val activeZone = WearSafetyStateRepository.activeSafeZone.value

                    if (zoneId.isBlank() || activeZone?.id != zoneId) {
                        Log.w(TAG, "Ignoring deletion for a different Safe Zone")
                    } else {
                        val cleared = WearSafeZoneStorage.clear(this)

                        if (cleared) {
                            WearSafetyStateRepository.clearActiveSafeZone()
                        } else {
                            Log.e(TAG, "Failed to clear Safe Zone from storage")
                        }
                    }
                } catch (e: Exception) {
                    Log.e(TAG, "Failed to process Safe Zone deletion", e)
                }
            }

            SAFEZONE_PATH -> {
                val payload = messageEvent.data.toString(Charsets.UTF_8)
                try {
                    val json = JSONObject(payload)
                    val zoneId = json.optString("id", "")
                    val childId = json.optString("childId", "")
                    val lat = json.optDouble("lat", 0.0)
                    val lng = json.optDouble("lng", 0.0)
                    val radius = json.optInt("radius", 500)
                    val enabled = json.optBoolean("monitoringEnabled", true)
                    val safeZone = WearSafeZone(
                        id = zoneId,
                        childId = childId,
                        lat = lat,
                        lng = lng,
                        radiusFeet = radius,
                        monitoringEnabled = enabled
                    )

                    if (
                        !lat.isFinite() ||
                        !lng.isFinite() ||
                        lat !in -90.0..90.0 ||
                        lng !in -180.0..180.0 ||
                        radius <= 0
                    ) {
                        Log.w(TAG, "Ignoring invalid Safe Zone configuration")
                        return
                    }

                    WearSafeZoneStorage.save(this, safeZone)
                    WearSafetyStateRepository.updateActiveSafeZone(safeZone)
                    if (!WearLocationPreferences.isLocationEnabled(this) ||
                        !WearLocationManager.hasLocationPermission(this)
                    ) {
                        Log.d(TAG, "Monitoring not started: location sharing or permission disabled")
                        return
                    }

                        val serviceIntent = Intent(
                            this,
                            WearGeofenceMonitoringService::class.java
                        )

                        try {
                            androidx.core.content.ContextCompat.startForegroundService(
                                this,
                                serviceIntent
                            )

                        } catch (e: Exception) {
                            Log.e(
                                TAG,
                                "Unable to start monitoring service from background",
                                e
                            )
                        }

                } catch (e: Exception) {
                    Log.e(TAG, "Failed to parse safezone payload", e)
                }
            }
        }
    }

    private fun handleLocationPrivacyRequest(messageEvent: MessageEvent) {
        val caregiverNodeId = getSharedPreferences(
            "wanderspectra_connection",
            Context.MODE_PRIVATE
        ).getString("caregiverNodeId", null)

        if (caregiverNodeId != messageEvent.sourceNodeId) {
            Log.w(TAG, "Ignoring unauthorized location privacy request")
            return
        }

        try {
            val request = JSONObject(
                messageEvent.data.toString(Charsets.UTF_8)
            )

            val requestId = request.getString("requestId")
            var success = true

            if (request.has("enabled")) {
                val enabled = request.getBoolean("enabled")

                if (!enabled &&
                    WearSafetyStateRepository.isElopementDetected.value
                ) {
                    success = false
                } else {
                    success = WearLocationPreferences.setLocationEnabled(
                        this,
                        enabled
                    )

                    if (success) {
                        val serviceIntent = Intent(
                            this,
                            WearGeofenceMonitoringService::class.java
                        )

                        if (!enabled) {
                            stopService(serviceIntent)
                        } else if (
                            WearLocationManager.hasLocationPermission(this)
                        ) {
                            try {
                                androidx.core.content.ContextCompat
                                    .startForegroundService(this, serviceIntent)
                            } catch (e: Exception) {
                                Log.e(TAG, "Unable to restart monitoring", e)
                            }
                        }
                    }
                }
            }

            val response = JSONObject().apply {
                put("requestId", requestId)
                put("success", success)
                put(
                    "enabled",
                    WearLocationPreferences.isLocationEnabled(
                        this@WearConnectionListenerService
                    )
                )
                put(
                    "permissionGranted",
                    WearLocationManager.hasLocationPermission(
                        this@WearConnectionListenerService
                    )
                )
            }

            Wearable.getMessageClient(this)
                .sendMessage(
                    messageEvent.sourceNodeId,
                    LOCATION_PRIVACY_RESPONSE_PATH,
                    response.toString().toByteArray(Charsets.UTF_8)
                )
                .addOnFailureListener {
                    Log.e(TAG, "Failed to send location privacy response", it)
                }

        } catch (e: Exception) {
            Log.e(TAG, "Failed to process location privacy request", e)
        }
    }

    private fun stopWearableAlarm() {
        synchronized(alarmLock) {
            try {
                alarmPlayer?.let { player ->
                    if (player.isPlaying) {
                        player.stop()
                    }
                    player.release()
                }
            } catch (e: Exception) {
                Log.e(TAG, "Failed to stop wearable alarm", e)
            } finally {
                alarmPlayer = null
            }

            try {
                alarmVibrator?.cancel()
            } catch (e: Exception) {
                Log.e(TAG, "Failed to stop wearable vibration", e)
            } finally {
                alarmVibrator = null
            }

            WearSafetyStateRepository.setPlayingSound(false)
        }
    }

    private fun playWearableSound(context: Context) {
        synchronized(alarmLock) {
            if (alarmPlayer?.isPlaying == true) {

                return
            }

            stopWearableAlarm()

            try {
                val player = MediaPlayer().apply {
                    setAudioAttributes(
                        AudioAttributes.Builder()
                            .setUsage(AudioAttributes.USAGE_ALARM)
                            .setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION)
                            .build()
                    )
                    val audioFile = context.resources.openRawResourceFd(R.raw.alert_sound)
                    setDataSource(
                        audioFile.fileDescriptor,
                        audioFile.startOffset,
                        audioFile.length
                    )
                    audioFile.close()
                    isLooping = true
                    prepare()
                }

                alarmPlayer = player
                player.start()

                val vibrator = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                    val vibratorManager = context.getSystemService(VibratorManager::class.java)
                    vibratorManager.defaultVibrator
                } else {
                    @Suppress("DEPRECATION")
                    context.getSystemService(Context.VIBRATOR_SERVICE) as Vibrator
                }
                alarmVibrator = vibrator

                val vibrationPattern = longArrayOf(0, 500, 250, 500, 750)

                vibrator.vibrate(
                    VibrationEffect.createWaveform(vibrationPattern, 0)
                )

                WearSafetyStateRepository.setPlayingSound(true)

            } catch (e: Exception) {
                Log.e(TAG, "Failed to start wearable alarm", e)
                stopWearableAlarm()
            }
        }
    }
}
