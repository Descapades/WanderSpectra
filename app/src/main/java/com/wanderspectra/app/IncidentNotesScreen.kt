package com.wanderspectra.app

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.wanderspectra.app.ui.theme.ButtonRed
import com.wanderspectra.app.ui.theme.CardCream
import com.wanderspectra.app.ui.theme.EmergencyRed
import com.wanderspectra.app.ui.theme.PrimaryBlue
import com.wanderspectra.app.ui.theme.Salsa
import com.wanderspectra.app.ui.theme.SecondaryBlue
import com.wanderspectra.app.ui.theme.SecondaryRed
import com.wanderspectra.app.ui.theme.TanSongbird

@Composable
fun IncidentNotesScreen(
    initialNotes: String,
    initialPossibleTrigger: String,
    onSave: (String, String) -> Unit
) {
    var notes by remember(initialNotes) {
        mutableStateOf(initialNotes)
    }

    var possibleTrigger by remember(initialPossibleTrigger) {
        mutableStateOf(initialPossibleTrigger)
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .imePadding()
            .padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp)
    ) {
        Text(
            text = if (initialNotes.isBlank()) "Add Notes" else "Edit Notes",
            color = EmergencyRed,
            fontFamily = TanSongbird,
            fontSize = 20.sp,
            modifier = Modifier.fillMaxWidth(),
            textAlign = TextAlign.Center
        )
        OutlinedTextField(
            value = possibleTrigger,
            onValueChange = { possibleTrigger = it },
            label = {
                Text(
                    text = "Possible Trigger",
                    fontFamily = Salsa
                )
            },
            modifier = Modifier
                .fillMaxWidth()
                .heightIn(min = 180.dp),
            shape = RoundedCornerShape(12.dp),
            textStyle = TextStyle(
                fontFamily = Salsa,
                fontSize = 20.sp,
                color = SecondaryBlue
            ),
            colors = OutlinedTextFieldDefaults.colors(
                focusedContainerColor = CardCream,
                unfocusedContainerColor = CardCream,
                focusedBorderColor = PrimaryBlue,
                unfocusedBorderColor = PrimaryBlue,
                disabledBorderColor = PrimaryBlue,
                errorBorderColor = PrimaryBlue,
                focusedLabelColor = SecondaryBlue,
                unfocusedLabelColor = SecondaryBlue,
                cursorColor = PrimaryBlue,
                focusedTextColor = SecondaryBlue,
                unfocusedTextColor = SecondaryBlue,
            )
        )

        OutlinedTextField(
            value = notes,
            onValueChange = { notes = it },
            label = {
                Text(
                    text = "Incident Notes",
                    fontFamily = Salsa
                )
            },
            modifier = Modifier
                .fillMaxWidth()
                .heightIn(min = 180.dp),
            shape = RoundedCornerShape(12.dp),
            textStyle = TextStyle(
                fontFamily = Salsa,
                fontSize = 20.sp,
                color = SecondaryBlue
            ),
            colors = OutlinedTextFieldDefaults.colors(
                focusedContainerColor = CardCream,
                unfocusedContainerColor = CardCream,
                focusedBorderColor = PrimaryBlue,
                unfocusedBorderColor = PrimaryBlue,
                disabledBorderColor = PrimaryBlue,
                errorBorderColor = PrimaryBlue,
                focusedLabelColor = SecondaryBlue,
                unfocusedLabelColor = SecondaryBlue,
                cursorColor = PrimaryBlue,
                focusedTextColor = SecondaryBlue,
                unfocusedTextColor = SecondaryBlue,
            )
        )

        Button(
            onClick = { onSave(notes, possibleTrigger) },
            modifier = Modifier
                .fillMaxWidth(0.85f)
                .align(Alignment.CenterHorizontally)
                .heightIn(min = 48.dp),
            shape = RoundedCornerShape(9.dp),
            colors = ButtonDefaults.buttonColors(
                containerColor = ButtonRed,
                contentColor = EmergencyRed
            ),
            border = BorderStroke(1.dp, SecondaryRed)
        ) {
            Text(
                text = "Save Notes",
                color = SecondaryRed,
                fontFamily = Salsa,
                fontSize = 20.sp
            )
        }
    }
}
