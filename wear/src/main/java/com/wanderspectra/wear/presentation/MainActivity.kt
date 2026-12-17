package com.wanderspectra.wear.presentation

import android.content.Context
import android.content.Intent
import android.graphics.Paint
import android.graphics.Path
import android.os.Bundle
import android.util.Log
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.scale
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.nativeCanvas
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.content.ContextCompat
import androidx.core.content.res.ResourcesCompat
import androidx.core.splashscreen.SplashScreen.Companion.installSplashScreen
import androidx.wear.tooling.preview.devices.WearDevices
import androidx.work.ExistingPeriodicWorkPolicy
import androidx.work.PeriodicWorkRequestBuilder
import androidx.work.WorkManager
import com.wanderspectra.wear.R
import com.wanderspectra.wear.WearBatteryWorker
import com.wanderspectra.wear.location.WearLocationManager
import com.wanderspectra.wear.location.WearLocationPreferences
import com.wanderspectra.wear.presentation.theme.PrimaryBlue
import com.wanderspectra.wear.presentation.theme.WanderSpectraTheme
import kotlinx.coroutines.delay
import java.util.concurrent.TimeUnit


private val BackgroundCream = Color(0xFFEEE9D5)

class MainActivity : ComponentActivity() {

    override fun onCreate(savedInstanceState: Bundle?) {
        installSplashScreen()
        super.onCreate(savedInstanceState)
        val batteryWorkRequest =
            PeriodicWorkRequestBuilder<WearBatteryWorker>(
                15, TimeUnit.MINUTES
            ).build()

        WorkManager.getInstance(applicationContext)
            .enqueueUniquePeriodicWork(
                "wander_spectra_battery_reporting",
                ExistingPeriodicWorkPolicy.KEEP,
                batteryWorkRequest
            )
        setTheme(android.R.style.Theme_DeviceDefault)
        WearSafetyStateRepository.restoreCaregiverElopementState(this)
        WearSafeZoneStorage.restore(this)
        startWearableMonitoring()
        setContent {
            var showSplash by remember { mutableStateOf(true) }

            val isElopement by WearSafetyStateRepository
                .isElopementDetected.collectAsState()

            LaunchedEffect(Unit) {
                delay(2000L)
                showSplash = false
            }

            LaunchedEffect(isElopement) {
                if (isElopement) {
                    showSplash = false
                }
            }

            if (showSplash && !isElopement) {
                WanderSpectraSplashScreen()
            } else {
                WearApp(
                    activity = this,
                    onLocationPermissionGranted = {
                        startWearableMonitoring()
                    }
                )
            }
        }
    }

    private fun startWearableMonitoring() {
        if (!WearLocationPreferences.isLocationEnabled(this) ||
            !WearLocationManager.hasLocationPermission(this)
        ) {
            return
        }

        val intent = Intent(
            this,
            WearGeofenceMonitoringService::class.java
        )

        try {
            ContextCompat.startForegroundService(this, intent)
        } catch (e: Exception) {
            Log.e("MainActivity", "Unable to start wearable monitoring", e)
        }
    }
}

@Composable
fun WearApp(
    activity: ComponentActivity,
    onLocationPermissionGranted: () -> Unit
) {
    val isElopement by WearSafetyStateRepository.isElopementDetected.collectAsState()

    LaunchedEffect(isElopement) {
        activity.setShowWhenLocked(isElopement)
        activity.setTurnScreenOn(isElopement)

        if (isElopement) {
            activity.window.addFlags(
                android.view.WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON
            )
        } else {
            activity.window.clearFlags(
                android.view.WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON
            )
        }
    }

    WanderSpectraTheme {
        WearLocationPermissionPopup(
            activity = activity,
            onLocationPermissionGranted = onLocationPermissionGranted
        )

        when {
            isElopement -> StopScreen()
            else -> SafeScreen()
        }
    }
}

@Composable
fun SafeScreen(childName: String = "") {
    val context = LocalContext.current

    val savedChildName = context.getSharedPreferences(
        "wanderspectra_child",
        Context.MODE_PRIVATE
    ).getString("childName", "") ?: ""

    val displayName = childName.ifBlank { savedChildName }
    val salsaTypeface = remember {
        ResourcesCompat.getFont(context, R.font.salsa)
    }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(BackgroundCream),
        contentAlignment = Alignment.Center
    ) {
        Image(
            painter = painterResource(id = R.drawable.wear_safe_face),
            contentDescription = "Safe",
            modifier = Modifier
                .size(135.dp)
                .offset(y = (-25).dp)
        )

        val greeting = if (displayName.isNotBlank()) {
            "Hi, $displayName!"
        } else {
            "Hi!"
        }

        Canvas(
            modifier = Modifier
                .width(200.dp)
                .height(100.dp)
                .offset(y = 40.dp)
                .semantics { contentDescription = greeting }
        ) {
            val paint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                color = PrimaryBlue.toArgb()
                textSize = 22.sp.toPx()
                typeface = salsaTypeface
                textAlign = Paint.Align.LEFT
            }

            val path = Path().apply {
                addArc(
                    size.width * 0.05f,
                    -size.height * 0.85f,
                    size.width * 0.95f,
                    size.height * 0.85f,
                    155f,
                    -130f
                )
            }

            val pathLength = android.graphics.PathMeasure(path, false).length
            val textWidth = paint.measureText(greeting)

            val horizontalOffset = (pathLength - textWidth) / 2f

            drawContext.canvas.nativeCanvas.drawTextOnPath(
                greeting,
                path,
                horizontalOffset,
                0f,
                paint
            )
        }
    }
}

@Preview(
    device = WearDevices.SMALL_ROUND,
    showSystemUi = true
)
@Composable
fun DefaultPreview() {
    val context = LocalContext.current
    WanderSpectraTheme {
        if (context is ComponentActivity) {
            WearLocationPermissionPopup(
                activity = context,
                onLocationPermissionGranted = {}
            )
        }
        SafeScreen()
    }
}

@Preview(
    device = WearDevices.SMALL_ROUND,
    showSystemUi = true
)
@Composable
fun StopScreenDefaultPreview() {
    WanderSpectraTheme {
        StopScreen()
    }
}

@Composable
fun WanderSpectraSplashScreen() {
    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(BackgroundCream),
        contentAlignment = Alignment.Center
    ) {
        Image(
            painter = painterResource(
                id = R.drawable.wanderspectra_logo
            ),
            contentDescription = "WanderSpectra",
            modifier = Modifier
                .fillMaxWidth()
                .scale(3f),
            contentScale = ContentScale.Fit
        )
    }
}
