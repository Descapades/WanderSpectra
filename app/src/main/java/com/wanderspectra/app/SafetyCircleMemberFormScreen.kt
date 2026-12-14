package com.wanderspectra.app


import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.RadioButton
import androidx.compose.material3.RadioButtonDefaults
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.wanderspectra.app.ui.theme.ButtonBlue
import com.wanderspectra.app.ui.theme.CardCream
import com.wanderspectra.app.ui.theme.EmergencyRed
import com.wanderspectra.app.ui.theme.PrimaryBlue
import com.wanderspectra.app.ui.theme.Salsa
import com.wanderspectra.app.ui.theme.SecondaryBlue
import com.wanderspectra.app.ui.theme.TanSongbird
import androidx.compose.foundation.layout.imePadding

@Composable
fun SafetyCircleMemberFormScreen(
    member: SafetyCircleMember,
    saveError: String?,
    onBack: () -> Unit,
    onSave: (SafetyCircleMember, Set<String>) -> Unit,
    isSaving: Boolean,
) {
    var children by remember { mutableStateOf<List<ChildProfile>>(emptyList()) }
    var selectedChildIds by remember(member.memberId) { mutableStateOf(member.childId.takeIf { it.isNotBlank() }?.let { setOf(it) } ?: emptySet<String>()) }
    var assignmentsLoading by remember(member.memberId) { mutableStateOf(member.memberId.isNotBlank()) }
    var name by remember(member.memberId) { mutableStateOf(member.name) }
    var relationship by remember(member.memberId) { mutableStateOf(member.relationship) }
    var phone by remember(member.memberId) { mutableStateOf(member.phone) }
    var email by remember(member.memberId) { mutableStateOf(member.email) }
    var address by remember(member.memberId) { mutableStateOf(member.address) }
    var isActive by remember(member.memberId) { mutableStateOf(member.isActive) }
    var elopementAlertsEnabled by remember(member.memberId) { mutableStateOf(member.elopementAlertsEnabled) }
    var locationAccess by remember(member.memberId) { mutableStateOf(member.locationAccess) }
    var errorMessage by remember { mutableStateOf<String?>(null) }
    val childRepository = remember { ChildProfileRepository() }
    val safetyCircleRepository = remember { SafetyCircleRepository() }

    LaunchedEffect(member.memberId) {
        if (member.memberId.isNotBlank()) {
            safetyCircleRepository.getAssignedChildIds(
                memberId = member.memberId,
                onSuccess = { assignedIds ->
                    selectedChildIds = assignedIds.ifEmpty {
                        member.childId.takeIf { it.isNotBlank() }
                            ?.let { setOf(it) }
                            ?: emptySet()
                    }
                    assignmentsLoading = false
                },
                onError = { exception ->
                    errorMessage = exception.localizedMessage
                        ?: "Unable to load assigned children."
                    assignmentsLoading = false
                }
            )
        }
    }

    LaunchedEffect(Unit) {
        childRepository.getChildProfiles(
            onSuccess = { children = it },
            onFailure = {
                errorMessage = it.localizedMessage
            }
        )
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .padding(horizontal = 16.dp, vertical = 12.dp)
            .verticalScroll(rememberScrollState())
            .imePadding()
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
            text = if (member.memberId.isBlank()) "Add Member" else "Edit Member",
            color = EmergencyRed,
            fontFamily = TanSongbird,
            fontSize = 22.sp,
            textAlign = TextAlign.Center,
            modifier = Modifier.fillMaxWidth()
        )

        OnboardingField(
            label = "Member Name",
            placeholder = "Name",
            value = name,
            onValueChange = { name = it }
        )

        OnboardingField(
            label = "Relationship",
            placeholder = "Relationship",
            value = relationship,
            onValueChange = { relationship = it }
        )

        OnboardingField(
            label = "Phone",
            placeholder = "Phone Number",
            value = phone,
            onValueChange = { phone = it }
        )

        OnboardingField(
            label = "Email (optional)",
            placeholder = "Email Address",
            value = email,
            onValueChange = { email = it }
        )

        OnboardingField(
            label = "Address",
            placeholder = "Street Address",
            value = address,
            onValueChange = { address = it }
        )

        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                text = buildAnnotatedString {
                    withStyle(SpanStyle(color = EmergencyRed)) {
                        append("Status: ")
                    }
                    withStyle(SpanStyle(color = PrimaryBlue)) {
                        append(if (isActive) "Active" else "Inactive")
                    }
                },
                fontFamily = Salsa,
                fontSize = 20.sp,
            )

            Switch(
                checked = isActive,
                onCheckedChange = { isActive = it },
                colors = SwitchDefaults.colors(
                    checkedThumbColor = Color.White,
                    checkedTrackColor = Color(0xFF4681B2),
                    checkedBorderColor = Color(0xFF4681B2),
                    uncheckedThumbColor = Color.White,
                    uncheckedTrackColor = Color(0xFFE2A0A2),
                    uncheckedBorderColor = Color(0xFFC34A5B)
                ),
                modifier = Modifier.height(40.dp)
            )
        }

        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                text = buildAnnotatedString {
                    withStyle(SpanStyle(color = EmergencyRed)) {
                        append("Elopement Alerts: ")
                    }
                    withStyle(SpanStyle(color = PrimaryBlue)) {
                        append(if (elopementAlertsEnabled) "On" else "Off")
                    }
                },
                fontFamily = Salsa,
                fontSize = 20.sp,
            )

            Switch(
                checked = elopementAlertsEnabled,
                onCheckedChange = { elopementAlertsEnabled = it },
                colors = SwitchDefaults.colors(
                    checkedThumbColor = Color.White,
                    checkedTrackColor = Color(0xFF4681B2),
                    checkedBorderColor = Color(0xFF4681B2),
                    uncheckedThumbColor = Color.White,
                    uncheckedTrackColor = Color(0xFFE2A0A2),
                    uncheckedBorderColor = Color(0xFFC34A5B)
                ),
                modifier = Modifier.height(40.dp)
            )
        }


        Spacer(modifier = Modifier.height(16.dp))

        Text(
            text = "Location Access:",
            fontFamily = Salsa,
            fontSize = 20.sp,
            color = EmergencyRed
        )

        Row(
            verticalAlignment = Alignment.CenterVertically
        ) {
            RadioButton(
                selected = locationAccess == "ALWAYS",
                onClick = { locationAccess = "ALWAYS" },
                colors = RadioButtonDefaults.colors(
                    selectedColor = SecondaryBlue,
                    unselectedColor = SecondaryBlue
                )
            )

            Text(
                text = "Always",
                fontFamily = Salsa,
                fontSize = 20.sp,
                color = PrimaryBlue
            )
        }

        Row(
            modifier = Modifier
                .fillMaxWidth()
                .heightIn(min = 48.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            RadioButton(
                selected = locationAccess == "DURING_ELOPEMENT",
                onClick = { locationAccess = "DURING_ELOPEMENT" },
                colors = RadioButtonDefaults.colors(
                    selectedColor = SecondaryBlue,
                    unselectedColor = SecondaryBlue
                )
            )

            Text(
                text = "During Elopement",
                fontFamily = Salsa,
                fontSize = 20.sp,
                color = PrimaryBlue
            )
        }

        Spacer(modifier = Modifier.height(16.dp))


        Text(
            text = "Assigned Children:",
            fontFamily = Salsa,
            fontSize = 20.sp,
            color = EmergencyRed
        )

        Column(
            modifier = Modifier
                .fillMaxWidth()
        ) {
            children.forEach { child ->
                val childName = child.preferredName.ifBlank {
                    child.fullName
                }

                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(46.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = childName,
                        color = PrimaryBlue,
                        fontFamily = Salsa,
                        fontSize = 20.sp,
                        modifier = Modifier.padding(start = 20.dp)
                    )

                    Switch(
                        checked = child.childId in selectedChildIds,
                        onCheckedChange = { enabled ->
                            selectedChildIds = if (enabled) {
                                selectedChildIds + child.childId
                            } else {
                                selectedChildIds - child.childId
                            }
                        },
                        colors = SwitchDefaults.colors(
                            checkedThumbColor = Color.White,
                            checkedTrackColor = Color(0xFF4681B2),
                            checkedBorderColor = Color(0xFF4681B2),
                            uncheckedThumbColor = Color.White,
                            uncheckedTrackColor = Color(0xFFE2A0A2),
                            uncheckedBorderColor = Color(0xFFC34A5B)
                        ),
                        modifier = Modifier.height(40.dp)
                    )
                }
            }
        }


        errorMessage?.let {
            Text(
                text = it,
                color = MaterialTheme.colorScheme.error
            )
        }
        saveError?.let { message ->
            Text(
                text = message,
                color = MaterialTheme.colorScheme.error
            )
        }

        Spacer(modifier = Modifier.height(16.dp))

        Button(
            onClick = {
                onSave(
                    member.copy(
                        name = name.trim(),
                        relationship = relationship.trim(),
                        phone = phone.trim(),
                        email = email.trim(),
                        address = address.trim(),
                        isActive = isActive,
                        elopementAlertsEnabled = elopementAlertsEnabled,
                        locationAccess = locationAccess
                    ),
                    selectedChildIds
                )
            },
            enabled = name.isNotBlank() &&
                    relationship.isNotBlank() &&
                    phone.isNotBlank() &&
                    selectedChildIds.isNotEmpty() &&
                    !assignmentsLoading &&
                    errorMessage == null &&
                    !isSaving,
            modifier = Modifier
                .fillMaxWidth()
                .heightIn(min = 48.dp),
            shape = RoundedCornerShape(9.dp),
            colors = ButtonDefaults.buttonColors(
                containerColor = ButtonBlue,
                contentColor = SecondaryBlue,
                disabledContainerColor = ButtonBlue,
                disabledContentColor = SecondaryBlue
            ),
            border = BorderStroke(1.dp, SecondaryBlue)
        ) {
            Text(
                text = "Save",
                fontFamily = Salsa,
                fontSize = 18.sp,
                maxLines = 1
            )
        }
    }
}
