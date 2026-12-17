package com.wanderspectra.app


import android.os.Handler
import android.os.Looper
import android.util.Log
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.RadioButton
import androidx.compose.material3.RadioButtonDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.google.android.gms.wearable.Node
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
import java.util.concurrent.atomic.AtomicBoolean

private val WearableCardShape = RoundedCornerShape(14.dp)
private val WearableButtonShape = RoundedCornerShape(8.dp)
private val WearableButtonBorder = BorderStroke(1.dp, PrimaryBlue)

@Composable
fun WearableSettingsContent(
    children: List<ChildProfile>
) {
    Column(
        modifier = Modifier
            .fillMaxSize()
            .padding(
                top = 12.dp
            )
            .verticalScroll(rememberScrollState())
    ) {
        Text(
            text = "Wearable Settings",
            color = EmergencyRed,
            fontFamily = TanSongbird,
            fontSize = 22.sp,
            lineHeight = 40.sp,
            textAlign = TextAlign.Center,
            modifier = Modifier.fillMaxWidth()
        )

        children.forEach { child ->
            key(child.childId) {
                ChildWearableCard(child = child)
            }
        }
    }
}

@Composable
private fun ChildWearableCard(
    child: ChildProfile
) {
    var showDeviceSelection by remember { mutableStateOf(false) }
    var isConnected by remember { mutableStateOf(false) }
    var connectedDeviceName by remember { mutableStateOf("") }
    var batteryLevel by remember { mutableStateOf(-1) }
    var latitude by remember { mutableStateOf<Double?>(null) }
    var longitude by remember { mutableStateOf<Double?>(null) }
    val context = LocalContext.current
    val wearableRepository = remember {
        WearableRepository(context.applicationContext)
    }
    val childName = child.preferredName
        .ifBlank { child.fullName }
    val childId = child.childId

    LaunchedEffect(childId) {
        wearableRepository.getWearable(
            childId = childId,
            onSuccess = { wearable ->
                if (wearable != null) {
                    connectedDeviceName = wearable.deviceName
                    batteryLevel = wearable.batteryLevel
                    isConnected = wearable.connected
                    latitude = wearable.latitude
                    longitude = wearable.longitude
                }
            },
            onFailure = { exception ->
                Log.e(
                    "WearableFirestore",
                    "Failed to retrieve wearable",
                    exception
                )
            }
        )
    }

    if (isConnected) {

        WearableConnectedScreen(
            childName = childName,
            deviceName = connectedDeviceName,
            batteryLevel = batteryLevel,
            latitude = latitude,
            longitude = longitude,
            onDisconnectDevice = {
                wearableRepository.updateWearableConnection(
                    childId = childId,
                    connected = false,
                    onSuccess = {
                        if (CaregiverNotificationPreferences.isWearableDisconnectedEnabled(context)) {
                            CaregiverNotificationManager.sendCaregiverNotification(
                                context = context,
                                title = "Wearable Disconnected",
                                message = "$childName's wearable has disconnected."
                            )
                        }
                        isConnected = false
                        showDeviceSelection = false
                        connectedDeviceName = ""
                        batteryLevel = -1
                        latitude = null
                        longitude = null
                    },
                    onFailure = { exception ->
                        Log.e(
                            "WearableFirestore",
                            "Failed to disconnect wearable",
                            exception
                        )
                    }
                )
            }
        )
    } else if (showDeviceSelection) {

        ConnectWearableScreen(
            childName = childName,
            childId = childId,
            onDeviceConnected = { deviceId, deviceName, battery, lat, lng ->

                connectedDeviceName = deviceName
                batteryLevel = battery
                latitude = lat
                longitude = lng
                isConnected = true

                val wearable = Wearable(
                    deviceId = deviceId,
                    deviceName = deviceName,
                    batteryLevel = battery,
                    connected = true,
                    lastSync = System.currentTimeMillis(),
                    latitude = lat,
                    longitude = lng,
                    locationTimestamp = System.currentTimeMillis()
                )

                wearableRepository.saveWearable(
                    childId = childId,
                    wearable = wearable,
                    onSuccess = {
                    },
                    onFailure = { exception ->
                        Log.e(
                            "WearableFirestore",
                            "Failed to save wearable",
                            exception
                        )
                    }
                )
            }
        )

    } else {

        WearableNotConnectedScreen(
            childName = childName,
            onFindDevice = {
                showDeviceSelection = true
            }
        )
    }
}

