package com.j.m3play.ui.component

import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.Image
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Button
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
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
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.mediarouter.media.MediaRouter
import com.google.android.gms.cast.framework.CastContext
import com.j.m3play.LocalPlayerConnection
import com.j.m3play.R
import com.j.m3play.constants.EnableGoogleCastKey
import com.j.m3play.playback.CastConnectionHandler
import com.j.m3play.ui.screens.settings.LOCAL_NETWORK_PERMISSION
import com.j.m3play.ui.screens.settings.hasLocalNetworkAccess
import com.j.m3play.ui.screens.settings.rememberLocalNetworkAccess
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
    val ensureLocalNetworkAccess = rememberLocalNetworkAccess()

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
            if (hasLocalNetworkAccess(context)) {
                castHandler?.initialize() == true
            } else {
                // Keep Cast button visible so tapping can request Android 17 local network permission
                true
            }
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
                    ensureLocalNetworkAccess {
                        castHandler?.initialize()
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
    menuState.show {
        val context = LocalContext.current
        var hasPermission by remember { mutableStateOf(hasLocalNetworkAccess(context)) }
        val permissionLauncher = rememberLauncherForActivityResult(
            ActivityResultContracts.RequestPermission(),
        ) { granted ->
            hasPermission = granted
            if (granted) {
                castHandler?.initialize()
                castHandler?.refreshDiscovery()
            } else {
                Toast.makeText(
                    context,
                    R.string.local_network_permission_required,
                    Toast.LENGTH_LONG,
                ).show()
            }
        }

        if (!hasPermission) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(bottom = 24.dp),
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    modifier = Modifier.padding(bottom = 12.dp),
                ) {
                    Icon(
                        painter = painterResource(R.drawable.cast),
                        contentDescription = null,
                        modifier = Modifier.size(28.dp),
                        tint = MaterialTheme.colorScheme.primary,
                    )
                    Spacer(modifier = Modifier.width(12.dp))
                    Text(
                        text = stringResource(R.string.cast_local_network_title),
                        style = MaterialTheme.typography.titleLarge,
                        fontWeight = FontWeight.Bold,
                    )
                }
                Text(
                    text = stringResource(R.string.local_network_permission_required),
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                Spacer(modifier = Modifier.height(16.dp))
                Button(
                    onClick = { permissionLauncher.launch(LOCAL_NETWORK_PERMISSION) },
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Text(text = stringResource(R.string.cast_local_network_allow))
                }
            }
        } else {
            LaunchedEffect(castHandler) {
                castHandler?.initialize()
                castHandler?.refreshDiscovery()
            }
            val isConnecting = castHandler?.isConnecting?.collectAsStateWithLifecycle()?.value ?: false
            val isCasting = castHandler?.isCasting?.collectAsStateWithLifecycle()?.value ?: false
            val availableRoutes = castHandler?.availableRoutes?.collectAsStateWithLifecycle()?.value ?: emptyList()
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
}
