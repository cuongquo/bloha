package com.mts.syncservice

import android.util.Log

/**
 * Manages tunnel lifecycle and state.
 * This is a stub for baseline testing.
 */
object TunnelManager {
    private const val TAG = "TunnelManager"

    fun start(config: Map<String, String>) {
        Log.i(TAG, "Starting tunnel with config: $config")
    }

    fun stop() {
        Log.i(TAG, "Stopping tunnel")
    }

    fun status(): Boolean {
        return false
    }
}
