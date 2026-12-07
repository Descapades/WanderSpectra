package com.wanderspectra.app

import android.Manifest
import android.content.pm.PackageManager
import android.os.Build
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.ui.platform.LocalContext
import androidx.core.content.ContextCompat
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Groups
import androidx.compose.material.icons.filled.History
import androidx.compose.material.icons.filled.Home
import androidx.compose.material.icons.filled.Person
import androidx.compose.material.icons.filled.SupervisedUserCircle
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.google.firebase.auth.FirebaseAuth
import com.wanderspectra.app.ui.theme.BackgroundCream
import com.wanderspectra.app.ui.theme.ButtonYellow
import com.wanderspectra.app.ui.theme.EmergencyRed
import com.wanderspectra.app.ui.theme.PrimaryBlue
import com.wanderspectra.app.ui.theme.Salsa
import com.wanderspectra.app.ui.theme.TanSongbird
import com.wanderspectra.app.ui.theme.ButtonBlue
import com.wanderspectra.app.ui.theme.ButtonRed
import com.wanderspectra.app.ui.theme.SecondaryRed
import kotlinx.coroutines.launch
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.defaultMinSize
import kotlinx.coroutines.tasks.await

enum class AppDestination {
    HOME,
    CHILD_PROFILE,
    ADD_CHILD_PROFILE,
    HISTORY,
    SAFETY_CIRCLE,
    COMMUNITY,
    CAREGIVER_ACCOUNT,
    SAFE_ZONE_SETTINGS,
    SAFE_ZONE_EDIT,
    WEARABLE_SETTINGS,
    ALERT_NOTIFICATIONS,
    PRIVACY_PERMISSIONS,
    HELP_ABOUT,
    CHILD_MISSING,
    ELOPEMENT_MODE,
    EMERGENCY_PROFILE
}

