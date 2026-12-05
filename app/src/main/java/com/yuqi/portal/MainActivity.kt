package com.yuqi.portal

import android.Manifest
import android.content.pm.PackageManager
import android.os.Build
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.List
import androidx.compose.material.icons.filled.Home
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Badge
import androidx.compose.material3.BadgedBox
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.yuqi.portal.core.PortalController
import com.yuqi.portal.service.PortalService
import com.yuqi.portal.ui.screens.DashboardScreen
import com.yuqi.portal.ui.screens.DevicesScreen
import com.yuqi.portal.ui.screens.SettingsScreen
import com.yuqi.portal.ui.theme.YuqiPortalTheme
import com.yuqi.portal.ui.theme.yuqiBackgroundBrush

class MainActivity : ComponentActivity() {

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        PortalController.get(this).init()
        setContent {
            YuqiPortalTheme {
                PortalApp(controller = PortalController.get(this))
            }
        }
    }

    override fun onResume() {
        super.onResume()
        PortalController.get(this).setUiVisible(true)
    }

    override fun onPause() {
        PortalController.get(this).setUiVisible(false)
        super.onPause()
    }
}

private enum class PortalTab(val label: String, val icon: ImageVector) {
    Dashboard("仪表盘", Icons.Filled.Home),
    Devices("设备", Icons.AutoMirrored.Filled.List),
    Settings("设置", Icons.Filled.Settings)
}

@Composable
private fun PortalApp(controller: PortalController) {
    val context = LocalContext.current
    val state by controller.uiState.collectAsStateWithLifecycle()
    val snackbarHostState = remember { SnackbarHostState() }
    var tabIndex by rememberSaveable { mutableIntStateOf(0) }
    val tabs = PortalTab.entries

    val notificationPermission = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestPermission()
    ) { }

    LaunchedEffect(Unit) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU &&
            ContextCompat.checkSelfPermission(
                context,
                Manifest.permission.POST_NOTIFICATIONS
            ) != PackageManager.PERMISSION_GRANTED
        ) {
            notificationPermission.launch(Manifest.permission.POST_NOTIFICATIONS)
        }
    }

    LaunchedEffect(state.message) {
        val message = state.message ?: return@LaunchedEffect
        controller.dismissMessage()
        snackbarHostState.showSnackbar(message)
    }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(yuqiBackgroundBrush())
    ) {
        Scaffold(
            containerColor = Color.Transparent,
            snackbarHost = { SnackbarHost(hostState = snackbarHostState) },
            bottomBar = {
                NavigationBar(
                    containerColor = MaterialTheme.colorScheme.surface.copy(alpha = 0.96f)
                ) {
                    tabs.forEachIndexed { index, tab ->
                        NavigationBarItem(
                            selected = tabIndex == index,
                            onClick = { tabIndex = index },
                            label = { Text(text = tab.label) },
                            icon = {
                                if (tab == PortalTab.Devices && state.pendingCount > 0) {
                                    BadgedBox(
                                        badge = {
                                            Badge { Text(text = "${state.pendingCount}") }
                                        }
                                    ) {
                                        Icon(imageVector = tab.icon, contentDescription = tab.label)
                                    }
                                } else {
                                    Icon(imageVector = tab.icon, contentDescription = tab.label)
                                }
                            }
                        )
                    }
                }
            }
        ) { innerPadding ->
            val contentModifier = Modifier
                .fillMaxSize()
                .padding(innerPadding)
            when (tabs[tabIndex]) {
                PortalTab.Dashboard -> DashboardScreen(
                    state = state,
                    onStart = { PortalService.start(context) },
                    onStop = { PortalService.stop(context) },
                    onRefresh = controller::refreshEnvironment,
                    onDiagnose = controller::diagnose,
                    modifier = contentModifier
                )

                PortalTab.Devices -> DevicesScreen(
                    state = state,
                    onApprove = controller::approve,
                    onReject = controller::reject,
                    onDisconnect = controller::disconnect,
                    onRemove = { controller.removeDevice(it) },
                    onRename = controller::renameDevice,
                    onClearOffline = controller::clearOfflineDevices,
                    modifier = contentModifier
                )

                PortalTab.Settings -> SettingsScreen(
                    state = state,
                    onAuthMode = controller::setAuthMode,
                    onSetPassword = controller::setPassword,
                    onSaveOverrides = { iface, gateway ->
                        controller.updateOverrides(iface, gateway)
                    },
                    onAutoDetect = {
                        controller.updateOverrides(null, null)
                        controller.refreshEnvironment()
                    },
                    onDnsHijack = controller::setDnsHijack,
                    onClearApprovals = controller::clearApprovals,
                    onStopPortal = { PortalService.stop(context) },
                    onRebuildRules = controller::rebuildFirewall,
                    onResetTraffic = controller::resetTrafficStats,
                    onClearLogs = controller::clearLogs,
                    onActivationMode = controller::setActivationMode,
                    onShizukuPermission = controller::requestShizukuPermission,
                    onRefreshShell = controller::refreshShellStatus,
                    onMultiCore = controller::setMultiCore,
                    modifier = contentModifier
                )
            }
        }

        state.newDevice?.let { alert ->
            AlertDialog(
                onDismissRequest = controller::dismissNewDevice,
                title = { Text(text = alert.title) },
                text = {
                    Column {
                        Text(text = alert.summary.ifBlank { "未知设备" })
                        Spacer(modifier = Modifier.height(6.dp))
                        Text(
                            text = "IP：${alert.ip}",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        Spacer(modifier = Modifier.height(10.dp))
                        Text(
                            text = "选择「允许」后该设备即可上网，选择「拒绝」需要 60 秒后才能再次申请。",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                },
                confirmButton = {
                    TextButton(onClick = {
                        controller.approve(alert.mac)
                        controller.dismissNewDevice()
                    }) { Text("允许") }
                },
                dismissButton = {
                    Row {
                        TextButton(onClick = {
                            controller.reject(alert.mac)
                            controller.dismissNewDevice()
                        }) { Text("拒绝") }
                        TextButton(onClick = controller::dismissNewDevice) { Text("稍后") }
                    }
                }
            )
        }
    }
}
