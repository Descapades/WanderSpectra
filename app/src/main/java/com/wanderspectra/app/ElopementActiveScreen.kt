package com.wanderspectra.app

import android.content.ActivityNotFoundException
import android.content.Intent
import android.net.Uri
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.wanderspectra.app.ui.theme.ButtonBlue
import com.wanderspectra.app.ui.theme.ButtonRed
import com.wanderspectra.app.ui.theme.CardCream
import com.wanderspectra.app.ui.theme.EmergencyRed
import com.wanderspectra.app.ui.theme.PrimaryBlue
import com.wanderspectra.app.ui.theme.SafeMint
import com.wanderspectra.app.ui.theme.Salsa
import com.wanderspectra.app.ui.theme.SecondaryBlue
import com.wanderspectra.app.ui.theme.SecondaryRed
import com.wanderspectra.app.ui.theme.TanSongbird


@Composable
fun ElopementActiveContent(
    incidentId: String?,
    childName: String = "",
    onChildSafe: (String) -> Unit,
    isBusy: Boolean = false,
    childId: String = "",
    onEmergencyProfile: (() -> Unit)? = null,
    emergencyProfileAvailable: Boolean = false,
    onSafetyCircle: (() -> Unit)? = null,
    onNotifySafetyCircle: (() -> Unit)? = null,
    onCommunity: (() -> Unit)? = null,
    safetyCircleNotified: Boolean = false,
    communityAlertIssued: Boolean = false,
    communityAlertStatus: String = ""
) {
    var isWatchConnected by remember(childId) { mutableStateOf(false) }
    var watchBatteryLevel by remember(childId) { mutableIntStateOf(-1) }
    var watchLastSync by remember(childId) { mutableLongStateOf(0L) }
    val context = LocalContext.current
    val wearableRepository = remember {
        WearableRepository(context.applicationContext)
    }
    var wearableLocation by remember(childId) { mutableStateOf<com.google.android.gms.maps.model.LatLng?>(null) }
    var locationTimestamp by remember(childId) { mutableLongStateOf(0L) }

    LaunchedEffect(childId) {
        if (childId.isNotBlank()) {
            while (true) {
                wearableRepository.getWearable(
                    childId = childId,

                    onSuccess = { wearable ->
                        isWatchConnected = wearable?.connected == true
                        watchBatteryLevel = wearable?.batteryLevel ?: -1
                        watchLastSync = wearable?.lastSync ?: 0L

                        wearableLocation = if (
                            wearable?.latitude != null &&
                            wearable.longitude != null
                        ) {
                            com.google.android.gms.maps.model.LatLng(
                                wearable.latitude,
                                wearable.longitude
                            )
                        } else {
                            null
                        }

                        locationTimestamp = wearable?.locationTimestamp
                            ?.takeIf { it > 0L }
                            ?: wearable?.lastSync
                                    ?: 0L
                    },

                    onFailure = { exception ->
                        android.util.Log.e(
                            "ElopementActive",
                            "Failed to retrieve wearable for child",
                            exception
                        )
                    }
                )
                kotlinx.coroutines.delay(5_000L)
            }
        }
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .padding(horizontal = 16.dp, vertical = 12.dp)
            .verticalScroll(rememberScrollState())
            .background(
                color = CardCream,
                shape = RoundedCornerShape(12.dp)
            )
            .border(
                width = 1.dp,
                color = PrimaryBlue,
                shape = RoundedCornerShape(12.dp)
            )
            .padding(20.dp)
    ) {
        Text(
            text = "ELOPEMENT\nMODE ACTIVE",
            color = EmergencyRed,
            fontFamily = TanSongbird,
            fontSize = 20.sp,
            lineHeight = 40.sp,
            textAlign = TextAlign.Center,
            modifier = Modifier.fillMaxWidth()
        )

        Text(
            text = "$childName is missing!",
            color = SecondaryRed,
            fontFamily = Salsa,
            fontSize = 30.sp,
            textAlign = TextAlign.Center,
            modifier = Modifier.fillMaxWidth()
        )

        Text(
            text = if (isWatchConnected) "● WATCH CONNECTED" else "● WATCH NOT CONNECTED",
            color = if (isWatchConnected) Color(0xFF86DDB2) else SecondaryRed,
            fontFamily = Salsa,
            fontSize = 20.sp,
            textAlign = TextAlign.Center
        )

        Text(
            text = if (watchBatteryLevel >= 0) {
                "Battery $watchBatteryLevel%"
            } else {
                "Battery Unknown"
            },
            color = PrimaryBlue,
            fontFamily = Salsa,
            fontSize = 18.sp,
            textAlign = TextAlign.Center
        )

        Text(
            text = buildAnnotatedString {
                withStyle(SpanStyle(color = EmergencyRed)) {
                    append("Last Synced: ")
                }
                withStyle(SpanStyle(color = PrimaryBlue)) {
                    append(
                        if (watchLastSync > 0L) {
                            java.text.SimpleDateFormat(
                                "MMM d, h:mm a",
                                java.util.Locale.getDefault()
                            ).format(java.util.Date(watchLastSync))
                        } else {
                            "Unknown"
                        }
                    )
                }
            },
            fontFamily = Salsa,
            fontSize = 16.sp,
            textAlign = TextAlign.Center
        )

        onSafetyCircle?.let { action ->

            Spacer(modifier = Modifier.height(16.dp))

            Text(
                text = "Notify Safety Circle",
                color = SecondaryBlue,
                fontFamily = Salsa,
                fontSize = 24.sp,
                modifier = Modifier.fillMaxWidth()
            )

            Text(
                text = if (safetyCircleNotified) {
                    buildAnnotatedString {
                        withStyle(SpanStyle(color = PrimaryBlue)) {
                            append("Safety Circle Notified   ")
                        }
                        withStyle(SpanStyle(color = SafeMint)) {
                            append("✓ ")
                        }
                    }
                } else {
                    AnnotatedString(
                        "Sends the active elopement alert and child profile " +
                                "to trusted Safety Circle members."
                    )
                },
                color = PrimaryBlue,
                fontFamily = Salsa,
                fontSize = 18.sp,
                lineHeight = 24.sp,
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 12.dp)
            )

            Spacer(modifier = Modifier.height(8.dp))

            Button(
                onClick = { onNotifySafetyCircle?.invoke() },
                modifier = Modifier
                    .fillMaxWidth(0.85f)
                    .align(Alignment.CenterHorizontally)
                    .height(48.dp)
                    .border(
                        width = 1.dp,
                        color = SecondaryBlue,
                        shape = RoundedCornerShape(10.dp)
                    ),
                shape = RoundedCornerShape(10.dp),
                colors = ButtonDefaults.buttonColors(
                    containerColor = ButtonBlue,
                    contentColor = PrimaryBlue
                )
            ) {
                Text(
                    text = if (safetyCircleNotified) {
                        "View Safety Circle"
                    } else {
                        "Notify Safety Circle"
                    },
                    fontFamily = Salsa,
                    fontSize = 18.sp,
                    color = SecondaryBlue
                )
            }
        }
        onCommunity?.let { action ->

            Spacer(modifier = Modifier.height(16.dp))

            Text(
                text = "Issue Community Alert",
                color = SecondaryBlue,
                fontFamily = Salsa,
                fontSize = 24.sp,
                modifier = Modifier.fillMaxWidth()
            )


            Text(
                text = if (communityAlertIssued) {
                    buildAnnotatedString {
                        if (communityAlertStatus == "Community Alert Issued ✓") {
                            withStyle(SpanStyle(color = PrimaryBlue)) {
                                append("Community Alert Issued   ")
                            }
                            withStyle(SpanStyle(color = SafeMint)) {
                                append("✓")
                            }
                        } else {
                            withStyle(SpanStyle(color = PrimaryBlue)) {
                                append(
                                    communityAlertStatus.ifBlank {
                                        "Community Alert publication recorded. Notification delivery unconfirmed."
                                    }
                                )
                            }
                        }
                    }
                } else {
                    AnnotatedString(
                        communityAlertStatus.ifBlank {
                            "Share $childName's missing-child information " +
                                    "with nearby participating WanderSpectra users."
                        }
                    )
                },
                color = PrimaryBlue,
                fontFamily = Salsa,
                fontSize = 18.sp,
                lineHeight = 24.sp,
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 12.dp)
            )

            Spacer(modifier = Modifier.height(8.dp))

            Button(
                onClick = action,
                modifier = Modifier
                    .fillMaxWidth(0.85f)
                    .align(Alignment.CenterHorizontally)
                    .height(48.dp)
                    .border(
                        width = 1.dp,
                        color = SecondaryBlue,
                        shape = RoundedCornerShape(10.dp)
                    ),
                shape = RoundedCornerShape(10.dp),
                colors = ButtonDefaults.buttonColors(
                    containerColor = ButtonBlue,
                    contentColor = SecondaryBlue
                )
            ) {
                Text(
                    text = if (communityAlertIssued) {
                        "View Community Alert"
                    } else {
                        "Issue Community Alert"
                    },
                    fontFamily = Salsa,
                    fontSize = 16.sp
                )
            }
        }

        val context = LocalContext.current
        var dialerError by remember { mutableStateOf<String?>(null) }

        Spacer(modifier = Modifier.height(24.dp))

        Text(
            text = "Call Emergency Services",
            color = SecondaryRed,
            fontFamily = Salsa,
            fontSize = 22.sp,
            modifier = Modifier.fillMaxWidth()
        )

        Text(
            text = "Provides access to emergency services and 911 calling through your phone dialer.",
            color = EmergencyRed,
            fontFamily = Salsa,
            fontSize = 18.sp,
            lineHeight = 24.sp,
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 12.dp)
        )

        Spacer(modifier = Modifier.height(8.dp))

        Button(
            onClick = {
                dialerError = null

                try {
                    context.startActivity(
                        Intent(
                            Intent.ACTION_DIAL,
                            Uri.fromParts("tel", "911", null)
                        )
                    )
                } catch (_: ActivityNotFoundException) {
                    dialerError =
                        "No calling app is available. Use another phone to contact emergency services."
                } catch (_: SecurityException) {
                    dialerError =
                        "Unable to open the calling app. Open your phone app to contact emergency services."
                }
            },
            modifier = Modifier
                .fillMaxWidth(0.85f)
                .align(Alignment.CenterHorizontally)
                .height(48.dp)
                .border(
                    width = 1.dp,
                    color = SecondaryRed,
                    shape = RoundedCornerShape(10.dp)
                ),
            shape = RoundedCornerShape(10.dp),
            colors = ButtonDefaults.buttonColors(
                containerColor = ButtonRed,
                contentColor = SecondaryRed
            )
        ) {
            Text(
                text = "Call for Help",
                fontFamily = Salsa,
                fontSize = 18.sp
            )
        }

        dialerError?.let { message ->
            Spacer(modifier = Modifier.height(8.dp))

            Text(
                text = message,
                color = MaterialTheme.colorScheme.error,
                fontFamily = Salsa
            )
        }

        Spacer(modifier = Modifier.height(32.dp))

        Text(
            text = "Child is Safe",
            color = Color(0xFF168452),
            fontFamily = Salsa,
            fontSize = 24.sp,
            modifier = Modifier.fillMaxWidth()
        )

        Text(
            text = "Ends Elopement Mode and completes the incident record.",
            color = Color(0xFF29AE6A),
            fontFamily = Salsa,
            fontSize = 18.sp,
            lineHeight = 24.sp,
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 12.dp)
        )

        Spacer(modifier = Modifier.height(8.dp))

        Button(
            onClick = {
                incidentId?.let { id ->
                    onChildSafe(id)
                }
            },
            enabled = incidentId != null && !isBusy,
            modifier = Modifier
                .fillMaxWidth(0.85f)
                .align(Alignment.CenterHorizontally)
                .height(48.dp)
                .border(
                    width = 1.dp,
                    color = Color(0xFF168452),
                    shape = RoundedCornerShape(10.dp)
                ),
            shape = RoundedCornerShape(10.dp),
            colors = ButtonDefaults.buttonColors(
                containerColor = Color(0xFFBFE4C8),
                contentColor = Color(0xFF168452)
            )
        ) {
            Text(
                text = if (isBusy) "Saving..." else "Child is Safe",
                fontFamily = Salsa,
                fontSize = 18.sp
            )
        }
    }
}
