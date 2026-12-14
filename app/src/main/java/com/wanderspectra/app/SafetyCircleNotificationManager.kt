package com.wanderspectra.app

import android.content.Context
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.Source

object SafetyCircleNotificationManager {

    data class NotificationResult(
        val sentCount: Int,
        val failedCount: Int,
        val skippedCount: Int,
        val errors: List<String>,
        val notifiedPhoneNumbers: Set<String> = emptySet()
    )

    fun notifySafetyCircle(
        context: Context,
        caregiverId: String,
        incidentId: String,
        childId: String,
        message: String,
        onComplete: (NotificationResult) -> Unit,
        onError: (String) -> Unit
    ) {
        if (!PrivacyPreferences.isSafetyCircleEnabled(context)) {
            onError("Safety Circle sharing is disabled in Privacy & Permissions.")
            return
        }

        if (caregiverId.isBlank() || childId.isBlank() || incidentId.isBlank()) {
            onError("Caregiver, child, or incident information is missing.")
            return
        }

        if (FirebaseAuth.getInstance().currentUser?.uid != caregiverId) {
            onError("Unable to verify the authenticated caregiver.")
            return
        }

        if (message.isBlank()) {
            onError("The notification message cannot be empty.")
            return
        }

        if (!SmsHelper.hasSmsPermission(context)) {
            onError("SMS permission is required to notify your Safety Circle.")
            return
        }

        FirebaseFirestore.getInstance()
            .collection("incidents")
            .document(incidentId)
            .get(Source.SERVER)
            .addOnSuccessListener { incident ->

                if (!incident.exists() ||
                    incident.getString("caregiverId") != caregiverId ||
                    incident.getString("childId") != childId ||
                    incident.getString("status") != "open"
                ) {
                    onError("Unable to verify an active incident. No SMS was sent.")
                    return@addOnSuccessListener
                }

        val repository = SafetyCircleRepository()

        repository.getMembersForCaregiver(
            caregiverId = caregiverId,
            onSuccess = { members ->

                val eligibleMembers = members.filter {
                    it.isActive &&
                            it.elopementAlertsEnabled &&
                            it.phone.isNotBlank()
                }

                var skippedCount = members.size - eligibleMembers.size

                if (eligibleMembers.isEmpty()) {
                    onComplete(
                        NotificationResult(
                            sentCount = 0,
                            failedCount = 0,
                            skippedCount = skippedCount,
                            errors = emptyList()
                        )
                    )
                    return@getMembersForCaregiver
                }

                var remainingChecks = eligibleMembers.size
                val assignedMembers = mutableListOf<SafetyCircleMember>()
                val errors = mutableListOf<String>()

                eligibleMembers.forEach { member ->
                    repository.isMemberAssignedToChild(
                        member = member,
                        childId = childId,
                        onSuccess = { assigned ->
                            if (assigned) {
                                assignedMembers.add(member)
                            } else {
                                skippedCount++
                            }

                            remainingChecks--

                            if (remainingChecks == 0) {
                                sendNotifications(
                                    context = context,
                                    members = assignedMembers,
                                    message = message,
                                    skippedCount = skippedCount,
                                    initialErrors = errors,
                                    onComplete = onComplete
                                )
                            }
                        },
                        onError = { exception ->
                            errors.add(
                                "${member.name}: Unable to verify child assignment. " +
                                        (exception.localizedMessage ?: "")
                            )

                            skippedCount++
                            remainingChecks--

                            if (remainingChecks == 0) {
                                sendNotifications(
                                    context = context,
                                    members = assignedMembers,
                                    message = message,
                                    skippedCount = skippedCount,
                                    initialErrors = errors,
                                    onComplete = onComplete
                                )
                            }
                        }
                    )
                }
            },
            onError = { exception ->
                onError(
                    exception.localizedMessage
                        ?: "Unable to load Safety Circle members."
                )
            }
        )
            }
            .addOnFailureListener {
                onError("Unable to verify the incident with the server. No SMS was sent.")
            }
    }

    fun notifyFoundSafe(
        context: Context,
        phoneNumbers: Set<String>,
        childName: String,
        onComplete: (NotificationResult) -> Unit
    ) {
        val recipients = phoneNumbers.filter { it.isNotBlank() }

        if (recipients.isEmpty()) {
            onComplete(
                NotificationResult(
                    sentCount = 0,
                    failedCount = 0,
                    skippedCount = 0,
                    errors = emptyList()
                )
            )
            return
        }

        val message = """
        WanderSpectra - Child Found Safe:
        $childName has been found safe.

        Thank you for your help and support.
    """.trimIndent()

        var sentCount = 0
        var failedCount = 0
        var remainingMessages = recipients.size
        val errors = mutableListOf<String>()

        fun completeMessage() {
            remainingMessages--

            if (remainingMessages == 0) {
                onComplete(
                    NotificationResult(
                        sentCount = sentCount,
                        failedCount = failedCount,
                        skippedCount = 0,
                        errors = errors.toList()
                    )
                )
            }
        }

        recipients.forEach { phoneNumber ->
            SmsHelper.sendSms(
                context = context,
                phoneNumber = phoneNumber,
                message = message,
                onSuccess = {
                    sentCount++
                    completeMessage()
                },
                onFailure = { error ->
                    failedCount++
                    errors.add(error)
                    completeMessage()
                }
            )
        }
    }

    private fun sendNotifications(
        context: Context,
        members: List<SafetyCircleMember>,
        message: String,
        skippedCount: Int,
        initialErrors: List<String>,
        onComplete: (NotificationResult) -> Unit
    ) {
        if (!PrivacyPreferences.isSafetyCircleEnabled(context)) {
            onComplete(
                NotificationResult(
                    sentCount = 0,
                    failedCount = 0,
                    skippedCount = skippedCount + members.size,
                    errors = initialErrors + "Safety Circle sharing is disabled."
                )
            )
            return
        }

        if (members.isEmpty()) {
            onComplete(
                NotificationResult(
                    sentCount = 0,
                    failedCount = 0,
                    skippedCount = skippedCount,
                    errors = initialErrors.toList()
                )
            )
            return
        }

        var sentCount = 0
        var failedCount = 0
        var remainingMessages = members.size
        val errors = initialErrors.toMutableList()
        val notifiedPhoneNumbers = mutableSetOf<String>()

        members.forEach { member ->
            SmsHelper.sendSms(
                context = context,
                phoneNumber = member.phone,
                message = message,
                onSuccess = {
                    sentCount++
                    notifiedPhoneNumbers.add(member.phone)
                    remainingMessages--

                    if (remainingMessages == 0) {
                        onComplete(
                            NotificationResult(
                                sentCount = sentCount,
                                failedCount = failedCount,
                                skippedCount = skippedCount,
                                errors = errors.toList(),
                                notifiedPhoneNumbers = notifiedPhoneNumbers.toSet()
                            )
                        )
                    }
                },
                onFailure = { error ->
                    failedCount++
                    errors.add("${member.name}: $error")
                    remainingMessages--

                    if (remainingMessages == 0) {
                        onComplete(
                            NotificationResult(
                                sentCount = sentCount,
                                failedCount = failedCount,
                                skippedCount = skippedCount,
                                errors = errors.toList(),
                                notifiedPhoneNumbers = notifiedPhoneNumbers.toSet()
                            )
                        )
                    }
                }
            )
        }
    }
}


