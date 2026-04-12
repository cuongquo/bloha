package com.mts.syncservice

import android.content.Intent
import android.net.VpnService
import android.util.Log

/**
 * VPN Service for managing WireGuard tunnel.
 * This is a stub implementation for baseline testing.
 * Full implementation with AmneziaWG will be added after UI validation.
 */
class GatewayVpnService : VpnService() {
    companion object {
        private const val TAG = "GatewayVpnService"
    }

    override fun onCreate() {
        super.onCreate()
        Log.i(TAG, "GatewayVpnService created")
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        Log.i(TAG, "Starting VPN Service...")
        return START_STICKY
    }

    override fun onDestroy() {
        super.onDestroy()
        Log.i(TAG, "GatewayVpnService destroyed")
    }
}
