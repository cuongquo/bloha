package com.mts.syncservice

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent

/**
 * Broadcast receiver for BOOT_COMPLETED events.
 * If the user has auto-reconnect enabled in preferences,
 * reconnects to the VPN after device reboot.
 */
class BootReceiver : BroadcastReceiver() {

    override fun onReceive(ctx: Context, intent: Intent) {
        if (intent.action != Intent.ACTION_BOOT_COMPLETED) return

        val prefs = ctx.getSharedPreferences("gateway_prefs", Context.MODE_PRIVATE)
        if (!prefs.getBoolean("auto_connect", false)) return

        // Load stored configuration and reconnect
        val storedConfig = loadStoredConfig(prefs) ?: return
        TunnelManager.getInstance(ctx).start(storedConfig, null)
    }

    private fun loadStoredConfig(prefs: android.content.SharedPreferences): Map<String, String>? {
        val pk = prefs.getString("privateKey", null) ?: return null
        val ppk = prefs.getString("peerPublicKey", null) ?: return null
        val ep = prefs.getString("endpoint", null) ?: return null

        return mapOf(
            "privateKey" to pk,
            "peerPublicKey" to ppk,
            "endpoint" to ep
        )
    }
}