@Composable
private fun WearableNotConnectedScreen(
    childName: String,
    onFindDevice: () -> Unit
) {

    Box(
        modifier = Modifier
            .fillMaxSize()
            .padding(16.dp)
            .background(
                color = CardCream,
                shape = WearableCardShape
            )
            .border(
                width = 1.dp,
                color = PrimaryBlue,
                shape = WearableCardShape
            )
            .padding(16.dp)
    ) {

        Column(
            modifier = Modifier.fillMaxSize()
        ) {

            // Child name
            Text(
                text = childName,
                color = PrimaryBlue,
                fontFamily = TanSongbird,
                fontSize = 16.sp
            )

            // Connection status
            Row(
                modifier = Modifier.padding(
                    start = 20.dp,
                    top = 2.dp
                ),
                verticalAlignment = Alignment.CenterVertically
            ) {

                Text(
                    text = "●",
                    color = EmergencyRed,
                    fontSize = 30.sp
                )

                Spacer(modifier = Modifier.width(10.dp))

                Text(
                    text = "Not Connected",
                    color = EmergencyRed,
                    fontFamily = Salsa,
                    fontSize = 22.sp
                )
            }

            Spacer(modifier = Modifier.height(28.dp))

            Text(
                text = "Connected Wearable",
                color = SecondaryBlue,
                fontFamily = Salsa,
                fontSize = 20.sp
            )

            Spacer(modifier = Modifier.height(4.dp))

            Text(
                text = "No wearable is currently\n" +
                        "connected to $childName’s\n" +
                        "profile. Please connect a\n" +
                        "device.",
                modifier = Modifier.padding(start = 20.dp),
                color = PrimaryBlue,
                fontFamily = Salsa,
                fontSize = 16.sp,
                lineHeight = 22.sp
            )

            Spacer(modifier = Modifier.height(48.dp))

            Button(
                onClick = onFindDevice,
                modifier = Modifier
                    .fillMaxWidth(0.85f)
                    .align(Alignment.CenterHorizontally)
                    .height(48.dp),
                shape = WearableButtonShape,
                border = WearableButtonBorder,
                colors = ButtonDefaults.buttonColors(
                    containerColor = ButtonBlue,
                    contentColor = SecondaryBlue
                )
            ) {
                Text(
                    text = "Find Device",
                    fontFamily = Salsa,
                    fontSize = 16.sp
                )
            }
        }
    }
}

