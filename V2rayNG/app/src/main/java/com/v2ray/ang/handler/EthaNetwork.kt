package com.v2ray.ang.handler

import android.content.Context
import android.net.ConnectivityManager
import android.net.Network
import android.net.NetworkCapabilities
import android.os.SystemClock
import android.provider.Settings
import android.telephony.TelephonyManager
import com.v2ray.ang.AppConfig

/** A short name for the network the phone is on, to remember which fetch way answered there: "cell:43235", "wifi", "other".
 *  [network]: the network to name — the one under the tunnel while it is up; with the tunnel up the active network is the
 *  tunnel itself and reads "other" (2.1.1). */
object EthaNetwork {
    fun signature(context: Context, network: Network? = null): String = try {
        val cm = context.getSystemService(Context.CONNECTIVITY_SERVICE) as ConnectivityManager
        val caps = cm.getNetworkCapabilities(network ?: cm.activeNetwork)
        when {
            caps == null -> "other"
            caps.hasTransport(NetworkCapabilities.TRANSPORT_WIFI) -> "wifi"
            caps.hasTransport(NetworkCapabilities.TRANSPORT_CELLULAR) -> {
                val op = (context.getSystemService(Context.TELEPHONY_SERVICE) as? TelephonyManager)?.networkOperator.orEmpty()
                "cell:" + op.filter { it.isDigit() }.ifEmpty { "unknown" }
            }
            else -> "other"
        }
    } catch (_: Exception) {
        "other"
    }

    /** Whether our VPN is up now (3.0.2, for the report's `on`). 4.0.2: by the tunnel's own word — its engine writes a beat while
     *  it ticks and takes it back when it stops (EthaReport.tunnelUp), read from the store, so it holds in the app's process and
     *  in the service's alike. Until 4.0.1 this asked the system whether the app's ACTIVE network is a VPN: it never is — the
     *  app's own package is left out of the tunnel (CoreVpnService) — and every Android report said `on=0`. (A profile Auto does
     *  not run for — no subscription of ours — writes no beat and sends no report either.) */
    fun vpnUp(context: Context): Boolean = try {
        EthaReport.tunnelUp(MmkvManager.decodeSettingsString(AppConfig.PREF_ETHA_TUNNEL_BEAT), bootCount(context), SystemClock.uptimeMillis())
    } catch (_: Exception) {
        false
    }

    /** How many times this phone has booted (4.0.2, for the tunnel's beat: its awake clock begins again at every boot). 0 where
     *  the system does not say — then the beat is told by its clock alone, as it would be without this. */
    fun bootCount(context: Context): Int = try {
        Settings.Global.getInt(context.contentResolver, Settings.Global.BOOT_COUNT, 0)
    } catch (_: Exception) {
        0
    }

    /** Whether the phone has a network of its own under the tunnel at this moment (3.1.1, for the report's `net`): any network
     *  that offers the internet and is no VPN. Read from the system when it is asked — the service hears of a lost network only
     *  where it has a callback (Android 9 and later, VPN mode) and only once an engine runs. null when the system cannot say. */
    fun underlying(context: Context): Boolean? = try {
        val cm = context.getSystemService(Context.CONNECTIVITY_SERVICE) as ConnectivityManager
        @Suppress("DEPRECATION")
        cm.allNetworks.any { n ->
            val caps = cm.getNetworkCapabilities(n)
            caps != null && caps.hasCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET) && !caps.hasTransport(NetworkCapabilities.TRANSPORT_VPN)
        }
    } catch (_: Exception) {
        null
    }

    /** Pure: the SIM's MCC-MNC from a signature on mobile data ("cell:43235" → "43235"), for the fetch's X-Etha-Carrier (2.1.2);
     *  null on Wi-Fi, anything else, or no proper digits — the box uses it only when the fetch's address says nothing. */
    fun carrier(signature: String): String? {
        if (!signature.startsWith("cell:")) return null
        val digits = signature.removePrefix("cell:")
        return digits.takeIf { it.length in 5..6 && it.all(Char::isDigit) }
    }
}
