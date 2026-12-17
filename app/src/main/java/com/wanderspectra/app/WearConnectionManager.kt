package com.wanderspectra.app

import android.content.Context
import android.os.Handler
import android.os.Looper
import android.util.Log
import com.google.android.gms.wearable.MessageClient
import com.google.android.gms.wearable.Node
import com.google.android.gms.wearable.PutDataMapRequest
import com.google.android.gms.wearable.Wearable
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import org.json.JSONObject
import java.util.UUID
import java.util.concurrent.atomic.AtomicBoolean

data class WearableLocationResult(
    val connected: Boolean,
    val batteryLevel: Int,
    val latitude: Double? = null,
    val longitude: Double? = null,
    val timestamp: Long = System.currentTimeMillis()
)

data class WearableLocationPrivacyResult(
    val success: Boolean,
    val enabled: Boolean,
    val permissionGranted: Boolean
)

object WearConnectionManager {

    private const val TAG = "WearConnection"
    private const val CONNECT_PATH = "/wanderspectra/connect"
    private const val CONNECTED_PATH = "/wanderspectra/connected"
    private const val LOCATION_PATH = "/wanderspectra/location"
    private const val LOCATION_RESPONSE_PATH = "/wanderspectra/location_response"
    private const val LOCATION_PRIVACY_PATH = "/wanderspectra/location/privacy"
    private const val LOCATION_PRIVACY_RESPONSE_PATH = "/wanderspectra/location/privacy_response"
    private const val PLAY_SOUND_PATH = "/wanderspectra/play_sound"
    private const val STOP_SOUND_PATH = "/wanderspectra/stop_sound"
    private const val SAFEZONE_PATH = "/wanderspectra/safezone"
    private const val ELOPEMENT_PATH = "/wanderspectra/elopement"
    private const val SAFEZONE_STATE_PATH = "/wanderspectra/safezone/state"
    private const val OPEN_APP_PATH = "/wanderspectra/open_app"
    private const val REQUEST_TIMEOUT_MS = 15_000L
    private val _alarmStates = MutableStateFlow<Map<String, Boolean>>(emptyMap())
    val alarmStates = _alarmStates.asStateFlow()
    private val batteryRegex = """"batteryLevel"\s*:\s*(-?\d+)""".toRegex()
    private val latRegex = """"latitude"\s*:\s*(-?\d+(?:\.\d+)?)""".toRegex()
    private val lngRegex = """"longitude"\s*:\s*(-?\d+(?:\.\d+)?)""".toRegex()
    private val timeRegex = """"timestamp"\s*:\s*(\d+)""".toRegex()

    private fun safeLogE(msg: String, throwable: Throwable) {
        try {
            Log.e(TAG, msg, throwable)
        } catch (_: Throwable) {
            // Ignored in plain JVM unit test environment
        }
    }

    fun getAvailableWearables(
        context: Context,
        onResult: (List<Node>) -> Unit
    ) {
        Wearable.getNodeClient(context)
            .connectedNodes
            .addOnSuccessListener(onResult)
            .addOnFailureListener { exception ->
                safeLogE(
                    "Failed to find Wear OS devices",
                    exception
                )
                onResult(emptyList())
            }
    }

    fun getWearableForChild(
        context: Context,
        childId: String,
        onResult: (Node?) -> Unit
    ) {
        if (childId.isBlank()) {
            onResult(null)
            return
        }

        WearableRepository(context.applicationContext).getWearable(
            childId = childId,
            onSuccess = { wearable ->

                val deviceId = wearable?.deviceId

                if (deviceId.isNullOrBlank()) {
                    onResult(null)
                } else {
                    getAvailableWearables(context) { nodes ->
                        onResult(nodes.firstOrNull { it.id == deviceId })
                    }
                }
            },
            onFailure = { exception ->
                safeLogE(
                    "Failed to retrieve wearable for child $childId",
                    exception
                )
                onResult(null)
            }
        )
    }

