package com.wanderspectra.app

import android.content.Context
import android.util.Log
import com.google.firebase.firestore.FirebaseFirestore
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.tasks.await
import kotlin.coroutines.resume
import kotlin.coroutines.resumeWithException

class CommunityAlertManager(
    context: Context,
    private val communityAlertRepository: CommunityAlertRepository =
        CommunityAlertRepository(),
    private val incidentRepository: IncidentRepository =
        IncidentRepository(),
    private val wearableRepository: WearableRepository =
        WearableRepository(context.applicationContext)
) {
    private val db = FirebaseFirestore.getInstance()

    private companion object {
        const val TAG = "CommunityAlertManager"
        const val DEFAULT_ALERT_RADIUS_KM = 1.0

        const val PUBLIC_ALERT_URL =
            "https://wanderspectra-community.pages.dev/"
    }

    private data class AlertLocation(
        val latitude: Double,
        val longitude: Double,
        val timestamp: Long = 0L
    )

    // Validate geographic coordinates.

    private fun isValidLocation(
        latitude: Double?,
        longitude: Double?
    ): Boolean {
        return latitude != null &&
                longitude != null &&
                latitude.isFinite() &&
                longitude.isFinite() &&
                latitude in -90.0..90.0 &&
                longitude in -180.0..180.0 &&
                !(latitude == 0.0 && longitude == 0.0)
    }

    // Retrieve the last-known location from the active incident.

    private suspend fun getIncidentLocation(
        incidentId: String,
        childId: String
    ): AlertLocation =
        suspendCancellableCoroutine { continuation ->

            incidentRepository.getIncidentsForChild(
                childId = childId,
                onSuccess = { incidents ->

                    if (continuation.isActive) {
                        val activeIncident = incidents.firstOrNull {
                            it.incidentId == incidentId &&
                                    it.status == "open"
                        }

                        if (activeIncident == null) {
                            continuation.resumeWithException(
                                IllegalStateException(
                                    "Active incident could not be found."
                                )
                            )
                        } else {
                            val latitude =
                                activeIncident.lastKnownLatitude

                            val longitude =
                                activeIncident.lastKnownLongitude

                            if (isValidLocation(latitude, longitude)) {
                                continuation.resume(
                                    AlertLocation(
                                        latitude = latitude!!,
                                        longitude = longitude!!
                                    )
                                )
                            } else {
                                continuation.resumeWithException(
                                    IllegalStateException(
                                        "Last-known incident location is unavailable."
                                    )
                                )
                            }
                        }
                    }
                },
                onFailure = { error ->
                    if (continuation.isActive) {
                        continuation.resumeWithException(
                            IllegalStateException(
                                error.message
                                    ?: "Unable to retrieve active incident."
                            )
                        )
                    }
                }
            )
        }

    // Retrieve the child's last-known wearable location.

    private suspend fun getWearableLocation(
        childId: String
    ): AlertLocation? =
        suspendCancellableCoroutine { continuation ->

            wearableRepository.getWearable(
                childId = childId,
                onSuccess = { wearable ->

                    if (continuation.isActive) {
                        val latitude = wearable?.latitude
                        val longitude = wearable?.longitude
                        val timestamp =
                            wearable?.locationTimestamp ?: 0L

                        val validLocation =
                            isValidLocation(latitude, longitude) &&
                                    timestamp > 0L &&
                                    timestamp <= System.currentTimeMillis()

                        if (validLocation) {
                            continuation.resume(
                                AlertLocation(
                                    latitude = latitude!!,
                                    longitude = longitude!!,
                                    timestamp = timestamp
                                )
                            )
                        } else {
                            continuation.resume(null)
                        }
                    }
                },
                onFailure = { error ->

                    Log.w(
                        TAG,
                        "Unable to retrieve wearable location.",
                        error
                    )

                    if (continuation.isActive) {
                        continuation.resume(null)
                    }
                }
            )
        }

    // Construct a Community Alert using a validated location.

    private fun buildCommunityAlert(
        incidentId: String,
        caregiverId: String,
        childId: String,
        childName: String,
        location: AlertLocation
    ): CommunityAlert {

        require(incidentId.isNotBlank()) {
            "An incident ID is required."
        }

        require(caregiverId.isNotBlank()) {
            "A caregiver ID is required."
        }

        require(childId.isNotBlank()) {
            "A child ID is required."
        }

        require(
            isValidLocation(
                location.latitude,
                location.longitude
            )
        ) {
            "A valid last-known location is required."
        }

        return CommunityAlert(
            incidentId = incidentId,
            caregiverId = caregiverId,
            childId = childId,
            childName = childName,
            latitude = location.latitude,
            longitude = location.longitude,
            locationTimestamp = location.timestamp,
            alertRadiusKm = DEFAULT_ALERT_RADIUS_KM
        )
    }

    // Prepare a public alert without distributing notifications.

    suspend fun preparePublicAlert(
        context: Context,
        incidentId: String,
        caregiverId: String,
        childId: String,
        childName: String
    ): String {

        val location = getIncidentLocation(
            incidentId = incidentId,
            childId = childId
        )

        val alert = buildCommunityAlert(
            incidentId = incidentId,
            caregiverId = caregiverId,
            childId = childId,
            childName = childName,
            location = location
        )

        return preparePublicAlert(
            context = context,
            alert = alert
        )
    }

    suspend fun preparePublicAlert(
        context: Context,
        alert: CommunityAlert
    ): String {

        return communityAlertRepository.createAlert(
            context = context,
            alert = alert
        )
    }

    // Publish an alert and request notification distribution.

    suspend fun publishCommunityAlert(
        context: Context,
        incidentId: String,
        caregiverId: String,
        childId: String,
        childName: String
    ): CommunityAlertPublicationResult {
        check(PrivacyPreferences.isCommunityAlertsEnabled(context)) {
            "Community Alerts are disabled in Privacy & Permissions."
        }

        val incidentLocation = getIncidentLocation(
            incidentId = incidentId,
            childId = childId
        )

        val location = getWearableLocation(childId)
            ?: incidentLocation

        val alert = buildCommunityAlert(
            incidentId = incidentId,
            caregiverId = caregiverId,
            childId = childId,
            childName = childName,
            location = location
        )

        return publishCommunityAlert(
            context = context,
            alert = alert
        )
    }

    suspend fun publishCommunityAlert(
        context: Context,
        alert: CommunityAlert
    ): CommunityAlertPublicationResult {
        check(PrivacyPreferences.isCommunityAlertsEnabled(context)) {
            "Community Alerts are disabled in Privacy & Permissions."
        }

        val alertId = communityAlertRepository.createAlert(
            context = context,
            alert = alert
        )

        return checkNotNull(
            communityAlertRepository.publishAlert(alertId)
        ) {
            "Community Alert was saved, but notification distribution could not be confirmed."
        }
    }

    // Verify an existing public alert after restoring Elopement Mode.

    suspend fun hasActivePublicAlert(
        incidentId: String,
        caregiverId: String
    ): Boolean {

        if (incidentId.isBlank() || caregiverId.isBlank()) {
            return false
        }

        return try {
            val document = db.collection("communityAlerts")
                .document(incidentId)
                .get()
                .await()

            document.exists() &&
                    document.getString("status") == "ACTIVE" &&
                    document.getString("incidentId") == incidentId &&
                    document.getString("caregiverId") == caregiverId

        } catch (error: CancellationException) {
            throw error
        } catch (error: Exception) {
            Log.e(
                TAG,
                "Unable to verify active public alert.",
                error
            )

            false
        }
    }

    // Resolve the public alert after the incident has been closed.

    suspend fun resolveCommunityAlert(
        alertId: String
    ) {

        require(alertId.isNotBlank()) {
            "An alert ID is required."
        }

        communityAlertRepository.resolveAlert(alertId)
    }

    // Generate the public alert link for sharing.

    fun getPublicAlertUrl(
        alertId: String
    ): String {

        require(alertId.isNotBlank()) {
            "An alert ID is required."
        }

        return "$PUBLIC_ALERT_URL?alertId=${android.net.Uri.encode(alertId)}"
    }
}