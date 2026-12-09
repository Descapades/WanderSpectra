import { buildPushPayload } from "@block65/webcrypto-web-push";
function calculateDistanceKm(lat1, lon1, lat2, lon2) {
  const earthRadiusKm = 6371;
  const toRadians = (degrees) => degrees * (Math.PI / 180);
  const latitudeDifference = toRadians(lat2 - lat1);
  const longitudeDifference = toRadians(lon2 - lon1);
  const a =
    Math.sin(latitudeDifference / 2) ** 2 +
    Math.cos(toRadians(lat1)) *
      Math.cos(toRadians(lat2)) *
      Math.sin(longitudeDifference / 2) ** 2;
  const c = 2 * Math.atan2(
    Math.sqrt(a),
    Math.sqrt(1 - a)
  );
  return earthRadiusKm * c;
}
function formatPrivateKey(key) {
   return key.replace(/\\n/g, "\n");
}
async function getFirebaseAccessToken(env) {
  const now = Math.floor(Date.now() / 1000);
  const header = {
    alg: "RS256",
    typ: "JWT"
  };
  const payload = {
    iss: env.FIREBASE_CLIENT_EMAIL,
    sub: env.FIREBASE_CLIENT_EMAIL,
    aud: "https://oauth2.googleapis.com/token",
    iat: now,
    exp: now + 3600,
   scope: "https://www.googleapis.com/auth/firebase.messaging https://www.googleapis.com/auth/datastore"
  };
  const encode = (value) =>
    btoa(JSON.stringify(value))
      .replace(/\+/g, "-")
      .replace(/\//g, "_")
      .replace(/=/g, "");
  const unsignedToken =
    encode(header) + "." + encode(payload);
  const privateKey = formatPrivateKey(env.FIREBASE_PRIVATE_KEY);
  const keyData = Uint8Array.from(
    atob(
      privateKey
        .replace(/-----BEGIN PRIVATE KEY-----/, "")
        .replace(/-----END PRIVATE KEY-----/, "")
        .replace(/\s/g, "")
    ),
    (character) => character.charCodeAt(0)
  );
  const cryptoKey = await crypto.subtle.importKey(
    "pkcs8",
    keyData,
    {
      name: "RSASSA-PKCS1-v1_5",
      hash: "SHA-256"
    },
    false,
    ["sign"]
  );
  const signature = await crypto.subtle.sign(
    "RSASSA-PKCS1-v1_5",
    cryptoKey,
    new TextEncoder().encode(unsignedToken)
  );
  const encodedSignature = btoa(
    String.fromCharCode(...new Uint8Array(signature))
  )
    .replace(/\+/g, "-")
    .replace(/\//g, "_")
    .replace(/=/g, "");
  const assertion = unsignedToken + "." + encodedSignature;
  const response = await fetch(
    "https://oauth2.googleapis.com/token",
    {
      method: "POST",
      headers: {
        "Content-Type": "application/x-www-form-urlencoded"
      },
      body: new URLSearchParams({
        grant_type:
          "urn:ietf:params:oauth:grant-type:jwt-bearer",
        assertion
      })
    }
  );
  if (!response.ok) {
    throw new Error("Firebase authentication failed");
  }
  const result = await response.json();
  return result.access_token;
}
async function getCommunityAlertParticipants(env) {
  const accessToken = await getFirebaseAccessToken(env);
  const projectId = "wanderspectra-72e32";
  const url =
    `https://firestore.googleapis.com/v1/projects/${projectId}` +
    `/databases/(default)/documents/communityAlertParticipants`;
  const response = await fetch(url, {
    method: "GET",
    headers: {
      Authorization: `Bearer ${accessToken}`
    }
  });
  if (!response.ok) {
    throw new Error(
      `Firestore request failed with status ${response.status}`
    );
  }
  const result = await response.json();
  return result.documents || [];
}

function getEligibleParticipants(
  participants,
  alertLatitude,
  alertLongitude,
  radiusKm
) {
  const now = Date.now();
  const maxLocationAgeMs = 24 * 60 * 60 * 1000;
  if (
    !Number.isFinite(alertLatitude) ||
    !Number.isFinite(alertLongitude) ||
    !Number.isFinite(radiusKm) ||
    radiusKm <= 0
  ) {
    return [];
  }
  return participants.filter((document) => {
    const fields = document.fields || {};
    const optedIn = fields.optedIn?.booleanValue === true;
    const token = fields.fcmToken?.stringValue;
    const latitude = Number(fields.latitude?.doubleValue);
    const longitude = Number(fields.longitude?.doubleValue);
    const locationTimestamp =
      fields.locationUpdatedAt?.timestampValue;
    if (!optedIn || !token || !locationTimestamp) {
      return false;
    }
    if (
      !Number.isFinite(latitude) ||
      !Number.isFinite(longitude) ||
      latitude < -90 ||
      latitude > 90 ||
      longitude < -180 ||
      longitude > 180
    ) {
      return false;
    }
    const locationAge = now - Date.parse(locationTimestamp);
    if (
      !Number.isFinite(locationAge) ||
      locationAge < 0 ||
      locationAge > maxLocationAgeMs
    ) {
      return false;
    }
    const distanceKm = calculateDistanceKm(
      alertLatitude,
      alertLongitude,
      latitude,
      longitude
    );
    return distanceKm <= radiusKm;
  });
}
async function sendCommunityAlertNotification(
    env, fcmToken, alertId, foundSafe = false
) {
  const accessToken = await getFirebaseAccessToken(env);
  const response = await fetch(
    "https://fcm.googleapis.com/v1/projects/wanderspectra-72e32/messages:send",
    {
      method: "POST",
      headers: {
        Authorization: `Bearer ${accessToken}`,
        "Content-Type": "application/json"
      },
      body: JSON.stringify({
        message: {
          token: fcmToken,
          data: {
              type: foundSafe
                  ? "COMMUNITY_ALERT_RESOLVED"
                  : "COMMUNITY_ALERT",
              alertId: alertId
          }
        }
      })
    }
  );
  if (!response.ok) {
    throw new Error(`FCM delivery request failed: ${response.status}`);
  }
  return await response.json();
}

async function getSightingReport(env, reportId) {
  if (!/^[A-Za-z0-9_-]{1,128}$/.test(reportId)) {
    throw new Error("Invalid sighting report ID");
  }
  const accessToken = await getFirebaseAccessToken(env);
  const projectId = "wanderspectra-72e32";
  const url =
    `https://firestore.googleapis.com/v1/projects/${projectId}` +
    `/databases/(default)/documents/sightingReports/${reportId}`;
  const response = await fetch(url, {
    method: "GET",
    headers: {
      Authorization: `Bearer ${accessToken}`
    }
  });
  if (!response.ok) {
    throw new Error("Unable to retrieve sighting report");
  }
  return await response.json();
}
async function verifySightingAlert(env, report) {
  const fields = report.fields || {};
  const alertId = fields.communityAlertId?.stringValue;
  if (!alertId || !/^[A-Za-z0-9_-]{1,128}$/.test(alertId)) {
    throw new Error("Invalid Community Alert ID");
  }
  const accessToken = await getFirebaseAccessToken(env);
  const projectId = "wanderspectra-72e32";
  const url =
    `https://firestore.googleapis.com/v1/projects/${projectId}` +
    `/databases/(default)/documents/communityAlerts/${alertId}`;
  const response = await fetch(url, {
    headers: {
      Authorization: `Bearer ${accessToken}`
    }
  });
  if (!response.ok) {
    throw new Error("Unable to verify Community Alert");
  }
  const alert = await response.json();
  const alertFields = alert.fields || {};
  if (
    alertFields.status?.stringValue !== "ACTIVE" ||
    !alertFields.caregiverId?.stringValue
  ) {
    throw new Error("Sighting does not belong to an active caregiver alert");
  }
  return {
    alertId,
    caregiverId: alertFields.caregiverId.stringValue
  };
}
async function createCaregiverSightingNotification(env, alertId, caregiverId, reportId) {
  const accessToken = await getFirebaseAccessToken(env);
  const projectId = "wanderspectra-72e32";
  const url =
    `https://firestore.googleapis.com/v1/projects/${projectId}` +
    `/databases/(default)/documents/caregiverSightingNotifications?documentId=${encodeURIComponent(reportId)}`;
  const response = await fetch(url, {
    method: "POST",
    headers: {
      Authorization: `Bearer ${accessToken}`,
      "Content-Type": "application/json"
    },
    body: JSON.stringify({
      fields: {
        caregiverId: { stringValue: caregiverId },
        communityAlertId: { stringValue: alertId },
        reportId: { stringValue: reportId },
        createdAt: { timestampValue: new Date().toISOString() }
      }
    })
  });
  if (!response.ok && response.status !== 409) {
    throw new Error(`Unable to create caregiver notification: ${response.status}`);
  }
  return { created: response.ok, alreadyExists: response.status === 409 };
}
function approximateCoordinate(value) {
  return Math.round(value * 100) / 100;
}
async function publishCommunityAlert(env, alertId) {
    const alert = await getActiveCommunityAlert(env, alertId);
    const dryRun = false;

    let browserDistribution;

    try {
        browserDistribution =
           await distributeBrowserCommunityAlert(env, alert, dryRun);

       console.log(
           dryRun
               ? "Browser distribution dry-run results:"
               : "Browser distribution live results:",
           browserDistribution
       );
    } catch (error) {
        console.error(
            "Browser distribution failed:",
            error.message
        );

        browserDistribution = {
            failed: true,
            error: "Browser notification distribution could not be completed."
        };
    }
let androidDistribution;

try {
    androidDistribution =
        await distributeCommunityAlert(env, alertId, dryRun);

    console.log(
        "Android distribution results:",
        androidDistribution
    );
} catch (error) {
    console.error(
        "Android distribution failed:",
        error.message
    );

    androidDistribution = {
        failed: true,
        error: "Android notification distribution could not be completed."
    };
}

    return {
        published: true,
        alreadyExists: true,
        alertId: alert.id,
        dryRun,
        browserDistribution,
        androidDistribution
    };
}

async function getChildProfileForAlert(env, alertId) {
  if (!/^[A-Za-z0-9_-]{1,128}$/.test(alertId)) {
    throw new Error("Invalid Community Alert ID");
  }
  const accessToken = await getFirebaseAccessToken(env);
  const baseUrl =
    "https://firestore.googleapis.com/v1/projects/wanderspectra-72e32/databases/(default)/documents";
  const headers = {
    Authorization: `Bearer ${accessToken}`
  };
const alertResponse = await fetch(
  `${baseUrl}/communityAlerts/${alertId}`,
  { headers }
);
if (!alertResponse.ok) {
  throw new Error("Community Alert not found");
}
const alert = await alertResponse.json();
const fields = alert.fields || {};
const status = fields.status?.stringValue;
const resolvedAt = fields.resolvedAt?.timestampValue;
const resolvedTime = resolvedAt ? Date.parse(resolvedAt) : NaN;
const isVisible = status === "ACTIVE";
if (!isVisible) {
  throw new Error("Community Alert is no longer available");
}
  const caregiverId = fields.caregiverId?.stringValue;
  const childId = fields.childId?.stringValue;
  if (
    !caregiverId ||
    !childId ||
    !/^[A-Za-z0-9_-]{1,128}$/.test(caregiverId) ||
    !/^[A-Za-z0-9_-]{1,128}$/.test(childId)
  ) {
    throw new Error("Invalid child profile reference");
  }
  const profileResponse = await fetch(
    `${baseUrl}/caregivers/${caregiverId}/children/${childId}`,
    { headers }
  );
  if (!profileResponse.ok) {
    throw new Error("Child Profile not found");
  }
  const profileDocument = await profileResponse.json();
  const allowedFields = [
    "fullName",
    "preferredName",
    "birthdate",
    "photoUrl",
    "height",
    "weight",
    "hairColor",
    "eyeColor",
    "communicationStyle",
    "helpfulCommunicationInfo",
    "sensorySensitivities",
    "elopementTriggers",
    "calmingStrategies",
    "safetyConcerns",
    "allergies",
    "medicalConsiderations",
    "criticalInformation"
  ];
  const profile = {};
  for (const field of allowedFields) {
    profile[field] =
      profileDocument.fields?.[field]?.stringValue ?? "";
  }
  return profile;
}
async function getActiveCommunityAlert(env, alertId) {
  if (!/^[A-Za-z0-9_-]{1,128}$/.test(alertId)) {
    throw new Error("Invalid alert ID");
  }
  const accessToken = await getFirebaseAccessToken(env);
  const projectId = "wanderspectra-72e32";
  const url =
    `https://firestore.googleapis.com/v1/projects/${projectId}` +
    `/databases/(default)/documents/communityAlerts/${alertId}`;
  const response = await fetch(url, {
    method: "GET",
    headers: {
      Authorization: `Bearer ${accessToken}`
    }
  });
  if (!response.ok) {
    throw new Error(`Unable to retrieve alert: ${response.status}`);
  }
  const document = await response.json();
  const fields = document.fields || {};
  if (fields.status?.stringValue !== "ACTIVE") {
    throw new Error("Community Alert is not active");
  }
  const latitude = Number(fields.latitude?.doubleValue);
  const longitude = Number(fields.longitude?.doubleValue);
  const radiusKm = Number(fields.alertRadiusKm?.doubleValue);
  if (
    !fields.latitude ||
    !fields.longitude ||
    !fields.alertRadiusKm ||
    !Number.isFinite(latitude) ||
    !Number.isFinite(longitude) ||
    latitude < -90 ||
    latitude > 90 ||
    longitude < -180 ||
    longitude > 180 ||
    !Number.isFinite(radiusKm) ||
    radiusKm <= 0 ||
    radiusKm > 50
  ) {
    throw new Error("Invalid Community Alert geographic settings");
  }
  return {
    id: alertId,
    latitude,
    longitude,
    radiusKm
  };
}
async function distributeBrowserCommunityAlert(
    env,
    alert,
    dryRun = true
) {
    const eligible = await getEligibleBrowserSubscribers(
        env,
        alert.latitude,
        alert.longitude,
        alert.radiusKm
    );

    const result = {
        eligibleSubscribers: eligible.length,
        notificationsSent: 0,
        notificationsFailed: 0,
        duplicatesSkipped: 0,
        optedOutSkipped: 0
    };
    if (dryRun) {
        return result;
    }
   for (const subscription of eligible) {
            const activeSubscription = await env.DB.prepare(`
            SELECT id
            FROM browser_subscriptions
            WHERE id = ?
            AND opted_in = 1
        `).bind(subscription.id).first();
        if (!activeSubscription) {
            result.optedOutSkipped++;
            continue;
        }
        const claimed = await claimWebPushDelivery(
            env,
            alert.id,
            subscription.id
        );
        if (!claimed) {
            const existingDelivery = await env.DB.prepare(`
                SELECT status
                FROM web_push_deliveries
                WHERE alert_id = ?
                    AND subscription_id = ?
            `).bind(alert.id, subscription.id).first();

            if (existingDelivery?.status === "SENT") {
                result.duplicatesSkipped++;
            } else {
                result.notificationsFailed++;
            }

            continue;
        }
        let deliveryStatus = "FAILED";
        try {
            await sendCommunityWebPush(
                env,
                alert.id,
                subscription
            );
            deliveryStatus = "SENT";
            result.notificationsSent++;
        } catch (error) {
            deliveryStatus = error.retryable === true
                ? "RETRYABLE"
                : "FAILED";

            result.notificationsFailed++;

            console.error(
                "Community Web Push delivery failed:",
                subscription.id,
                error.message
            );
        }
        await updateWebPushDeliveryStatus(
            env,
            alert.id,
            subscription.id,
            deliveryStatus
        );
    }
    return result;
}

async function sendCommunityWebPush(
    env, alertId, subscription, foundSafe = false
) {
    const vapid = {
        subject: env.VAPID_SUBJECT,
        publicKey: env.VAPID_PUBLIC_KEY,
        privateKey: env.VAPID_PRIVATE_KEY
    };
    const pushSubscription = {
        endpoint: subscription.endpoint,
        expirationTime: null,
        keys: {
            p256dh: subscription.p256dh,
            auth: subscription.auth
        }
    };
   const message = {
       data: JSON.stringify({
           title: foundSafe
               ? "WanderSpectra - Child Found Safe"
               : "WanderSpectra Community Alert",
           body: foundSafe
               ? "The child previously reported missing has been found safe. Thank you for helping keep our community safe."
               : "A child has been reported missing near your location. Tap to view the Community Alert.",
           type: foundSafe
               ? "COMMUNITY_ALERT_RESOLVED"
               : "COMMUNITY_ALERT",
           alertId: alertId,
           url: "/?alertId=" + encodeURIComponent(alertId)
       }),
       options: {
           ttl: 300
       }
   };
    const pushPayload = await buildPushPayload(
        message,
        pushSubscription,
        vapid
    );
   const response = await fetch(
       pushSubscription.endpoint,
       {
           ...pushPayload,
           redirect: "manual"
       }
   );
    if (response.status === 404 || response.status === 410) {
        await deactivateBrowserSubscription(
            env,
            subscription.id
        );
    }
    if (!response.ok) {
        const error = new Error(
            "Web Push rejected: " + response.status
        );

        error.pushStatus = response.status;
       const retryAfter = response.headers.get("Retry-After");

       error.retryable =
           response.status === 429 &&
           (
               retryAfter === null ||
               (/^\d+$/.test(retryAfter.trim()) &&
                   Number(retryAfter) <= 60)
           );

        throw error;
    }
    return true;
}
async function deactivateBrowserSubscription(env, subscriptionId) {
    await env.DB.prepare(`
        UPDATE browser_subscriptions
        SET opted_in = 0,
            deactivation_reason = 'EXPIRED',
            updated_at = CURRENT_TIMESTAMP
        WHERE id = ?
            AND opted_in = 1
    `).bind(subscriptionId).run();
}

async function updateWebPushDeliveryStatus(
    env,
    alertId,
    subscriptionId,
    status
) {
    if (!["SENT", "FAILED", "RETRYABLE"].includes(status)) {
        throw new Error("Invalid Web Push delivery status");
    }
    await env.DB.prepare(`
        UPDATE web_push_deliveries
        SET status = ?,
            updated_at = CURRENT_TIMESTAMP
        WHERE alert_id = ?
        AND subscription_id = ?
        AND status = 'PENDING'
    `).bind(
        status,
        alertId,
        subscriptionId
    ).run();
}
async function claimWebPushDelivery(env, alertId, subscriptionId) {
    const result = await env.DB.prepare(`
        INSERT INTO web_push_deliveries (
            alert_id,
            subscription_id,
            status,
            attempt_count
        )
        VALUES (?, ?, 'PENDING', 1)
        ON CONFLICT (alert_id, subscription_id)
        DO UPDATE SET
            status = 'PENDING',
            attempt_count = attempt_count + 1,
            updated_at = CURRENT_TIMESTAMP
        WHERE web_push_deliveries.status = 'RETRYABLE'
            AND web_push_deliveries.attempt_count < 3
            AND web_push_deliveries.updated_at
                <= datetime('now', '-60 seconds')
    `).bind(alertId, subscriptionId).run();

    return result.meta.changes === 1;
}
async function getEligibleBrowserSubscribers(
    env,
    alertLatitude,
    alertLongitude,
    radiusKm
) {
    const result = await env.DB.prepare(`
        SELECT id, endpoint, p256dh, auth,
               latitude, longitude
        FROM browser_subscriptions
        WHERE opted_in = 1
    `).all();

    return (result.results || []).filter(subscription => {
        if (subscription.latitude == null ||
            subscription.longitude == null) {
            return false;
        }

        const latitude = Number(subscription.latitude);
        const longitude = Number(subscription.longitude);

        if (
            !subscription.endpoint ||
            !subscription.p256dh ||
            !subscription.auth ||
            !Number.isFinite(latitude) ||
            !Number.isFinite(longitude) ||
            latitude < -90 ||
            latitude > 90 ||
            longitude < -180 ||
            longitude > 180
        ) {
            return false;
        }

        const distanceKm = calculateDistanceKm(
            latitude,
            longitude,
            alertLatitude,
            alertLongitude
        );

        return distanceKm <= radiusKm;
    });
}
async function claimFoundSafeDelivery(
    env, alertId, recipientId, channel
) {
    const result = await env.DB.prepare(`
        INSERT INTO found_safe_deliveries (
            alert_id,
            recipient_id,
            channel,
            status
        )
        VALUES (?, ?, ?, 'PENDING')
        ON CONFLICT (alert_id, recipient_id, channel)
        DO NOTHING
    `).bind(alertId, recipientId, channel).run();

    return result.meta.changes === 1;
}

async function updateFoundSafeDeliveryStatus(
    env, alertId, recipientId, channel, status
) {
    if (!["SENT", "FAILED"].includes(status)) {
        throw new Error("Invalid Found Safe delivery status");
    }

    await env.DB.prepare(`
        UPDATE found_safe_deliveries
        SET status = ?,
            updated_at = CURRENT_TIMESTAMP
        WHERE alert_id = ?
            AND recipient_id = ?
            AND channel = ?
            AND status = 'PENDING'
    `).bind(
        status,
        alertId,
        recipientId,
        channel
    ).run();
}

async function getFoundSafeBrowserRecipients(env, alertId) {
    const result = await env.DB.prepare(`
        SELECT
            s.id,
            s.endpoint,
            s.p256dh,
            s.auth
        FROM web_push_deliveries AS d
        INNER JOIN browser_subscriptions AS s
            ON d.subscription_id = s.id
        WHERE d.alert_id = ?
            AND d.status = 'SENT'
            AND s.opted_in = 1
    `).bind(alertId).all();

    return result.results || [];
}

async function getFoundSafeAndroidRecipients(env, alertId) {
    const result = await env.DB.prepare(`
        SELECT participant_id
        FROM android_push_deliveries
        WHERE alert_id = ?
            AND status = 'SENT'
    `).bind(alertId).all();

    const recipientIds = new Set(
        (result.results || []).map(row => row.participant_id)
    );

    if (recipientIds.size === 0) {
        return [];
    }

    const participants = await getCommunityAlertParticipants(env);

    return participants.filter(participant => {
        const participantId = participant.name?.split("/").pop();
        const fields = participant.fields || {};

        return recipientIds.has(participantId) &&
            fields.optedIn?.booleanValue === true &&
            Boolean(fields.fcmToken?.stringValue);
    });
}

async function distributeBrowserFoundSafe(env, alertId, dryRun = true) {
    const recipients = await getFoundSafeBrowserRecipients(env, alertId);

    const result = {
        eligibleRecipients: recipients.length,
        notificationsSent: 0,
        notificationsFailed: 0,
        duplicatesSkipped: 0,
        optedOutSkipped: 0
    };

    if (dryRun) {
        return result;
    }

    for (const recipient of recipients) {
        const currentSubscription = await env.DB.prepare(`
            SELECT id, endpoint, p256dh, auth
            FROM browser_subscriptions
            WHERE id = ?
                AND opted_in = 1
        `).bind(recipient.id).first();

        if (!currentSubscription) {
            result.optedOutSkipped++;
            continue;
        }

        const claimed = await claimFoundSafeDelivery(
            env, alertId, recipient.id, "BROWSER"
        );

        if (!claimed) {
            result.duplicatesSkipped++;
            continue;
        }

        let deliveryStatus = "FAILED";

        try {
            await sendCommunityWebPush(
                env, alertId, currentSubscription, true
            );

            deliveryStatus = "SENT";
            result.notificationsSent++;
        } catch (error) {
            result.notificationsFailed++;

            console.error(
                "Browser Found Safe notification failed:",
                error.message
            );
        }

        await updateFoundSafeDeliveryStatus(
            env,
            alertId,
            recipient.id,
            "BROWSER",
            deliveryStatus
        );
    }

    return result;
}

async function distributeAndroidFoundSafe(env, alertId, dryRun = true) {
    const recipients = await getFoundSafeAndroidRecipients(env, alertId);

    const result = {
        eligibleRecipients: recipients.length,
        notificationsSent: 0,
        notificationsFailed: 0,
        duplicatesSkipped: 0,
        optedOutSkipped: 0
    };

    if (dryRun) {
        return result;
    }

    for (const recipient of recipients) {
        const participantId = recipient.name?.split("/").pop();

        const currentParticipants =
            await getCommunityAlertParticipants(env);

        const currentParticipant = currentParticipants.find(
            participant => participant.name === recipient.name
        );

        const fields = currentParticipant?.fields || {};
        const token = fields.fcmToken?.stringValue;

        if (fields.optedIn?.booleanValue !== true || !token) {
            result.optedOutSkipped++;
            continue;
        }

        const claimed = await claimFoundSafeDelivery(
            env, alertId, participantId, "ANDROID"
        );

        if (!claimed) {
            result.duplicatesSkipped++;
            continue;
        }

        let deliveryStatus = "FAILED";

        try {
            await sendCommunityAlertNotification(
                env, token, alertId, true
            );

            deliveryStatus = "SENT";
            result.notificationsSent++;
        } catch (error) {
            result.notificationsFailed++;

            console.error(
                "Android Found Safe notification failed:",
                error.message
            );
        }

        await updateFoundSafeDeliveryStatus(
            env,
            alertId,
            participantId,
            "ANDROID",
            deliveryStatus
        );
    }

    return result;
}

async function distributeFoundSafeNotifications(
    env, alertId, dryRun = true
) {
    let browserDistribution;
    let androidDistribution;

    try {
        browserDistribution = await distributeBrowserFoundSafe(
            env, alertId, dryRun
        );
    } catch (error) {
        console.error(
            "Browser Found Safe distribution failed:",
            error.message
        );

        browserDistribution = { failed: true };
    }

    try {
        androidDistribution = await distributeAndroidFoundSafe(
            env, alertId, dryRun
        );
    } catch (error) {
        console.error(
            "Android Found Safe distribution failed:",
            error.message
        );

        androidDistribution = { failed: true };
    }

    const result = {
        alertId,
        dryRun,
        browserDistribution,
        androidDistribution
    };

    console.log("Found Safe distribution results:", result);

    return result;
}

async function claimAndroidPushDelivery(env, alertId, participantId) {
    const result = await env.DB.prepare(`
        INSERT INTO android_push_deliveries (
            alert_id,
            participant_id,
            status
        )
        VALUES (?, ?, 'PENDING')
        ON CONFLICT (alert_id, participant_id) DO NOTHING
    `).bind(alertId, participantId).run();

    return result.meta.changes === 1;
}

async function updateAndroidPushDeliveryStatus(
    env, alertId, participantId, status
) {
    if (!["SENT", "FAILED"].includes(status)) {
        throw new Error("Invalid Android delivery status");
    }

    await env.DB.prepare(`
        UPDATE android_push_deliveries
        SET status = ?,
            updated_at = CURRENT_TIMESTAMP
        WHERE alert_id = ?
            AND participant_id = ?
            AND status = 'PENDING'
    `).bind(status, alertId, participantId).run();
}

async function distributeCommunityAlert(env, alertId, dryRun = true) {
  const alert = await getActiveCommunityAlert(env, alertId);
  const participants = await getCommunityAlertParticipants(env);
  const eligible = getEligibleParticipants(
    participants,
    alert.latitude,
    alert.longitude,
    alert.radiusKm
  );
  const result = {
      mode: dryRun ? "dry-run" : "live",
      alertId,
      totalParticipants: participants.length,
      eligibleParticipants: eligible.length,
      notificationsSent: 0,
      notificationsFailed: 0,
      duplicatesSkipped: 0,
      optedOutSkipped: 0,
      privacyVerified: true
  };
  if (dryRun) {
      return result;
  }
  for (const participant of eligible) {
      const participantId = participant.name?.split("/").pop();
          if (!participantId) {
          result.notificationsFailed++;
          continue;
      }

      const currentParticipants =
          await getCommunityAlertParticipants(env);

      const currentParticipant = currentParticipants.find(
          document => document.name === participant.name
      );

      const currentAlert =
          await getActiveCommunityAlert(env, alertId);

      const stillEligible = currentParticipant &&
          getEligibleParticipants(
              [currentParticipant],
              currentAlert.latitude,
              currentAlert.longitude,
              currentAlert.radiusKm
          ).length === 1;

      if (!stillEligible) {
          result.optedOutSkipped++;
          continue;
      }

      const claimed = await claimAndroidPushDelivery(
          env,
          alertId,
          participantId
      );

      if (!claimed) {
          const existingDelivery = await env.DB.prepare(`
              SELECT status
              FROM android_push_deliveries
              WHERE alert_id = ?
                  AND participant_id = ?
          `).bind(alertId, participantId).first();

          if (existingDelivery?.status === "SENT") {
              result.duplicatesSkipped++;
          } else {
              result.notificationsFailed++;
          }

          continue;
      }

      let deliveryStatus = "FAILED";

      try {
          await sendCommunityAlertNotification(
              env,
              currentParticipant.fields.fcmToken.stringValue,
              alertId
          );

          deliveryStatus = "SENT";
          result.notificationsSent++;
      } catch (error) {
          result.notificationsFailed++;

          console.error(
              "Android Community Alert delivery failed:",
              error.message
          );
      }

      await updateAndroidPushDeliveryStatus(
          env,
          alertId,
          participantId,
          deliveryStatus
      );
  }

  return result;
}

async function verifyFirebaseUser(request, env) {
  const authorization = request.headers.get("Authorization");
  if (!authorization?.startsWith("Bearer ")) {
    throw new Error("Missing Firebase authentication token");
  }
  const idToken = authorization.slice(7).trim();
  if (!idToken) {
    throw new Error("Empty Firebase authentication token");
  }
  const apiKey = env.FIREBASE_WEB_API_KEY;
  if (!apiKey) {
    throw new Error("Firebase API key is not configured");
  }
  const response = await fetch(
    `https://identitytoolkit.googleapis.com/v1/accounts:lookup?key=${encodeURIComponent(apiKey)}`,
    {
      method: "POST",
      headers: {
        "Content-Type": "application/json"
      },
      body: JSON.stringify({
        idToken
      })
    }
  );
  if (!response.ok) {
  const errorBody = await response.json().catch(() => ({}));
  console.error("Firebase token verification failed", {
    status: response.status,
    errorCode: errorBody.error?.status,
    errorMessage: errorBody.error?.message
  });
  throw new Error("Invalid Firebase authentication token");
}
  const result = await response.json();
  const user = result.users?.[0];
  if (!user?.localId || user.disabled === true) {
    throw new Error("Firebase user is not authorized");
  }
  return user.localId;
}
async function verifyCommunitySubscriber(request, env) {
    const uid = await verifyFirebaseUser(request, env);
    const idToken = request.headers
        .get("Authorization")
        .slice(7)
        .trim();
    const response = await fetch(
        `https://identitytoolkit.googleapis.com/v1/accounts:lookup?key=${encodeURIComponent(env.FIREBASE_WEB_API_KEY)}`,
        {
            method: "POST",
            headers: {
                "Content-Type": "application/json"
            },
            body: JSON.stringify({ idToken })
        }
    );
    if (!response.ok) {
        throw new Error("Unable to verify subscriber");
    }
    const data = await response.json();
    const user = data.users?.[0];
    const tokenPayload = JSON.parse(
        atob(
            idToken.split(".")[1]
                .replace(/-/g, "+")
                .replace(/_/g, "/")
                .padEnd(
                    Math.ceil(idToken.split(".")[1].length / 4) * 4,
                    "="
                )
        )
    );
if (tokenPayload.firebase?.sign_in_provider !== "phone") {
    throw new Error("Phone authentication required");
}
if (
    !user ||
    user.localId !== uid ||
    user.disabled === true ||
    !user.phoneNumber
) {
        throw new Error("Verified phone number required");
    }
    return uid;
}
// Public, read-only sighting data for an ACTIVE Community Alert.
// Never return reporter IDs or unrelated Firestore fields.
async function getPublicCommunitySightings(env, alertId) {
  const accessToken = await getFirebaseAccessToken(env);
  const base = "https://firestore.googleapis.com/v1/projects/wanderspectra-72e32/databases/(default)/documents";
  const headers = { Authorization: `Bearer ${accessToken}` };
  const alertResponse = await fetch(`${base}/communityAlerts/${alertId}`, { headers });
  if (alertResponse.status === 404) return { status: 404, sightings: [] };
  if (!alertResponse.ok) throw new Error(`Alert lookup failed: ${alertResponse.status}`);
  const alert = await alertResponse.json();
  if (alert.fields?.status?.stringValue !== "ACTIVE") {
    return { status: 404, sightings: [] };
  }
  const response = await fetch(`${base}:runQuery`, {
    method: "POST",
    headers: { ...headers, "Content-Type": "application/json" },
    body: JSON.stringify({
      structuredQuery: {
        from: [{ collectionId: "sightingReports" }],
        where: {
          fieldFilter: {
            field: { fieldPath: "communityAlertId" },
            op: "EQUAL",
            value: { stringValue: alertId }
          }
        },
        limit: 100
      }
    })
  });
  if (!response.ok) throw new Error(`Sighting query failed: ${response.status}`);
  const results = await response.json();
  const sightings = results.flatMap(({ document }) => {
    if (!document) return [];
    const f = document.fields || {};
    const latField = f.latitude;
    const lonField = f.longitude;
    if (!latField || !lonField) return [];
    const latitude = Number(latField.doubleValue ?? latField.integerValue);
    const longitude = Number(lonField.doubleValue ?? lonField.integerValue);
    if (!Number.isFinite(latitude) || latitude < -90 || latitude > 90 ||
        !Number.isFinite(longitude) || longitude < -180 || longitude > 180) return [];
    return [{
      id: document.name.split("/").pop(),
      latitude,
      longitude,
      locationDescription: f.locationDescription?.stringValue || "",
      sightingTime: f.sightingTime?.timestampValue || f.sightingTime?.stringValue || null,
      direction: f.direction?.stringValue || "",
      details: f.details?.stringValue || "",
      submittedAt: f.submittedAt?.timestampValue || null
    }];
  });
  sightings.sort((a, b) => Date.parse(b.sightingTime || b.submittedAt || 0) - Date.parse(a.sightingTime || a.submittedAt || 0));
  return { status: 200, sightings };
}
// Public sighting submissions require a valid Cloudflare Turnstile token.
async function verifyPublicSightingTurnstile(env, token, request) {
  if (!env.TURNSTILE_SECRET_KEY || typeof token !== "string" || token.length > 2048 || !token) return false;
  const form = new URLSearchParams({ secret: env.TURNSTILE_SECRET_KEY, response: token });
  const ip = request.headers.get("CF-Connecting-IP");
  if (ip) form.set("remoteip", ip);
  const result = await fetch("https://challenges.cloudflare.com/turnstile/v0/siteverify", {
    method: "POST", body: form
  });
  if (!result.ok) return false;
  const data = await result.json();
  return data.success === true && data.hostname === "wanderspectra-community.pages.dev";
}
async function createPublicSighting(env, body) {
  const alertId = body.alertId;
  const accessToken = await getFirebaseAccessToken(env);
  const base = "https://firestore.googleapis.com/v1/projects/wanderspectra-72e32/databases/(default)/documents";
  const headers = { Authorization: `Bearer ${accessToken}`, "Content-Type": "application/json" };
  const alertResponse = await fetch(`${base}/communityAlerts/${encodeURIComponent(alertId)}`, { headers });
  if (!alertResponse.ok) return { status: 404 };
  const alert = await alertResponse.json();
  const fields = alert.fields || {};
  const caregiverId = fields.caregiverId?.stringValue;
  if (fields.status?.stringValue !== "ACTIVE" || !caregiverId || !/^[A-Za-z0-9_-]{1,128}$/.test(caregiverId)) return { status: 409 };
  const sightingTime = new Date(body.sightingTime).toISOString();
  const reportFields = {
    communityAlertId: { stringValue: alertId },
    reporterId: { stringValue: "PUBLIC_ANONYMOUS" },
    latitude: { doubleValue: body.latitude },
    longitude: { doubleValue: body.longitude },
    locationDescription: { stringValue: body.locationDescription.trim() },
    sightingTime: { timestampValue: sightingTime },
    direction: { stringValue: body.direction.trim() },
    details: { stringValue: (body.details || "").trim() },
    submittedAt: { timestampValue: new Date().toISOString() },
    source: { stringValue: "PUBLIC_WEBSITE" }
  };
  const reportId = crypto.randomUUID();
  reportFields.id = { stringValue: reportId };
  const saveResponse = await fetch(`${base}/sightingReports?documentId=${encodeURIComponent(reportId)}`, {
    method: "POST", headers, body: JSON.stringify({ fields: reportFields })
  });
  if (!saveResponse.ok) throw new Error(`Unable to save public sighting: ${saveResponse.status}`);
  // A saved report remains successful even if caregiver notification is temporarily unavailable.
  let notificationCreated = false;
  try {
    const result = await createCaregiverSightingNotification(env, alertId, caregiverId, reportId);
    notificationCreated = result.created || result.alreadyExists;
  } catch (error) {
    console.error("Public sighting saved but caregiver notification failed:", error.message);
  }
  return { status: 201, reportId, notificationCreated };
}
export default {
  async fetch(request, env, ctx) {
    const url = new URL(request.url);
if (url.pathname === "/test-web-push") {
    const origin = request.headers.get("Origin");
    const allowedOrigins = [
        "https://wanderspectra-community.pages.dev",
        "http://localhost:8000"
    ];
    if (!allowedOrigins.includes(origin)) {
        return Response.json(
            { error: "Origin not allowed" },
            { status: 403 }
        );
    }
    const headers = {
        "Access-Control-Allow-Origin": origin,
        "Access-Control-Allow-Methods": "POST, OPTIONS",
        "Access-Control-Allow-Headers":
            "Authorization, Content-Type, X-Subscription-ID",
        "Cache-Control": "no-store",
        "Vary": "Origin"
    };
    if (request.method === "OPTIONS") {
        return new Response(null, { status: 204, headers });
    }
    if (request.method !== "POST") {
        return Response.json(
            { error: "Method not allowed" },
            { status: 405, headers }
        );
    }
    let uid;
    try {
        uid = await verifyCommunitySubscriber(request, env);
    } catch (error) {
        return Response.json(
            { error: "Unauthorized" },
            { status: 401, headers }
        );
    }
  const subscriptionId = request.headers.get("X-Subscription-ID");
  if (!subscriptionId) {
      return Response.json(
          { error: "Subscription ID required" },
          { status: 400, headers }
      );
  }
 const subscription = await env.DB.prepare(`
     SELECT id, endpoint, p256dh, auth,
            opted_in, deactivation_reason
     FROM browser_subscriptions
     WHERE id = ?
         AND firebase_uid = ?
 `).bind(subscriptionId, uid).first();

 if (
     subscription?.opted_in === 0 &&
     subscription?.deactivation_reason === "EXPIRED"
 ) {
     return Response.json(
         {
             error: "Your notification subscription has expired. Please enable notifications again.",
             code: "SUBSCRIPTION_EXPIRED"
         },
         { status: 410, headers }
     );
 }

 if (!subscription || subscription.opted_in !== 1) {
     return Response.json(
         { error: "Subscription not found" },
         { status: 404, headers }
     );
 }

const vapid = {
    subject: env.VAPID_SUBJECT,
    publicKey: env.VAPID_PUBLIC_KEY,
    privateKey: env.VAPID_PRIVATE_KEY
};
const pushSubscription = {
    endpoint: subscription.endpoint,
    expirationTime: null,
    keys: {
        p256dh: subscription.p256dh,
        auth: subscription.auth
    }
};
const message = {
    data: JSON.stringify({
        title: "WanderSpectra Test",
        body: "Your Community Alert notifications are working!",
        type: "TEST_NOTIFICATION"
    }),
    options: {
        ttl: 60
    }
};
const now = Date.now();
const rateLimitResult = await env.DB.prepare(`
    INSERT INTO web_push_test_limits (
        subscription_id,
        last_test_at
    )
    VALUES (?, ?)
    ON CONFLICT(subscription_id) DO UPDATE SET
        last_test_at = excluded.last_test_at
    WHERE last_test_at <= excluded.last_test_at - 60000
`).bind(subscription.id, now).run();
if (rateLimitResult.meta?.changes !== 1) {
    return Response.json(
        { error: "Please wait 60 seconds before testing again" },
        { status: 429, headers }
    );
}
let pushPayload;
try {
    pushPayload = await buildPushPayload(
        message,
        pushSubscription,
        vapid
    );
} catch (error) {
    console.error("Web Push payload creation failed:", error);
    return Response.json(
        { error: "Unable to prepare push notification" },
        { status: 500, headers }
    );
}
let pushResponse;
try {
   pushResponse = await fetch(
       pushSubscription.endpoint,
       {
           ...pushPayload,
           redirect: "manual"
       }
   );
} catch (error) {
    console.error("Web Push delivery failed:", error);
    return Response.json(
        { error: "Unable to contact the push service" },
        { status: 502, headers }
    );
}
if (pushResponse.status === 404 || pushResponse.status === 410) {
    await deactivateBrowserSubscription(env, subscription.id);

    return Response.json(
        {
            error: "Your notification subscription has expired. Please enable notifications again.",
            code: "SUBSCRIPTION_EXPIRED"
        },
        { status: 410, headers }
    );
}
if (!pushResponse.ok) {
    console.error(
        "Web Push rejected:",
        pushResponse.status
    );
    return Response.json(
        { error: "Push service rejected the notification" },
        { status: 502, headers }
    );
}
  return Response.json(
      {
          success: true,
          message: "Test notification accepted by push service",
          pushStatus: pushResponse.status
      },
      { headers }
  );
}
if (url.pathname === "/unsubscribe-web-push") {
    const origin = request.headers.get("Origin");
    const allowedOrigins = [
        "https://wanderspectra-community.pages.dev",
        "http://localhost:8000"
    ];
    if (!allowedOrigins.includes(origin)) {
        return Response.json(
            { error: "Origin not allowed" },
            { status: 403 }
        );
    }
    const headers = {
        "Access-Control-Allow-Origin": origin,
        "Access-Control-Allow-Methods": "POST, OPTIONS",
        "Access-Control-Allow-Headers": "Authorization, Content-Type",
        "Cache-Control": "no-store",
        "Vary": "Origin"
    };
    if (request.method === "OPTIONS") {
        return new Response(null, {
            status: 204,
            headers
        });
    }
    if (request.method !== "POST") {
        return Response.json(
            { error: "Method not allowed" },
            { status: 405, headers }
        );
    }
    let uid;
    try {
        uid = await verifyCommunitySubscriber(request, env);
    } catch {
        return Response.json(
            { error: "Unauthorized" },
            { status: 401, headers }
        );
    }
    try {
        const body = await request.json();
        const subscriptionId = body?.subscriptionId;
        if (
            typeof subscriptionId !== "string" ||
            !subscriptionId ||
            subscriptionId.length > 128
        ) {
            return Response.json(
                { error: "Invalid subscription ID" },
                { status: 400, headers }
            );
        }
        await env.DB.prepare(`
            UPDATE browser_subscriptions
            SET opted_in = 0,
                deactivation_reason = 'UNSUBSCRIBED',
                updated_at = CURRENT_TIMESTAMP
            WHERE id = ?
                AND firebase_uid = ?
        `).bind(subscriptionId, uid).run();
        return Response.json(
            { success: true },
            { headers }
        );
    } catch (error) {
        console.error("Unsubscribe failed:", error.message);
        return Response.json(
            { error: "Unable to unsubscribe" },
            { status: 500, headers }
        );
    }
}
if (url.pathname === "/web-push-status") {
    const origin = request.headers.get("Origin");
    const allowedOrigins = [
        "https://wanderspectra-community.pages.dev",
        "http://localhost:8000"
    ];
    if (!allowedOrigins.includes(origin)) {
        return Response.json(
            { error: "Origin not allowed" },
            { status: 403 }
        );
    }
    const headers = {
        "Access-Control-Allow-Origin": origin,
        "Access-Control-Allow-Methods": "POST, OPTIONS",
        "Access-Control-Allow-Headers": "Authorization, Content-Type",
        "Cache-Control": "no-store",
        "Vary": "Origin"
    };
    if (request.method === "OPTIONS") {
        return new Response(null, { status: 204, headers });
    }
    if (request.method !== "POST") {
        return Response.json(
            { error: "Method not allowed" },
            { status: 405, headers }
        );
    }
    let uid;
    try {
        uid = await verifyCommunitySubscriber(request, env);
    } catch {
        return Response.json(
            { error: "Unauthorized" },
            { status: 401, headers }
        );
    }
    try {
        const body = await request.json();
        const endpoint = body?.endpoint;
        if (typeof endpoint !== "string" ||
            !endpoint || endpoint.length > 2048) {
            return Response.json(
                { error: "Invalid subscription endpoint" },
                { status: 400, headers }
            );
        }
       const subscription = await env.DB.prepare(`
           SELECT id, community_label, opted_in, deactivation_reason
           FROM browser_subscriptions
           WHERE endpoint = ?
               AND firebase_uid = ?
       `).bind(endpoint, uid).first();

       const isSubscribed = subscription?.opted_in === 1;

       const isExpired =
           subscription?.opted_in === 0 &&
           subscription?.deactivation_reason === "EXPIRED";

       return Response.json(
           {
               subscribed: isSubscribed,
               expired: isExpired,
               subscriptionId: isSubscribed ? subscription.id : null,
               communityLabel: isSubscribed ? subscription.community_label : null
           },
           { headers }
       );
    } catch (error) {
        console.error("Subscription status check failed:", error.message);
        return Response.json(
            { error: "Unable to check subscription status" },
            { status: 500, headers }
        );
    }
}

if (url.pathname === "/search-community-location") {
    const origin = request.headers.get("Origin");

    const allowedOrigins = [
        "https://wanderspectra-community.pages.dev",
        "http://localhost:8000"
    ];

    if (!allowedOrigins.includes(origin)) {
        return Response.json(
            { error: "Origin not allowed" },
            { status: 403 }
        );
    }

    const headers = {
        "Access-Control-Allow-Origin": origin,
        "Access-Control-Allow-Methods": "POST, OPTIONS",
        "Access-Control-Allow-Headers": "Authorization, Content-Type",
        "Cache-Control": "no-store",
        "Vary": "Origin"
    };

    if (request.method === "OPTIONS") {
        return new Response(null, {
            status: 204,
            headers
        });
    }

    if (request.method !== "POST") {
        return Response.json(
            { error: "Method not allowed" },
            { status: 405, headers }
        );
    }

    let uid;

    try {
        uid = await verifyCommunitySubscriber(request, env);
    } catch {
        return Response.json(
            { error: "Unauthorized" },
            { status: 401, headers }
        );
    }

    let body;

    try {
        body = await request.json();
    } catch {
        return Response.json(
            { error: "Invalid JSON" },
            { status: 400, headers }
        );
    }

    const query = typeof body?.query === "string"
        ? body.query.trim()
        : "";

    if (query.length < 2 || query.length > 150) {
        return Response.json(
            { error: "Invalid location search" },
            { status: 400, headers }
        );
    }

    if (!env.GEOAPIFY_API_KEY) {
        return Response.json(
            { error: "Location search is unavailable" },
            { status: 503, headers }
        );
    }

    try {
    const now = Date.now();

    const rateLimitResult = await env.DB.prepare(`
        INSERT INTO community_location_search_limits (
            firebase_uid,
            last_search_at
        )
        VALUES (?, ?)
        ON CONFLICT(firebase_uid) DO UPDATE SET
            last_search_at = excluded.last_search_at
        WHERE last_search_at <= excluded.last_search_at - 5000
    `).bind(uid, now).run();

    if (rateLimitResult.meta?.changes !== 1) {
        return Response.json(
            { error: "Please wait five seconds before searching again." },
            { status: 429, headers }
        );
    }

    const usageDate = new Date().toISOString().slice(0, 10);

    const dailyLimitResult = await env.DB.prepare(`
        INSERT INTO community_location_daily_usage (
            usage_date,
            search_count
        )
        VALUES (?, 1)
        ON CONFLICT(usage_date) DO UPDATE SET
            search_count = search_count + 1
        WHERE search_count < 2500
    `).bind(usageDate).run();

    if (dailyLimitResult.meta?.changes !== 1) {
        return Response.json(
            {
                error: "The daily location search limit has been reached. Please try again tomorrow or use your current location."
            },
            { status: 429, headers }
        );
    }
        const searchUrl = new URL(
            "https://api.geoapify.com/v1/geocode/search"
        );

        searchUrl.searchParams.set("text", query);
        searchUrl.searchParams.set("filter", "countrycode:us");
        searchUrl.searchParams.set("limit", "5");
        searchUrl.searchParams.set("format", "json");
        searchUrl.searchParams.set("apiKey", env.GEOAPIFY_API_KEY);

        const response = await fetch(searchUrl.toString(), {
            redirect: "manual"
        });

        if (!response.ok) {
            return Response.json(
                { error: "Location search service unavailable" },
                { status: 502, headers }
            );
        }

        const data = await response.json();

        const results = (data.results || [])
            .filter(result =>
             ["city", "suburb", "district", "postcode", "village", "town", "hamlet"]
                    .includes(result.result_type) &&
                typeof result.formatted === "string" &&
                result.country_code === "us" &&
                Number.isFinite(result.lat) &&
                Number.isFinite(result.lon) &&
                result.lat >= -90 &&
                result.lat <= 90 &&
                result.lon >= -180 &&
                result.lon <= 180
            )
            .map(result => ({
                label: result.formatted,
                latitude: result.lat,
                longitude: result.lon
            }));

        return Response.json(
            { results },
            { headers }
        );

    } catch {
        console.error("Community location search failed");

        return Response.json(
            { error: "Unable to search community locations" },
            { status: 500, headers }
        );
    }
}
if (url.pathname === "/update-web-push-location") {
    const origin = request.headers.get("Origin");
    const allowedOrigins = [
        "https://wanderspectra-community.pages.dev",
        "http://localhost:8000"
    ];

    if (!allowedOrigins.includes(origin)) {
        return Response.json(
            { error: "Origin not allowed" },
            { status: 403 }
        );
    }

    const headers = {
        "Access-Control-Allow-Origin": origin,
        "Access-Control-Allow-Methods": "POST, OPTIONS",
        "Access-Control-Allow-Headers": "Authorization, Content-Type",
        "Cache-Control": "no-store",
        "Vary": "Origin"
    };

    if (request.method === "OPTIONS") {
        return new Response(null, { status: 204, headers });
    }

    if (request.method !== "POST") {
        return Response.json(
            { error: "Method not allowed" },
            { status: 405, headers }
        );
    }

    let uid;

    try {
        uid = await verifyCommunitySubscriber(request, env);
    } catch {
        return Response.json(
            { error: "Unauthorized" },
            { status: 401, headers }
        );
    }

    let body;

    try {
        body = await request.json();
    } catch {
        return Response.json(
            { error: "Invalid JSON" },
            { status: 400, headers }
        );
    }

    const subscriptionId = body?.subscriptionId;
    const latitude = body?.latitude;
    const longitude = body?.longitude;
const communityLabel =
    typeof body?.communityLabel === "string"
        ? body.communityLabel.trim()
        : null;
    if (
        typeof subscriptionId !== "string" ||
        !subscriptionId ||
        subscriptionId.length > 128 ||
        typeof latitude !== "number" ||
        typeof longitude !== "number" ||
        !Number.isFinite(latitude) ||
        !Number.isFinite(longitude) ||
        latitude < -90 ||
        latitude > 90 ||
        longitude < -180 ||
        longitude > 180 ||
        (
            communityLabel !== null &&
            (communityLabel.length === 0 || communityLabel.length > 300)
        )
    ) {
        return Response.json(
            { error: "Invalid location update details" },
            { status: 400, headers }
        );
    }

    try {
        const now = new Date().toISOString();

        const result = await env.DB.prepare(`
            UPDATE browser_subscriptions
            SET latitude = ?,
                longitude = ?,
                community_label = ?,
                location_updated_at = ?,
                updated_at = ?
            WHERE id = ?
                AND firebase_uid = ?
                AND opted_in = 1
        `).bind(
            latitude,
            longitude,
            communityLabel,
            now,
            now,
            subscriptionId,
            uid
        ).run();

        if (result.meta?.changes !== 1) {
            return Response.json(
                { error: "Active subscription not found" },
                { status: 404, headers }
            );
        }

        return Response.json(
            { success: true },
            { headers }
        );

    } catch (error) {
        console.error("Subscriber location update failed:", error.message);

        return Response.json(
            { error: "Unable to update subscriber location" },
            { status: 500, headers }
        );
    }
}
if (url.pathname === "/register-web-push") {
    const origin = request.headers.get("Origin");
    const allowedOrigins = [
        "https://wanderspectra-community.pages.dev",
        "http://localhost:8000"
    ];
    if (!allowedOrigins.includes(origin)) {
        return Response.json(
            { error: "Origin not allowed" },
            { status: 403 }
        );
    }
    const headers = {
        "Access-Control-Allow-Origin": origin,
        "Access-Control-Allow-Methods": "POST, OPTIONS",
        "Access-Control-Allow-Headers": "Authorization, Content-Type",
        "Cache-Control": "no-store",
        "Vary": "Origin"
    };
    if (request.method === "OPTIONS") {
        return new Response(null, { status: 204, headers });
    }
   if (request.method !== "POST") {
       return Response.json(
           { error: "Method not allowed" },
           { status: 405, headers }
       );
   }
const contentLength = Number(
    request.headers.get("Content-Length") || 0
);
if (
    !Number.isFinite(contentLength) ||
    contentLength > 8192
) {
    return Response.json(
        { error: "Request too large" },
        { status: 413, headers }
    );
}
    try {
const authorization = request.headers.get("Authorization");
if (
    !authorization?.startsWith("Bearer ") ||
    !authorization.slice(7).trim()
) {
    return Response.json(
        { error: "Authentication required" },
        { status: 401, headers }
    );
}
let uid;
try {
    uid = await verifyCommunitySubscriber(request, env);
} catch (error) {
    console.error("Subscriber authentication failed:", error.message);
    return Response.json(
        { error: "Phone authentication required" },
        { status: 401, headers }
    );
}
        if (!env.DB) {
            throw new Error("D1 binding unavailable");
        }
const reader = request.body?.getReader();
if (!reader) {
    return Response.json(
        { error: "Request body required" },
        { status: 400, headers }
    );
}
const chunks = [];
let totalBytes = 0;
while (true) {
    const { done, value } = await reader.read();
    if (done) break;
    totalBytes += value.byteLength;
    if (totalBytes > 8192) {
        await reader.cancel();
        return Response.json(
            { error: "Request too large" },
            { status: 413, headers }
        );
    }
    chunks.push(value);
}
const bytes = new Uint8Array(totalBytes);
let offset = 0;
for (const chunk of chunks) {
    bytes.set(chunk, offset);
    offset += chunk.byteLength;
}
let body;
try {
    body = JSON.parse(
new TextDecoder("utf-8", {
    fatal: true,
    ignoreBOM: false
}).decode(bytes)
    );
} catch {
    return Response.json(
        { error: "Invalid JSON request body" },
        { status: 400, headers }
    );
}
        const subscription = body?.subscription;
        const endpoint = subscription?.endpoint;
        const p256dh = subscription?.keys?.p256dh;
        const auth = subscription?.keys?.auth;
        const latitude = body?.latitude;
        const longitude = body?.longitude;
        const communityLabel =
            typeof body?.communityLabel === "string"
                ? body.communityLabel.trim()
                : null;
let validPushEndpoint = false;
try {
    const pushUrl = new URL(endpoint);
    const allowedPushHosts = [
        "fcm.googleapis.com",
        "updates.push.services.mozilla.com",
        "web.push.apple.com",
       "wns2-ch1p.notify.windows.com"
    ];
    validPushEndpoint =
        pushUrl.protocol === "https:" &&
        allowedPushHosts.includes(pushUrl.hostname) &&
        pushUrl.port === "" &&
        !pushUrl.username &&
        !pushUrl.password;
} catch {
    validPushEndpoint = false;
}
const validPushKey = (value, expectedBytes) => {
    if (typeof value !== "string" ||
        !/^[A-Za-z0-9_-]+$/.test(value)) {
        return false;
    }
    try {
        const base64 = value
            .replace(/-/g, "+")
            .replace(/_/g, "/");
        const decoded = atob(
            base64.padEnd(Math.ceil(base64.length / 4) * 4, "=")
        );
        return decoded.length === expectedBytes;
    } catch {
        return false;
    }
};
const valid =
    typeof endpoint === "string" &&
    endpoint.length <= 2048 &&
    validPushEndpoint &&
    validPushKey(p256dh, 65) &&
    validPushKey(auth, 16) &&
    typeof latitude === "number" &&
    Number.isFinite(latitude) &&
    latitude >= -90 &&
    latitude <= 90 &&
    typeof longitude === "number" &&
    Number.isFinite(longitude) &&
    longitude >= -180 &&
    longitude <= 180 &&
    body?.optedIn === true &&
    (
        communityLabel === null ||
        (communityLabel.length > 0 && communityLabel.length <= 300)
    );
        if (!valid) {
            return Response.json(
                { error: "Invalid subscription details" },
                { status: 400, headers }
            );
        }
        const now = new Date().toISOString();
        const dbResult = await env.DB.prepare(`
            INSERT INTO browser_subscriptions (
                id, firebase_uid, endpoint, p256dh, auth,
                latitude, longitude, community_label, location_updated_at,
                opted_in, created_at, updated_at
            )
            VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?, 1, ?, ?)
            ON CONFLICT(endpoint) DO UPDATE SET
                firebase_uid = excluded.firebase_uid,
                p256dh = excluded.p256dh,
                auth = excluded.auth,
                latitude = excluded.latitude,
                longitude = excluded.longitude,
                community_label = excluded.community_label,
               location_updated_at = excluded.location_updated_at,
               opted_in = 1,
               deactivation_reason = NULL,
               updated_at = excluded.updated_at
            WHERE browser_subscriptions.firebase_uid = excluded.firebase_uid
        `).bind(
            crypto.randomUUID(),
            uid,
            endpoint,
            p256dh,
            auth,
            latitude,
            longitude,
            communityLabel,
            now,
            now,
            now
        ).run();
if (dbResult.meta?.changes !== 1) {
    return Response.json(
        { error: "Subscription belongs to another account" },
        { status: 409, headers }
    );
}
        const registeredSubscription = await env.DB.prepare(`
            SELECT id
            FROM browser_subscriptions
            WHERE endpoint = ?
                AND firebase_uid = ?
                AND opted_in = 1
        `).bind(endpoint, uid).first();
        if (!registeredSubscription) {
            return Response.json(
                { error: "Unable to retrieve subscription ID" },
                { status: 500, headers }
            );
        }
        return Response.json(
            {
                success: true,
                subscriptionId: registeredSubscription.id
            },
            { status: 201, headers }
        );
    } catch (error) {
        console.error("Web push registration failed:", error.message);
        return Response.json(
            { error: "Unable to register subscription" },
            { status: 500, headers }
        );
    }
}
if (url.pathname === "/vapid-public-key" && request.method === "GET") {
    if (!env.VAPID_PUBLIC_KEY) {
        return Response.json(
            { error: "VAPID public key is not configured" },
            { status: 500 }
        );
    }
    return Response.json(
        { publicKey: env.VAPID_PUBLIC_KEY },
        {
            headers: {
                "Access-Control-Allow-Origin":
    request.headers.get("Origin") === "http://localhost:8000"
        ? "http://localhost:8000"
        : "https://wanderspectra-community.pages.dev",
                "Cache-Control": "no-store"
            }
        }
    );
}
    if (url.pathname === "/public-submit-sighting" && request.method === "OPTIONS") {
      return new Response(null, { status: 204, headers: {
        "Access-Control-Allow-Origin": "https://wanderspectra-community.pages.dev",
        "Access-Control-Allow-Methods": "POST, OPTIONS",
        "Access-Control-Allow-Headers": "Content-Type",
        "Cache-Control": "no-store"
      }});
    }
    if (url.pathname === "/public-submit-sighting" && request.method === "POST") {
      const headers = { "Access-Control-Allow-Origin": "https://wanderspectra-community.pages.dev", "Cache-Control": "no-store" };
      if (request.headers.get("Origin") !== "https://wanderspectra-community.pages.dev") {
        return Response.json({ error: "Invalid origin" }, { status: 403, headers });
      }
      const length = Number(request.headers.get("Content-Length") || 0);
      if (length > 12000) return Response.json({ error: "Request too large" }, { status: 413, headers });
      let body;
      try { body = await request.json(); } catch { return Response.json({ error: "Invalid JSON" }, { status: 400, headers }); }
      const validId = typeof body?.alertId === "string" && /^[A-Za-z0-9_-]{1,128}$/.test(body.alertId);
      const validCoords = typeof body?.latitude === "number" && typeof body?.longitude === "number" &&
        Number.isFinite(body.latitude) && Number.isFinite(body.longitude) &&
        body.latitude >= -90 && body.latitude <= 90 && body.longitude >= -180 && body.longitude <= 180;
      const time = typeof body?.sightingTime === "string" ? Date.parse(body.sightingTime) : NaN;
      const validTime = Number.isFinite(time) && time <= Date.now() + 5 * 60 * 1000 && time >= Date.now() - 30 * 24 * 60 * 60 * 1000;
      const validText = typeof body?.direction === "string" && body.direction.trim().length > 0 && body.direction.length <= 100 &&
        typeof body?.locationDescription === "string" && body.locationDescription.length <= 500 &&
        (body.details === undefined || (typeof body.details === "string" && body.details.length <= 2000));
      if (!validId || !validCoords || !validTime || !validText) {
        return Response.json({ error: "Invalid sighting details" }, { status: 400, headers });
      }
      try {
        if (!await verifyPublicSightingTurnstile(env, body.turnstileToken, request)) {
          return Response.json({ error: "Security verification failed" }, { status: 403, headers });
        }
        const result = await createPublicSighting(env, body);
        if (result.status !== 201) return Response.json({ error: "Community Alert is not active or unavailable" }, { status: result.status, headers });
        return Response.json({ success: true, reportId: result.reportId, notificationCreated: result.notificationCreated }, { status: 201, headers });
      } catch (error) {
        console.error("Public sighting submission failed:", error.message);
        return Response.json({ error: "Unable to submit sighting" }, { status: 500, headers });
      }
    }
    if (url.pathname === "/community-sightings" && request.method === "GET") {
      const publicHeaders = {
        "Cache-Control": "no-store",
        "Access-Control-Allow-Origin": "https://wanderspectra-community.pages.dev"
      };
      const alertId = url.searchParams.get("alertId");
      if (!alertId || !/^[A-Za-z0-9_-]{1,128}$/.test(alertId)) {
        return Response.json({ error: "Invalid Community Alert ID" }, { status: 400, headers: publicHeaders });
      }
      try {
        const result = await getPublicCommunitySightings(env, alertId);
        if (result.status !== 200) {
          return Response.json({ error: "Community Alert is not active or unavailable" }, { status: 404, headers: publicHeaders });
        }
        return Response.json({ sightings: result.sightings }, { headers: publicHeaders });
      } catch (error) {
        console.error("Public sighting retrieval failed:", error.message);
        return Response.json({ error: "Unable to retrieve sightings" }, { status: 500, headers: publicHeaders });
      }
    }
    if (url.pathname === "/get-emergency-profile" && request.method === "OPTIONS") {
  return new Response(null, {
    status: 204,
    headers: {
      "Access-Control-Allow-Origin": "https://wanderspectra-community.pages.dev",
      "Access-Control-Allow-Methods": "POST, OPTIONS",
      "Access-Control-Allow-Headers": "Content-Type",
      "Cache-Control": "no-store"
    }
  });
}
if (url.pathname === "/get-emergency-profile" && request.method === "POST") {
  const publicHeaders = {
    "Cache-Control": "no-store",
    "Access-Control-Allow-Origin": "https://wanderspectra-community.pages.dev"
  };
  try {
    const body = await request.json();
    const alertId = body?.alertId;
    if (typeof alertId !== "string" || !/^[A-Za-z0-9_-]{1,128}$/.test(alertId)) {
      return Response.json({ error: "Invalid Community Alert ID" }, { status: 400, headers: publicHeaders });
    }
    // getChildProfileForAlert independently verifies the alert is ACTIVE
    // before retrieving any child profile information.
    const profile = await getChildProfileForAlert(env, alertId);
    return Response.json({ profile }, { headers: publicHeaders });
  } catch (error) {
    console.error("Public Emergency Profile retrieval failed:", error.message);
    return Response.json(
      { error: "Emergency Profile unavailable for this alert" },
      { status: 404, headers: publicHeaders }
    );
  }
}
if (
  url.pathname === "/publish-community-alert" &&
  request.method === "POST"
) {
  try {
  const caregiverId = await verifyFirebaseUser(request, env);
  const body = await request.json();
  const alertId = body.alertId;
  if (body.distributeNotifications !== true) {
      return Response.json(
          { error: "Explicit notification distribution request required" },
          { status: 400 }
      );
  }
  if (
  typeof alertId !== "string" ||
  !/^[A-Za-z0-9_-]{1,128}$/.test(alertId)
) {
  return Response.json(
    { error: "Invalid Community Alert ID" },
    { status: 400 }
  );
}
  const accessToken = await getFirebaseAccessToken(env);
const alertResponse = await fetch(
  `https://firestore.googleapis.com/v1/projects/wanderspectra-72e32/databases/(default)/documents/communityAlerts/${alertId}`,
  {
    headers: {
      Authorization: `Bearer ${accessToken}`
    }
  }
);
if (!alertResponse.ok) {
  return Response.json(
    { error: "Community Alert not found" },
    { status: 404 }
  );
}
const alertDocument = await alertResponse.json();
if (alertDocument.fields?.caregiverId?.stringValue !== caregiverId) {
  return Response.json(
    { error: "You are not authorized to publish this Community Alert" },
    { status: 403 }
  );
}
const incidentId = alertDocument.fields?.incidentId?.stringValue;
if (!incidentId || !/^[A-Za-z0-9_-]{1,128}$/.test(incidentId)) {
  return Response.json(
    { error: "Invalid associated incident" },
    { status: 400 }
  );
}
const incidentResponse = await fetch(
  `https://firestore.googleapis.com/v1/projects/wanderspectra-72e32/databases/(default)/documents/incidents/${incidentId}`,
  {
    headers: {
      Authorization: `Bearer ${accessToken}`
    }
  }
);
if (!incidentResponse.ok) {
  return Response.json(
    { error: "Associated incident not found" },
    { status: 404 }
  );
}
const incidentDocument = await incidentResponse.json();
const incidentFields = incidentDocument.fields || {};
const alertFields = alertDocument.fields || {};
if (
  incidentFields.status?.stringValue !== "open" ||
  incidentFields.caregiverId?.stringValue !== caregiverId ||
  incidentFields.childId?.stringValue !== alertFields.childId?.stringValue
) {
  return Response.json(
    { error: "Community Alert does not match an active incident" },
    { status: 403 }
  );
}
if (alertFields.status?.stringValue !== "ACTIVE") {
  return Response.json(
    { error: "Community Alert is not active" },
    { status: 409 }
  );
}
const latitude = Number(alertFields.latitude?.doubleValue);
const longitude = Number(alertFields.longitude?.doubleValue);
const radiusKm = Number(alertFields.alertRadiusKm?.doubleValue);
if (
  !alertFields.latitude ||
  !alertFields.longitude ||
  !alertFields.alertRadiusKm ||
  !Number.isFinite(latitude) ||
  !Number.isFinite(longitude) ||
  latitude < -90 ||
  latitude > 90 ||
  longitude < -180 ||
  longitude > 180 ||
  (latitude === 0 && longitude === 0) ||
  !Number.isFinite(radiusKm) ||
  radiusKm <= 0 ||
  radiusKm > 50
) {
  return Response.json(
    { error: "Community Alert requires a valid location and radius" },
    { status: 400 }
  );
}
if (alertFields.communityPublished?.booleanValue !== true) {
    const publicationResponse = await fetch(
        `https://firestore.googleapis.com/v1/projects/wanderspectra-72e32/databases/(default)/documents:commit`,
        {
            method: "POST",
            headers: {
                Authorization: `Bearer ${accessToken}`,
                "Content-Type": "application/json"
            },
            body: JSON.stringify({
                writes: [{
                    update: {
                        name: alertDocument.name,
                        fields: {
                            communityPublished: { booleanValue: true }
                        }
                    },
                    updateMask: {
                        fieldPaths: ["communityPublished"]
                    },
                    currentDocument: {
                        updateTime: alertDocument.updateTime
                    }
                }]
            })
        }
    );

    if (!publicationResponse.ok) {
        return Response.json(
            { error: "Unable to mark Community Alert as published" },
            { status: 500 }
        );
    }
}
const result = await publishCommunityAlert(env, alertId);
return Response.json({
  success: true,
  alertId,
  ...result
});
} catch (error) {
  console.error("Community Alert publication failed:", error.message);
  return Response.json(
    { error: "Unable to publish Community Alert" },
    { status: 500 }
  );
}
}
if (
  url.pathname === "/resolve-community-alert" &&
  request.method === "POST"
) {
  try {
    const caregiverId = await verifyFirebaseUser(request, env);
    const body = await request.json();
    const alertId = body?.alertId;
    if (
      typeof alertId !== "string" ||
      !/^[A-Za-z0-9_-]{1,128}$/.test(alertId)
    ) {
      return Response.json(
        { error: "Invalid Community Alert ID" },
        { status: 400 }
      );
    }
    const accessToken = await getFirebaseAccessToken(env);
    const firestoreBase =
      "https://firestore.googleapis.com/v1/projects/wanderspectra-72e32/databases/(default)";
    // Alert document IDs match incident IDs. Verify the closed incident
    // and its owner BEFORE treating a missing alert as resolved.
    const incidentResponse = await fetch(
      `${firestoreBase}/documents/incidents/${alertId}`,
      {
        headers: { Authorization: `Bearer ${accessToken}` }
      }
    );
    if (incidentResponse.status === 404) {
      return Response.json(
        { error: "Associated incident not found" },
        { status: 404 }
      );
    }
    if (!incidentResponse.ok) {
      return Response.json(
        { error: "Unable to retrieve associated incident" },
        { status: 502 }
      );
    }
    const incidentDocument = await incidentResponse.json();
    const incidentFields = incidentDocument.fields || {};
    const incidentChildId = incidentFields.childId?.stringValue;
    if (
      incidentFields.caregiverId?.stringValue !== caregiverId ||
      typeof incidentChildId !== "string" ||
      incidentChildId.length === 0 ||
      incidentFields.status?.stringValue !== "closed"
    ) {
      return Response.json(
        { error: "Incident does not belong to caregiver or is not closed" },
        { status: 403 }
      );
    }
    const alertResponse = await fetch(
      `${firestoreBase}/documents/communityAlerts/${alertId}`,
      {
        headers: { Authorization: `Bearer ${accessToken}` }
      }
    );
    if (alertResponse.status === 404) {
      return Response.json({
        success: true,
        alertId,
        status: "NOT_FOUND",
        alreadyResolved: true
      });
    }
    if (!alertResponse.ok) {
      return Response.json(
        { error: "Unable to retrieve Community Alert" },
        { status: 502 }
      );
    }
    const alertDocument = await alertResponse.json();
    const alertFields = alertDocument.fields || {};
    if (
      alertFields.caregiverId?.stringValue !== caregiverId ||
      alertFields.incidentId?.stringValue !== alertId ||
      alertFields.childId?.stringValue !== incidentChildId
    ) {
      return Response.json(
        { error: "Community Alert does not match the authorized incident" },
        { status: 403 }
      );
    }
   if (alertFields.status?.stringValue === "RESOLVED") {
       return Response.json({
           success: true,
           alertId,
           status: "RESOLVED",
           alreadyResolved: true
       });
   }
    if (alertFields.status?.stringValue !== "ACTIVE") {
      return Response.json(
        { error: "Community Alert is not active" },
        { status: 409 }
      );
    }
    const resolvedAt = new Date().toISOString();
    const updateDocument = {
      update: {
        name: `projects/wanderspectra-72e32/databases/(default)/documents/communityAlerts/${alertId}`,
        fields: {
          status: { stringValue: "RESOLVED" },
          resolvedAt: { timestampValue: resolvedAt },
          updatedAt: { timestampValue: resolvedAt }
        }
      },
      updateMask: {
        fieldPaths: ["status", "resolvedAt", "updatedAt"]
      },
      currentDocument: {
        updateTime: alertDocument.updateTime
      }
    };
    const commitResponse = await fetch(
      `${firestoreBase}/documents:commit`,
      {
        method: "POST",
        headers: {
          Authorization: `Bearer ${accessToken}`,
          "Content-Type": "application/json"
        },
        body: JSON.stringify({ writes: [updateDocument] })
      }
    );
    if (!commitResponse.ok) {
      console.error(
        "Community Alert resolution commit failed:",
        commitResponse.status,
        await commitResponse.text()
      );
      return Response.json(
        { error: "Unable to update Community Alert documents" },
        { status: 500 }
      );
    }
    const foundSafeDistribution =
        await distributeFoundSafeNotifications(
            env, alertId, false
        );

    return Response.json({
        success: true,
        alertId,
        status: "RESOLVED",
        foundSafeDistribution
    });
  } catch (error) {
    console.error("Community Alert resolution failed:", error);
    return Response.json(
      { error: "Unable to resolve Community Alert" },
      { status: 500 }
    );
  }
}

if (
  url.pathname === "/test-fcm-delivery" &&
  request.method === "POST"
) {
  const providedSecret = request.headers.get("X-Test-Secret");
  if (
    !env.FIREBASE_TEST_SECRET ||
    providedSecret !== env.FIREBASE_TEST_SECRET
  ) {
    return Response.json(
      { error: "Unauthorized" },
      { status: 401 }
    );
  }
  try {
    const alertId = "HZY8U2blOYGUc5dWRiac";
    const alert = await getActiveCommunityAlert(env, alertId);
    const participants = await getCommunityAlertParticipants(env);
    const eligible = getEligibleParticipants(
      participants,
      alert.latitude,
      alert.longitude,
      alert.radiusKm
    );
  // Safety: this test must target exactly one participant.
    if (eligible.length !== 1) {
      return Response.json(
        {
          error: "Test requires exactly one eligible participant",
          eligibleCount: eligible.length
        },
        { status: 409 }
      );
    }
    const token = eligible[0].fields.fcmToken.stringValue;
    const result = await sendCommunityAlertNotification(
      env,
      token,
      alertId
    );
    return Response.json({
      test: "FCM request accepted",
      alertId,
      eligibleParticipants: eligible.length,
      firebaseAccepted: Boolean(result.name)
    });
  } catch (error) {
    console.error("FCM test failed");
    return Response.json(
      { error: "FCM test failed" },
      { status: 500 }
    );
  }
}
if (url.pathname === "/test-alert-recipients" && request.method === "GET") {
  const providedSecret = request.headers.get("X-Test-Secret");
  if (!env.FIREBASE_TEST_SECRET ||
      providedSecret !== env.FIREBASE_TEST_SECRET) {
    return Response.json({ error: "Unauthorized" }, { status: 401 });
  }
  try {
    const alert = await getActiveCommunityAlert(
  env,
  "HZY8U2blOYGUc5dWRiac"
);
    const participants = await getCommunityAlertParticipants(env);
    const eligible = getEligibleParticipants(
      participants,
      alert.latitude,
      alert.longitude,
      alert.radiusKm
    );
    return Response.json({
      alertActive: true,
      totalParticipants: participants.length,
      eligibleParticipants: eligible.length
    });
  } catch (error) {
    console.error("Alert recipient test failed:", error.message);
    return Response.json(
      { error: "Unable to identify alert recipients" },
      { status: 500 }
    );
  }
}
if (
  url.pathname === "/submit-sighting" &&
  request.method === "POST"
) {
  try {
    const reporterId = await verifyFirebaseUser(request, env);
    const body = await request.json();
    const reportId = body?.reportId;
    if (
      typeof reportId !== "string" ||
      !/^[A-Za-z0-9_-]{1,128}$/.test(reportId)
    ) {
      return Response.json(
        { error: "Invalid sighting report ID" },
        { status: 400 }
      );
    }
    const report = await getSightingReport(env, reportId);
    if (report.fields?.reporterId?.stringValue !== reporterId) {
      return Response.json(
        { error: "Not authorized for this sighting report" },
        { status: 403 }
      );
    }
    const { alertId, caregiverId } =
      await verifySightingAlert(env, report);
    const result = await createCaregiverSightingNotification(
      env,
      alertId,
      caregiverId,
      reportId
    );
    return Response.json({
      success: true,
      notificationCreated: result.created,
      alreadyExists: result.alreadyExists
    });
  } catch (error) {
    console.error("Sighting notification processing failed:", error);
    return Response.json(
      { error: "Unable to process sighting notification" },
      { status: 500 }
    );
  }
}
if (
  url.pathname === "/community-alert" &&
  request.method === "GET"
) {
  const alertId = url.searchParams.get("alertId");
  if (!alertId || !/^[A-Za-z0-9_-]{1,128}$/.test(alertId)) {
    return Response.json(
      { error: "Invalid Community Alert ID" },
      { status: 400 }
    );
  }
  try {
    const accessToken = await getFirebaseAccessToken(env);
    const firestoreUrl =
      "https://firestore.googleapis.com/v1/projects/" +
      "wanderspectra-72e32/databases/(default)/documents/" +
      `communityAlerts/${alertId}`;
    const response = await fetch(firestoreUrl, {
      headers: {
        Authorization: `Bearer ${accessToken}`
      }
    });
    if (response.status === 404) {
  return Response.json(
    { error: "Community Alert not found" },
    {
      status: 404,
      headers: {
        "Cache-Control": "no-store",
        "Access-Control-Allow-Origin":
          "https://wanderspectra-community.pages.dev"
      }
    }
  );
}
    if (!response.ok) {
      throw new Error("Unable to retrieve public alert");
    }
    const document = await response.json();
    const fields = document.fields || {};
    const status = fields.status?.stringValue;
    const resolvedAt = fields.resolvedAt?.timestampValue;
    const resolvedTime = resolvedAt
      ? Date.parse(resolvedAt)
      : NaN;
    const isVisible =
      status === "ACTIVE" ||
      (
        status === "RESOLVED" &&
        Number.isFinite(resolvedTime) &&
        resolvedTime <= Date.now() &&
        Date.now() - resolvedTime < 24 * 60 * 60 * 1000
      );
    if (!isVisible) {
      return Response.json(
        { error: "Community Alert is no longer available" },
        { status: 404 }
      );
    }
    const alert = {
      alertId,
      childName: fields.childName?.stringValue || "",
      photoUrl: fields.photoUrl?.stringValue || "",
      lastKnownArea: fields.lastKnownArea?.stringValue || "",
      status,
      createdAt: fields.createdAt?.timestampValue || null,
      resolvedAt: resolvedAt || null,
      ...(status === "ACTIVE" ? {
        latitude: (() => {
          const n = Number(fields.latitude?.doubleValue ?? fields.latitude?.integerValue);
          return fields.latitude && Number.isFinite(n) && n >= -90 && n <= 90 ? n : null;
        })(),
        longitude: (() => {
          const n = Number(fields.longitude?.doubleValue ?? fields.longitude?.integerValue);
          return fields.longitude && Number.isFinite(n) && n >= -180 && n <= 180 ? n : null;
        })(),
        updatedAt: fields.updatedAt?.timestampValue || fields.createdAt?.timestampValue || null,
        locationTimestamp: fields.locationTimestamp?.timestampValue || null
      } : {})
    };
    return Response.json(
      { alert },
      {
        headers: {
          "Cache-Control": "no-store",
          "Access-Control-Allow-Origin":
            "https://wanderspectra-community.pages.dev"
        }
      }
    );
  } catch (error) {
  console.error("Public Community Alert retrieval failed");
  return Response.json(
    { error: "Unable to retrieve Community Alert" },
    {
      status: 500,
      headers: {
        "Cache-Control": "no-store",
        "Access-Control-Allow-Origin":
          "https://wanderspectra-community.pages.dev"
      }
    }
  );
}
}
  // Authenticated Community Alert history  // RESOLVED alerts remain visible for 24 hours.  // Authenticated Community Alert history  // RESOLVED alerts remain visible for 24 hours.
if (
  url.pathname === "/resolved-community-alerts" &&
  request.method === "GET"
) {
  // Require Firebase authentication.
  try {
    await verifyFirebaseUser(request, env);
  } catch (error) {
    return Response.json(
      { error: "Unauthorized" },
      {
        status: 401,
        headers: { "Cache-Control": "no-store" }
      }
    );
  }
  try {
    const accessToken = await getFirebaseAccessToken(env);
    const firestoreUrl =
      "https://firestore.googleapis.com/v1/projects/" +
      "wanderspectra-72e32/databases/(default)/documents:runQuery";
    const queryResponse = await fetch(firestoreUrl, {
      method: "POST",
      headers: {
        Authorization: `Bearer ${accessToken}`,
        "Content-Type": "application/json"
      },
      body: JSON.stringify({
        structuredQuery: {
          from: [{ collectionId: "communityAlerts" }],
          where: {
            fieldFilter: {
              field: { fieldPath: "status" },
              op: "EQUAL",
              value: { stringValue: "RESOLVED" }
            }
          }
        }
      })
    });
    if (!queryResponse.ok) {
      throw new Error(
        `Firestore query failed: ${queryResponse.status}`
      );
    }
    const queryResults = await queryResponse.json();
    const now = Date.now();
    const twentyFourHoursMs = 24 * 60 * 60 * 1000;
    const recentResolvedAlerts = queryResults.filter((result) => {
      const fields = result.document?.fields;
      const resolvedAt = fields?.resolvedAt?.timestampValue;
      if (
          fields?.status?.stringValue !== "RESOLVED" ||
          fields?.communityPublished?.booleanValue !== true ||
          !resolvedAt
      ) {
          return false;
      }
      const resolvedTime = Date.parse(resolvedAt);
      return (
        Number.isFinite(resolvedTime) &&
        resolvedTime <= now &&
        now - resolvedTime < twentyFourHoursMs
      );
    });
  // Return only approved Community Alert fields.
    const safeAlerts = recentResolvedAlerts.map((result) => {
        const document = result.document;
        const fields = document.fields || {};
        const latitude = Number(
            fields.latitude?.doubleValue ??
            fields.latitude?.integerValue
        );
        const longitude = Number(
            fields.longitude?.doubleValue ??
            fields.longitude?.integerValue
        );
        const validLocation =
            Number.isFinite(latitude) &&
            Number.isFinite(longitude) &&
            latitude >= -90 &&
            latitude <= 90 &&
            longitude >= -180 &&
            longitude <= 180 &&
            !(latitude === 0 && longitude === 0);
        return {
            id: document.name.split("/").pop(),
            incidentId: fields.incidentId?.stringValue || "",
            childName: fields.childName?.stringValue || "",
            photoUrl: fields.photoUrl?.stringValue || "",
            lastKnownArea: fields.lastKnownArea?.stringValue || "",
            status: "RESOLVED",
            approximateLatitude: validLocation
                ? approximateCoordinate(latitude)
                : null,
            approximateLongitude: validLocation
                ? approximateCoordinate(longitude)
                : null,
            createdAt: fields.createdAt?.timestampValue || null,
            resolvedAt: fields.resolvedAt?.timestampValue || null
        };
    });
    return Response.json(
      { alerts: safeAlerts },
      {
        headers: {
          "Cache-Control": "no-store"
        }
      }
    );
  } catch (error) {
    console.error(
      "Resolved Community Alert retrieval failed:",
      error.message
    );
    return Response.json(
      { error: "Unable to retrieve resolved Community Alerts" },
      {
        status: 500,
        headers: {
          "Cache-Control": "no-store"
        }
      }
    );
  }
}
    if (url.pathname === "/health" && request.method === "GET") {
      return Response.json({
        service: "WanderSpectra Community Alerts",
        status: "online"
      });
    }
    return Response.json(
      { error: "Not found" },
      { status: 404 }
    );
  }
};