    fun syncChildSafeZone(
        context: Context,
        childId: String,
        safeZone: SafeZone,
        enabled: Boolean,
        onResult: (Boolean) -> Unit
    ) {
        getWearableForChild(context, childId) { node ->

            if (node == null) {
                onResult(false)
                return@getWearableForChild
            }

            val childZone = safeZone.copy(
                childId = childId,
                monitoringEnabled = enabled
            )

            sendSafeZoneToWearable(
                context = context,
                nodeId = node.id,
                safeZone = childZone,
                childId = childId,
                onResult = onResult
            )
        }
    }

    private fun parseLocationResponse(rawString: String): WearableLocationResult {
        val trimmed = rawString.trim()
        return if (trimmed.startsWith("{")) {
            try {
                val json = JSONObject(trimmed)
                val battery = json.optInt("batteryLevel", -1)
                val lat =
                    if (json.has("latitude") && !json.isNull("latitude")) json.getDouble("latitude") else null
                val lng =
                    if (json.has("longitude") && !json.isNull("longitude")) json.getDouble("longitude") else null
                val time = json.optLong("timestamp", System.currentTimeMillis())

                if (battery == -1) {
                    parseJsonFallback(trimmed)
                } else {
                    WearableLocationResult(
                        connected = true,
                        batteryLevel = battery,
                        latitude = lat,
                        longitude = lng,
                        timestamp = time
                    )
                }
            } catch (_: Throwable) {
                parseJsonFallback(trimmed)
            }
        } else {
            val battery = trimmed.toIntOrNull() ?: -1
            WearableLocationResult(
                connected = true,
                batteryLevel = battery
            )
        }
    }

    private fun parseJsonFallback(jsonString: String): WearableLocationResult {
        val battery = batteryRegex.find(jsonString)?.groupValues?.get(1)?.toIntOrNull() ?: -1
        val lat = latRegex.find(jsonString)?.groupValues?.get(1)?.toDoubleOrNull()
        val lng = lngRegex.find(jsonString)?.groupValues?.get(1)?.toDoubleOrNull()
        val time = timeRegex.find(jsonString)?.groupValues?.get(1)?.toLongOrNull()
            ?: System.currentTimeMillis()

        return WearableLocationResult(
            connected = true,
            batteryLevel = battery,
            latitude = lat,
            longitude = lng,
            timestamp = time
        )
    }

    private fun requestResponse(
        context: Context,
        nodeId: String,
        requestPath: String,
        responsePath: String,
        payload: ByteArray,
        onResult: (WearableLocationResult) -> Unit
    ) {
        val client = Wearable.getMessageClient(context)
        val handler = Handler(Looper.getMainLooper())
        val completed = AtomicBoolean(false)

        val unavailable = WearableLocationResult(
            connected = false,
            batteryLevel = -1,
            timestamp = 0L
        )

        lateinit var listener: MessageClient.OnMessageReceivedListener
        lateinit var timeout: Runnable

        fun finish(result: WearableLocationResult) {
            if (!completed.compareAndSet(false, true)) return

            handler.removeCallbacks(timeout)
            client.removeListener(listener)

            handler.post {
                onResult(result)
            }
        }

        listener = MessageClient.OnMessageReceivedListener { event ->
            if (
                event.sourceNodeId == nodeId &&
                event.path == responsePath
            ) {
                finish(
                    parseLocationResponse(
                        event.data.toString(Charsets.UTF_8)
                    )
                )
            }
        }

        timeout = Runnable {
            Log.w(
                TAG,
                "Wearable request timed out: $requestPath"
            )
            finish(unavailable)
        }

        handler.postDelayed(timeout, REQUEST_TIMEOUT_MS)

        client.addListener(listener)
            .addOnSuccessListener {
                if (completed.get()) {
                    client.removeListener(listener)
                } else {
                    client.sendMessage(nodeId, requestPath, payload)
                        .addOnFailureListener { exception ->
                            safeLogE(
                                "Wearable request failed: $requestPath",
                                exception
                            )
                            finish(unavailable)
                        }
                }
            }
            .addOnFailureListener { exception ->
                safeLogE(
                    "Unable to register wearable response listener",
                    exception
                )
                finish(unavailable)
            }
    }

