package com.wanderspectra.app

import android.content.Context
import android.os.Handler
import android.os.Looper
import android.util.Log
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.Source

class SafetyCircleEmergencyNotifier(context: Context, private val caregiverId: String) {
    companion object {
        private val dispatchLock = Any()
    }

    data class Result(val message: String, val allSent: Boolean = false)

    private val appContext = context.applicationContext
    private val attempts = appContext.getSharedPreferences(
        "safety_circle_sms_$caregiverId", Context.MODE_PRIVATE
    )
    private val handler = Handler(Looper.getMainLooper())
    private var busy = false

    fun notify(
        incidentId: String,
        childId: String,
        isCurrentIncident: () -> Boolean,
        onComplete: (Result) -> Unit
    ) {
        if (busy) {
            onComplete(Result("Safety Circle notification is already in progress."))
            return
        }
        fun authorized() = caregiverId.isNotBlank() &&
            FirebaseAuth.getInstance().currentUser?.uid == caregiverId &&
            isCurrentIncident() &&
            SafetyCircleSharingPreferences(appContext, caregiverId).isEnabled()

        if (incidentId.isBlank() || childId.isBlank() ||
            '/' in incidentId || '/' in childId || !authorized()) {
            onComplete(Result("Check the active incident and enable Share with Safety Circle before sending."))
            return
        }
        if (!SmsHelper.hasSmsPermission(appContext)) {
            onComplete(Result("SMS permission is required to notify your Safety Circle."))
            return
        }
        val key = "${incidentId}_$childId"
        when (attempts.getString(key, null)) {
            "sent" -> {
                onComplete(Result("Safety Circle messages were already sent for this incident.", true))
                return
            }
            "attempted" -> {
                onComplete(Result("An SMS attempt is already recorded. Review the previous result before arranging another alert; messages will not be resent automatically."))
                return
            }
        }

        busy = true
        var finished = false
        var dispatchStarted = false
        lateinit var timeout: Runnable
        fun finish(result: Result) {
            if (finished) return
            finished = true
            busy = false
            handler.removeCallbacks(timeout)
            if (!result.allSent) Log.w("SafetyCircleSms", "Notification attempt did not finish with all messages sent.")
            onComplete(result)
        }
        timeout = Runnable {
            finish(Result(if (dispatchStarted) {
                "SMS outcome is unconfirmed. Some messages may have been sent. Automatic resending is blocked."
            } else {
                "Unable to verify the incident in time. No SMS was requested; please try again."
            }))
        }
        handler.postDelayed(timeout, 90_000L)
        val db = FirebaseFirestore.getInstance()
        db.collection("incidents").document(incidentId).get(Source.SERVER)
            .addOnSuccessListener { incident ->
                if (finished) return@addOnSuccessListener
                if (!authorized() || !incident.exists() ||
                    incident.getString("caregiverId") != caregiverId ||
                    incident.getString("childId") != childId ||
                    incident.getString("status") != "open") {
                    finish(Result("The active incident could not be verified. No SMS was requested."))
                    return@addOnSuccessListener
                }
                db.collection("caregivers").document(caregiverId)
                    .collection("children").document(childId).get(Source.SERVER)
                    .addOnSuccessListener childLoaded@{ child ->
                        if (finished) return@childLoaded
                        if (!authorized() || !child.exists()) {
                            finish(Result("The child's profile or sharing permission could not be verified. No SMS was requested."))
                            return@childLoaded
                        }
                        fun field(name: String) = child.getString(name).orEmpty().trim()
                        val name = field("preferredName").ifBlank { field("fullName") }
                        if (name.isBlank()) {
                            finish(Result("The child's name is missing. No SMS was requested."))
                            return@childLoaded
                        }
                        val message = buildString {
                            append("WanderSpectra emergency alert: $name is missing. ")
                            append("The caregiver has confirmed an elopement. Please contact the caregiver to assist.")
                            listOf(
                                "Height" to "height", "Hair" to "hairColor", "Eyes" to "eyeColor",
                                "Communication" to "communicationStyle",
                                "Helpful communication" to "helpfulCommunicationInfo",
                                "Critical information" to "criticalInformation",
                                "Allergies" to "allergies", "Medical considerations" to "medicalConsiderations",
                                "Calming strategies" to "calmingStrategies", "Safety concerns" to "safetyConcerns"
                            ).forEach { (label, property) ->
                                field(property).takeIf { it.isNotBlank() }?.let {
                                    append("\n$label: $it")
                                }
                            }
                        }
                        // Persist before dispatch so an interrupted attempt is not resent automatically.
                        val claimed = synchronized(dispatchLock) {
                            authorized() && attempts.getString(key, null) == null &&
                                attempts.edit().putString(key, "attempted").commit()
                        }
                        if (!claimed) {
                            finish(Result("Sharing permission changed, an attempt is already recorded, or the attempt could not be saved. No additional SMS was requested."))
                            return@childLoaded
                        }
                        dispatchStarted = true
                        SafetyCircleNotificationManager.notifySafetyCircle(
                            context = appContext,
                            caregiverId = caregiverId,
                            childId = childId,
                            message = message,
                            onComplete = { result ->
                                if (!finished) {
                                    val allSent = result.sentCount > 0 && result.failedCount == 0 && result.errors.isEmpty()
                                    if (allSent) {
                                        attempts.edit().putString(key, "sent").commit()
                                    } else if (result.sentCount == 0 && result.failedCount == 0) {
                                        attempts.edit().remove(key).commit()
                                    }
                                    val summary = "${result.sentCount} sent, ${result.failedCount} failed, ${result.skippedCount} skipped."
                                    finish(Result(when {
                                        allSent -> "$summary Recipient receipt is not confirmed."
                                        result.sentCount == 0 && result.failedCount == 0 ->
                                            "$summary No eligible recipients were confirmed. Check members and child assignments, then try again."
                                        else -> "$summary Review failed or unconfirmed messages. Automatic resending is blocked to avoid duplicates."
                                    }, allSent))
                                }
                            },
                            onError = {
                                if (!finished) {
                                    attempts.edit().remove(key).commit()
                                    finish(Result("Unable to start Safety Circle SMS. Check SMS permission and your connection, then try again."))
                                }
                            }
                        )
                    }
                    .addOnFailureListener {
                        finish(Result("Unable to load the child's profile from the server. No SMS was requested."))
                    }
            }
            .addOnFailureListener {
                finish(Result("Unable to verify the incident with the server. No SMS was requested."))
            }
    }
}
