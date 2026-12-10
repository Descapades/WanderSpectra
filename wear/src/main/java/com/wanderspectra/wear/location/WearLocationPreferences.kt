package com.wanderspectra.wear.location

import android.content.Context

object WearLocationPreferences {

    private const val PREFS_NAME = "wanderspectra_location_privacy"
    private const val KEY_LOCATION_ENABLED = "child_location_enabled"

    fun isLocationEnabled(context: Context): Boolean {
        return context.getSharedPreferences(
            PREFS_NAME,
            Context.MODE_PRIVATE
        ).getBoolean(KEY_LOCATION_ENABLED, true)
    }

    fun setLocationEnabled(context: Context, enabled: Boolean): Boolean {
        return context.getSharedPreferences(
            PREFS_NAME,
            Context.MODE_PRIVATE
        ).edit()
            .putBoolean(KEY_LOCATION_ENABLED, enabled)
            .commit()
    }
}