    fun sendConnectionRequest(
        context: Context,
        nodeId: String,
        childName: String,
        childId: String,
        onResult: (Boolean, Int, Double?, Double?) -> Unit
    ) {
        val locationEnabled =
            PrivacyPreferences.isChildLocationEnabled(context)

        val payload = JSONObject().apply {
            put("childName", childName)
            put("childId", childId)
            put("includeLocation", locationEnabled)
            put("locationPrivacyEnabled", locationEnabled)
        }.toString().toByteArray(Charsets.UTF_8)

        requestResponse(
            context = context,
            nodeId = nodeId,
            requestPath = CONNECT_PATH,
            responsePath = CONNECTED_PATH,
            payload = payload
        ) { result ->
            val currentLocationEnabled =
                PrivacyPreferences.isChildLocationEnabled(context)

            onResult(
                result.connected,
                result.batteryLevel,
                if (currentLocationEnabled) result.latitude else null,
                if (currentLocationEnabled) result.longitude else null
            )
        }
    }

    fun requestLocationPrivacy(
        context: Context,
        nodeId: String,
        enabled: Boolean?,
        onResult: (WearableLocationPrivacyResult?) -> Unit
    ) {
        val messageClient = Wearable.getMessageClient(context)
        val handler = Handler(Looper.getMainLooper())
        val requestId = UUID.randomUUID().toString()
        val completed = AtomicBoolean(false)

        lateinit var listener: MessageClient.OnMessageReceivedListener
        lateinit var timeout: Runnable

        fun finish(result: WearableLocationPrivacyResult?) {
            if (!completed.compareAndSet(false, true)) return

            handler.removeCallbacks(timeout)
            messageClient.removeListener(listener)

            handler.post {
                onResult(result)
            }
        }

        listener = MessageClient.OnMessageReceivedListener { event ->
            if (event.sourceNodeId == nodeId &&
                event.path == LOCATION_PRIVACY_RESPONSE_PATH
            ) {
                try {
                    val response = JSONObject(
                        event.data.toString(Charsets.UTF_8)
                    )

                    if (response.optString("requestId") == requestId) {
                        finish(
                            WearableLocationPrivacyResult(
                                success = response.getBoolean("success"),
                                enabled = response.getBoolean("enabled"),
                                permissionGranted = response.getBoolean(
                                    "permissionGranted"
                                )
                            )
                        )
                    }
                } catch (e: Exception) {
                    Log.e(
                        TAG,
                        "Invalid location privacy response",
                        e
                    )
                }
            }
        }

        timeout = Runnable {
            Log.w(
                TAG,
                "Location privacy request timed out"
            )
            finish(null)
        }

        val request = JSONObject().apply {
            put("requestId", requestId)

            if (enabled != null) {
                put("enabled", enabled)
            }
        }

        handler.postDelayed(timeout, REQUEST_TIMEOUT_MS)

        messageClient.addListener(listener)
            .addOnSuccessListener {
                if (completed.get()) {
                    messageClient.removeListener(listener)
                } else {
                    messageClient.sendMessage(
                        nodeId,
                        LOCATION_PRIVACY_PATH,
                        request.toString().toByteArray(Charsets.UTF_8)
                    ).addOnFailureListener {
                        finish(null)
                    }
                }
            }
            .addOnFailureListener {
                finish(null)
            }
    }

    fun requestWearableLocation(
        context: Context,
        nodeId: String,
        onResult: (WearableLocationResult) -> Unit
    ) {
        val locationEnabled =
            PrivacyPreferences.isChildLocationEnabled(context)

        val payload = JSONObject().apply {
            put("includeLocation", locationEnabled)
            put("locationPrivacyEnabled", locationEnabled)
        }.toString().toByteArray(Charsets.UTF_8)

        requestResponse(
            context = context,
            nodeId = nodeId,
            requestPath = LOCATION_PATH,
            responsePath = LOCATION_RESPONSE_PATH,
            payload = payload
        ) { result ->
            onResult(
                if (PrivacyPreferences.isChildLocationEnabled(context)) {
                    result
                } else {
                    result.copy(
                        latitude = null,
                        longitude = null,
                        timestamp = 0L
                    )
                }
            )
        }
    }