@Composable
fun AppShell(
    onSignOut: () -> Unit
) {
    var showSettingsMenu by remember { mutableStateOf(false) }
    var helpTopicOpen by remember { mutableStateOf(false) }
    var showChildProfileMenu by remember { mutableStateOf(false) }
    var showIncidentHistoryMenu by remember { mutableStateOf(false) }
    var currentDestination by remember { mutableStateOf(AppDestination.HOME) }
    var previousDestination by remember { mutableStateOf(AppDestination.HOME) }
    var communityBackHandler by remember { mutableStateOf<(() -> Unit)?>(null) }
    var communityCanGoBack by remember { mutableStateOf(false) }
    var safetyCircleBackHandler by remember { mutableStateOf<(() -> Unit)?>(null) }
    var safetyCircleCanGoBack by remember { mutableStateOf(false) }
    var editingSafeZoneId by remember { mutableStateOf<String?>(null) }
    var openIncidentId by remember { mutableStateOf<String?>(null) }
    var publicAlertCreated by remember { mutableStateOf(false) }
    var communityAlertIssued by remember { mutableStateOf(false) }
    var safetyCircleNotified by remember { mutableStateOf(false) }
    var pendingCommunityAlertResolutionId by remember { mutableStateOf<String?>(null) }
    var communityAlertResolutionInProgress by remember { mutableStateOf(false) }
    var incidentStatus by remember { mutableStateOf("") }
    var selectedIncidentReport by remember { mutableStateOf<IncidentRecord?>(null) }
    val context = LocalContext.current
    val caregiverUid = FirebaseAuth.getInstance().currentUser?.uid.orEmpty()
    var emergencyChildName by remember { mutableStateOf("") }
    var emergencyChildId by remember { mutableStateOf("") }
    var incidentBusy by remember { mutableStateOf(false) }
    val notificationPermission = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { }
    var emergencyProfileReturn by remember { mutableStateOf(AppDestination.CHILD_PROFILE) }
    var childProfiles by remember { mutableStateOf<List<ChildProfile>>(emptyList()) }
    var child by remember { mutableStateOf<ChildProfile?>(null) }
    val childRepository = remember { ChildProfileRepository() }
    val communityAlertRepository = remember { CommunityAlertRepository() }
    val wearableRepository = remember { WearableRepository() }
    val coroutineScope = rememberCoroutineScope()
    val emergencyStore = remember(
        context,
        caregiverUid
    ) {
        context.getSharedPreferences(
            "elopement_state_$caregiverUid",
            android.content.Context.MODE_PRIVATE
        )
    }
    val smsPermissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission()
    ) { isGranted ->
        if (!isGranted) {
            // We'll display an error message when permission is denied.
        }
    }

    LaunchedEffect(caregiverUid) {
        openIncidentId = emergencyStore.getString("incidentId", null)
        pendingCommunityAlertResolutionId = emergencyStore.getString("pendingCommunityAlertResolutionId", null)
        communityAlertIssued = emergencyStore.getBoolean("communityAlertIssued", false) && openIncidentId != null
        safetyCircleNotified = emergencyStore.getBoolean("safetyCircleNotified", false) && openIncidentId != null
        emergencyChildName = emergencyStore.getString("childName", "").orEmpty()
        emergencyChildId = emergencyStore.getString("childId", "").orEmpty()
        publicAlertCreated = false

        if (openIncidentId != null) {
            incidentStatus = "Active incident restored"
            currentDestination = AppDestination.ELOPEMENT_MODE

            val restoredIncidentId = openIncidentId!!

            try {
                val alertDocument = com.google.firebase.firestore.FirebaseFirestore
                    .getInstance()
                    .collection("communityAlerts")
                    .document(restoredIncidentId)
                    .get()
                    .await()

                publicAlertCreated =
                    alertDocument.exists() &&
                            alertDocument.getString("status") == "ACTIVE" &&
                            alertDocument.getString("incidentId") == restoredIncidentId &&
                            alertDocument.getString("caregiverId") == caregiverUid

            } catch (error: Exception) {
                android.util.Log.e(
                    "PublicAlert",
                    "Unable to verify restored public alert",
                    error
                )
            }
        }
    }




    LaunchedEffect(caregiverUid, pendingCommunityAlertResolutionId) {
        val alertId = pendingCommunityAlertResolutionId
            ?: return@LaunchedEffect

        if (communityAlertResolutionInProgress) {
            return@LaunchedEffect
        }

        communityAlertResolutionInProgress = true

        try {
            communityAlertRepository.resolveAlert(alertId)

            emergencyStore.edit()
                .remove("pendingCommunityAlertResolutionId")
                .apply()

            pendingCommunityAlertResolutionId = null

            android.util.Log.d(
                "CommunityAlert",
                "Pending Community Alert resolved successfully: $alertId"
            )
        } catch (error: Exception) {
            android.util.Log.e(
                "CommunityAlert",
                "Pending Community Alert resolution failed: $alertId",
                error
            )
        } finally {
            communityAlertResolutionInProgress = false
        }
    }

    LaunchedEffect(Unit) {
        childRepository.getChildProfiles(
            onSuccess = { children ->
                childProfiles = children
                child = children.firstOrNull()
            },
            onFailure = {
                childProfiles = emptyList()
                child = null
            }
        )
    }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(BackgroundCream)
    ) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .background(BackgroundCream)
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(start = 24.dp, end = 24.dp, top = 32.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = "Wander",
                    color = EmergencyRed,
                    fontFamily = TanSongbird,
                    fontSize = 22.sp
                )
                Text(
                    text = "Spectra",
                    color = PrimaryBlue,
                    fontFamily = TanSongbird,
                    fontSize = 22.sp
                )
                Image(
                    painter = painterResource(id = R.drawable.wanderspectra_logo),
                    contentDescription = "Open Settings",
                    modifier = Modifier
                        .size(60.dp)
                        .clickable { showSettingsMenu = !showSettingsMenu }
                )
            }

            Box(
                modifier = Modifier
                    .weight(1f)
                    .fillMaxWidth()
                    .padding(start = 28.dp, end = 28.dp, bottom = 8.dp)
                    .background(
                        color = if (
                            currentDestination == AppDestination.CHILD_MISSING ||
                            currentDestination == AppDestination.ELOPEMENT_MODE
                        ) ButtonRed else ButtonYellow,
                        shape = RoundedCornerShape(14.dp)
                    )
                    .border(
                        width = 1.dp,
                        color = if (
                            currentDestination == AppDestination.CHILD_MISSING ||
                            currentDestination == AppDestination.ELOPEMENT_MODE
                        ) SecondaryRed else PrimaryBlue,
                        shape = RoundedCornerShape(14.dp)
                    )
                    .padding(14.dp)
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxSize()
                        .background(color = BackgroundCream, shape = RoundedCornerShape(12.dp))
                        .border(
                            width = 1.dp,
                            color = PrimaryBlue,
                            shape = RoundedCornerShape(12.dp)
                        )
                ) {
                    Box(
                        modifier = Modifier
                            .weight(1f)
                            .fillMaxWidth()
                    ) {
                        when (currentDestination) {
                            AppDestination.HOME -> HomeContent(
                                children = childProfiles,
                                activeElopementChildId = if (openIncidentId != null) {
                                    emergencyChildId
                                } else {
                                    null
                                },
                                onChildMissing = { selectedChild ->
                                    child = selectedChild
                                    currentDestination = if (openIncidentId != null) {
                                        AppDestination.ELOPEMENT_MODE
                                    } else {
                                        AppDestination.CHILD_MISSING
                                    }
                                }
                            )

                            AppDestination.CHILD_PROFILE -> Column(
                                modifier = Modifier.fillMaxSize()
                            ) {
                                Box(modifier = Modifier.weight(1f)) {
                                    ChildProfileContent(
                                        selectedChild = child,
                                        onProfileUpdated = { updatedChild ->
                                            child = updatedChild

                                            childProfiles = childProfiles.map { profile ->
                                                if (profile.childId == updatedChild.childId) {
                                                    updatedChild
                                                } else {
                                                    profile
                                                }
                                            }
                                        }
                                    )
                                }
                            }

                            AppDestination.ADD_CHILD_PROFILE -> {
                                EditChildProfile(
                                    child = ChildProfile(),
                                    onCancel = {
                                        currentDestination = AppDestination.HOME
                                    },
                                    onSave = { newChild ->
                                        childRepository.createChildProfile(
                                            childProfile = newChild,
                                            onSuccess = { newChildId ->
                                                val savedChild = newChild.copy(
                                                    childId = newChildId,
                                                    caregiverUid = caregiverUid
                                                )

                                                childProfiles = childProfiles + savedChild
                                                child = savedChild
                                                currentDestination = AppDestination.CHILD_PROFILE
                                            },
                                            onFailure = { exception ->
                                                android.widget.Toast.makeText(
                                                    context,
                                                    exception.message
                                                        ?: "Unable to save child profile.",
                                                    android.widget.Toast.LENGTH_LONG
                                                ).show()
                                            }
                                        )
                                    }
                                )
                            }

                            AppDestination.EMERGENCY_PROFILE -> EmergencyProfileContent(
                                profile = if (emergencyProfileReturn == AppDestination.ELOPEMENT_MODE)
                                    childProfiles.firstOrNull { it.childId == emergencyChildId } else child,
                                onBack = {
                                    currentDestination = emergencyProfileReturn
                                }
                            )

                            AppDestination.HISTORY -> {
                                if (selectedIncidentReport != null) {
                                    IncidentReportScreen(
                                        report = selectedIncidentReport!!,
                                    )
                                } else {
                                    IncidentHistoryScreen(
                                        childId = child?.childId.orEmpty(),
                                        childName = child?.preferredName
                                            ?.ifBlank { child?.fullName.orEmpty() }
                                            .orEmpty(),
                                        onViewReport = { incident ->
                                            selectedIncidentReport = incident
                                        }
                                    )
                                }
                            }

                            AppDestination.SAFETY_CIRCLE -> SafetyCircleManagementScreen(
                                caregiverId = FirebaseAuth.getInstance().currentUser?.uid.orEmpty(),
                                childId = if (openIncidentId != null) emergencyChildId else child?.childId.orEmpty(),
                                onBackHandlerChanged = { handler ->
                                    safetyCircleBackHandler = handler
                                },
                                onBackAvailabilityChanged = { canGoBack ->
                                    safetyCircleCanGoBack = canGoBack
                                }
                            )

                            AppDestination.COMMUNITY -> CommunityContent(
                                onBackHandlerChanged = { handler ->
                                    communityBackHandler = handler
                                },
                                onBackAvailabilityChanged = { canGoBack ->
                                    communityCanGoBack = canGoBack
                                }
                            )

                            AppDestination.CAREGIVER_ACCOUNT -> CaregiverAccountContent()
                            AppDestination.SAFE_ZONE_SETTINGS -> SafeZoneScreen(
                                onAddClick = {
                                    editingSafeZoneId = null
                                    previousDestination = currentDestination
                                    currentDestination = AppDestination.SAFE_ZONE_EDIT
                                },
                                onEditClick = { zoneId ->
                                    editingSafeZoneId = zoneId
                                    previousDestination = currentDestination
                                    currentDestination = AppDestination.SAFE_ZONE_EDIT
                                }
                            )

                            AppDestination.SAFE_ZONE_EDIT -> {
                                child?.let { childProfile ->
                                    SafeZoneSettingsContent(
                                        childId = childProfile.childId,
                                        editingZoneId = editingSafeZoneId,
                                        onSaveSuccess = {
                                            editingSafeZoneId = null
                                            currentDestination = AppDestination.SAFE_ZONE_SETTINGS
                                        },
                                        onBack = {
                                            editingSafeZoneId = null
                                            currentDestination = AppDestination.SAFE_ZONE_SETTINGS
                                        }
                                    )
                                }
                            }

                            AppDestination.WEARABLE_SETTINGS -> {
                                WearableSettingsContent(
                                    children = childProfiles
                                )
                            }

                            AppDestination.ALERT_NOTIFICATIONS -> AlertNotificationsContent()
                            AppDestination.PRIVACY_PERMISSIONS -> PrivacyPermissionsContent()
                            AppDestination.HELP_ABOUT -> HelpAboutContent(
                                onTopicVisibilityChanged = { helpTopicOpen = it }
                            )
                            AppDestination.CHILD_MISSING -> ElopementConfirmationContent(
                                childName = child?.preferredName?.ifBlank { child?.fullName.orEmpty() }
                                    .orEmpty(),
                                statusText = incidentStatus,
                                isBusy = incidentBusy,
                                onConfirm = {
                                    val selectedChild = child
                                    when {
                                        incidentBusy -> Unit
                                        openIncidentId != null -> currentDestination =
                                            AppDestination.ELOPEMENT_MODE

                                        caregiverUid.isBlank() -> incidentStatus =
                                            "Sign in before activating Elopement Mode."

                                        selectedChild == null || selectedChild.childId.isBlank() ->
                                            incidentStatus =
                                                "Load a child profile before activating Elopement Mode."

                                        else -> {
                                            incidentBusy = true
                                            incidentStatus = "Saving incident..."
                                            ElopementWorkflow().startConfirmedIncident(
                                                childId = selectedChild.childId,
                                                caregiverId = caregiverUid
                                            ) { ok, message, id ->
                                                incidentBusy = false
                                                incidentStatus = message
                                                if (ok && !id.isNullOrBlank()) {
                                                    openIncidentId = id
                                                    publicAlertCreated = false
                                                    communityAlertIssued = false
                                                    safetyCircleNotified = false
                                                    emergencyChildId = selectedChild.childId
                                                    emergencyChildName =
                                                        selectedChild.preferredName.ifBlank { selectedChild.fullName }
                                                    emergencyStore.edit()
                                                        .putString("incidentId", id)
                                                        .putString("childId", emergencyChildId)
                                                        .putString("childName", emergencyChildName)
                                                        .apply()
                                                    coroutineScope.launch {
                                                        incidentStatus = "Preparing public alert..."

                                                        IncidentRepository().getIncidentsForChild(
                                                            childId = emergencyChildId,
                                                            onSuccess = { incidents ->
                                                                val activeIncident = incidents.firstOrNull {
                                                                    it.incidentId == id && it.status == "open"
                                                                }

                                                                if (activeIncident == null) {
                                                                    incidentStatus = "Unable to locate the active incident."
                                                                } else {
                                                                    val latitude = activeIncident.lastKnownLatitude
                                                                    val longitude = activeIncident.lastKnownLongitude

                                                                    if (
                                                                        latitude == null || longitude == null ||
                                                                        !latitude.isFinite() || !longitude.isFinite() ||
                                                                        latitude !in -90.0..90.0 ||
                                                                        longitude !in -180.0..180.0 ||
                                                                        (latitude == 0.0 && longitude == 0.0)
                                                                    ) {
                                                                        incidentStatus =
                                                                            "Elopement Mode activated. Public alert is waiting for a valid location."
                                                                    } else {
                                                                        coroutineScope.launch {
                                                                            try {
                                                                                communityAlertRepository.createAlert(
                                                                                    context = context,
                                                                                    alert = CommunityAlert(
                                                                                        incidentId = id,
                                                                                        caregiverId = caregiverUid,
                                                                                        childId = emergencyChildId,
                                                                                        childName = emergencyChildName,
                                                                                        latitude = latitude,
                                                                                        longitude = longitude,
                                                                                        locationTimestamp = 0L,
                                                                                        alertRadiusKm = 1.0
                                                                                    )
                                                                                )

                                                                                publicAlertCreated = true

                                                                                incidentStatus = "Public alert prepared successfully."

                                                                            } catch (error: Exception) {
                                                                                android.util.Log.e(
                                                                                    "PublicAlert",
                                                                                    "Unable to prepare public alert",
                                                                                    error
                                                                                )

                                                                                publicAlertCreated = false

                                                                                incidentStatus =
                                                                                    "Elopement Mode is active, but public alert preparation failed."
                                                                            }
                                                                        }
                                                                    }
                                                                }
                                                            },
                                                            onFailure = { error ->
                                                                incidentStatus =
                                                                    error.message ?: "Unable to retrieve the incident location."
                                                            }
                                                        )
                                                    }
                                                    currentDestination =
                                                        AppDestination.ELOPEMENT_MODE
                                                    WearConnectionManager.getWearableForChild(
                                                        context = context,
                                                        childId = selectedChild.childId
                                                    ) { node ->
                                                        if (node != null) {
                                                            WearConnectionManager.sendElopementToWearable(
                                                                context = context,
                                                                nodeId = node.id,
                                                                isElopement = true
                                                            ) { success ->
                                                                if (success) {
                                                                    WearConnectionManager.openWatchApp(
                                                                        context = context,
                                                                        nodeId = node.id
                                                                    ) { opened ->
                                                                        if (!opened) {
                                                                            android.util.Log.w(
                                                                                "WearConnection",
                                                                                "Unable to send Open on Watch request"
                                                                            )
                                                                        }
                                                                    }
                                                                } else {
                                                                    android.util.Log.w(
                                                                        "WearConnection",
                                                                        "Unable to activate Elopement Mode on wearable"
                                                                    )
                                                                }
                                                            }
                                                        } else {
                                                            android.util.Log.w(
                                                                "WearConnection",
                                                                "Child's wearable is not currently connected"
                                                            )
                                                        }
                                                    }
                                                    if (Build.VERSION.SDK_INT >= 33 && ContextCompat.checkSelfPermission(
                                                            context,
                                                            Manifest.permission.POST_NOTIFICATIONS
                                                        ) != PackageManager.PERMISSION_GRANTED
                                                    ) {
                                                        notificationPermission.launch(Manifest.permission.POST_NOTIFICATIONS)
                                                    }
                                                    ElopementNotifier.show(
                                                        context,
                                                        emergencyChildName
                                                    )
                                                }
                                            }
                                        }
                                    }
                                },
                                onCancel = {
                                    if (!incidentBusy) {
                                        incidentStatus = ""
                                        currentDestination = AppDestination.HOME
                                    }
                                }
                            )

                            AppDestination.ELOPEMENT_MODE -> ElopementActiveContent(
                                incidentId = openIncidentId,
                                childName = emergencyChildName,
                                childId = emergencyChildId,
                                communityAlertIssued = communityAlertIssued,
                                safetyCircleNotified = safetyCircleNotified,
                                onEmergencyProfile = {
                                    emergencyProfileReturn = AppDestination.ELOPEMENT_MODE
                                    currentDestination = AppDestination.EMERGENCY_PROFILE
                                },
                                emergencyProfileAvailable = childProfiles.any { it.childId == emergencyChildId },
                                onSafetyCircle = {
                                    currentDestination = AppDestination.SAFETY_CIRCLE
                                },
                                onNotifySafetyCircle = {
                                    if (safetyCircleNotified) {
                                        previousDestination = AppDestination.ELOPEMENT_MODE
                                        currentDestination = AppDestination.SAFETY_CIRCLE
                                    } else {
                                        val incidentId = openIncidentId

                                        when {
                                            incidentId.isNullOrBlank() -> {
                                                incidentStatus = "No active incident found."
                                            }

                                            !publicAlertCreated -> {
                                                incidentStatus = "Public alert is not ready yet."
                                            }

                                            safetyCircleNotified -> {
                                                incidentStatus =
                                                    "Safety Circle has already been notified."
                                            }

                                            !SmsHelper.hasSmsPermission(context) -> {
                                                smsPermissionLauncher.launch(Manifest.permission.SEND_SMS)
                                                incidentStatus = "SMS permission is required."
                                            }

                                            else -> {
                                                incidentBusy = true
                                                incidentStatus = "Notifying Safety Circle..."

                                                val alertUrl =
                                                    "https://wanderspectra-community.pages.dev/?alertId=$incidentId"

                                                val message = """
                WanderSpectra Emergency Alert:
                $emergencyChildName has been reported missing.

                View the public alert:
                $alertUrl
            """.trimIndent()

                                                SafetyCircleNotificationManager.notifySafetyCircle(
                                                    context = context,
                                                    caregiverId = caregiverUid,
                                                    childId = emergencyChildId,
                                                    message = message,
                                                    onComplete = { result ->
                                                        incidentBusy = false

                                                        if (result.sentCount > 0) {
                                                            safetyCircleNotified = true

                                                            emergencyStore.edit()
                                                                .putBoolean(
                                                                    "safetyCircleNotified",
                                                                    true
                                                                )
                                                                .apply()
                                                        }

                                                        incidentStatus =
                                                            "${result.sentCount} SMS sent, " +
                                                                    "${result.failedCount} failed, " +
                                                                    "${result.skippedCount} skipped."

                                                        android.widget.Toast.makeText(
                                                            context,
                                                            incidentStatus,
                                                            android.widget.Toast.LENGTH_LONG
                                                        ).show()
                                                    },
                                                    onError = { error ->
                                                        incidentBusy = false
                                                        incidentStatus = error

                                                        android.widget.Toast.makeText(
                                                            context,
                                                            error,
                                                            android.widget.Toast.LENGTH_LONG
                                                        ).show()
                                                    }
                                                )
                                            }
                                        }
                                    }
                                },
                                onCommunity = {
                                    if (communityAlertIssued) {
                                        previousDestination = AppDestination.ELOPEMENT_MODE
                                        currentDestination = AppDestination.COMMUNITY
                                    } else {
                                        val incidentId = openIncidentId

                                        if (incidentId.isNullOrBlank()) {
                                            incidentStatus = "No active incident found."
                                        } else {
                                            IncidentRepository().getIncidentsForChild(
                                                childId = emergencyChildId,
                                                onSuccess = { incidents ->
                                                    val activeIncident = incidents.firstOrNull {
                                                        it.incidentId == incidentId &&
                                                                it.status == "open"
                                                    }

                                                    if (activeIncident == null) {
                                                        incidentStatus =
                                                            "Active incident could not be found."
                                                    } else {
                                                        val latitude =
                                                            activeIncident.lastKnownLatitude
                                                        val longitude =
                                                            activeIncident.lastKnownLongitude

                                                        if (
                                                            latitude == null ||
                                                            longitude == null ||
                                                            !latitude.isFinite() ||
                                                            !longitude.isFinite() ||
                                                            latitude !in -90.0..90.0 ||
                                                            longitude !in -180.0..180.0 ||
                                                            (latitude == 0.0 && longitude == 0.0)
                                                        ) {
                                                            incidentStatus =
                                                                "Last-known wearable location unavailable. Community Alert cannot be published."
                                                        } else {
                                                            fun publishCommunityAlert(
                                                                selectedLatitude: Double,
                                                                selectedLongitude: Double,
                                                                selectedTimestamp: Long
                                                            ) {
                                                                coroutineScope.launch {
                                                                    incidentStatus =
                                                                        "Creating Community Alert..."

                                                                    try {
                                                                        communityAlertRepository.createAlert(
                                                                            context = context,
                                                                            alert = CommunityAlert(
                                                                                incidentId = incidentId,
                                                                                caregiverId = caregiverUid,
                                                                                childId = emergencyChildId,
                                                                                childName = emergencyChildName,
                                                                                latitude = selectedLatitude,
                                                                                longitude = selectedLongitude,
                                                                                locationTimestamp = selectedTimestamp,
                                                                                alertRadiusKm = 1.0
                                                                            )
                                                                        )
                                                                        communityAlertIssued = true

                                                                        emergencyStore.edit()
                                                                            .putBoolean("communityAlertIssued", true)
                                                                            .apply()

                                                                        incidentStatus =
                                                                            "Community Alert published successfully."
                                                                    } catch (error: Exception) {
                                                                        android.util.Log.e(
                                                                            "CommunityAlertDebug",
                                                                            "Community Alert creation failed",
                                                                            error
                                                                        )

                                                                        incidentStatus =
                                                                            error.message
                                                                                ?: "Unable to publish Community Alert."
                                                                    }
                                                                }
                                                            }

                                                            wearableRepository.getWearable(
                                                                childId = emergencyChildId,
                                                                onSuccess = { wearable ->
                                                                    val wearableLat =
                                                                        wearable?.latitude
                                                                    val wearableLng =
                                                                        wearable?.longitude
                                                                    val wearableTimestamp =
                                                                        wearable?.locationTimestamp
                                                                            ?: 0L

                                                                    val validWearableLocation =
                                                                        wearableLat != null &&
                                                                                wearableLng != null &&
                                                                                wearableLat.isFinite() &&
                                                                                wearableLng.isFinite() &&
                                                                                wearableLat in -90.0..90.0 &&
                                                                                wearableLng in -180.0..180.0 &&
                                                                                !(wearableLat == 0.0 && wearableLng == 0.0) &&
                                                                                wearableTimestamp > 0L &&
                                                                                wearableTimestamp <= System.currentTimeMillis()

                                                                    if (validWearableLocation) {
                                                                        publishCommunityAlert(
                                                                            wearableLat,
                                                                            wearableLng,
                                                                            wearableTimestamp
                                                                        )
                                                                    } else {
                                                                        publishCommunityAlert(
                                                                            latitude,
                                                                            longitude,
                                                                            0L
                                                                        )
                                                                    }
                                                                },
                                                                onFailure = { error ->
                                                                    android.util.Log.e(
                                                                        "CommunityAlertDebug",
                                                                        "Unable to retrieve wearable data; using incident location",
                                                                        error
                                                                    )

                                                                    publishCommunityAlert(
                                                                        latitude,
                                                                        longitude,
                                                                        0L
                                                                    )
                                                                }
                                                            )
                                                        }
                                                    }
                                                },
                                                onFailure = { error ->
                                                    incidentStatus =
                                                        error.message
                                                            ?: "Unable to retrieve active incident."
                                                }
                                            )
                                        }
                                    }
                                },
                                isBusy = incidentBusy,

                                onChildSafe = { id ->
                                    if (!incidentBusy && id == openIncidentId) {
                                        incidentBusy = true
                                        incidentStatus = "Closing incident..."

                                        IncidentRepository().closeIncident(id) { ok, message ->
                                            incidentStatus = message

                                            if (ok) {
                                                val shouldResolveCommunityAlert = true

                                                if (shouldResolveCommunityAlert) {
                                                    communityAlertResolutionInProgress = true
                                                    pendingCommunityAlertResolutionId = id
                                                    emergencyStore.edit()
                                                        .putString("pendingCommunityAlertResolutionId", id)
                                                        .apply()
                                                }

                                                coroutineScope.launch {
                                                    if (shouldResolveCommunityAlert) {
                                                        try {
                                                            communityAlertRepository.resolveAlert(id)

                                                            pendingCommunityAlertResolutionId = null
                                                            emergencyStore.edit()
                                                                .remove("pendingCommunityAlertResolutionId")
                                                                .apply()

                                                        } catch (error: Exception) {
                                                            android.util.Log.e(
                                                                "CommunityAlert",
                                                                "Unable to resolve Community Alert",
                                                                error
                                                            )
                                                            communityAlertResolutionInProgress = false
                                                            incidentStatus =
                                                                "Child marked safe, but Community Alert resolution failed."
                                                            android.widget.Toast.makeText(
                                                                context,
                                                                "Child marked safe, but the Community Alert could not be resolved. Please check your connection.",
                                                                android.widget.Toast.LENGTH_LONG
                                                            ).show()
                                                        }
                                                    }

                                                    emergencyStore.edit()
                                                        .remove("incidentId")
                                                        .remove("childId")
                                                        .remove("childName")
                                                        .remove("communityAlertIssued")
                                                        .remove("safetyCircleNotified")
                                                        .apply()

                                                    openIncidentId = null
                                                    emergencyChildId = ""
                                                    emergencyChildName = ""
                                                    publicAlertCreated = false
                                                    communityAlertIssued = false
                                                    safetyCircleNotified = false
                                                    incidentBusy = false
                                                    currentDestination = AppDestination.HOME
                                                }
                                            } else {
                                                incidentBusy = false
                                            }
                                        }
                                    }
                                },


                                )
                            }
                    }


                    if (
                        currentDestination != AppDestination.HOME &&
                        currentDestination != AppDestination.ELOPEMENT_MODE &&
                        currentDestination != AppDestination.CHILD_MISSING
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(start = 20.dp, end = 12.dp),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            if (openIncidentId != null) {
                                androidx.compose.material3.TextButton(
                                    onClick = {
                                        currentDestination = AppDestination.ELOPEMENT_MODE
                                    },
                                    contentPadding = PaddingValues(0.dp)
                                ) {
                                    Text(
                                        text = "Active Elopement",
                                        color = SecondaryRed,
                                        fontFamily = Salsa,
                                        fontSize = 18.sp
                                    )
                                }
                            } else {
                                Spacer(modifier = Modifier.weight(1f))
                            }

                            if (currentDestination != AppDestination.HELP_ABOUT || !helpTopicOpen) {
                                androidx.compose.material3.TextButton(
                                    onClick = {
                                        when {
                                            currentDestination == AppDestination.COMMUNITY &&
                                                    communityCanGoBack &&
                                                    communityBackHandler != null -> {
                                                communityBackHandler?.invoke()
                                            }

                                            currentDestination == AppDestination.SAFETY_CIRCLE &&
                                                    safetyCircleCanGoBack &&
                                                    safetyCircleBackHandler != null -> {
                                                safetyCircleBackHandler?.invoke()
                                            }

                                            else -> {
                                                val destination = previousDestination
                                                previousDestination = AppDestination.HOME
                                                currentDestination = destination
                                            }
                                        }
                                    },
                                    modifier = Modifier.defaultMinSize(minWidth = 0.dp),
                                    contentPadding = PaddingValues(0.dp)
                                ) {
                                    Text(
                                        text = "Back",
                                        color = PrimaryBlue,
                                        fontFamily = Salsa,
                                        fontSize = 18.sp
                                    )
                                }
                            }
                        }
                    }

                }
            }

            CaregiverSightingNotifications(
                caregiverId = caregiverUid,
                childId = child?.childId.orEmpty()
            )

            AppBottomNavigation(
                currentDestination = currentDestination,
                onDestinationSelected = { destination ->
                    if (destination != currentDestination) {
                        previousDestination = currentDestination
                        currentDestination = destination
                    }
                    showChildProfileMenu = false
                    showIncidentHistoryMenu = false
                },
                onChildProfileClick = {
                    showChildProfileMenu = !showChildProfileMenu
                    showIncidentHistoryMenu = false
                },
                onIncidentHistoryClick = {
                    showIncidentHistoryMenu = !showIncidentHistoryMenu
                    showChildProfileMenu = false
                }
            )
        }

        if (showChildProfileMenu) {
            Column(
                modifier = Modifier
                    .align(Alignment.BottomStart)
                    .padding(start = 28.dp, bottom = 105.dp)
                    .width(200.dp)
                    .background(
                        color = BackgroundCream,
                        shape = RoundedCornerShape(10.dp)
                    )
                    .border(
                        width = 1.dp,
                        color = PrimaryBlue,
                        shape = RoundedCornerShape(10.dp)
                    )
            ) {
                childProfiles.forEach { profile ->
                    Text(
                        text = profile.preferredName.ifBlank { profile.fullName },
                        color = PrimaryBlue,
                        fontFamily = Salsa,
                        modifier = Modifier
                            .fillMaxWidth()
                            .clickable {
                                child = profile
                                if (currentDestination != AppDestination.CHILD_PROFILE) {
                                    previousDestination = currentDestination
                                    currentDestination = AppDestination.CHILD_PROFILE
                                }
                                showChildProfileMenu = false
                            }
                            .padding(12.dp)
                    )
                }
                SettingsMenuItem("+ Add Child Profile") {
                    showChildProfileMenu = false
                    if (currentDestination != AppDestination.ADD_CHILD_PROFILE) {
                        previousDestination = currentDestination
                        currentDestination = AppDestination.ADD_CHILD_PROFILE
                    }
                }
            }
        }
        if (showIncidentHistoryMenu) {
            Column(
                modifier = Modifier
                    .align(Alignment.BottomStart)
                    .padding(start = 28.dp, bottom = 105.dp)
                    .width(200.dp)
                    .background(
                        color = BackgroundCream,
                        shape = RoundedCornerShape(10.dp)
                    )
                    .border(
                        width = 1.dp,
                        color = PrimaryBlue,
                        shape = RoundedCornerShape(10.dp)
                    )
            ) {
                childProfiles.forEach { profile ->
                    Text(
                        text = profile.preferredName.ifBlank { profile.fullName },
                        color = PrimaryBlue,
                        fontFamily = Salsa,
                        modifier = Modifier
                            .fillMaxWidth()
                            .clickable {
                                child = profile
                                if (currentDestination != AppDestination.HISTORY) {
                                    previousDestination = currentDestination
                                    currentDestination = AppDestination.HISTORY
                                }
                                showIncidentHistoryMenu = false
                            }
                            .padding(12.dp)
                    )
                }
            }
        }

        if (showSettingsMenu) {
            SettingsMenu(
                modifier = Modifier
                    .align(Alignment.TopEnd)
                    .padding(top = 105.dp, end = 28.dp),
                onSignOut = onSignOut,
                onDestinationSelected = { destination ->
                    if (destination != currentDestination) {
                        previousDestination = currentDestination
                        currentDestination = destination
                    }
                    showSettingsMenu = false
                }
            )
        }
    }
}

