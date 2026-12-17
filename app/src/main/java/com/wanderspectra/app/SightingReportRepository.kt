package com.wanderspectra.app


import android.os.Handler
import android.os.Looper
import android.util.Log
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.firestore.FieldValue
import com.google.firebase.firestore.FirebaseFirestore
import org.json.JSONObject
import java.net.HttpURLConnection
import java.net.URL

class SightingReportRepository(
    private val db: FirebaseFirestore = FirebaseFirestore.getInstance()
) {
    private companion object {
        const val SIGHTING_WORKER_URL =
            "https://wanderspectra-alerts.destin-champlin.workers.dev/submit-sighting"
    }

    fun submitReport(
        report: SightingReport,
        onDone: (Boolean, String) -> Unit
    ) {
        val reporterId = FirebaseAuth.getInstance().currentUser?.uid

        if (reporterId == null) {
            onDone(false, "You must be signed in to report a sighting.")
            return
        }

        if (report.communityAlertId.isBlank()) {
            onDone(false, "No Community Alert was selected.")
            return
        }

        if (report.sightingTime == null) {
            onDone(false, "Please select when the sighting occurred.")
            return
        }

        if (
            !report.latitude.isFinite() ||
            !report.longitude.isFinite() ||
            report.latitude !in -90.0..90.0 ||
            report.longitude !in -180.0..180.0
        ) {
            onDone(false, "Please select a valid sighting location.")
            return
        }

        if (report.direction.isBlank()) {
            onDone(false, "Please select a direction.")
            return
        }

        val alertRef = db.collection("communityAlerts")
            .document(report.communityAlertId)

        alertRef.get()
            .addOnSuccessListener { snapshot ->

                val alert = snapshot.toObject(CommunityAlert::class.java)

                if (!snapshot.exists() || alert?.status != "ACTIVE") {
                    onDone(
                        false,
                        "This Community Alert is no longer active."
                    )
                    return@addOnSuccessListener
                }

                val reportRef = db.collection("sightingReports").document()

                val data = mapOf<String, Any?>(
                    "id" to reportRef.id,
                    "communityAlertId" to report.communityAlertId,
                    "reporterId" to reporterId,
                    "latitude" to report.latitude,
                    "longitude" to report.longitude,
                    "locationDescription" to report.locationDescription,
                    "sightingTime" to report.sightingTime,
                    "direction" to report.direction,
                    "details" to report.details,
                    "submittedAt" to FieldValue.serverTimestamp()
                )

                reportRef.set(data)
                    .addOnSuccessListener {
                        notifyWorker(reportRef.id) { notified ->
                            if (!notified) {
                                Log.w(
                                    "SightingReport",
                                    "Sighting saved, but caregiver notification failed."
                                )
                            }

                            onDone(
                                true,
                                if (notified) {
                                    "Sighting submitted successfully."
                                } else {
                                    "Sighting saved, but caregiver notification could not be confirmed."
                                }
                            )
                        }
                    }
                    .addOnFailureListener { error ->
                        onDone(
                            false,
                            error.message ?: "Submission failed."
                        )
                    }
            }
            .addOnFailureListener { error ->
                onDone(
                    false,
                    error.message ?: "Unable to verify Community Alert."
                )
            }
    }

    private fun notifyWorker(reportId: String, onResult: (Boolean) -> Unit) {
        val currentUser = FirebaseAuth.getInstance().currentUser

        if (currentUser == null) {
            onResult(false)
            return
        }

        currentUser.getIdToken(false)
            .addOnSuccessListener { tokenResult ->
                val idToken = tokenResult.token

                if (idToken == null) {
                    onResult(false)
                    return@addOnSuccessListener
                }

                Thread {
                    var connection: HttpURLConnection? = null
                    val mainHandler = Handler(Looper.getMainLooper())

                    try {
                        connection = URL(SIGHTING_WORKER_URL)
                            .openConnection() as HttpURLConnection

                        connection.requestMethod = "POST"
                        connection.setRequestProperty(
                            "Authorization",
                            "Bearer $idToken"
                        )
                        connection.setRequestProperty(
                            "Content-Type",
                            "application/json"
                        )
                        connection.connectTimeout = 10000
                        connection.readTimeout = 10000
                        connection.doOutput = true

                        val body = JSONObject()
                            .put("reportId", reportId)
                            .toString()

                        connection.outputStream.use {
                            it.write(body.toByteArray(Charsets.UTF_8))
                        }

                        val success = connection.responseCode in 200..299

                        mainHandler.post {
                            onResult(success)
                        }
                    } catch (e: Exception) {
                        Log.e(
                            "SightingReport",
                            "Worker notification request failed",
                            e
                        )

                        Handler(
                            Looper.getMainLooper()
                        ).post {
                            onResult(false)
                        }
                    } finally {
                        connection?.disconnect()
                    }
                }.start()
            }
            .addOnFailureListener {
                onResult(false)
            }
    }
}