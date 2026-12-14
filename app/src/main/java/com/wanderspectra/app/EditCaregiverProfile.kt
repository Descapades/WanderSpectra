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
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.wanderspectra.app.ui.theme.ButtonBlue
import com.wanderspectra.app.ui.theme.CardCream
import com.wanderspectra.app.ui.theme.PrimaryBlue
import com.wanderspectra.app.ui.theme.Salsa
import com.wanderspectra.app.ui.theme.SecondaryBlue
import com.wanderspectra.app.ui.theme.SecondaryRed
import androidx.compose.foundation.layout.imePadding


@Composable
fun EditCaregiverProfile(
    caregiver: Map<String, Any>,
    onBack: () -> Unit,
    onSave: (
        phone: String,
        location: String,
        relationship: String,
        currentPassword: String,
        newPassword: String
    ) -> Unit,
    isSaving: Boolean = false
) {
    var phone by remember(caregiver) {
        mutableStateOf(caregiver["phone"] as? String ?: "")
    }
    var location by remember(caregiver) {
        mutableStateOf(caregiver["location"] as? String ?: "")
    }
    var relationship by remember(caregiver) {
        mutableStateOf(caregiver["relationship"] as? String ?: "")
    }
    var currentPassword by remember { mutableStateOf("") }
    var newPassword by remember { mutableStateOf("") }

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
            text = "Caregiver Information",
            color = SecondaryRed,
            fontFamily = Salsa,
            fontSize = 22.sp
        )

        OnboardingField(
            label = "Enter Phone Number",
            placeholder = "Phone Number",
            value = phone,
            keyboardType = KeyboardType.Phone,
            onValueChange = { phone = it }
        )

        OnboardingField(
            label = "Enter Location",
            placeholder = "Location",
            value = location,
            onValueChange = { location = it }
        )

        OnboardingField(
            label = "Relationship to Child",
            placeholder = "Relationship",
            value = relationship,
            onValueChange = { relationship = it }
        )

        Spacer(modifier = Modifier.height(8.dp))

        Text(
            text = "Change Password (optional)",
            color = SecondaryRed,
            fontFamily = Salsa,
            fontSize = 18.sp
        )

        OnboardingField(
            label = "Current Password",
            placeholder = "Current Password",
            value = currentPassword,
            isPassword = true,
            onValueChange = { currentPassword = it }
        )

        OnboardingField(
            label = "New Password",
            placeholder = "New Password",
            value = newPassword,
            isPassword = true,
            onValueChange = { newPassword = it }
        )

        Spacer(modifier = Modifier.height(16.dp))

        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.Center
        ) {
            Button(
                onClick = {
                    onSave(
                        phone.trim(),
                        location.trim(),
                        relationship.trim(),
                        currentPassword,
                        newPassword
                    )
                },
                enabled = !isSaving,
                modifier = Modifier
                    .fillMaxWidth(0.85f)
                    .height(48.dp),
                colors = ButtonDefaults.buttonColors(
                    containerColor = ButtonBlue
                ),
                border = BorderStroke(1.dp, PrimaryBlue),
                shape = RoundedCornerShape(10.dp)
            ) {
                Text(
                    text = if (isSaving) "Saving..." else "Save",
                    fontFamily = Salsa,
                    color = SecondaryBlue,
                    fontSize = 16.sp,
                )
            }
        }
    }
}