@Composable
fun AppBottomNavigation(
    currentDestination: AppDestination,
    onDestinationSelected: (AppDestination) -> Unit,
    onChildProfileClick: () -> Unit,
    onIncidentHistoryClick: () -> Unit
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(start = 16.dp, end = 16.dp, bottom = 18.dp)
            .background(color = BackgroundCream, shape = RoundedCornerShape(10.dp))
            .padding(6.dp),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {

        AppNavigationButton(
            icon = Icons.Default.Home,
            contentDescription = "Home",
            isSelected = currentDestination == AppDestination.HOME,
            onClick = {
                onDestinationSelected(AppDestination.HOME)
            }
        )

        AppNavigationButton(
            icon = Icons.Default.Person,
            contentDescription = "Child Profile",
            isSelected = currentDestination == AppDestination.CHILD_PROFILE,
            onClick = onChildProfileClick
        )

        AppNavigationButton(
            icon = Icons.Default.History,
            contentDescription = "History",
            isSelected = currentDestination == AppDestination.HISTORY,
            onClick = onIncidentHistoryClick
        )

        AppNavigationButton(
            icon = Icons.Default.SupervisedUserCircle,
            contentDescription = "Safety Circle",
            isSelected = currentDestination == AppDestination.SAFETY_CIRCLE,
            onClick = {
                onDestinationSelected(AppDestination.SAFETY_CIRCLE)
            }
        )

        AppNavigationButton(
            icon = Icons.Default.Groups,
            contentDescription = "Community",
            isSelected = currentDestination == AppDestination.COMMUNITY,
            onClick = {
                onDestinationSelected(AppDestination.COMMUNITY)
            }
        )
    }
}

