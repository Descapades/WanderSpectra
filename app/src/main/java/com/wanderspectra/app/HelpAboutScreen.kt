package com.wanderspectra.app

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.content.pm.PackageInfoCompat
import com.wanderspectra.app.ui.theme.CardCream
import com.wanderspectra.app.ui.theme.EmergencyRed
import com.wanderspectra.app.ui.theme.Salsa
import com.wanderspectra.app.ui.theme.SecondaryBlue
import com.wanderspectra.app.ui.theme.TanSongbird

@Composable
fun HelpAboutContent() {
    var aboutExpanded by rememberSaveable { mutableStateOf(true) }
    val context = LocalContext.current
    val version = remember(context) {
        // Read the installed package so this stays correct for future builds.
        runCatching {
            @Suppress("DEPRECATION")
            val info = context.packageManager.getPackageInfo(context.packageName, 0)
            "Version ${info.versionName ?: "Unknown"} (build ${PackageInfoCompat.getLongVersionCode(info)})"
        }.getOrDefault("Version information unavailable")
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp)
    ) {
        Text(
            text = "Help & About",
            color = EmergencyRed,
            fontFamily = TanSongbird,
            fontSize = 22.sp,
            modifier = Modifier.semantics { heading() }
        )
        HelpAboutCard {
            TextButton(
                onClick = { aboutExpanded = !aboutExpanded },
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(min = 48.dp)
                    .semantics {
                        stateDescription = if (aboutExpanded) "Expanded" else "Collapsed"
                    }
            ) {
                Text(
                    text = if (aboutExpanded) "About WanderSpectra — hide" else "About WanderSpectra — show",
                    color = SecondaryBlue,
                    fontFamily = Salsa,
                    fontSize = 18.sp
                )
            }
            if (aboutExpanded) {
                HelpAboutText("WanderSpectra helps caregivers of autistic children who may wander away from a safe or supervised area. It brings child safety information, wearable location tools and emergency response features together in one place.")
                HelpAboutText("Caregivers can manage child profiles, organize trusted Safety Circle contacts, access emergency information and review recorded elopement incidents. The Android app works with a compatible Wear OS smartwatch to support location and safety features.")
                HelpAboutHeading("When a child is missing")
                HelpAboutText("Elopement Mode brings the child’s emergency information and response tools together. Caregivers can coordinate help and mark the child safe when the incident has ended.")
            }
        }
        HelpAboutCard {
            HelpAboutHeading("Important to know")
            HelpAboutText("WanderSpectra supports caregiver supervision and response. Location and alerts depend on device permissions, connectivity, battery and available services. A displayed location may be the most recently available location.")
            HelpAboutText("The emergency services shortcut helps you access emergency assistance. It does not automatically contact or dispatch emergency responders.")
        }
        HelpAboutCard {
            HelpAboutHeading("Project team")
            HelpAboutText("Developed as a Full Sail University Capstone project by Destin Champlin, Logan Martinelli, George Irby and Rafael Ramos.")
            HelpAboutHeading("App version")
            HelpAboutText(version)
        }
    }
}

@Composable
private fun HelpAboutCard(content: @Composable () -> Unit) {
    Card(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(12.dp),
        colors = CardDefaults.cardColors(containerColor = CardCream),
        border = BorderStroke(1.dp, SecondaryBlue)
    ) {
        Column(
            modifier = Modifier.padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            content()
        }
    }
}

@Composable
private fun HelpAboutHeading(text: String) {
    Text(
        text = text,
        color = SecondaryBlue,
        fontFamily = Salsa,
        fontWeight = FontWeight.Bold,
        fontSize = 18.sp,
        modifier = Modifier.semantics { heading() }
    )
}

@Composable
private fun HelpAboutText(text: String) {
    Text(
        text = text,
        color = SecondaryBlue,
        fontFamily = Salsa,
        fontSize = 16.sp,
        lineHeight = 24.sp
    )
}
