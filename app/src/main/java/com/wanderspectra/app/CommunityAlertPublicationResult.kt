package com.wanderspectra.app

data class CommunityAlertPublicationResult(
    val alertId: String,
    val dryRun: Boolean,
    val eligibleSubscribers: Int,
    val notificationsSent: Int,
    val notificationsFailed: Int,
    val duplicatesSkipped: Int,
    val optedOutSkipped: Int,
    val eligibleAndroidParticipants: Int,
    val androidNotificationsSent: Int,
    val androidNotificationsFailed: Int,
    val androidDuplicatesSkipped: Int,
    val androidOptedOutSkipped: Int
)