@Composable
fun AppNavigationButton(
    icon: ImageVector,
    contentDescription: String,
    isSelected: Boolean,
    onClick: () -> Unit
) {
    Box(
        modifier = Modifier
            .size(70.dp)
            .background(
                color = if (isSelected) ButtonBlue else BackgroundCream,
                shape = RoundedCornerShape(12.dp)
            )
            .clickable { onClick() }
            .padding(6.dp),
        contentAlignment = Alignment.Center
    ) {
        Box(
            modifier = Modifier
                .size(58.dp)
                .background(
                    color = ButtonYellow,
                    shape = RoundedCornerShape(10.dp)
                )
                .border(
                    width = 1.dp,
                    color = PrimaryBlue,
                    shape = RoundedCornerShape(10.dp)
                ),
            contentAlignment = Alignment.Center
        ) {
            Icon(
                imageVector = icon,
                contentDescription = contentDescription,
                tint = PrimaryBlue,
                modifier = Modifier.size(38.dp)
            )
        }
    }
}

@Composable
fun SettingsMenu(
    modifier: Modifier = Modifier,
    onSignOut: () -> Unit,
    onDestinationSelected: (AppDestination) -> Unit
) {
    Column(
        modifier = modifier
            .width(185.dp)
            .background(color = BackgroundCream, shape = RoundedCornerShape(10.dp))
            .border(width = 1.dp, color = PrimaryBlue, shape = RoundedCornerShape(10.dp))
    ) {
        Text(
            text = "Settings",
            color = PrimaryBlue,
            fontFamily = Salsa,
            fontSize = 14.sp,
            modifier = Modifier
                .fillMaxWidth()
                .background(color = ButtonYellow, shape = RoundedCornerShape(topStart = 10.dp, topEnd = 10.dp))
                .padding(horizontal = 18.dp, vertical = 12.dp)
        )
        Box(modifier = Modifier.fillMaxWidth().height(1.dp).background(PrimaryBlue))
        SettingsMenuItem("Caregiver Account") { onDestinationSelected(AppDestination.CAREGIVER_ACCOUNT) }
        SettingsMenuItem("Safe Zone Settings") { onDestinationSelected(AppDestination.SAFE_ZONE_SETTINGS) }
        SettingsMenuItem("Wearable Settings") { onDestinationSelected(AppDestination.WEARABLE_SETTINGS) }
        SettingsMenuItem("Alert & Notifications") { onDestinationSelected(AppDestination.ALERT_NOTIFICATIONS) }
        SettingsMenuItem("Privacy & Permissions") { onDestinationSelected(AppDestination.PRIVACY_PERMISSIONS) }
        SettingsMenuItem("Help & About") { onDestinationSelected(AppDestination.HELP_ABOUT) }
        SettingsMenuItem("Sign Out") {
            FirebaseAuth.getInstance().signOut()
            onSignOut()
        }
    }
}

@Composable
fun SettingsMenuItem(
    text: String,
    onClick: () -> Unit = {}
) {
    Text(
        text = text,
        color = PrimaryBlue,
        fontFamily = Salsa,
        fontSize = 13.sp,
        modifier = Modifier
            .fillMaxWidth()
            .clickable { onClick() }
            .padding(horizontal = 18.dp, vertical = 12.dp)
    )
}


