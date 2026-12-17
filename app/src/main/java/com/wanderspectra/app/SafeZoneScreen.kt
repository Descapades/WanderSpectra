package com.wanderspectra.app

import android.location.Geocoder
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.google.firebase.auth.FirebaseAuth
import com.wanderspectra.app.WearConnectionManager.publishSafeZoneDeletion
import com.wanderspectra.app.ui.theme.ButtonBlue
import com.wanderspectra.app.ui.theme.ButtonRed
import com.wanderspectra.app.ui.theme.CardCream
import com.wanderspectra.app.ui.theme.EmergencyRed
import com.wanderspectra.app.ui.theme.PrimaryBlue
import com.wanderspectra.app.ui.theme.Salsa
import com.wanderspectra.app.ui.theme.SecondaryBlue
import com.wanderspectra.app.ui.theme.SecondaryRed
import com.wanderspectra.app.ui.theme.TanSongbird
import com.wanderspectra.app.ui.theme.White
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.util.Calendar
import java.util.Locale
import androidx.compose.ui.text.style.TextAlign


@Composable
fun SafeZoneScreen(
    onAddClick: () -> Unit,
    onEditClick: (String) -> Unit
) {
    var safeZones by remember { mutableStateOf<List<SafeZone>>(emptyList()) }
    var childProfiles by remember { mutableStateOf<List<ChildProfile>>(emptyList()) }
    var childMonitoring by remember { mutableStateOf<Map<String, ChildSafeZoneMonitoring>>(emptyMap()) }
    var loading by remember { mutableStateOf(true) }
    var updatingMonitoring by remember { mutableStateOf(false) }
    var monitoringStatuses by remember { mutableStateOf<Map<String, String>>(emptyMap()) }
    val context = LocalContext.current
    val safeZoneRepository = remember { SafeZoneRepository() }
    val monitoringRepository = remember { ChildSafeZoneMonitoringRepository() }
    var safeZoneAddresses by remember { mutableStateOf<Map<String, String>>(emptyMap()) }
    var zoneToDelete by remember { mutableStateOf<SafeZone?>(null) }
    var deletingSafeZone by remember { mutableStateOf(false) }
    val buttonShape = RoundedCornerShape(8.dp)
    val blueButtonColors = ButtonDefaults.buttonColors(
        containerColor = ButtonBlue,
        contentColor = SecondaryBlue
    )
    val blueButtonBorder = BorderStroke(1.dp, PrimaryBlue)

    LaunchedEffect(Unit) {
        safeZoneRepository.getAll { zones ->
            safeZones = zones
            loading = false
        }
    }

    LaunchedEffect(Unit) {
        ChildProfileRepository().getChildProfiles(
            onSuccess = { children ->
                childProfiles = children
            },
            onFailure = {
                childProfiles = emptyList()
            }
        )
    }

    LaunchedEffect(childProfiles) {
        childMonitoring = emptyMap()

        childProfiles.forEach { child ->
            monitoringRepository.get(child.childId) { settings ->
                if (settings != null) {
                    childMonitoring = childMonitoring + (
                            child.childId to settings
                            )
                }
            }
        }
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(
                start = 4.dp,
                top = 12.dp,
                end = 4.dp,
                bottom = 4.dp
            ),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
        ) {
            if (loading) {
                CircularProgressIndicator(
                    modifier = Modifier.padding(32.dp),
                    color = PrimaryBlue
                )
            } else if (safeZones.isEmpty()) {
                Text(
                    text = "Safe Zones",
                    color = EmergencyRed,
                    fontFamily = TanSongbird,
                    fontSize = 22.sp,
                    modifier = Modifier.fillMaxWidth(),
                    textAlign = TextAlign.Center
                )

                Spacer(Modifier.height(24.dp))

                Surface(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 12.dp),
                    shape = RoundedCornerShape(12.dp),
                    color = CardCream,
                    border = BorderStroke(1.dp, PrimaryBlue)
                ) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(16.dp),
                        horizontalAlignment = Alignment.CenterHorizontally
                    ) {
                        Text(
                            text = "No Safe Zone Created",
                            color = SecondaryBlue,
                            fontFamily = Salsa,
                            fontSize = 20.sp,
                            textAlign = TextAlign.Center
                        )

                        Spacer(Modifier.height(12.dp))

                        Text(
                            text = "Add a Safe Zone to begin monitoring.",
                            color = PrimaryBlue,
                            fontFamily = Salsa,
                            fontSize = 16.sp,
                            textAlign = TextAlign.Center
                        )

                        Spacer(Modifier.height(20.dp))

                        Button(
                            onClick = onAddClick,
                            modifier = Modifier
                                .fillMaxWidth(0.85f)
                                .height(48.dp),
                            shape = buttonShape,
                            colors = blueButtonColors,
                            border = blueButtonBorder
                        ) {
                            Text(
                                text = "Add Safe Zone",
                                fontFamily = Salsa,
                                fontSize = 16.sp
                            )
                        }
                    }
                }

                Spacer(Modifier.height(4.dp))

            } else {
                safeZones.forEach { zone ->
                    LaunchedEffect(zone.id, zone.lat, zone.lng) {
                        safeZoneAddresses = safeZoneAddresses + (
                                zone.id to "Loading address..."
                                )

                        val geocoder = Geocoder(context, Locale.getDefault())

                        try {
                            @Suppress("DEPRECATION")
                            val address = withContext(Dispatchers.IO) {
                                geocoder.getFromLocation(zone.lat, zone.lng, 1)
                                    ?.firstOrNull()
                                    ?.getAddressLine(0)
                            }

                            safeZoneAddresses = safeZoneAddresses + (
                                    zone.id to (address ?: "Address unavailable")
                                    )
                        } catch (_: Exception) {
                            safeZoneAddresses = safeZoneAddresses + (
                                    zone.id to "Address unavailable"
                                    )
                        }
                    }
                    Surface(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 12.dp),
                        shape = RoundedCornerShape(16.dp),
                        color = CardCream,
                        border = BorderStroke(1.dp, PrimaryBlue)
                    ) {
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(16.dp)
                        ) {

                            Column(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(start = 16.dp)
                            ) {
                                Text(
                                    text = zone.name,
                                    color = PrimaryBlue,
                                    fontFamily = TanSongbird,
                                    fontSize = 16.sp,
                                    modifier = Modifier.offset(x = (-16).dp)
                                )
                                Column(
                                    modifier = Modifier.padding(top = 8.dp),
                                    verticalArrangement = Arrangement.spacedBy(8.dp)
                                ) {
                                    childProfiles
                                        .filter { child ->
                                            zone.childMonitoring[child.childId] == true
                                        }
                                        .forEach { child ->
                                            val settings = childMonitoring[child.childId]

                                            val isEnabled =
                                                settings?.monitoringEnabled == true &&
                                                        settings.activeSafeZoneId == zone.id

                                            val childName = child.preferredName.ifBlank {
                                                child.fullName
                                            }

                                            Row(
                                                modifier = Modifier.fillMaxWidth(),
                                                verticalAlignment = Alignment.CenterVertically,
                                                horizontalArrangement = Arrangement.SpaceBetween
                                            ) {
                                                Text(
                                                    text = childName,
                                                    color = PrimaryBlue,
                                                    fontFamily = Salsa,
                                                    fontSize = 16.sp
                                                )

                                                Row(
                                                    verticalAlignment = Alignment.CenterVertically
                                                ) {
                                                    Switch(
                                                        checked = isEnabled,
                                                        enabled = !updatingMonitoring &&
                                                                (isEnabled || zone.scheduleAlwaysOn || zone.scheduleDays.isNotEmpty()),
                                                        onCheckedChange = { enabled ->
                                                            updatingMonitoring = true

                                                            monitoringStatuses =
                                                                monitoringStatuses + (
                                                                        zone.id to "Updating $childName..."
                                                                        )

                                                            monitoringRepository
                                                                .setMonitoring(
                                                                    childId = child.childId,
                                                                    safeZoneId = zone.id,
                                                                    enabled = enabled
                                                                ) { success, message ->

                                                                    if (success) {
                                                                        childMonitoring =
                                                                            childMonitoring + (
                                                                                    child.childId to
                                                                                            ChildSafeZoneMonitoring(
                                                                                                childId = child.childId,
                                                                                                caregiverId =
                                                                                                    FirebaseAuth.getInstance()
                                                                                                        .currentUser?.uid.orEmpty(),
                                                                                                activeSafeZoneId =
                                                                                                    if (enabled) zone.id else "",
                                                                                                monitoringEnabled = enabled
                                                                                            )
                                                                                    )

                                                                        WearConnectionManager.syncChildSafeZone(
                                                                            context = context,
                                                                            childId = child.childId,
                                                                            safeZone = zone,
                                                                            enabled = enabled
                                                                        ) { synced ->
                                                                            monitoringStatuses =
                                                                                monitoringStatuses + (
                                                                                        zone.id to if (synced) {
                                                                                            "$childName monitoring sent to watch."
                                                                                        } else {
                                                                                            "$childName monitoring saved. Watch sync failed."
                                                                                        }
                                                                                        )

                                                                            updatingMonitoring =
                                                                                false
                                                                        }
                                                                    } else {
                                                                        monitoringStatuses =
                                                                            monitoringStatuses + (
                                                                                    zone.id to message
                                                                                    )

                                                                        updatingMonitoring = false
                                                                    }
                                                                }
                                                        },
                                                        colors = SwitchDefaults.colors(
                                                            checkedThumbColor = White,
                                                            checkedTrackColor = PrimaryBlue,
                                                            checkedBorderColor = PrimaryBlue,
                                                            uncheckedThumbColor = White,
                                                            uncheckedTrackColor = ButtonRed,
                                                            uncheckedBorderColor = EmergencyRed
                                                        ),
                                                        modifier = Modifier.height(40.dp)
                                                    )

                                                    if (!zone.scheduleAlwaysOn && zone.scheduleDays.isEmpty()) {
                                                        Text(
                                                            text = "Set schedule days first",
                                                            color = EmergencyRed,
                                                            fontFamily = Salsa,
                                                            fontSize = 12.sp
                                                        )
                                                    }

                                                    Spacer(Modifier.width(8.dp))

                                                    Text(
                                                        text = if (isEnabled) "On" else "Off",
                                                        color = if (isEnabled) PrimaryBlue else EmergencyRed,
                                                        fontFamily = Salsa,
                                                        fontSize = 16.sp
                                                    )
                                                }
                                            }
                                        }
                                }

                                val zoneStatus = monitoringStatuses[zone.id].orEmpty()

                                if (zoneStatus.isNotEmpty()) {
                                    Text(
                                        text = zoneStatus,
                                        color = PrimaryBlue,
                                        fontFamily = Salsa,
                                        fontSize = 12.sp
                                    )
                                }

                                Spacer(Modifier.height(8.dp))

                                ZoneDetail(
                                    label = "Radius:",
                                    value = "${zone.radius} feet"
                                )

                                ZoneDetail(
                                    label = "Address:",
                                    value = safeZoneAddresses[zone.id] ?: "Loading address..."
                                )
                                ZoneDetail(
                                    label = "Status:",
                                    value = scheduleStatus(zone)
                                )

                                ZoneDetail(
                                    label = "Schedule:",
                                    value = if (zone.scheduleAlwaysOn) {
                                        "Always Active"
                                    } else {
                                        val days =
                                            if (zone.scheduleDays.isEmpty()) "No days" else zone.scheduleDays.joinToString(
                                                ", "
                                            )
                                        "$days ${zone.scheduleStart}-${zone.scheduleEnd}"
                                    }
                                )
                            }
                            Column(
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Spacer(Modifier.height(12.dp))

                                SafeZoneMap(
                                    latitude = zone.lat,
                                    longitude = zone.lng,
                                    radiusFeet = zone.radius
                                )
                                Spacer(Modifier.height(12.dp))


                                Button(
                                    onClick = { zoneToDelete = zone },
                                    modifier = Modifier
                                        .fillMaxWidth(0.85f)
                                        .align(Alignment.CenterHorizontally)
                                        .height(48.dp),
                                    shape = buttonShape,
                                    colors = ButtonDefaults.buttonColors(
                                        containerColor = ButtonRed,
                                        contentColor = SecondaryRed
                                    ),
                                    border = BorderStroke(1.dp, SecondaryRed)
                                ) {
                                    Text(
                                        "Delete",
                                        fontFamily = Salsa,
                                        fontSize = 16.sp
                                    )
                                }

                                Spacer(Modifier.height(12.dp))

                                Button(
                                    onClick = { onEditClick(zone.id) },
                                    modifier = Modifier
                                        .fillMaxWidth(0.85f)
                                        .align(Alignment.CenterHorizontally)
                                        .height(48.dp),
                                    shape = buttonShape,
                                    colors = blueButtonColors,
                                    border = blueButtonBorder
                                ) {
                                    Text(
                                        "Edit",
                                        fontFamily = Salsa,
                                        fontSize = 16.sp
                                    )
                                }


                            }
                        }
                    }
                    Spacer(modifier = Modifier.height(16.dp))

                }
                Button(
                    onClick = onAddClick,
                    modifier = Modifier
                        .fillMaxWidth(0.70f)
                        .align(Alignment.CenterHorizontally)
                        .height(48.dp),
                    shape = buttonShape,
                    colors = blueButtonColors,
                    border = blueButtonBorder
                ) {
                    Text(
                        text = "Add Another",
                        fontFamily = Salsa,
                        fontSize = 16.sp
                    )
                }
                Spacer(modifier = Modifier.height(8.dp))
            }
            if (zoneToDelete != null) {
                AlertDialog(
                    onDismissRequest = {
                        zoneToDelete = null
                    },
                    title = {
                        Text("Delete Safe Zone?")
                    },
                    text = {
                        Text(
                            "Are you sure you want to delete this Safe Zone? " +
                                    "This action cannot be undone."
                        )
                    },
                    confirmButton = {
                        TextButton(
                            enabled = !deletingSafeZone,
                            onClick = {
                                val selectedZone = zoneToDelete

                                if (selectedZone != null && !deletingSafeZone) {
                                    deletingSafeZone = true

                                    safeZoneRepository.delete(selectedZone.id) { success, message ->
                                        deletingSafeZone = false

                                        if (success) {
                                            safeZones =
                                                safeZones.filter { it.id != selectedZone.id }
                                            monitoringStatuses =
                                                monitoringStatuses - selectedZone.id
                                            zoneToDelete = null

                                            publishSafeZoneDeletion(
                                                context = context,
                                                zoneId = selectedZone.id
                                            ) { synced ->
                                                if (!synced) {
                                                    monitoringStatuses = monitoringStatuses + (
                                                            selectedZone.id to "Safe Zone deleted, but watch synchronization failed."
                                                            )
                                                }
                                            }
                                        } else {
                                            monitoringStatuses = monitoringStatuses + (
                                                    selectedZone.id to message
                                                    )
                                            zoneToDelete = null
                                        }
                                    }
                                }
                            }
                        ) {
                            if (deletingSafeZone) {
                                CircularProgressIndicator(
                                    modifier = Modifier.size(18.dp),
                                    strokeWidth = 2.dp,
                                    color = EmergencyRed
                                )
                            } else {
                                Text("Delete", color = EmergencyRed)
                            }
                        }
                    },
                    dismissButton = {
                        TextButton(
                            onClick = {
                                zoneToDelete = null
                            }
                        ) {
                            Text("Cancel")
                        }
                    }
                )
            }
        }
    }
}

@Composable
private fun ZoneDetail(
    label: String,
    value: String
) {
    Row(
        modifier = Modifier.fillMaxWidth()
    ) {
        Text(
            text = "$label ",
            color = EmergencyRed,
            fontFamily = Salsa,
            fontSize = 20.sp
        )

        Text(
            text = value,
            color = PrimaryBlue,
            fontFamily = Salsa,
            fontSize = 20.sp
        )
    }
}

private fun scheduleStatus(zone: SafeZone): String {
    if (zone.scheduleAlwaysOn) return "Active now"

    val dayName = when (Calendar.getInstance().get(Calendar.DAY_OF_WEEK)) {
        Calendar.SUNDAY -> "Sun"
        Calendar.MONDAY -> "Mon"
        Calendar.TUESDAY -> "Tue"
        Calendar.WEDNESDAY -> "Wed"
        Calendar.THURSDAY -> "Thu"
        Calendar.FRIDAY -> "Fri"
        Calendar.SATURDAY -> "Sat"
        else -> ""
    }

    return if (dayName in zone.scheduleDays) {
        "Active now"
    } else {
        "Outside schedule"
    }
}
