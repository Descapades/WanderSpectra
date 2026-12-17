package com.wanderspectra.app

internal data class HelpTopicSection(val title: String, val steps: List<String>)
internal data class HelpTopic(
    val id: String,
    val title: String,
    val introduction: String,
    val sections: List<HelpTopicSection>,
    val expectedResult: String,
    val ifNeeded: String,
    val troubleshooting: Boolean = false,
    val relatedIds: List<String> = emptyList(),
    val showAppSettings: Boolean = false
)

// Keep instructions aligned with the existing app labels and navigation.
internal val helpTopics = listOf(
    HelpTopic(
        id = "children",
        title = "Manage child profiles",
        introduction = "Keep each child's safety, emergency and communication information up to date. Sign in to your caregiver account first.",
        sections = listOf(
            HelpTopicSection(
                "Find or update a child", listOf(
                    "Tap the person silhouette in the bottom navigation (Child Profile).",
                    "Choose the child's name from the menu. Check the name on the Child Profile screen before editing.",
                    "Tap Edit Child Profile. Update the relevant Child Information, Emergency Information, Communication, or Safety & Sensory Info fields.",
                    "Tap Save. Address any validation or save error shown before leaving.",
                    "Reopen the child's profile and check the saved information."
                )
            ),
            HelpTopicSection(
                "Add another child", listOf(
                    "Tap the person silhouette in the bottom navigation.",
                    "Choose + Add Child Profile.",
                    "Enter the child's details and any emergency, communication or sensory information you want recorded.",
                    "Tap Save. Check that the new child appears in the child menu."
                )
            )
        ),
        expectedResult = "The selected child's saved profile shows your changes. Other children's information stays separate.",
        ifNeeded = "If the profile cannot load or save, check your connection and signed-in account. Review any message before retrying. Back leaves the edit form without saving pending edits.",
        relatedIds = listOf("saving")
    ),
    HelpTopic(
        id = "caregiver",
        title = "Update caregiver information",
        introduction = "Caregiver Account contains your own account details. Safety Circle members are managed separately.",
        sections = listOf(
            HelpTopicSection(
                "Update your details", listOf(
                    "Tap the menu icon in the top-right corner to open Settings.",
                    "Choose Caregiver Account, then Edit Profile.",
                    "Update Enter Phone Number, Enter Location, or Relationship to Child as needed.",
                    "Leave the optional password fields blank if you only want to change profile details.",
                    "Tap Save and wait for the account screen to return. Check your updated details."
                )
            ),
            HelpTopicSection(
                "Change your password", listOf(
                    "Open Caregiver Account, then Edit Profile.",
                    "In Change Password (optional), enter your current password and the new password in the corresponding fields. The new password must contain at least six characters.",
                    "Tap Save. If your current password cannot be verified, check the message and retry."
                )
            )
        ),
        expectedResult = "Your caregiver account displays the saved profile details. Editing these fields does not edit a parent's separate Safety Circle contact.",
        ifNeeded = "If saving fails, read the displayed message and check your connection. Changing a password requires verification of the current password. Back leaves the form without saving pending edits."
    ),
    HelpTopic(
        id = "circle",
        title = "Manage a Safety Circle",
        introduction = "A Safety Circle contains trusted people who can help during an elopement. Select the correct child before managing their contacts.",
        sections = listOf(
            HelpTopicSection(
                "Add a trusted contact", listOf(
                    "Use the bottom Child Profile person icon and choose the child's name.",
                    "Tap the Safety Circle icon in the bottom navigation (the people-in-a-circle symbol).",
                    "Tap Add Member and enter Member Name, Relationship, Phone, Address and, if wanted, Email (optional).",
                    "Review Active, Elopement Alerts, Location Access and Assigned Children. Choose the intended child assignments.",
                    "Tap Save. Review any validation message, then check the member in the child's Safety Circle."
                )
            ),
            HelpTopicSection(
                "Edit details or change alerts", listOf(
                    "Open the child's Safety Circle and select the contact's View Details > action.",
                    "Tap Edit Member. Change the contact details or turn Elopement Alerts off or on as needed.",
                    "Review Assigned Children and the other settings, then tap Save.",
                    "Reopen the contact's details to check what was saved."
                )
            ),
            HelpTopicSection(
                "Remove an assignment or member", listOf(
                    "To change which children a contact belongs to, use Edit Member and review Assigned Children. At least one child must remain selected when saving.",
                    "To remove the person entirely, open View Details > and select Remove Member.",
                    "Read the confirmation: Remove permanently removes the member and all child assignments. Cancel keeps the member."
                )
            )
        ),
        expectedResult = "The contact appears for the intended children with the saved details and settings. Turning an alert setting on does not itself send a message or confirm delivery.",
        ifNeeded = "If the list fails to load, check your connection and use Retry loading when offered. If no child is selected, select a child profile first. Review form errors before retrying Save."
    ),
    HelpTopic(
        id = "elopement",
        title = "Use Elopement Mode",
        introduction = "Use this response when you have determined a child is missing. Selecting a child and activating a response records an incident; do not activate one merely to explore the app.",
        sections = listOf(
            HelpTopicSection(
                "Start a response", listOf(
                    "On Home, find the correct child’s card and check the name.",
                    "Tap ELOPEMENT MODE. Read the CHILD IS MISSING confirmation and check the child’s name again.",
                    "Tap ACTIVATE to begin, or Cancel to leave without activating. Wait for the save result."
                )
            ),
            HelpTopicSection(
                "During and after the response", listOf(
                    "The active screen identifies the missing child and offers Safety Circle, Community Alert and emergency-call options. Each action has its own prerequisites.",
                    "Use Home’s ACTIVE ELOPEMENT / ELOPEMENT MODE entry to return to the response after navigating away.",
                    "When the child has been found safe, tap Child is Safe. Wait for the save to complete, then review the record in History."
                )
            )
        ),
        expectedResult = "An active response is recorded for the identified child. Ending it completes the incident. Location and watch status depend on available device data.",
        ifNeeded = "If activation or completion reports an error, check your connection and the message before trying again. The emergency shortcut opens a phone dialer; it does not automatically call or dispatch help.",
        relatedIds = listOf("emergency", "history", "notify", "connection")
    ),
    HelpTopic(
        id = "emergency",
        title = "Find emergency information",
        introduction = "The child profile contains emergency, communication and sensory information that may help someone assist the child.",
        sections = listOf(
            HelpTopicSection(
                "Find the correct information", listOf(
                    "Tap the person silhouette in the bottom navigation and select the child by name.",
                    "Check the Child Profile heading/name, then scroll through Emergency Information, Communication and Safety & Sensory Information.",
                    "Share relevant details with the person helping. If a field is empty, do not assume that there are no medical or communication needs."
                )
            ),
            HelpTopicSection(
                "Keep details current", listOf(
                    "Use Edit Child Profile to update information before an emergency, then Save.",
                    "During an active incident, use Home’s active elopement entry to return to the response after viewing the profile."
                )
            )
        ),
        expectedResult = "You can review information associated with the selected child. Profile details are entered by the caregiver and should be checked for accuracy.",
        ifNeeded = "If information is missing or outdated, check the selected child and saved profile. Do not delay seeking emergency assistance while troubleshooting the app.",
        relatedIds = listOf("children", "elopement")
    ),
    HelpTopic(
        id = "history",
        title = "Review incident history and notes",
        introduction = "History contains recorded incidents for a selected child. An empty list means no incidents are available in that view.",
        sections = listOf(
            HelpTopicSection(
                "Review a record", listOf(
                    "Tap the History clock icon in the bottom navigation.",
                    "Choose the child from the menu and check the displayed incidents.",
                    "Tap View Report > on the intended incident. Review its status, time and available route or location information."
                )
            ),
            HelpTopicSection(
                "Add or edit notes", listOf(
                    "In Incident Report, tap Add Notes or Edit Notes.",
                    "Enter the Possible Trigger and Incident Notes as appropriate.",
                    "Tap Save Notes. Use Back to leave without saving pending note edits.",
                    "Reopen the report to check that the notes were saved."
                )
            )
        ),
        expectedResult = "Saved notes remain with the incident. A route is shown only when route information was recorded; no route does not establish that the child stayed in one place.",
        ifNeeded = "If history cannot load, check your connection and use Retry when offered. Check the child selection and error message before creating a duplicate record.",
        relatedIds = listOf("elopement", "saving")
    ),
    HelpTopic(
        id = "notify",
        title = "Notify the Safety Circle",
        introduction = "The current notification action uses phone SMS for eligible contacts during an active incident. It requires a ready public alert link and SMS permission.",
        sections = listOf(
            HelpTopicSection(
                "Prepare and notify", listOf(
                    "Check the child’s Safety Circle: intended recipients need a phone number, Active status, Elopement Alerts on and the correct child assignment.",
                    "During the active response, choose Notify Safety Circle when you intend to send real messages. The SMS includes the child’s name and a public alert link.",
                    "If the app reports that the public alert is not ready, sending cannot proceed yet. Follow the Community Alert flow only if you intend to publish the approved information.",
                    "If SMS permission is requested, choose whether to allow it. After granting permission, retry the action if needed.",
                    "Read the sent, failed and skipped feedback. After a successful attempt the action may become View Safety Circle."
                )
            )
        ),
        expectedResult = "The app reports SMS attempt results. A sent count is not proof that the recipient received or read the message; this feature needs an SMS-capable phone and service.",
        ifNeeded = "If nobody is eligible, review assignments, phone numbers, Active and Elopement Alerts settings. Do not repeatedly retry after success; recipients could receive duplicate messages. No automatic email or push delivery is promised here.",
        relatedIds = listOf("circle", "community", "permissions"),
        showAppSettings = true
    ),
    HelpTopic(
        id = "watch",
        title = "Connect a watch and check status",
        introduction = "Use a compatible Wear OS watch with WanderSpectra installed. Pair the watch to your Android phone using the device’s setup process before searching in the app.",
        sections = listOf(
            HelpTopicSection(
                "Connect to a child", listOf(
                    "Open Settings using the menu icon in the top-right corner, then choose Wearable Settings.",
                    "Find the correct child’s card and choose Connect Wearable.",
                    "Wait for Available Devices, select the intended device and tap Connect Device.",
                    "Review the resulting connection state for that child. Use Search Again if the device search finishes without finding the watch."
                )
            ),
            HelpTopicSection(
                "Review status", listOf(
                    "Open Wearable Settings to review the child’s device information.",
                    "Check the displayed connection, battery and available location information. A stored Connected label alone does not establish that new data is arriving.",
                    "Use Disconnect Device only when you intend to remove that association."
                )
            )
        ),
        expectedResult = "The selected child is associated with the intended watch if setup succeeds. Pairing the device and installing the app alone do not prove all location or alert functions work.",
        ifNeeded = "Check that both devices are powered, paired and connected, with WanderSpectra installed. A watch outside Bluetooth range needs supported connectivity; do not assume remote updates will continue.",
        relatedIds = listOf("connection", "location")
    ),
    HelpTopic(
        id = "location",
        title = "View location and play a sound",
        introduction = "Location and sound depend on the child’s assigned watch, permissions and connectivity.",
        sections = listOf(
            HelpTopicSection(
                "Read the available location", listOf(
                    "Open Home and find the correct child’s card.",
                    "Review the map, Location and Last Updated information. Treat the result as the most recently available location rather than a guarantee of the child’s current position.",
                    "If the location is unavailable, check watch setup and permissions. A map center or Safe Zone center is not evidence of the child’s position."
                )
            ),
            HelpTopicSection(
                "Play or stop a sound", listOf(
                    "On the child’s Home card, tap Play Sound when you want the assigned watch to make a sound.",
                    "Listen for the actual watch response and review any error. A successful request alone does not prove the sound was audible.",
                    "Tap Stop Sound when it is available to stop the sound request."
                )
            )
        ),
        expectedResult = "The map shows available location data. A reachable, supported watch may respond to the sound command; an unavailable device cannot be located from the command alone.",
        ifNeeded = "Check the correct child/device association, battery, permissions and connection. Follow any no-wearable or request-failed message rather than assuming success.",
        relatedIds = listOf("watch", "connection", "permissions")
    ),
    HelpTopic(
        id = "zones",
        title = "Manage Safe Zones",
        introduction = "Safe Zones store a named location and radius. Automatic exit detection also needs a working wearable, location access and monitoring setup.",
        sections = listOf(
            HelpTopicSection(
                "Create or edit a zone", listOf(
                    "Open Settings using the menu icon in the top-right corner and choose Safe Zone Settings.",
                    "Use Add Safe Zone or Add Another to create a zone, or the zone’s Edit control to change it.",
                    "Review Children to Monitor, Zone Name, Radius (ft) and Street Address.",
                    "Use Find Address and check the map/location before saving.",
                    "Tap Save Zone. Reopen the zone to verify its saved details."
                )
            ),
            HelpTopicSection(
                "Monitoring and schedule settings", listOf(
                    "Review the zone’s monitoring control before changing it. A saved zone does not alone prove that monitoring is running on the watch.",
                    "Always On and Custom schedule fields are available. In this build, saved custom days/times and displayed status do not establish reliable time-window enforcement. Do not rely on the schedule to automatically start or stop monitoring.",
                    "Use the delete action only when you intend to remove the zone, and review its confirmation."
                )
            )
        ),
        expectedResult = "The intended zone details are saved if the operation succeeds. Verify actual monitoring separately from saving a boundary.",
        ifNeeded = "If address lookup fails, check the connection and address. Check permissions and wearable setup for monitoring problems. Do not assume that an absent alert means the child is inside the zone.",
        relatedIds = listOf("watch", "location", "permissions")
    ),
    HelpTopic(
        id = "community",
        title = "Use Community Alerts",
        introduction = "Community Alerts share approved missing-child information during a confirmed elopement. Publishing is a deliberate action separate from viewing these instructions.",
        sections = listOf(
            HelpTopicSection(
                "Publish an alert", listOf(
                    "During the active response, choose Issue Community Alert only when you intend to publish missing-child information.",
                    "Community Alerts must be enabled in Privacy & Permissions.",
                    "The alert shares child information and a general location without exposing exact live wearable coordinates.",
                    "Wait for the publication result. A successful publication changes the action to View Community Alert.",
                    "Do not assume nearby people received a notification just because the alert was published."
                )
            ),
            HelpTopicSection(
                "View an available alert", listOf(
                    "Open Community using the bottom navigation.",
                    "Choose VIEW ALERT for the intended alert and review its approved information. Access depends on the account and alert eligibility.",
                    "When the child is safe, finish the active incident and check the alert’s resulting state."
                )
            )
        ),
        expectedResult = "An available alert presents approved child information and a general area. Publication, recipient access and notification delivery are separate results.",
        ifNeeded = "If no alert appears or access is unavailable, check sign-in, participation settings, eligibility and connectivity. Do not repeatedly publish duplicates.",
        relatedIds = listOf("sightings", "elopement", "notifications")
    ),
    HelpTopic(
        id = "sightings",
        title = "Report and review a sighting",
        introduction = "A participating recipient can submit a private report about an active Community Alert. A report is information to assess, not confirmation that the child was found.",
        sections = listOf(
            HelpTopicSection(
                "Submit a sighting", listOf(
                    "Open the intended alert and check the child’s approved information.",
                    "Choose Report Sighting or Report a Sighting, depending on the alert view.",
                    "Choose the sighting location, time, direction and useful details. Report what you actually observed.",
                    "Tap Submit Sighting only when you intend to send the report. Wait for the result; Cancel leaves without submitting."
                )
            ),
            HelpTopicSection(
                "Review a received report", listOf(
                    "As the caregiver, open the relevant Community Alert details.",
                    "Review Reported Sightings and select the report to read its information.",
                    "Use the reported time and location in context; they are not live wearable coordinates."
                )
            )
        ),
        expectedResult = "A successful submission links the sighting to the intended alert for caregiver review. A notification is separate from the report’s existence.",
        ifNeeded = "Check required information, the alert’s active state and connection if submission fails. Avoid duplicate reports when the first result is uncertain.",
        relatedIds = listOf("community", "saving")
    ),
    HelpTopic(
        id = "notifications",
        title = "Understand notification settings",
        introduction = "App preferences and Android notification permissions are separate. Turning on a preference does not grant a device permission or guarantee delivery.",
        sections = listOf(
            HelpTopicSection(
                "Review app preferences", listOf(
                    "Open Settings using the menu icon in the top-right corner and choose Alert & Notifications.",
                    "Review Safe Zone Exit Alert, Wearable Disconnected, Low Battery Alert, Safety Circle Updates, Community Sightings and Community Alerts.",
                    "Use Manage Notification Settings to review Android notification channels, sound and vibration preferences. Do Not Disturb can also affect what you hear or feel.",
                    "For Community Alerts, read any participation or permission message. Check that the requested change succeeds."
                )
            ),
            HelpTopicSection(
                "Check Android settings", listOf(
                    "Use Open Android app settings below, then review Notifications and Permissions as available on your device.",
                    "If you change a permission, return to WanderSpectra and review its status. Changes may require retrying the intended action."
                )
            )
        ),
        expectedResult = "Preferences express which alerts you want. Actual results still depend on the implemented alert path, Android settings and network/device conditions.",
        ifNeeded = "If a notification does not arrive, check the underlying event or report in the app, permissions, channel settings and connection. Do not treat silence as proof that no event occurred.",
        relatedIds = listOf("permissions", "notify", "connection"),
        showAppSettings = true
    ),
    HelpTopic(
        id = "permissions",
        title = "Understand privacy and permissions",
        introduction = "Android controls device permissions. The app’s privacy screen is not a substitute for Android permission settings.",
        sections = listOf(
            HelpTopicSection(
                "Review available access", listOf(
                    "Open Settings using the menu icon in the top-right corner, then Privacy & Permissions to review the location and sharing options shown.",
                    "Child Location, Share with Safety Circle, and Community Alerts preferences are saved locally for the signed-in caregiver.",
                    "Disabling Child Location stops wearable location sharing and Safe Zone monitoring when the change is successfully synchronized with the wearable. Child Location cannot be disabled during an active incident.",
                    "If wearable synchronization fails, review the displayed message and check wearable connectivity.",
                    "The Caregiver Location switch opens Android location permission settings. App privacy preferences do not directly change Android permissions.",
                    "Use Open Android app settings below to review the phone app’s actual Permissions. Watch location access must also be reviewed on the watch.",
                    "Review child assignments and each Safety Circle member’s status, alert and location settings separately."
                )
            ),
            HelpTopicSection(
                "Community information", listOf(
                    "Before publishing a Community Alert, ensure the child's profile information is accurate and appropriate for public sharing.",
                    "Community Alerts share a general location without exposing exact live wearable coordinates."
                )
            )
        ),
        expectedResult = "You can distinguish Android device access from app preferences and review the information you intend to share.",
        ifNeeded = "If a permission was denied, you can review it in Android settings. Allow only the access you intend. Restricting location or notifications can affect related safety functions.",
        relatedIds = listOf("notifications", "circle", "community"),
        showAppSettings = true
    ),
    HelpTopic(
        id = "signout",
        title = "Sign out",
        introduction = "Sign out before handing the phone to someone who should not access your account.",
        sections = listOf(
            HelpTopicSection(
                "Finish using the account", listOf(
                    "Before signing out, review any active incident and unsaved form edits. Do not mark a child safe merely to sign out.",
                    "Tap the menu icon in the top-right corner to open Settings.",
                    "Choose Sign Out. Check that the sign-in screen is displayed."
                )
            )
        ),
        expectedResult = "Account access returns to sign-in. Signing out is not a substitute for ending a resolved incident or confirming alert delivery.",
        ifNeeded = "Keep your sign-in details private. If a page remains visible after sign-out, reopen the app and verify the account state before handing over the phone.",
        relatedIds = listOf("elopement", "saving")
    ),
    HelpTopic(
        id = "connection",
        title = "Watch disconnected or location unavailable",
        introduction = "Missing device data is not evidence that the child is safe or inside a Safe Zone.",
        sections = listOf(
            HelpTopicSection(
                "Check the connection", listOf(
                    "Confirm the correct child and watch association in Wearable Settings.",
                    "Check phone/watch power, pairing and available network connectivity. Open WanderSpectra on the watch if needed.",
                    "Review location permissions on the watch and phone.",
                    "Return to the child’s Home card and compare Last Updated with the time now. Treat stale information as stale."
                )
            )
        ),
        expectedResult = "Use the actual displayed response and data age to assess recovery. A completed no-device search is different from a successful connection.",
        ifNeeded = "If you cannot restore the connection, use other ways to check the child’s safety. Do not delay emergency assistance to troubleshoot an app.",
        troubleshooting = true,
        relatedIds = listOf("watch", "location", "permissions"),
        showAppSettings = true
    ),
    HelpTopic(
        id = "saving",
        title = "Information will not load or save",
        introduction = "A form being visible does not mean its latest edits were saved.",
        sections = listOf(
            HelpTopicSection(
                "Check before retrying", listOf(
                    "Read the displayed error and confirm you are signed into the intended caregiver account.",
                    "Check the phone’s network connection and the selected child or record.",
                    "Review required fields and validation messages. Wait for any Saving or processing state to finish.",
                    "Use Retry or Retry loading when offered. Reopen the saved record before assuming a retry is needed.",
                    "Avoid repeatedly creating a new child, member, incident or alert when the first result is uncertain."
                )
            )
        ),
        expectedResult = "Confirm success by reopening the intended record. Cancel or Back may leave pending edits unsaved.",
        ifNeeded = "If the problem persists, note the screen, message, time and action without sharing passwords or private child information in public screenshots.",
        troubleshooting = true,
        relatedIds = listOf("children", "caregiver", "circle", "history")
    ),
    HelpTopic(
        id = "missingalerts",
        title = "An alert did not arrive",
        introduction = "A saved contact or enabled switch does not confirm notification receipt.",
        sections = listOf(
            HelpTopicSection(
                "Check the intended alert path", listOf(
                    "For Safety Circle SMS, check the child assignment, phone number, Active status and Elopement Alerts setting. Review the send feedback and the public-alert prerequisite.",
                    "For phone notifications, review Android notification permission, channel settings, sound, vibration and Do Not Disturb.",
                    "For Community Alerts, check participation, account eligibility, connectivity and the alert’s state.",
                    "Check whether the actual incident or sighting is visible in the app. Confirm receipt with the intended person when appropriate."
                )
            )
        ),
        expectedResult = "Publication, message-send feedback, notification display and recipient receipt are different checks.",
        ifNeeded = "Use another reliable contact method when help is urgently needed. Avoid repeated sends after a successful attempt.",
        troubleshooting = true,
        relatedIds = listOf("notify", "notifications", "community"),
        showAppSettings = true
    )
)

