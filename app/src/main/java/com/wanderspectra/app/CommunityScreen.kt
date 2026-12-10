package com.wanderspectra.app

import android.location.Geocoder
import android.location.Location
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.google.android.gms.maps.model.LatLng
import com.google.android.gms.tasks.CancellationTokenSource
import com.google.firebase.auth.FirebaseAuth
import com.wanderspectra.app.ui.theme.PrimaryBlue
import com.wanderspectra.app.ui.theme.Salsa
import com.wanderspectra.app.ui.theme.TanSongbird
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import kotlinx.coroutines.tasks.await
import kotlinx.coroutines.withContext
import org.json.JSONObject
import java.net.HttpURLConnection
import java.net.URL
import java.util.Locale
import java.util.concurrent.TimeUnit

@Composable
fun CommunityContent(
    onBackHandlerChanged: (() -> Unit) -> Unit,
    onBackAvailabilityChanged: (Boolean) -> Unit
) {
    val repository = remember { CommunityAlertRepository() }
    var alerts by remember { mutableStateOf<List<CommunityAlert>>(emptyList()) }
    var isLoading by remember { mutableStateOf(true) }
    var errorMessage by remember { mutableStateOf<String?>(null) }
    var selectedAlert by remember { mutableStateOf<CommunityAlert?>(null) }
    var showingSightingForm by remember { mutableStateOf(false) }
    var showingEmergencyProfile by remember { mutableStateOf(false) }
    var sightingBackHandler by remember { mutableStateOf<(() -> Unit)?>(null) }
    var emergencyProfile by remember { mutableStateOf<ChildProfile?>(null) }
    var profileLoading by remember { mutableStateOf(false) }
    var profileError by remember { mutableStateOf<String?>(null) }
    val distanceOptions = listOf(
        "All Community Alerts",
        "Within 100 miles",
        "Within 50 miles",
        "Within 25 miles",
        "Within 10 miles",
        "Within 5 miles"
    )

    var selectedDistanceFilter by remember {
        mutableStateOf(distanceOptions.first())
    }

    var distanceDropdownExpanded by remember {
        mutableStateOf(false)
    }
    val context = LocalContext.current

    val locationManager = remember(context) {
        CommunityAlertLocationManager(context)
    }

    var userLocation by remember {
        mutableStateOf<LatLng?>(null)
    }

    var locationError by remember {
        mutableStateOf<String?>(null)
    }

    var isLocationLoading by remember {
        mutableStateOf(false)
    }

    DisposableEffect(locationManager) {
        val cancellationSource = CancellationTokenSource()

        isLocationLoading = false
        locationError = null
        userLocation = null

        isLocationLoading = true

            locationManager.getCurrentLocation(
                requireOptIn = false,
                cancellationToken = cancellationSource.token,
                onSuccess = { latitude, longitude ->
                    if (!cancellationSource.token.isCancellationRequested) {
                        userLocation = LatLng(latitude, longitude)
                        isLocationLoading = false
                    }
                },
                onFailure = { error ->
                    if (!cancellationSource.token.isCancellationRequested) {
                        locationError = error
                        isLocationLoading = false
                    }
                }
            )

        onDispose {
            cancellationSource.cancel()
        }
    }
    SideEffect {
        onBackAvailabilityChanged(selectedAlert != null)

        onBackHandlerChanged {
            when {
                showingEmergencyProfile -> showingEmergencyProfile = false
                showingSightingForm -> showingSightingForm = false
                sightingBackHandler != null -> sightingBackHandler?.invoke()
                selectedAlert != null -> selectedAlert = null
            }
        }
    }

    LaunchedEffect(Unit) {
        while (isActive) {
            try {
                alerts = repository.getAlerts().sortedWith(
                    compareByDescending<CommunityAlert> { it.status == "ACTIVE" }
                        .thenByDescending { it.createdAt?.seconds ?: 0L }
                )
                errorMessage = null
            } catch (e: Exception) {
                errorMessage = e.message ?: "Unable to load alerts"
            } finally {
                isLoading = false
            }

            delay(30_000L)
        }
    }
    val maximumDistanceMiles = when (selectedDistanceFilter) {
        "Within 100 miles" -> 100.0
        "Within 50 miles" -> 50.0
        "Within 25 miles" -> 25.0
        "Within 10 miles" -> 10.0
        "Within 5 miles" -> 5.0
        else -> null
    }

    val filteredAlerts = remember(
        alerts,
        userLocation,
        maximumDistanceMiles
    ) {
        val location = userLocation

        val alertsWithDistance = alerts.map { alert ->
            alert.copy(
                distanceMiles = location?.let {
                    calculateAlertDistanceMiles(it, alert)
                }
            )
        }

        if (maximumDistanceMiles == null) {
            alertsWithDistance
        } else {
            alertsWithDistance.filter { alert ->
                alert.distanceMiles?.let {
                    it <= maximumDistanceMiles
                } ?: false
            }
        }
    }
    if (selectedAlert != null) {
        val alert = selectedAlert!!
        if (showingEmergencyProfile) {

            LaunchedEffect(alert.id, showingEmergencyProfile) {
                profileLoading = true
                profileError = null
                emergencyProfile = null

                try {
                    val user = FirebaseAuth.getInstance().currentUser
                        ?: throw Exception("User is not authenticated")

                    val idToken = user.getIdToken(false).await().token
                        ?: throw Exception("Unable to retrieve Firebase token")

                    val connection = (
                            URL("https://wanderspectra-alerts.destin-champlin.workers.dev/get-emergency-profile")
                                .openConnection() as HttpURLConnection
                            )

                    try {
                        connection.requestMethod = "POST"
                        connection.setRequestProperty("Authorization", "Bearer $idToken")
                        connection.setRequestProperty("Content-Type", "application/json")
                        connection.connectTimeout = 15000
                        connection.readTimeout = 15000
                        connection.doOutput = true

                        val requestBody = JSONObject()
                            .put("alertId", alert.id)
                            .toString()

                        withContext(Dispatchers.IO) {
                            connection.outputStream.use {
                                it.write(requestBody.toByteArray(Charsets.UTF_8))
                            }

                            val responseCode = connection.responseCode

                            if (responseCode != HttpURLConnection.HTTP_OK) {
                                throw Exception("Emergency Profile request failed: $responseCode")
                            }

                            val response = connection.inputStream.bufferedReader().use {
                                it.readText()
                            }

                            val profileJson = JSONObject(response).getJSONObject("profile")

                            emergencyProfile = ChildProfile(
                                fullName = profileJson.optString("fullName"),
                                preferredName = profileJson.optString("preferredName"),
                                birthdate = profileJson.optString("birthdate"),
                                photoUrl = profileJson.optString("photoUrl"),
                                height = profileJson.optString("height"),
                                weight = profileJson.optString("weight"),
                                hairColor = profileJson.optString("hairColor"),
                                eyeColor = profileJson.optString("eyeColor"),
                                communicationStyle = profileJson.optString("communicationStyle"),
                                helpfulCommunicationInfo = profileJson.optString("helpfulCommunicationInfo"),
                                sensorySensitivities = profileJson.optString("sensorySensitivities"),
                                elopementTriggers = profileJson.optString("elopementTriggers"),
                                calmingStrategies = profileJson.optString("calmingStrategies"),
                                safetyConcerns = profileJson.optString("safetyConcerns"),
                                allergies = profileJson.optString("allergies"),
                                medicalConsiderations = profileJson.optString("medicalConsiderations"),
                                criticalInformation = profileJson.optString("criticalInformation")
                            )
                        }
                    } finally {
                        connection.disconnect()
                    }
                } catch (e: Exception) {
                    profileError = e.message ?: "Unable to load Emergency Profile"
                } finally {
                    profileLoading = false
                }
            }

            when {
                profileLoading -> {
                    Box(
                        modifier = Modifier.fillMaxSize(),
                        contentAlignment = Alignment.Center
                    ) {
                        CircularProgressIndicator(color = PrimaryBlue)
                    }
                }

                profileError != null -> {
                    Column(
                        modifier = Modifier.padding(16.dp)
                    ) {
                        Text(
                            text = "Unable to load Emergency Profile: $profileError",
                            color = PrimaryBlue
                        )

                        TextButton(
                            onClick = {
                                showingEmergencyProfile = false
                            }
                        ) {
                            Text("Back")
                        }
                    }
                }

                else -> {
                    EmergencyProfileContent(
                        profile = emergencyProfile,
                        onBack = {
                            showingEmergencyProfile = false
                        }
                    )
                }
            }

        } else if (showingSightingForm) {
            SightingReportScreen(
                alert = alert,
                onCancel = {
                    showingSightingForm = false
                },
                onSubmitted = {
                    showingSightingForm = false
                    selectedAlert = null

                }
            )
        } else {
            CommunityAlertDetailScreen(
                alert = alert,
                onBack = {
                    selectedAlert = null
                },
                onReportSighting = {
                    showingSightingForm = true
                },
                onViewChildProfile = {
                    showingEmergencyProfile = true
                },
                onSightingBackHandlerChanged = { handler ->
                    sightingBackHandler = handler
                }
            )
        }

        return
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .padding(16.dp),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Text(
            text = "Community",
            color = Color(0xFFC34A5B),
            fontFamily = TanSongbird,
            fontSize = 22.sp
        )

        Spacer(modifier = Modifier.height(20.dp))
        Box(
            modifier = Modifier.fillMaxWidth()
        ) {
            OutlinedButton(
                onClick = { distanceDropdownExpanded = true },
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(6.dp),
                border = BorderStroke(1.dp, PrimaryBlue),
                colors = ButtonDefaults.outlinedButtonColors(
                    contentColor = PrimaryBlue,
                    containerColor = Color(0xFFF4F1E8)
                )
            ) {
                Text(
                    text = selectedDistanceFilter,
                    fontFamily = Salsa,
                    fontSize = 18.sp,
                    modifier = Modifier.weight(1f)
                )

                Text(
                    text = "▼",
                    fontSize = 14.sp
                )
            }

            DropdownMenu(
                expanded = distanceDropdownExpanded,
                onDismissRequest = {
                    distanceDropdownExpanded = false
                },
                modifier = Modifier.fillMaxWidth(0.85f)
            ) {
                distanceOptions.forEach { option ->
                    DropdownMenuItem(
                        text = {
                            Text(
                                text = option,
                                fontFamily = Salsa,
                                fontSize = 18.sp,
                                color = PrimaryBlue
                            )
                        },
                        onClick = {
                            selectedDistanceFilter = option
                            distanceDropdownExpanded = false
                        }
                    )
                }
            }
        }

        Spacer(modifier = Modifier.height(16.dp))
        when {
            isLoading -> {
                CircularProgressIndicator(color = PrimaryBlue)
            }

            errorMessage != null -> {
                Text(
                    text = "Unable to load community alerts:\n$errorMessage",
                    color = PrimaryBlue
                )
            }

            maximumDistanceMiles != null && isLocationLoading -> {
                CircularProgressIndicator(color = PrimaryBlue)
            }

            maximumDistanceMiles != null && locationError != null -> {
                Text(
                    text = locationError.orEmpty(),
                    color = PrimaryBlue,
                    fontFamily = Salsa,
                    fontSize = 18.sp
                )
            }

            filteredAlerts.isEmpty() -> {
                Box(
                    modifier = Modifier.fillMaxSize(),
                    contentAlignment = Alignment.Center
                ) {
                    Text(
                        text = if (maximumDistanceMiles == null) {
                            "No Community Alerts"
                        } else {
                            "No Community Alerts Within ${maximumDistanceMiles.toInt()} Miles"
                        },
                        color = PrimaryBlue,
                        fontFamily = Salsa,
                        fontSize = 24.sp,
                        textAlign = androidx.compose.ui.text.style.TextAlign.Center
                    )
                }
            }

            else -> {
                LazyColumn(
                    verticalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    items(filteredAlerts, key = { it.id }) { alert ->
                        CommunityAlertCard(
                            alert = alert,
                            onClick = {
                                selectedAlert = alert
                            }
                        )
                    }
                }
            }
        }
    }
}

