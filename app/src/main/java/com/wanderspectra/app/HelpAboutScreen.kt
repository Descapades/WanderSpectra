package com.wanderspectra.app

import android.content.Intent
import android.net.Uri
import android.provider.Settings
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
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
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.content.pm.PackageInfoCompat
import com.wanderspectra.app.ui.theme.CardCream
import com.wanderspectra.app.ui.theme.PrimaryBlue
import com.wanderspectra.app.ui.theme.Salsa
import com.wanderspectra.app.ui.theme.SecondaryBlue
import com.wanderspectra.app.ui.theme.SecondaryRed

@Composable
fun HelpAboutContent(
    onTopicVisibilityChanged: (Boolean) -> Unit,
    onBackHandlerChanged: ((() -> Unit)?) -> Unit
) {
    var searchQuery by rememberSaveable { mutableStateOf("") }
    var aboutExpanded by rememberSaveable { mutableStateOf(true) }
    var selectedTopicId by rememberSaveable { mutableStateOf<String?>(null) }
    val selectedTopic = helpTopics.firstOrNull { it.id == selectedTopicId }
    SideEffect {
        onTopicVisibilityChanged(selectedTopic != null)

        onBackHandlerChanged(
            if (selectedTopic != null) {
                { selectedTopicId = null }
            } else {
                null
            }
        )
    }
    DisposableEffect(Unit) {
        onDispose {
            onTopicVisibilityChanged(false)
            onBackHandlerChanged(null)
        }
    }

    BackHandler(enabled = selectedTopic != null) { selectedTopicId = null }
    if (selectedTopic != null) {
        key(selectedTopic.id) {
            HelpTopicPage(
                selectedTopic,
                onOpenTopic = { selectedTopicId = it }
            )
        }
        return
    }
    val context = LocalContext.current
    val version = remember(context) {
        // Read the installed package so this stays correct for future builds.
        runCatching {
            @Suppress("DEPRECATION")
            val info = context.packageManager.getPackageInfo(context.packageName, 0)
            "Version ${info.versionName ?: "Unknown"} (build ${
                PackageInfoCompat.getLongVersionCode(
                    info
                )
            })"
        }.getOrDefault("Version information unavailable")
    }

    val matchingTopics = remember(searchQuery) {
        val words = searchQuery.trim().split(Regex("\\s+")).filter { it.isNotBlank() }
        helpTopics.filter { topic ->
            val searchableText = buildString {
                append(topic.title).append(' ')
                append(topic.introduction).append(' ')
                topic.sections.forEach { section ->
                    append(section.title).append(' ')
                    section.steps.forEach { append(it).append(' ') }
                }
                append(topic.expectedResult).append(' ').append(topic.ifNeeded)
            }
            words.all { searchableText.contains(it, ignoreCase = true) }
        }
    }
    val howToMatches = matchingTopics.filterNot { it.troubleshooting }
    val troubleshootingMatches = matchingTopics.filter { it.troubleshooting }

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 16.dp, vertical = 12.dp)
    ) {
        OnboardingField(
            label = "Search help topics",
            placeholder = "Try alerts, profiles or notes",
            value = searchQuery,
            onValueChange = { searchQuery = it }
        )

        if (searchQuery.isNotEmpty()) {
            TextButton(
                onClick = { searchQuery = "" },
                modifier = Modifier.align(Alignment.End)
            ) {
                Text(
                    text = "Clear",
                    color = PrimaryBlue,
                    fontFamily = Salsa
                )
            }
        }
        if (searchQuery.isNotBlank()) {
            HelpAboutText(
                if (matchingTopics.isEmpty())
                    "No matching topics. Try another word or clear the search."
                else "${matchingTopics.size} matching ${if (matchingTopics.size == 1) "topic" else "topics"}"
            )
        }
        if (howToMatches.isNotEmpty()) {
            HelpAboutCard {
                HelpAboutHeading("How to use WanderSpectra")
                HelpAboutText("Choose a topic for step-by-step help. These pages explain the app without changing your saved information.")
                howToMatches.forEach { topic ->
                    TextButton(
                        onClick = { selectedTopicId = topic.id },
                        modifier = Modifier
                            .fillMaxWidth()
                            .heightIn(min = 48.dp)
                    ) {
                        Text(
                            topic.title,
                            modifier = Modifier.fillMaxWidth(),
                            textAlign = TextAlign.Start,
                            color = PrimaryBlue,
                            fontFamily = Salsa,
                            fontSize = 16.sp
                        )
                    }
                }
            }
        }
        Spacer(modifier = Modifier.height(16.dp))

        if (troubleshootingMatches.isNotEmpty()) {
            HelpAboutCard {
                HelpAboutHeading("Troubleshooting")
                troubleshootingMatches.forEach { topic ->
                    TextButton(
                        onClick = { selectedTopicId = topic.id },
                        modifier = Modifier
                            .fillMaxWidth()
                            .heightIn(min = 48.dp)
                    ) {
                        Text(
                            topic.title,
                            modifier = Modifier.fillMaxWidth(),
                            textAlign = TextAlign.Start,
                            color = PrimaryBlue,
                            fontFamily = Salsa,
                            fontSize = 16.sp
                        )
                    }
                }
            }
        }

        Spacer(modifier = Modifier.height(16.dp))

        HelpAboutCard {
            TextButton(
                onClick = { aboutExpanded = !aboutExpanded },
                contentPadding = PaddingValues(0.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(min = 48.dp)
                    .semantics {
                        stateDescription = if (aboutExpanded) "Expanded" else "Collapsed"
                    }
            ) {
                Text(
                    text = buildAnnotatedString {
                        append("About WanderSpectra  ")

                        withStyle(
                            style = SpanStyle(
                                color = PrimaryBlue,
                                fontSize = 14.sp
                            )
                        ) {
                            append(if (aboutExpanded) " — hide" else " — show")
                        }
                    },
                    color = SecondaryRed,
                    fontFamily = Salsa,
                    fontSize = 22.sp,
                    modifier = Modifier.fillMaxWidth()
                )
            }
            if (aboutExpanded) {
                HelpAboutText("WanderSpectra helps caregivers of autistic children who may wander away from a safe or supervised area. It brings child safety information, wearable location tools and emergency response features together in one place.")
                HelpAboutText("Caregivers can manage child profiles, organize trusted Safety Circle contacts, access emergency information and review recorded elopement incidents. The Android app works with a compatible Wear OS smartwatch to support location and safety features.")
                HelpAboutHeading("When a child is missing")
                HelpAboutText("Elopement Mode brings the child’s emergency information and response tools together. Caregivers can coordinate help and mark the child safe when the incident has ended.")
            }
        }

        Spacer(modifier = Modifier.height(16.dp))

        HelpAboutCard {
            HelpAboutHeading("Important to know")
            HelpAboutText("WanderSpectra supports caregiver supervision and response. Location and alerts depend on device permissions, connectivity, battery and available services. A displayed location may be the most recently available location.")
            HelpAboutText("The emergency services shortcut helps you access emergency assistance. It does not automatically contact or dispatch emergency responders.")
        }

        Spacer(modifier = Modifier.height(16.dp))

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
        color = SecondaryRed,
        fontFamily = Salsa,
        fontSize = 24.sp,
        modifier = Modifier.fillMaxWidth()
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


@Composable
private fun HelpTopicPage(topic: HelpTopic, onOpenTopic: (String) -> Unit) {
    val context = LocalContext.current
    var settingsError by remember { mutableStateOf<String?>(null) }
    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp)
    ) {
        HelpAboutHeading(topic.title)
        HelpAboutText(topic.introduction)
        topic.sections.forEach { section ->
            HelpAboutCard {
                HelpAboutHeading(section.title)
                section.steps.forEachIndexed { index, step ->
                    HelpAboutText("${index + 1}. $step")
                }
            }
        }
        HelpAboutCard {
            HelpAboutHeading("What to expect")
            HelpAboutText(topic.expectedResult)
            HelpAboutHeading("If you need help")
            HelpAboutText(topic.ifNeeded)
        }
        if (topic.showAppSettings) {
            TextButton(
                onClick = {
                    settingsError = null
                    runCatching {
                        context.startActivity(
                            Intent(
                                Settings.ACTION_APPLICATION_DETAILS_SETTINGS,
                                Uri.parse("package:${context.packageName}")
                            )
                                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                        )
                    }.onFailure {
                        settingsError =
                            "Unable to open Android app settings. Open Settings on your phone, then Apps and WanderSpectra."
                    }
                },
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(min = 48.dp)
            ) {
                Text(
                    "Open Android app settings",
                    color = SecondaryBlue,
                    fontFamily = Salsa,
                    fontSize = 16.sp
                )
            }
            settingsError?.let { HelpAboutText(it) }
        }
        if (topic.relatedIds.isNotEmpty()) {
            HelpAboutCard {
                HelpAboutHeading("Related help")
                topic.relatedIds.forEach { id ->
                    helpTopics.firstOrNull { it.id == id }?.let { related ->
                        TextButton(
                            onClick = { onOpenTopic(related.id) },
                            modifier = Modifier
                                .fillMaxWidth()
                                .heightIn(min = 48.dp)
                        ) {
                            Text(
                                related.title,
                                modifier = Modifier.fillMaxWidth(),
                                textAlign = TextAlign.Start,
                                color = SecondaryBlue,
                                fontFamily = Salsa,
                                fontSize = 16.sp
                            )
                        }
                    }
                }
            }
        }
    }
}