@Composable
private fun ConnectWearableScreen(
    childName: String,
    childId: String,
    onDeviceConnected: (String, String, Int, Double?, Double?) -> Unit
) {
    val context = LocalContext.current

    val wearableButtonColors = ButtonDefaults.buttonColors(
        containerColor = ButtonBlue,
        contentColor = SecondaryBlue
    )

    var availableDevices by remember {
        mutableStateOf<List<Node>>(emptyList())
    }

    var selectedDevice by remember {
        mutableStateOf<Node?>(null)
    }

    var searching by remember { mutableStateOf(true) }
    var searchVersion by remember { mutableIntStateOf(0) }
    var connecting by remember { mutableStateOf(false) }
    var connectionError by remember { mutableStateOf<String?>(null) }

    val screenActive = remember {
        AtomicBoolean(true)
    }

    DisposableEffect(Unit) {
        screenActive.set(true)

        onDispose {
            screenActive.set(false)
        }
    }

    DisposableEffect(searchVersion) {
        val handler = Handler(Looper.getMainLooper())
        val completed = AtomicBoolean(false)

        searching = true
        availableDevices = emptyList()
        selectedDevice = null
        connectionError = null

        val timeout = Runnable {
            if (completed.compareAndSet(false, true)) {
                searching = false
                connectionError = "Device search timed out. Please try again."
            }
        }

        handler.postDelayed(timeout, 10_000L)

        WearConnectionManager.getAvailableWearables(context) { nodes ->
            handler.post {
                if (
                    screenActive.get() &&
                    completed.compareAndSet(false, true)
                ) {
                    handler.removeCallbacks(timeout)
                    availableDevices = nodes
                    selectedDevice = nodes.firstOrNull()
                    searching = false
                }
            }
        }

        onDispose {
            completed.set(true)
            handler.removeCallbacks(timeout)
        }
    }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .padding(16.dp)
            .background(
                color = CardCream,
                shape = WearableCardShape
            )
            .border(
                width = 1.dp,
                color = PrimaryBlue,
                shape = WearableCardShape
            )
            .padding(16.dp)
    ) {

        Column(
            modifier = Modifier.fillMaxSize()
        ) {

            Text(
                text = childName,
                color = PrimaryBlue,
                fontFamily = TanSongbird,
                fontSize = 16.sp
            )

            Row(
                modifier = Modifier.padding(
                    start = 20.dp,
                    top = 2.dp
                ),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = "●",
                    color = EmergencyRed,
                    fontSize = 30.sp
                )

                Spacer(modifier = Modifier.width(10.dp))

                Text(
                    text = "Not Connected",
                    color = EmergencyRed,
                    fontFamily = Salsa,
                    fontSize = 22.sp
                )
            }

            Spacer(modifier = Modifier.height(28.dp))

            Text(
                text = "Connect Wearable",
                color = SecondaryBlue,
                fontFamily = Salsa,
                fontSize = 20.sp
            )

            Spacer(modifier = Modifier.height(4.dp))

            Text(
                text = "Available Devices:",
                color = EmergencyRed,
                fontFamily = Salsa,
                fontSize = 16.sp
            )

            if (searching) {

                Spacer(modifier = Modifier.height(8.dp))

                Row(
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    CircularProgressIndicator(
                        modifier = Modifier.size(24.dp),
                        color = PrimaryBlue,
                        strokeWidth = 2.dp
                    )

                    Spacer(modifier = Modifier.width(12.dp))

                    Text(
                        text = "Searching for Wear OS devices...",
                        color = PrimaryBlue,
                        fontFamily = Salsa,
                        fontSize = 16.sp
                    )
                }

            } else if (availableDevices.isEmpty()) {

                Spacer(modifier = Modifier.height(8.dp))

                Text(
                    text = connectionError ?: "No Wear OS devices found.",
                    color = PrimaryBlue,
                    fontFamily = Salsa,
                    fontSize = 16.sp
                )

            } else {

                availableDevices.forEach { node ->

                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clickable(enabled = !connecting && !searching) {
                                selectedDevice = node
                            },
                        verticalAlignment = Alignment.Top
                    ) {

                        RadioButton(
                            selected = selectedDevice?.id == node.id,
                            enabled = !connecting && !searching,
                            onClick = {
                                selectedDevice = node
                            },
                            colors = RadioButtonDefaults.colors(
                                selectedColor = SecondaryBlue
                            )
                        )

                        Column(
                            modifier = Modifier.padding(top = 8.dp)
                        ) {
                            Text(
                                text = node.displayName,
                                color = PrimaryBlue,
                                fontFamily = Salsa,
                                fontSize = 16.sp
                            )

                            Text(
                                text = "Wear OS Device",
                                color = SecondaryBlue,
                                fontFamily = Salsa,
                                fontSize = 16.sp
                            )
                        }
                    }
                }
            }

            Spacer(modifier = Modifier.height(72.dp))

            Button(
                onClick = { searchVersion++ },
                enabled = !searching && !connecting,
                modifier = Modifier
                    .fillMaxWidth(0.85f)
                    .align(Alignment.CenterHorizontally)
                    .height(48.dp),
                shape = WearableButtonShape,
                border = WearableButtonBorder,
                colors = wearableButtonColors
            ) {
                Text(
                    text = if (searching) "Searching..." else "Search Again",
                    fontFamily = Salsa,
                    fontSize = 16.sp
                )
            }

            Spacer(modifier = Modifier.height(12.dp))

            Button(
                enabled = selectedDevice != null && !searching && !connecting,
                onClick = {
                    if (!connecting && !searching) {
                        selectedDevice?.let { node ->
                            connecting = true
                            connectionError = null

                            WearConnectionManager.sendConnectionRequest(
                                context = context,
                                nodeId = node.id,
                                childName = childName,
                                childId = childId,
                            ) { connected, battery, lat, lng ->
                                if (screenActive.get()) {
                                    connecting = false

                                    if (connected) {
                                        onDeviceConnected(
                                            node.id,
                                            node.displayName,
                                            battery,
                                            lat,
                                            lng
                                        )
                                    } else {
                                        connectionError =
                                            "Unable to connect to the wearable. Please try again."
                                    }
                                }
                            }
                        }
                    }
                },
                modifier = Modifier
                    .fillMaxWidth(0.85f)
                    .align(Alignment.CenterHorizontally)
                    .height(48.dp),
                shape = WearableButtonShape,
                border = WearableButtonBorder,
                colors = wearableButtonColors
            ) {
                Text(
                    text = "Connect Device",
                    fontFamily = Salsa,
                    fontSize = 16.sp
                )
            }

            Spacer(modifier = Modifier.height(110.dp))
        }
    }
}

