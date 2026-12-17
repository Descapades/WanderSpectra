package com.wanderspectra.app

import android.content.Context
import android.widget.Toast
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import com.google.firebase.auth.FirebaseAuth
import com.wanderspectra.app.ui.theme.CardCream
import com.wanderspectra.app.ui.theme.EmergencyRed
import com.wanderspectra.app.ui.theme.PrimaryBlue
import com.wanderspectra.app.ui.theme.Salsa
import com.wanderspectra.app.ui.theme.SecondaryBlue
import com.wanderspectra.app.ui.theme.TanSongbird
import com.wanderspectra.app.ui.theme.White


@Composable
fun PrivacyPermissionsContent(
    children: List<ChildProfile>,
    locationChangeBlocked: Boolean
) {
    val context = LocalContext.current

    var childLocationEnabled by remember {
        mutableStateOf(
            PrivacyPreferences.isChildLocationEnabled(context)
        )
    }

    var childLocationLoading by remember {
        mutableStateOf(false)
    }

    var showDisableLocationConfirmation by remember {
        mutableStateOf(false)
    }

    fun updateChildLocationPreference(enabled: Boolean) {
        if (childLocationLoading) return

        if (!enabled && locationChangeBlocked) {
            Toast.makeText(
                context,
                "Location sharing cannot be disabled during an active incident.",
                Toast.LENGTH_LONG
            ).show()
            return
        }

        PrivacyPreferences.setChildLocationEnabled(context, enabled)
        childLocationEnabled = enabled

        if (children.isEmpty()) return

        childLocationLoading = true

        var remaining = children.size
        var synchronizationFailed = false

        fun completeRequest(success: Boolean) {
            if (!success) {
                synchronizationFailed = true
            }

            remaining--

            if (remaining == 0) {
                childLocationLoading = false

                if (synchronizationFailed) {
                    Toast.makeText(
                        context,
                        "Preference saved. Some wearables could not be synchronized.",
                        Toast.LENGTH_LONG
                    ).show()
                }
            }
        }

        children.forEach { child ->
            WearConnectionManager.getWearableForChild(
                context = context,
                childId = child.childId
            ) { node ->
                if (node == null) {
                    completeRequest(false)
                } else {
                    WearConnectionManager.requestLocationPrivacy(
                        context = context,
                        nodeId = node.id,
                        enabled = enabled
                    ) { result ->
                        completeRequest(
                            result?.success == true &&
                                    result.enabled == enabled
                        )
                    }
                }
            }
        }
    }

    val lifecycleOwner = LocalLifecycleOwner.current

    var caregiverLocationEnabled by remember {
        mutableStateOf(
            CaregiverLocationManager.hasLocationPermission(context)
        )
    }

    DisposableEffect(lifecycleOwner, context) {
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_RESUME) {
                caregiverLocationEnabled =
                    CaregiverLocationManager.hasLocationPermission(context)
            }
        }

        lifecycleOwner.lifecycle.addObserver(observer)

        onDispose {
            lifecycleOwner.lifecycle.removeObserver(observer)
        }
    }
    var safetyCircleEnabled by remember {
        mutableStateOf(
            PrivacyPreferences.isSafetyCircleEnabled(context)
        )
    }
    var communityAlertsEnabled by remember {
        mutableStateOf(
            PrivacyPreferences.isCommunityAlertsEnabled(context)
        )
    }

    if (showDisableLocationConfirmation) {
        AlertDialog(
            onDismissRequest = {
                showDisableLocationConfirmation = false
            },
            title = {
                Text(
                    text = "Disable Child Location?",
                    color = EmergencyRed,
                    fontFamily = Salsa
                )
            },
            text = {
                Text(
                    text = "Disabling Child Location will stop wearable GPS sharing, automatic Safe Zone monitoring, and wearable location tracking during emergencies.",
                    color = PrimaryBlue,
                    fontFamily = Salsa
                )
            },
            confirmButton = {
                TextButton(
                    onClick = {
                        showDisableLocationConfirmation = false
                        updateChildLocationPreference(false)
                    }
                ) {
                    Text(
                        text = "Disable",
                        color = EmergencyRed,
                        fontFamily = Salsa
                    )
                }
            },
            dismissButton = {
                TextButton(
                    onClick = {
                        showDisableLocationConfirmation = false
                    }
                ) {
                    Text(
                        text = "Cancel",
                        color = PrimaryBlue,
                        fontFamily = Salsa
                    )
                }
            },
            containerColor = CardCream
        )
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(
                start = 16.dp,
                end = 16.dp,
                top = 16.dp,
                bottom = 0.dp
            )
            .background(
                color = CardCream,
                shape = RoundedCornerShape(12.dp)
            )
            .border(
                width = 1.dp,
                color = PrimaryBlue,
                shape = RoundedCornerShape(12.dp)
            )
            .padding(16.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(16.dp)
    ) {
        Text(
            text = "Privacy &\nPermissions",
            color = EmergencyRed,
            fontFamily = TanSongbird,
            fontSize = 20.sp,
            lineHeight = 34.sp,
            textAlign = TextAlign.Center,
            modifier = Modifier.fillMaxWidth()
        )

        Card(
            modifier = Modifier.fillMaxWidth(),
            colors = CardDefaults.cardColors(
                containerColor = CardCream
            ),
            shape = RoundedCornerShape(10.dp)
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(
                        start = 4.dp,
                        end = 4.dp,
                        bottom = 4.dp
                    )
            ) {
                Text(
                    text = "Location Permissions",
                    color = PrimaryBlue,
                    fontFamily = TanSongbird,
                    fontSize = 16.sp,
                    modifier = Modifier.fillMaxWidth()
                )

                PrivacySettingRow(
                    title = "Child Location",
                    description = "Allow WanderSpectra to access wearable locations for Safe Zone monitoring and location features.",
                    checked = childLocationEnabled,
                    enabled = !childLocationLoading,
                    onCheckedChange = { enabled ->
                        if (enabled) {
                            updateChildLocationPreference(true)
                        } else if (locationChangeBlocked) {
                            Toast.makeText(
                                context,
                                "Location sharing cannot be disabled during an active incident.",
                                Toast.LENGTH_LONG
                            ).show()
                        } else {
                            showDisableLocationConfirmation = true
                        }
                    }
                )

                Spacer(modifier = Modifier.height(10.dp))

                PrivacySettingRow(
                    title = "Caregiver Location",
                    description = "Allow caregiver location when needed for map and location features.",
                    checked = caregiverLocationEnabled,
                    onCheckedChange = {
                        CaregiverLocationManager.openLocationSettings(context)
                    }
                )

                Spacer(modifier = Modifier.height(10.dp))

                Text(
                    text = "Community Privacy",
                    color = PrimaryBlue,
                    fontFamily = TanSongbird,
                    fontSize = 16.sp,
                    modifier = Modifier.fillMaxWidth()
                )

                PrivacySettingRow(
                    title = "Share with Safety Circle",
                    description = "Allow trusted Safety Circle members to receive information during an active elopement.",
                    checked = safetyCircleEnabled,
                    onCheckedChange = { enabled ->
                        PrivacyPreferences.setSafetyCircleEnabled(context, enabled)
                        safetyCircleEnabled = enabled
                    }
                )

                Spacer(modifier = Modifier.height(10.dp))

                PrivacySettingRow(
                    title = "Community Alerts",
                    description = "Allow the caregiver to issue Community Alerts during an active elopement.",
                    checked = communityAlertsEnabled,
                    onCheckedChange = { enabled ->
                        PrivacyPreferences.setCommunityAlertsEnabled(context, enabled)
                        communityAlertsEnabled = enabled
                    }
                )
            }
        }
    }
}