@Composable
fun CommunityAlertCard(
    alert: CommunityAlert,
    onClick: () -> Unit = {}
) {
    val isActive = alert.status == "ACTIVE"
    val context = LocalContext.current


    val publicLocation = if (
        alert.latitude != null &&
        alert.longitude != null &&
        alert.latitude in -90.0..90.0 &&
        alert.longitude in -180.0..180.0
    ) {
        LatLng(alert.latitude, alert.longitude)
    } else {
        null
    }


    var publicLocationAddress by remember(publicLocation) {
        mutableStateOf("Loading location...")
    }

    LaunchedEffect(publicLocation) {
        val location = publicLocation

        if (location == null) {
            publicLocationAddress = "Location unavailable"
            return@LaunchedEffect
        }

        publicLocationAddress = "Loading location..."

        publicLocationAddress = withContext(Dispatchers.IO) {
            try {
                @Suppress("DEPRECATION")
                Geocoder(context, Locale.getDefault())
                    .getFromLocation(
                        location.latitude,
                        location.longitude,
                        1
                    )
                    ?.firstOrNull()
                    ?.getAddressLine(0)
                    ?: "Location unavailable"
            } catch (e: Exception) {
                "Location unavailable"
            }
        }
    }

    val alertColor = if (isActive) {
        Color(0xFFC34A5B)
    } else {
        Color(0xFF80D8B5)
    }

    val elapsedTime = alert.createdAt?.let { timestamp ->
        val elapsedMillis = (
                System.currentTimeMillis() - timestamp.toDate().time
                ).coerceAtLeast(0L)

        val minutes = TimeUnit.MILLISECONDS.toMinutes(elapsedMillis)
        val hours = TimeUnit.MILLISECONDS.toHours(elapsedMillis)

        when {
            minutes < 1 -> "Just now"
            minutes < 60 -> "$minutes minutes ago"
            hours < 24 -> "$hours hours ago"
            else -> "${TimeUnit.MILLISECONDS.toDays(elapsedMillis)} days ago"
        }
    }

    Card(
        modifier = Modifier
            .fillMaxWidth()
            .clickable { onClick() },
        shape = RoundedCornerShape(6.dp),
        colors = CardDefaults.cardColors(
            containerColor = Color(0xFFF4F1E8)
        ),
        border = BorderStroke(1.dp, PrimaryBlue)
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(12.dp),
            verticalAlignment = Alignment.Top
        ) {
            Text(
                text = "●",
                color = alertColor,
                fontSize = 18.sp
            )

            Spacer(modifier = Modifier.width(8.dp))

            Column(
                modifier = Modifier.weight(1f)
            ) {
                Text(
                    text = if (isActive) {
                        "ACTIVE ALERT"
                    } else {
                        "FOUND SAFE"
                    },
                    color = alertColor,
                    fontFamily = Salsa,
                    fontSize = 18.sp
                )

                Spacer(modifier = Modifier.height(4.dp))

                val distanceMiles = alert.distanceMiles

                Text(
                    text = if (distanceMiles != null) {
                        String.format(
                            Locale.US,
                            "%.1f Miles Away",
                            distanceMiles
                        )
                    } else {
                        "Distance Unavailable"
                    },
                    color = PrimaryBlue,
                    fontFamily = Salsa,
                    fontSize = 16.sp
                )

                Text(
                    text = if (isActive) {
                        "Child last seen near"
                    } else {
                        "Child was found safe"
                    },
                    color = PrimaryBlue,
                    fontFamily = Salsa,
                    fontSize = 16.sp
                )

                if (isActive) {
                    Text(
                        text = publicLocationAddress,
                        color = PrimaryBlue,
                        fontFamily = Salsa,
                        fontSize = 16.sp
                    )
                }

                Spacer(modifier = Modifier.height(8.dp))

                if (elapsedTime != null) {
                    Text(
                        text = elapsedTime,
                        color = Color(0xFFC34A5B),
                        fontFamily = Salsa,
                        fontSize = 14.sp
                    )
                }

                Spacer(modifier = Modifier.height(4.dp))

                Text(
                    text = "VIEW ALERT",
                    color = Color(0xFFC34A5B),
                    fontFamily = Salsa,
                    fontSize = 16.sp,
                    modifier = Modifier.align(Alignment.End)
                )
            }
        }
    }
}

private fun calculateAlertDistanceMiles(
    userLocation: LatLng,
    alert: CommunityAlert
): Double? {
    val latitude = if (alert.status == "RESOLVED") {
        alert.approximateLatitude
    } else {
        alert.latitude
    } ?: return null

    val longitude = if (alert.status == "RESOLVED") {
        alert.approximateLongitude
    } else {
        alert.longitude
    } ?: return null

    if (latitude !in -90.0..90.0 ||
        longitude !in -180.0..180.0
    ) {
        return null
    }

    val results = FloatArray(1)

    Location.distanceBetween(
        userLocation.latitude,
        userLocation.longitude,
        latitude,
        longitude,
        results
    )

    return results[0].toDouble() / 1609.344
}
