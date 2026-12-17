package com.wanderspectra.app

import android.location.Location
import com.google.firebase.Timestamp
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.firestore.FirebaseFirestore
import java.util.Date

class IncidentRepository(
    private val db: FirebaseFirestore = FirebaseFirestore.getInstance()
) {
    private val auth = FirebaseAuth.getInstance()

    fun startIncident(incident: Incident, onDone: (Boolean, String, String?) -> Unit) {
        val data = hashMapOf(
            "childId" to incident.childId,
            "caregiverId" to incident.caregiverId,
            "status" to "open",
            "startTime" to incident.startTime,
            "endTime" to null,
            "lastKnownLat" to incident.lastKnownLat,
            "lastKnownLng" to incident.lastKnownLng,
            "type" to incident.type,
            "safeZoneId" to incident.safeZoneId
        )

        db.collection("incidents")
            .add(data)
            .addOnSuccessListener { doc ->
                onDone(true, "Incident saved", doc.id)
            }
            .addOnFailureListener { error ->
                onDone(false, error.message ?: "Incident save failed", null)
            }
    }

    fun saveSafeZoneExitIncident(
        incident: Incident,
        onDone: (Boolean, String) -> Unit
    ) {
        val eventId = "${incident.childId}_${incident.safeZoneId}_${incident.startTime}"

        val data = hashMapOf(
            "childId" to incident.childId,
            "caregiverId" to incident.caregiverId,
            "status" to "open",
            "startTime" to incident.startTime,
            "endTime" to null,
            "lastKnownLat" to incident.lastKnownLat,
            "lastKnownLng" to incident.lastKnownLng,
            "type" to "SAFE_ZONE_EXIT",
            "safeZoneId" to incident.safeZoneId,
            "safeZoneName" to incident.safeZoneName
        )

        val incidentRef = db.collection("incidents").document(eventId)

        db.runTransaction { transaction ->
            val existingIncident = transaction.get(incidentRef)

            if (!existingIncident.exists()) {
                transaction.set(incidentRef, data)
            }

            null
        }.addOnSuccessListener {
            onDone(true, "Safe Zone exit incident processed")
        }.addOnFailureListener { exception ->
            onDone(
                false,
                exception.message ?: "Failed to save Safe Zone exit"
            )
        }
    }

    private fun calculateDisplacementMeters(
        startLatitude: Double?,
        startLongitude: Double?,
        endLatitude: Double,
        endLongitude: Double
    ): Double? {
        if (
            startLatitude == null ||
            startLongitude == null ||
            !startLatitude.isFinite() ||
            !startLongitude.isFinite() ||
            !endLatitude.isFinite() ||
            !endLongitude.isFinite() ||
            startLatitude !in -90.0..90.0 ||
            startLongitude !in -180.0..180.0 ||
            endLatitude !in -90.0..90.0 ||
            endLongitude !in -180.0..180.0 ||
            (startLatitude == 0.0 && startLongitude == 0.0) ||
            (endLatitude == 0.0 && endLongitude == 0.0)
        ) {
            return null
        }

        val results = FloatArray(1)

        Location.distanceBetween(
            startLatitude,
            startLongitude,
            endLatitude,
            endLongitude,
            results
        )

        return results[0].toDouble()
    }

    private fun calculateRouteDistanceMeters(
        routePoints: List<Map<String, Any>>
    ): Double? {
        if (routePoints.size < 2) return null

        var distanceTraveledMeters = 0.0

        for (i in 1 until routePoints.size) {
            val previous = routePoints[i - 1]
            val current = routePoints[i]

            val results = FloatArray(1)

            Location.distanceBetween(
                previous["latitude"] as Double,
                previous["longitude"] as Double,
                current["latitude"] as Double,
                current["longitude"] as Double,
                results
            )

            distanceTraveledMeters += results[0].toDouble()
        }

        return distanceTraveledMeters
    }

    private fun filterIncidentRoutePoints(
        routePoints: List<Map<String, Any>>,
        startTimestamp: Long,
        endTimestamp: Long
    ): List<Map<String, Any>> {
        return routePoints.filter { point ->
            val timestamp = point["timestamp"] as? Long

            timestamp != null &&
                    timestamp >= startTimestamp &&
                    timestamp <= endTimestamp
        }.sortedBy { point ->
            point["timestamp"] as Long
        }.distinctBy { point ->
            point["timestamp"]
        }
    }

    fun closeSafeZoneExitOnReentry(
        caregiverId: String,
        childId: String,
        safeZoneId: String,
        reentryTimestamp: Long,
        reentryLatitude: Double,
        reentryLongitude: Double,
        routePoints: List<Map<String, Any>>,
        onDone: (Boolean, String) -> Unit
    ) {
        if (
            caregiverId.isBlank() ||
            childId.isBlank() ||
            safeZoneId.isBlank() ||
            reentryTimestamp <= 0L ||
            !reentryLatitude.isFinite() ||
            !reentryLongitude.isFinite() ||
            reentryLatitude !in -90.0..90.0 ||
            reentryLongitude !in -180.0..180.0 ||
            (reentryLatitude == 0.0 && reentryLongitude == 0.0) ||
            auth.currentUser?.uid != caregiverId
        ) {
            onDone(false, "Invalid Safe Zone re-entry request")
            return
        }

        db.collection("incidents")
            .whereEqualTo("caregiverId", caregiverId)
            .whereEqualTo("childId", childId)
            .whereEqualTo("safeZoneId", safeZoneId)
            .whereEqualTo("type", "SAFE_ZONE_EXIT")
            .whereEqualTo("status", "open")
            .get()
            .addOnSuccessListener { snapshot ->

                val matchingIncident = snapshot.documents
                    .filter { document ->
                        val startTime = (document.get("startTime") as? Number)
                            ?.toLong()

                        startTime != null && startTime <= reentryTimestamp
                    }
                    .maxByOrNull { document ->
                        (document.get("startTime") as Number).toLong()
                    }

                if (matchingIncident == null) {
                    onDone(false, "No matching open Safe Zone Exit incident")
                    return@addOnSuccessListener
                }

                db.runTransaction { transaction ->
                    val incidentRef = matchingIncident.reference
                    val current = transaction.get(incidentRef)

                    if (
                        current.exists() &&
                        current.getString("caregiverId") == caregiverId &&
                        current.getString("childId") == childId &&
                        current.getString("safeZoneId") == safeZoneId &&
                        current.getString("type") == "SAFE_ZONE_EXIT" &&
                        current.getString("status") == "open" &&
                        ((current.get("startTime") as? Number)?.toLong()
                            ?: Long.MAX_VALUE) <= reentryTimestamp
                    ) {
                        val incidentStartTime =
                            (current.get("startTime") as? Number)?.toLong()
                                ?: reentryTimestamp

                        val filteredRoutePoints = filterIncidentRoutePoints(
                            routePoints = routePoints,
                            startTimestamp = incidentStartTime,
                            endTimestamp = reentryTimestamp
                        )

                        val distanceTraveledMeters =
                            calculateRouteDistanceMeters(filteredRoutePoints)

                        val startLatitude = current.getDouble("lastKnownLat")
                        val startLongitude = current.getDouble("lastKnownLng")

                        val distanceMeters = calculateDisplacementMeters(
                            startLatitude = startLatitude,
                            startLongitude = startLongitude,
                            endLatitude = reentryLatitude,
                            endLongitude = reentryLongitude
                        )
                        transaction.update(
                            incidentRef,
                            mapOf(
                                "status" to "closed",
                                "endTime" to reentryTimestamp,
                                "resolutionType" to "RETURNED_TO_SAFE_ZONE",
                                "endLatitude" to reentryLatitude,
                                "endLongitude" to reentryLongitude,
                                "displacementMeters" to distanceMeters,
                                "routePoints" to filteredRoutePoints,
                                "distanceTraveledMeters" to distanceTraveledMeters
                            )
                        )
                    }

                    null
                }.addOnSuccessListener {
                    onDone(true, "Safe Zone re-entry processed")
                }.addOnFailureListener { exception ->
                    onDone(
                        false,
                        exception.message ?: "Failed to close Safe Zone Exit"
                    )
                }
            }
            .addOnFailureListener { exception ->
                onDone(
                    false,
                    exception.message ?: "Failed to find Safe Zone Exit"
                )
            }
    }

    fun closeIncident(
        incidentId: String,
        routePoints: List<Map<String, Any>> = emptyList(),
        onDone: (Boolean, String) -> Unit
    ) {
        val caregiverId = auth.currentUser?.uid

        if (caregiverId == null || incidentId.isBlank()) {
            onDone(false, "No authenticated caregiver or valid incident ID")
            return
        }

        val incidentRef = db.collection("incidents").document(incidentId)

        db.runTransaction { transaction ->
            val incident = transaction.get(incidentRef)

            if (!incident.exists() ||
                incident.getString("caregiverId") != caregiverId
            ) {
                throw IllegalStateException("Incident not found or access denied")
            }

            if (incident.getString("status") != "open") {
                throw IllegalStateException("Incident is already resolved")
            }

            val endTimestamp = System.currentTimeMillis()

            val incidentStartTime = when (val value = incident.get("startTime")) {
                is Number -> value.toLong()
                is Timestamp -> value.toDate().time
                else -> endTimestamp
            }

            val filteredRoutePoints = filterIncidentRoutePoints(
                routePoints = routePoints,
                startTimestamp = incidentStartTime,
                endTimestamp = endTimestamp
            )

            val distanceTraveledMeters =
                calculateRouteDistanceMeters(filteredRoutePoints)

            val finalRoutePoint = filteredRoutePoints.lastOrNull()

            val endLatitude = finalRoutePoint?.get("latitude") as? Double
            val endLongitude = finalRoutePoint?.get("longitude") as? Double

            val startLatitude = incident.getDouble("lastKnownLatitude")
                ?: incident.getDouble("lastKnownLat")

            val startLongitude = incident.getDouble("lastKnownLongitude")
                ?: incident.getDouble("lastKnownLng")

            val displacementMeters = if (
                endLatitude != null && endLongitude != null
            ) {
                calculateDisplacementMeters(
                    startLatitude = startLatitude,
                    startLongitude = startLongitude,
                    endLatitude = endLatitude,
                    endLongitude = endLongitude
                )
            } else {
                null
            }

            val updates = mutableMapOf<String, Any?>(
                "status" to "closed",
                "endTime" to endTimestamp,
                "resolutionType" to "CAREGIVER_CONFIRMED_SAFE"
            )

            if (filteredRoutePoints.isNotEmpty()) {
                updates["routePoints"] = filteredRoutePoints
                updates["distanceTraveledMeters"] = distanceTraveledMeters
                updates["endLatitude"] = endLatitude
                updates["endLongitude"] = endLongitude
                updates["displacementMeters"] = displacementMeters
            }

            transaction.update(incidentRef, updates)

            null
        }.addOnSuccessListener {
            onDone(true, "Child marked safe")
        }.addOnFailureListener { exception ->
            onDone(false, exception.message ?: "Unable to close incident")
        }
    }

    fun saveIncidentRoute(
        incidentId: String,
        caregiverId: String,
        childId: String,
        routePoints: List<Map<String, Any>>,
        onDone: (Boolean, String) -> Unit
    ) {
        if (
            incidentId.isBlank() ||
            incidentId.contains("/") ||
            childId.isBlank() ||
            caregiverId.isBlank() ||
            auth.currentUser?.uid != caregiverId ||
            routePoints.isEmpty()
        ) {
            onDone(false, "Invalid incident route request")
            return
        }

        val incidentRef = db.collection("incidents").document(incidentId)

        db.runTransaction { transaction ->
            val incident = transaction.get(incidentRef)

            if (
                !incident.exists() ||
                incident.getString("caregiverId") != caregiverId ||
                incident.getString("childId") != childId ||
                incident.getString("status") != "closed" ||
                incident.getString("resolutionType") != "CAREGIVER_CONFIRMED_SAFE"
            ) {
                throw IllegalStateException("Invalid incident or access denied")
            }

            val startTimestamp = when (val value = incident.get("startTime")) {
                is Number -> value.toLong()
                is Timestamp -> value.toDate().time
                else -> throw IllegalStateException("Missing incident start time")
            }

            val endTimestamp = when (val value = incident.get("endTime")) {
                is Number -> value.toLong()
                is Timestamp -> value.toDate().time
                else -> throw IllegalStateException("Missing incident end time")
            }

            val filteredRoutePoints = filterIncidentRoutePoints(
                routePoints = routePoints,
                startTimestamp = startTimestamp,
                endTimestamp = endTimestamp
            )

            if (filteredRoutePoints.isEmpty()) {
                throw IllegalStateException("No GPS points within incident duration")
            }

            val distanceTraveledMeters =
                calculateRouteDistanceMeters(filteredRoutePoints)

            val finalRoutePoint = filteredRoutePoints.last()

            val endLatitude = finalRoutePoint["latitude"] as Double
            val endLongitude = finalRoutePoint["longitude"] as Double

            val startLatitude = incident.getDouble("lastKnownLatitude")
                ?: incident.getDouble("lastKnownLat")

            val startLongitude = incident.getDouble("lastKnownLongitude")
                ?: incident.getDouble("lastKnownLng")

            val displacementMeters = calculateDisplacementMeters(
                startLatitude = startLatitude,
                startLongitude = startLongitude,
                endLatitude = endLatitude,
                endLongitude = endLongitude
            )

            transaction.update(
                incidentRef,
                mapOf(
                    "routePoints" to filteredRoutePoints,
                    "distanceTraveledMeters" to distanceTraveledMeters,
                    "endLatitude" to endLatitude,
                    "endLongitude" to endLongitude,
                    "displacementMeters" to displacementMeters
                )
            )

            null
        }.addOnSuccessListener {
            onDone(true, "Incident GPS route saved")
        }.addOnFailureListener { exception ->
            onDone(false, exception.message ?: "Failed to save incident route")
        }
    }

    fun getIncidentsForChild(
        childId: String,
        onSuccess: (List<IncidentRecord>) -> Unit,
        onFailure: (Exception) -> Unit
    ) {
        val user = auth.currentUser

        if (user == null) {
            onFailure(Exception("No authenticated caregiver found."))
            return
        }

        if (childId.isBlank()) {
            onFailure(
                IllegalArgumentException("A child ID is required.")
            )
            return
        }

        db.collection("incidents")
            .whereEqualTo("caregiverId", user.uid)
            .whereEqualTo("childId", childId)
            .get()
            .addOnSuccessListener { querySnapshot ->

                val incidents = querySnapshot.documents.map { document ->

                    fun readTimestamp(field: String): Timestamp? {
                        return when (val value = document.get(field)) {
                            is Timestamp -> value
                            is Number -> Timestamp(Date(value.toLong()))
                            else -> null
                        }
                    }

                    IncidentRecord(
                        incidentId = document.id,
                        childId = document.getString("childId") ?: "",
                        caregiverId = document.getString("caregiverId") ?: "",
                        startTime = readTimestamp("startTime"),
                        endTime = readTimestamp("endTime"),
                        status = document.getString("status") ?: "",
                        lastKnownLatitude = document.getDouble("lastKnownLatitude")
                            ?: document.getDouble("lastKnownLat"),
                        lastKnownLongitude = document.getDouble("lastKnownLongitude")
                            ?: document.getDouble("lastKnownLng"),
                        type = document.getString("type") ?: "ELOPEMENT",
                        safeZoneId = document.getString("safeZoneId"),
                        safeZoneName = document.getString("safeZoneName"),
                        resolutionType = document.getString("resolutionType"),
                        displacementMeters = document.getDouble("displacementMeters"),
                        distanceTraveledMeters = document.getDouble("distanceTraveledMeters"),
                        routePoints = (document.get("routePoints") as? List<*>)
                            ?.mapNotNull { point ->
                                val data = point as? Map<*, *> ?: return@mapNotNull null

                                val latitude = (data["latitude"] as? Number)?.toDouble()
                                val longitude = (data["longitude"] as? Number)?.toDouble()
                                val timestamp = (data["timestamp"] as? Number)?.toLong()

                                if (
                                    latitude == null || longitude == null ||
                                    !latitude.isFinite() || !longitude.isFinite() ||
                                    latitude !in -90.0..90.0 ||
                                    longitude !in -180.0..180.0 ||
                                    timestamp == null
                                ) {
                                    null
                                } else {
                                    mapOf(
                                        "latitude" to latitude,
                                        "longitude" to longitude,
                                        "timestamp" to timestamp
                                    )
                                }
                            } ?: emptyList(),
                        endLatitude = document.getDouble("endLatitude"),
                        endLongitude = document.getDouble("endLongitude"),
                        notes = document.getString("notes") ?: "",
                        possibleTrigger = document.getString("possibleTrigger") ?: ""
                    )
                }

                val sortedIncidents = incidents.sortedByDescending {
                    it.startTime?.seconds ?: Long.MIN_VALUE
                }

                onSuccess(sortedIncidents)
            }
            .addOnFailureListener { exception ->
                onFailure(exception)
            }
    }

    fun updateIncidentNotes(
        incidentId: String,
        notes: String,
        possibleTrigger: String,
        onSuccess: () -> Unit,
        onFailure: (Exception) -> Unit
    ) {
        db.collection("incidents")
            .document(incidentId)
            .update(
                mapOf(
                    "notes" to notes,
                    "possibleTrigger" to possibleTrigger
                )
            )
            .addOnSuccessListener {
                onSuccess()
            }
            .addOnFailureListener { exception ->
                onFailure(exception)
            }
    }
}
