package com.wanderspectra.app

import com.google.firebase.firestore.FirebaseFirestoreException

internal fun caregiverDataError(
    exception: Throwable,
    fallback: String
): String {
    return when ((exception as? FirebaseFirestoreException)?.code) {

        FirebaseFirestoreException.Code.PERMISSION_DENIED ->
            "You do not have permission to access this information."

        FirebaseFirestoreException.Code.UNAUTHENTICATED ->
            "Please sign in again and retry."

        FirebaseFirestoreException.Code.UNAVAILABLE,
        FirebaseFirestoreException.Code.DEADLINE_EXCEEDED ->
            "Unable to connect. Check your internet connection and try again."

        else -> fallback
    }
}