@Composable
private fun WearableConnectedScreen(
    childName: String,
    deviceName: String,
    batteryLevel: Int,
    latitude: Double?,
    longitude: Double?,
    onDisconnectDevice: () -> Unit
) {
    Box(
        modifier = Modifier
            .fillMaxSize()
            .padding(16.dp)
            .background(
                color = CardCream,
                shape = WearableCardShape
            )
            .border(
                width = 1.dp,
                color = PrimaryBlue,
                shape = WearableCardShape
            )
            .padding(16.dp)
    ) {

        Column(
            modifier = Modifier.fillMaxSize()
        ) {

            Text(
                text = childName,
                color = PrimaryBlue,
                fontFamily = TanSongbird,
                fontSize = 16.sp
            )

            Row(
                modifier = Modifier.padding(
                    start = 20.dp,
                    top = 2.dp
                ),
                verticalAlignment = Alignment.CenterVertically
            ) {

                Text(
                    text = "●",
                    color = SafeMint,
                    fontSize = 22.sp
                )

                Spacer(modifier = Modifier.width(10.dp))

                Text(
                    text = "Connected",
                    color = SafeMint,
                    fontFamily = Salsa,
                    fontSize = 22.sp
                )
            }

            if (batteryLevel >= 0) {
                Text(
                    text = "Battery $batteryLevel%",
                    modifier = Modifier.padding(start = 20.dp),
                    color = PrimaryBlue,
                    fontFamily = Salsa,
                    fontSize = 14.sp
                )
            }

            Spacer(modifier = Modifier.height(28.dp))

            Text(
                text = "Connected Wearable",
                color = SecondaryBlue,
                fontFamily = Salsa,
                fontSize = 20.sp
            )

            Spacer(modifier = Modifier.height(4.dp))

            Text(
                text = "Wear OS Device",
                modifier = Modifier.padding(start = 10.dp),
                color = SecondaryBlue,
                fontFamily = Salsa,
                fontSize = 18.sp
            )

            Spacer(modifier = Modifier.height(4.dp))

            Text(
                text = "Device Name:",
                modifier = Modifier.padding(start = 20.dp),
                color = EmergencyRed,
                fontFamily = Salsa,
                fontSize = 16.sp
            )

            Text(
                text = deviceName,
                modifier = Modifier.padding(start = 36.dp),
                color = PrimaryBlue,
                fontFamily = Salsa,
                fontSize = 16.sp
            )

            Spacer(modifier = Modifier.height(12.dp))

            Text(
                text = "Wearable Location:",
                modifier = Modifier.padding(start = 20.dp),
                color = EmergencyRed,
                fontFamily = Salsa,
                fontSize = 16.sp
            )

            Text(
                text = if (latitude != null && longitude != null) {
                    "%.4f, %.4f".format(latitude, longitude)
                } else {
                    "Location Pending"
                },
                modifier = Modifier.padding(start = 36.dp),
                color = PrimaryBlue,
                fontFamily = Salsa,
                fontSize = 16.sp
            )

            Spacer(modifier = Modifier.height(12.dp))

            Text(
                text = "Last Sync:",
                modifier = Modifier.padding(start = 20.dp),
                color = EmergencyRed,
                fontFamily = Salsa,
                fontSize = 16.sp
            )

            Text(
                text = "Just Now",
                modifier = Modifier.padding(start = 36.dp),
                color = PrimaryBlue,
                fontFamily = Salsa,
                fontSize = 16.sp
            )

            Spacer(modifier = Modifier.height(48.dp))

            Button(
                onClick = onDisconnectDevice,
                modifier = Modifier
                    .fillMaxWidth(0.85f)
                    .align(Alignment.CenterHorizontally)
                    .height(48.dp),
                shape = WearableButtonShape,
                border = BorderStroke(1.dp, SecondaryRed),
                colors = ButtonDefaults.buttonColors(
                    containerColor = ButtonRed,
                    contentColor = SecondaryRed
                ),
                contentPadding = PaddingValues(
                    horizontal = 16.dp,
                    vertical = 0.dp
                )
            ) {
                Text(
                    text = "Disconnect Device",
                    fontFamily = Salsa,
                    fontSize = 16.sp
                )
            }
        }
    }
}
