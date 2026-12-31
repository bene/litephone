@file:Suppress("DEPRECATION") // Closed to ordinary apps since Android 10, but not to the device owner.

package dev.bene.litephone

import android.annotation.SuppressLint
import android.content.Context
import android.net.wifi.SupplicantState
import android.net.wifi.WifiConfiguration
import android.net.wifi.WifiInfo
import android.net.wifi.WifiManager
import android.os.Build

/** Joins Wi-Fi networks, now that Settings cannot be opened. */
@SuppressLint("MissingPermission") // install.sh grants them
class Wifi(context: Context) {
    private val manager = context.applicationContext.getSystemService(WifiManager::class.java)

    enum class Security { None, EnhancedOpen, Wpa2, Wpa3 }

    /** [savedId] is set once the phone knows the password. [strength] goes from 0 to 1. */
    data class Network(
        val name: String, val security: Security, val savedId: Int? = null, val isConnected: Boolean = false, val strength: Float = 1f,
    )

    var isOn: Boolean
        get() = manager.isWifiEnabled
        set(value) {
            manager.setWifiEnabled(value)
        }

    fun scan() {
        manager.startScan()
    }

    /** What is in reach: first the network in use, then known ones, then the rest by strength. */
    fun networks(): List<Network> {
        val saved = configured()
        // Android tells nobody what is in reach while location is off. Then only known networks are listed.
        val inReach = try {
            manager.scanResults.sortedByDescending { it.level }
        } catch (_: SecurityException) {
            emptyList()
        }
        val found = inReach.filter { it.SSID.isNotBlank() }.mapNotNull { result ->
            val known = saved[result.SSID]
            val security = security(result.capabilities) ?: if (known != null) Security.None else return@mapNotNull null
            val strength = manager.calculateSignalLevel(result.level) / manager.maxSignalLevel.toFloat()
            Network(result.SSID, security, known?.networkId, known.isCurrent(), strength)
        }
        val rest = saved.filterValues { it.isCurrent() || found.isEmpty() }
            .map { (name, known) -> Network(name, Security.None, known.networkId, known.isCurrent()) }
        return (found + rest).distinctBy { it.name }.sortedByDescending { if (it.isConnected) 2 else if (it.savedId != null) 1 else 0 }
    }

    fun isConnected(name: String) = configured()[name].isCurrent()

    /**
     * Starts to join, with the known password if [password] is empty. Whether it worked shows in
     * [isConnected] a few seconds later.
     */
    fun join(network: Network, password: String): Boolean {
        val known = network.savedId?.takeIf { password.isEmpty() }
        if (known == null) forget(network.name)
        val id = known ?: manager.addNetwork(configuration(network, password))
        return id >= 0 && manager.enableNetwork(id, true)
    }

    /** Goes back to a network that worked, at once instead of after the next scan. */
    fun reconnect() {
        manager.reconnect()
    }

    fun forget(name: String) {
        configured()[name]?.let { manager.removeNetwork(it.networkId) }
    }

    private fun configured(): Map<String, WifiConfiguration> = try {
        manager.configuredNetworks.associateBy { it.SSID.removeSurrounding("\"") }
    } catch (_: SecurityException) {
        emptyMap()
    }

    /** Android 11 takes this status back as soon as the internet works, so there the connection has to be asked. */
    private fun WifiConfiguration?.isCurrent() = this != null &&
        (status == WifiConfiguration.Status.CURRENT || manager.connectionInfo.isTo(networkId))

    private fun WifiInfo.isTo(networkId: Int) = this.networkId == networkId && supplicantState == SupplicantState.COMPLETED

    /** Null for company networks, which need more than a password. Those have to be set up before locking. */
    private fun security(capabilities: String): Security? = when {
        "EAP" in capabilities || "WEP" in capabilities -> null
        "PSK" in capabilities -> Security.Wpa2
        "SAE" in capabilities -> Security.Wpa3
        "OWE" in capabilities -> Security.EnhancedOpen
        else -> Security.None
    }

    private fun configuration(network: Network, password: String) = WifiConfiguration().apply {
        SSID = "\"${network.name}\""
        hiddenSSID = true // Also finds networks that were typed in by name
        if (password.isNotEmpty()) preSharedKey = "\"$password\""
        if (Build.VERSION.SDK_INT >= 31) {
            setSecurityParams(
                when (network.security) {
                    Security.None -> WifiInfo.SECURITY_TYPE_OPEN
                    Security.EnhancedOpen -> WifiInfo.SECURITY_TYPE_OWE
                    Security.Wpa2 -> WifiInfo.SECURITY_TYPE_PSK
                    Security.Wpa3 -> WifiInfo.SECURITY_TYPE_SAE
                }
            )
        } else {
            allowedKeyManagement.set(
                when (network.security) {
                    Security.None -> WifiConfiguration.KeyMgmt.NONE
                    Security.EnhancedOpen -> WifiConfiguration.KeyMgmt.OWE
                    Security.Wpa2 -> WifiConfiguration.KeyMgmt.WPA_PSK
                    Security.Wpa3 -> WifiConfiguration.KeyMgmt.SAE
                }
            )
        }
    }
}
