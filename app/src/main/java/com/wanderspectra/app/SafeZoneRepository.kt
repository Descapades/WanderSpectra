package com.wanderspectra.app

import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.firestore.DocumentSnapshot
import com.google.firebase.firestore.FirebaseFirestore

class SafeZoneRepository(
    private val db: FirebaseFirestore = FirebaseFirestore.getInstance()
) {
    private val safeZonesCollection
        get() = db.collection("safeZones")

    private fun zoneDocument(zoneId: String) =
        safeZonesCollection.document(zoneId)

    private fun zoneFields(zone: SafeZone): Map<String, Any> =
        mapOf(
            "name" to zone.name,
            "childId" to zone.childId,
            "childMonitoring" to zone.childMonitoring,
            "radius" to zone.radius,
            "monitoringEnabled" to zone.monitoringEnabled,
            "lat" to zone.lat,
            "lng" to zone.lng,
            "savedAt" to System.currentTimeMillis(),
            "scheduleAlwaysOn" to zone.scheduleAlwaysOn,
            "scheduleDays" to zone.scheduleDays,
            "scheduleStart" to zone.scheduleStart,
            "scheduleEnd" to zone.scheduleEnd
        )

    private fun readZone(document: DocumentSnapshot): SafeZone =
        SafeZone(
            id = document.id,
            caregiverId = document.getString("caregiverId").orEmpty(),
            name = document.getString("name").orEmpty(),
            childId = document.getString("childId").orEmpty(),
            radius = document.getLong("radius")?.toInt() ?: 500,
            monitoringEnabled = document.getBoolean("monitoringEnabled") ?: true,
            childMonitoring = (document.get("childMonitoring") as? Map<*, *>)
                ?.entries
                ?.mapNotNull { (key, value) ->
                    if (key is String && value is Boolean) {
                        key to value
                    } else {
                        null
                    }
                }
                ?.toMap()
                ?: emptyMap(),
            lat = document.getDouble("lat") ?: 0.0,
            lng = document.getDouble("lng") ?: 0.0,
            scheduleAlwaysOn = document.getBoolean("scheduleAlwaysOn") ?: true,
            scheduleDays = (document.get("scheduleDays") as? List<*>)
                ?.mapNotNull { it as? String }
                ?: emptyList(),
            scheduleStart = document.getString("scheduleStart") ?: "08:00",
            scheduleEnd = document.getString("scheduleEnd") ?: "20:00"
        )

    fun create(
        zone: SafeZone,
        onDone: (Boolean, String, SafeZone?) -> Unit
    ) {
        val caregiverId = FirebaseAuth.getInstance().currentUser?.uid

        if (caregiverId == null) {
            onDone(false, "You must be signed in to create a Safe Zone.", null)
            return
        }

        val data = zoneFields(zone) + ("caregiverId" to caregiverId)

        safeZonesCollection
            .add(data)
            .addOnSuccessListener { documentReference ->
                val savedZone = zone.copy(id = documentReference.id)

                onDone(
                    true,
                    "New Safe Zone created.",
                    savedZone
                )
            }
            .addOnFailureListener { error ->
                onDone(false, error.message ?: "Unable to create Safe Zone.", null)
            }
    }

    fun update(
        zone: SafeZone,
        onDone: (Boolean, String, SafeZone?) -> Unit
    ) {
        val caregiverId = FirebaseAuth.getInstance().currentUser?.uid

        if (caregiverId == null) {
            onDone(false, "You must be signed in to edit a Safe Zone.", null)
            return
        }

        if (zone.id.isBlank()) {
            onDone(false, "Safe Zone ID is missing.", null)
            return
        }

        val updates = zoneFields(zone)

        val document = zoneDocument(zone.id)

        db.runTransaction { transaction ->
            val snapshot = transaction.get(document)

            if (!snapshot.exists() ||
                snapshot.getString("caregiverId") != caregiverId
            ) {
                throw IllegalStateException("Safe Zone not found or access denied.")
            }

            transaction.update(document, updates)
        }
            .addOnSuccessListener {
                onDone(true, "Safe Zone updated.", zone)
            }
            .addOnFailureListener { error ->
                onDone(false, error.message ?: "Unable to update Safe Zone.", null)
            }
    }

    fun delete(
        zoneId: String,
        onDone: (Boolean, String) -> Unit
    ) {
        val caregiverId = FirebaseAuth.getInstance().currentUser?.uid

        if (caregiverId == null) {
            onDone(false, "You must be signed in to delete a Safe Zone.")
            return
        }

        if (zoneId.isBlank()) {
            onDone(false, "Safe Zone ID is missing.")
            return
        }

        val document = zoneDocument(zoneId)

        db.runTransaction { transaction ->
            val snapshot = transaction.get(document)

            if (!snapshot.exists() ||
                snapshot.getString("caregiverId") != caregiverId
            ) {
                throw IllegalStateException("Safe Zone not found or access denied.")
            }

            transaction.delete(document)
        }
            .addOnSuccessListener {
                onDone(true, "Safe Zone deleted.")
            }
            .addOnFailureListener { error ->
                onDone(false, error.message ?: "Unable to delete Safe Zone.")
            }
    }

    fun getAll(onDone: (List<SafeZone>) -> Unit) {
        val caregiverId = FirebaseAuth.getInstance().currentUser?.uid

        if (caregiverId == null) {
            onDone(emptyList())
            return
        }

        safeZonesCollection
            .whereEqualTo("caregiverId", caregiverId)
            .get()
            .addOnSuccessListener { snapshot ->
                val zones = snapshot.documents.map(::readZone)
                onDone(zones)
            }
            .addOnFailureListener {
                onDone(emptyList())
            }
    }

    fun getById(
        zoneId: String,
        onResult: (SafeZone?) -> Unit
    ) {
        val caregiverId = FirebaseAuth.getInstance().currentUser?.uid

        if (caregiverId == null || zoneId.isBlank()) {
            onResult(null)
            return
        }

        zoneDocument(zoneId)
            .get()
            .addOnSuccessListener { document ->
                if (!document.exists() ||
                    document.getString("caregiverId") != caregiverId
                ) {
                    onResult(null)
                    return@addOnSuccessListener
                }

                val zone = SafeZone(
                    id = document.id,
                    caregiverId = document.getString("caregiverId").orEmpty(),
                    childId = document.getString("childId").orEmpty(),
                    name = document.getString("name").orEmpty(),
                    radius = document.getLong("radius")?.toInt() ?: 500,
                    monitoringEnabled = document.getBoolean("monitoringEnabled") ?: true,
                    childMonitoring = (document.get("childMonitoring") as? Map<*, *>)
                        ?.entries
                        ?.mapNotNull { (key, value) ->
                            if (key is String && value is Boolean) {
                                key to value
                            } else {
                                null
                            }
                        }
                        ?.toMap()
                        ?: emptyMap(),
                    lat = document.getDouble("lat") ?: 0.0,
                    lng = document.getDouble("lng") ?: 0.0,
                    scheduleAlwaysOn = document.getBoolean("scheduleAlwaysOn") ?: true,
                    scheduleDays = (document.get("scheduleDays") as? List<*>)?.mapNotNull { it as? String }
                        ?: emptyList(),
                    scheduleStart = document.getString("scheduleStart") ?: "08:00",
                    scheduleEnd = document.getString("scheduleEnd") ?: "20:00"
                )

                onResult(readZone(document))
            }
            .addOnFailureListener {
                onResult(null)
            }
    }
}