@Composable
private fun PrivacySettingRow(
    title: String,
    description: String,
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit,
    enabled: Boolean = true
) {
    Column(
        modifier = Modifier.fillMaxWidth()
    ) {
        Text(
            text = title,
            color = SecondaryBlue,
            fontFamily = Salsa,
            fontSize = 22.sp,
            modifier = Modifier.padding(start = 16.dp)
        )

        Spacer(modifier = Modifier.height(10.dp))

        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Switch(
                checked = checked,
                onCheckedChange = onCheckedChange,
                enabled = enabled,
                colors = SwitchDefaults.colors(
                    checkedThumbColor = White,
                    checkedTrackColor = PrimaryBlue,
                    checkedBorderColor = PrimaryBlue,
                    uncheckedThumbColor = White,
                    uncheckedTrackColor = EmergencyRed.copy(alpha = 0.35f),
                    uncheckedBorderColor = EmergencyRed
                )
            )

            Spacer(modifier = Modifier.width(12.dp))

            Text(
                text = description,
                color = PrimaryBlue,
                fontFamily = Salsa,
                fontSize = 18.sp,
                modifier = Modifier.weight(1f)
            )
        }
    }
}

object PrivacyPreferences {
    private const val KEY_CHILD_LOCATION = "child_location_enabled"
    private const val KEY_SAFETY_CIRCLE = "safety_circle_enabled"
    private const val KEY_COMMUNITY_ALERTS = "community_alerts_enabled"

    private fun preferences(context: Context) =
        context.getSharedPreferences(
            "privacy_permissions_${FirebaseAuth.getInstance().currentUser?.uid.orEmpty()}",
            Context.MODE_PRIVATE
        )

    fun isChildLocationEnabled(context: Context): Boolean =
        preferences(context).getBoolean(KEY_CHILD_LOCATION, true)

    fun setChildLocationEnabled(context: Context, enabled: Boolean) {
        preferences(context).edit()
            .putBoolean(KEY_CHILD_LOCATION, enabled)
            .apply()
    }

    fun isSafetyCircleEnabled(context: Context): Boolean =
        preferences(context).getBoolean(KEY_SAFETY_CIRCLE, true)

    fun setSafetyCircleEnabled(context: Context, enabled: Boolean) {
        preferences(context).edit()
            .putBoolean(KEY_SAFETY_CIRCLE, enabled)
            .apply()
    }

    fun isCommunityAlertsEnabled(context: Context): Boolean =
        preferences(context).getBoolean(KEY_COMMUNITY_ALERTS, true)

    fun setCommunityAlertsEnabled(context: Context, enabled: Boolean) {
        preferences(context).edit()
            .putBoolean(KEY_COMMUNITY_ALERTS, enabled)
            .apply()
    }
}
