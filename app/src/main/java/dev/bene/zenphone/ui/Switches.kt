package dev.bene.zenphone.ui

import android.annotation.SuppressLint
import android.bluetooth.BluetoothAdapter
import android.bluetooth.BluetoothManager
import android.content.Context
import android.hardware.camera2.CameraCharacteristics
import android.hardware.camera2.CameraManager
import android.net.wifi.WifiManager
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.platform.LocalContext

/**
 * Quick settings are off while the phone is locked, so the few that matter are here. None of them is worth a
 * broken home screen, so whatever a phone answers, it is caught.
 */
class Switch(val isOn: Boolean, val toggle: () -> Unit)

/** Null on a phone without a flash. */
@Composable
fun torch(): Switch? {
    val cameras = LocalContext.current.getSystemService(CameraManager::class.java)
    val flash = remember { cameras.flash() } ?: return null
    var isOn by remember { mutableStateOf(false) }
    DisposableEffect(flash) {
        val callback = object : CameraManager.TorchCallback() {
            override fun onTorchModeChanged(cameraId: String, enabled: Boolean) {
                if (cameraId == flash) isOn = enabled
            }
        }
        cameras.registerTorchCallback(callback, null)
        onDispose { cameras.unregisterTorchCallback(callback) }
    }
    return Switch(isOn) {
        try {
            cameras.setTorchMode(flash, !isOn)
        } catch (_: Exception) {
            // A video call is using the camera.
        }
    }
}

/** For a focus, as nobody could switch it off any more. */
fun switchOffTorch(context: Context) {
    val cameras = context.getSystemService(CameraManager::class.java)
    try {
        cameras.flash()?.let { cameras.setTorchMode(it, false) }
    } catch (_: Exception) {
        // Some app is using the camera, and then the torch is off anyway.
    }
}

private fun CameraManager.flash(): String? = try {
    cameraIdList.firstOrNull { getCameraCharacteristics(it)[CameraCharacteristics.FLASH_INFO_AVAILABLE] == true }
} catch (_: Exception) {
    null
}

/** Shows whether Wi-Fi is on. A tap opens the list of networks. */
@Composable
fun wifi(open: () -> Unit): Switch {
    val wifi = LocalContext.current.getSystemService(WifiManager::class.java)
    val isOn by broadcastValue(WifiManager.WIFI_STATE_CHANGED_ACTION) { wifi.isWifiEnabled }
    return Switch(isOn, open)
}

/** Null on a phone without Bluetooth. Devices have to be paired before the phone is locked. */
@SuppressLint("MissingPermission") // install.sh grants it
@Composable
fun bluetooth(): Switch? {
    val context = LocalContext.current
    val adapter = remember { context.getSystemService(BluetoothManager::class.java)?.adapter } ?: return null
    val isOn by broadcastValue(BluetoothAdapter.ACTION_STATE_CHANGED) { adapter.isEnabled }
    return Switch(isOn) { toggle(adapter, context) }
}

@Suppress("DEPRECATION") // Only for ordinary apps. The device owner may still do this.
@SuppressLint("MissingPermission")
private fun toggle(adapter: BluetoothAdapter, context: Context) {
    try {
        if (adapter.isEnabled) adapter.disable() else adapter.enable()
    } catch (_: RuntimeException) {
        // Installed without its permissions, so not by install.sh.
    }
}