    private fun sendSoundCommand(
        context: Context,
        nodeId: String,
        path: String,
        message: String,
        errorMessage: String,
        onResult: (Boolean) -> Unit
    ) {
        Wearable.getMessageClient(context)
            .sendMessage(
                nodeId,
                path,
                message.toByteArray(Charsets.UTF_8)
            )
            .addOnSuccessListener {
                _alarmStates.update { states ->
                    states + (nodeId to (path == PLAY_SOUND_PATH))
                }

                onResult(true)
            }
            .addOnFailureListener { exception ->
                safeLogE(errorMessage, exception)
                onResult(false)
            }
    }

    fun playSoundOnWearable(
        context: Context,
        nodeId: String,
        onResult: (Boolean) -> Unit
    ) {
        sendSoundCommand(
            context = context,
            nodeId = nodeId,
            path = PLAY_SOUND_PATH,
            message = "Play sound request",
            errorMessage = "Failed to send play sound message to $nodeId",
            onResult = onResult
        )
    }

    fun stopSoundOnWearable(
        context: Context,
        nodeId: String,
        onResult: (Boolean) -> Unit
    ) {
        sendSoundCommand(
            context = context,
            nodeId = nodeId,
            path = STOP_SOUND_PATH,
            message = "Stop sound request",
            errorMessage = "Failed to send stop sound message to $nodeId",
            onResult = onResult
        )
    }

    fun sendSafeZoneToWearable(
        context: Context,
        nodeId: String,
        safeZone: SafeZone,
        childId: String,
        onResult: (Boolean) -> Unit
    ) {
        val payload = JSONObject().apply {
            put("id", safeZone.id)
            put("childId", childId)
            put("lat", safeZone.lat)
            put("lng", safeZone.lng)
            put("radius", safeZone.radius)
            put("monitoringEnabled", safeZone.monitoringEnabled)
        }

        Wearable.getMessageClient(context)
            .sendMessage(
                nodeId,
                SAFEZONE_PATH,
                payload.toString().toByteArray(Charsets.UTF_8)
            )
            .addOnSuccessListener {
                onResult(true)
            }
            .addOnFailureListener { exception ->
                safeLogE(
                    "Failed to send Safe Zone to wearable $nodeId",
                    exception
                )
                onResult(false)
            }
    }

    fun publishSafeZoneDeletion(
        context: Context,
        zoneId: String,
        onResult: (Boolean) -> Unit
    ) {
        if (zoneId.isBlank()) {
            onResult(false)
            return
        }

        val dataRequest = PutDataMapRequest.create(SAFEZONE_STATE_PATH).apply {
            dataMap.putBoolean("deleted", true)
            dataMap.putString("zoneId", zoneId)
            dataMap.putLong("updatedAt", System.currentTimeMillis())
        }.asPutDataRequest().setUrgent()

        Wearable.getDataClient(context)
            .putDataItem(dataRequest)
            .addOnSuccessListener {
                onResult(true)
            }
            .addOnFailureListener { exception ->
                safeLogE(
                    "Failed to publish Safe Zone deletion state",
                    exception
                )
                onResult(false)
            }
    }

    fun openWatchApp(
        context: Context,
        nodeId: String,
        onResult: (Boolean) -> Unit
    ) {
        Wearable.getMessageClient(context)
            .sendMessage(
                nodeId,
                OPEN_APP_PATH,
                ByteArray(0)
            )
            .addOnSuccessListener {
                onResult(true)
            }
            .addOnFailureListener { exception ->
                safeLogE(
                    "Failed to send open app request",
                    exception
                )
                onResult(false)
            }
    }

    fun sendElopementToWearable(
        context: Context,
        nodeId: String,
        isElopement: Boolean,
        incidentId: String? = null,
        onResult: (Boolean) -> Unit
    ) {
        val payload = if (!incidentId.isNullOrBlank()) {
            JSONObject().apply {
                put("incidentId", incidentId)
                put("isElopement", isElopement)
            }.toString().toByteArray(Charsets.UTF_8)
        } else {
            isElopement.toString().toByteArray(Charsets.UTF_8)
        }

        Wearable.getMessageClient(context)
            .sendMessage(
                nodeId,
                ELOPEMENT_PATH,
                payload
            )
            .addOnSuccessListener {
                onResult(true)
            }
            .addOnFailureListener { exception ->
                safeLogE(
                    "Failed to send Elopement Mode command to $nodeId",
                    exception
                )
                onResult(false)
            }
    }
}
