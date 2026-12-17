package com.wanderspectra.app

import android.content.Context
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.firestore.FirebaseFirestore

class WearableRepository(
    private val context: Context
) {

    private val auth = FirebaseAuth.getInstance()
    private val firestore = FirebaseFirestore.getInstance()

    private fun wearableDocument(childId: String) =
        firestore.collection("caregivers")
            .document(auth.currentUser?.uid ?: "")
            .collection("children")
            .document(childId)
            .collection("wearable")
            .document("device")

    private fun applyLocationPrivacy(wearable: Wearable): Wearable {
        return if (PrivacyPreferences.isChildLocationEnabled(context)) {
            wearable
        } else {
            wearable.copy(
                latitude = null,
                longitude = null,
                locationTimestamp = 0L
            )
        }
    }

    fun saveWearable(
        childId: String,
        wearable: Wearable,
        onSuccess: () -> Unit,
        onFailure: (Exception) -> Unit
    ) {
        val wearableToSave =
            if (PrivacyPreferences.isChildLocationEnabled(context)) {
                wearable
            } else {
                wearable.copy(
                    latitude = null,
                    longitude = null,
                    locationTimestamp = 0L
                )
            }

        wearableDocument(childId)
            .set(wearableToSave)
            .addOnSuccessListener {
                onSuccess()
            }
            .addOnFailureListener(onFailure)
    }

    fun getWearable(
        childId: String,
        onSuccess: (Wearable?) -> Unit,
        onFailure: (Exception) -> Unit
    ) {
        wearableDocument(childId)
            .get()
            .addOnSuccessListener { document ->
                val wearable = document.toObject(Wearable::class.java)
                onSuccess(wearable?.let(::applyLocationPrivacy))
            }
            .addOnFailureListener(onFailure)
    }

    fun updateWearableLocation(
        childId: String,
        latitude: Double,
        longitude: Double,
        timestamp: Long,
        onSuccess: () -> Unit,
        onFailure: (Exception) -> Unit
    ) {
        if (!PrivacyPreferences.isChildLocationEnabled(context)) {
            onFailure(
                IllegalStateException("Child location sharing is disabled.")
            )
            return
        }
        val updates = mapOf(
            "latitude" to latitude,
            "longitude" to longitude,
            "locationTimestamp" to timestamp,
            "lastSync" to System.currentTimeMillis()
        )

        wearableDocument(childId)
            .update(updates)
            .addOnSuccessListener {
                onSuccess()
            }
            .addOnFailureListener(onFailure)
    }


    fun updateWearableConnection(
        childId: String,
        connected: Boolean,
        onSuccess: () -> Unit,
        onFailure: (Exception) -> Unit
    ) {
        wearableDocument(childId)
            .update("connected", connected)
            .addOnSuccessListener {
                onSuccess()
            }
            .addOnFailureListener(onFailure)
    }


    fun updateWearableBattery(
        childId: String,
        batteryLevel: Int,
        onSuccess: () -> Unit,
        onFailure: (Exception) -> Unit
    ) {
        if (batteryLevel !in 0..100) {
            onFailure(IllegalArgumentException("Invalid battery level"))
            return
        }

        wearableDocument(childId)
            .update("batteryLevel", batteryLevel)
            .addOnSuccessListener {
                onSuccess()
            }
            .addOnFailureListener(onFailure)
    }
}



