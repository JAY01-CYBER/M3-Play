package com.j.m3play.ui.component

import com.j.m3play.playback.CastConnectionHandler

import androidx.compose.foundation.Image
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.mediarouter.media.MediaRouter
import com.google.android.gms.cast.framework.CastContext
import com.j.m3play.LocalPlayerConnection
import com.j.m3play.R
import com.j.m3play.constants.EnableGoogleCastKey
import com.j.m3play.utils.rememberPreference
import timber.log.Timber

@Composable
fun CastButton(
    modifier: Modifier = Modifier,
    tintColor: Color = MaterialTheme.colorScheme.onSurface,
) {
    val context = LocalContext.current
    val playerConnection = LocalPlayerConnection.current
    val menuState = LocalMenuState.current

    var castAvailable by remember { mutableStateOf(false) }
    val (enableGoogleCast) = rememberPreference(key = EnableGoogleCastKey, defaultValue = true)

    val castHandler = playerConnection?.service?.castConnectionHandler
    val isCasting = castHandler?.isCasting?.collectAsStateWithLifecycle() ?: remember { mutableStateOf(false) }
    val isConnecting = castHandler?.isConnecting?.collectAsStateWithLifecycle() ?: remember { mutableStateOf(false) }
    val availableRoutes = castHandler?.availableRoutes?.collectAsStateWithLifecycle()
        ?: remember { mutableStateOf<List<MediaRouter.RouteInfo>>(emptyList()) }

    LaunchedEffect(enableGoogleCast, castHandler) {
        if (!enableGoogleCast) {
            if (isCasting.value) castHandler?.disconnect()
            castHandler?.stopDiscovery()
            castAvailable = false
            return@LaunchedEffect
        }
        castAvailable = try {
            CastContext.getSharedInstance(context)
            castHandler?.initialize() == true
        } catch (e: Exception) {
            Timber.d("Cast not available: ${e.message}")
            false
        }
    }

    if (enableGoogleCast && castAvailable) {
        Box(
            contentAlignment = Alignment.Center,
            modifier = modifier
                .size(32.dp)
                .clip(RoundedCornerShape(16.dp))
                .clickable {
                    castHandler?.refreshDiscovery()
                    menuState.show {
                        CastPickerSheet(
                            routes = availableRoutes.value,
                            isConnecting = isConnecting.value,
                            currentlyConnectedRoute = if (isCasting.value) castHandler?.selectedRoute else null,
                            onRouteSelected = { route ->
                                castHandler?.connectToRoute(route)
                                menuState.dismiss()
                            },
                            onDisconnect = {
                                castHandler?.disconnect()
                                menuState.dismiss()
                            },
                            onRefresh = { castHandler?.refreshDiscovery() },
                        )
                    }
                },
        ) {
            Image(
                painter = painterResource(if (isCasting.value) R.drawable.cast_connected else R.drawable.cast),
                contentDescription = if (isCasting.value) "Stop casting" else "Cast",
                colorFilter = ColorFilter.tint(if (isCasting.value) MaterialTheme.colorScheme.primary else tintColor),
                modifier = Modifier.size(22.dp),
            )
        }
    }
}

fun openCastPicker(
    menuState: MenuState,
    castHandler: CastConnectionHandler?,
) {
    castHandler?.initialize()
    castHandler?.refreshDiscovery()
    menuState.show {
        val isConnecting by (castHandler?.isConnecting ?: remember { mutableStateOf(false) }).collectAsStateWithLifecycle()
        val isCasting by (castHandler?.isCasting ?: remember { mutableStateOf(false) }).collectAsStateWithLifecycle()
        val availableRoutes by (castHandler?.availableRoutes ?: remember { mutableStateOf(emptyList()) }).collectAsStateWithLifecycle()
        CastPickerSheet(
            routes = availableRoutes,
            isConnecting = isConnecting,
            currentlyConnectedRoute = if (isCasting) castHandler?.selectedRoute else null,
            onRouteSelected = { route ->
                castHandler?.connectToRoute(route)
                menuState.dismiss()
            },
            onDisconnect = {
                castHandler?.disconnect()
                menuState.dismiss()
            },
            onRefresh = { castHandler?.refreshDiscovery() },
        )
    }
}
