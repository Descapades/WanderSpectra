package com.wanderspectra.app

import android.content.Context
import android.net.ConnectivityManager
import android.net.Network
import android.net.NetworkCapabilities
import android.os.Handler
import android.os.Looper
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.platform.LocalContext
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.wanderspectra.app.ui.theme.ButtonRed
import com.wanderspectra.app.ui.theme.EmergencyRed
import com.wanderspectra.app.ui.theme.Salsa

@Composable
fun rememberPhoneInternetAvailable(): Boolean? {
    val context = LocalContext.current.applicationContext

    val connectivityManager = remember(context) {
        context.getSystemService(
            Context.CONNECTIVITY_SERVICE
        ) as ConnectivityManager
    }

    var internetAvailable by remember {
        mutableStateOf<Boolean?>(null)
    }

    DisposableEffect(connectivityManager) {
        val handler = Handler(Looper.getMainLooper())
        var active = true

        fun updateConnectivity() {
            handler.post {
                if (active) {
                    internetAvailable = try {
                        val network = connectivityManager.activeNetwork
                        val capabilities =
                            connectivityManager.getNetworkCapabilities(network)

                        capabilities?.hasCapability(
                            NetworkCapabilities.NET_CAPABILITY_INTERNET
                        ) == true &&
                                capabilities.hasCapability(
                                    NetworkCapabilities.NET_CAPABILITY_VALIDATED
                                )
                    } catch (_: SecurityException) {
                        null
                    }
                }
            }
        }

        val callback = object : ConnectivityManager.NetworkCallback() {

            override fun onAvailable(network: Network) {
                updateConnectivity()
            }

            override fun onLost(network: Network) {
                updateConnectivity()
            }

            override fun onCapabilitiesChanged(
                network: Network,
                networkCapabilities: NetworkCapabilities
            ) {
                updateConnectivity()
            }
        }

        val registered = try {
            connectivityManager.registerDefaultNetworkCallback(callback)
            updateConnectivity()
            true
        } catch (_: SecurityException) {
            internetAvailable = null
            false
        }

        onDispose {
            active = false

            if (registered) {
                connectivityManager.unregisterNetworkCallback(callback)
            }

            handler.removeCallbacksAndMessages(null)
        }
    }

    return internetAvailable
}

@Composable
fun PhoneConnectivityBanner(
    internetAvailable: Boolean?
) {
    if (internetAvailable == false) {
        Text(
            text = "Internet unavailable. Location and alert updates may be delayed.",
            color = EmergencyRed,
            fontFamily = Salsa,
            fontSize = 14.sp,
            lineHeight = 18.sp,
            textAlign = TextAlign.Center,
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 12.dp, vertical = 6.dp)
                .background(
                    color = ButtonRed,
                    shape = RoundedCornerShape(8.dp)
                )
                .border(
                    width = 1.dp,
                    color = EmergencyRed,
                    shape = RoundedCornerShape(8.dp)
                )
                .padding(horizontal = 12.dp, vertical = 8.dp)
        )
    }
}

