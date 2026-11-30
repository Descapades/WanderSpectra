package com.wanderspectra.app

import android.content.Context

/** Stores the caregiver's Safety Circle sharing preference on this device. */
class SafetyCircleSharingPreferences(context: Context, private val caregiverId: String) {
    private val preferences = context.applicationContext.getSharedPreferences(
        "safety_circle_sharing_$caregiverId", Context.MODE_PRIVATE
    )

    fun isEnabled(): Boolean = caregiverId.isNotBlank() &&
        preferences.getBoolean("sharing_enabled", false)

    fun setEnabled(enabled: Boolean) {
        if (caregiverId.isNotBlank()) {
            preferences.edit().putBoolean("sharing_enabled", enabled).apply()
        }
    }
}
