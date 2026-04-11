package com.mts.syncservice

import android.content.Context
import android.content.Intent
import io.flutter.plugin.common.EventChannel
import io.flutter.plugin.common.MethodChannel
import org.amnezia.awg.backend.Tunnel

/**
 * Singleton that manages the AWG tunnel lifecycle.
 * Coordinates between Flutter UI and the native VPN service.
 * Implements the bridge between MethodChannel and TunnelManager.
 */
class TunnelManager private constructor(private val ctx: Context) {

    var pendingConfig: Map<String, String>? = null
    var eventSink: EventChannel.EventSink? = null

    private var isRunning = false

    /**
     * Start the VPN tunnel with the given configuration.
     * Builds the AWG config, starts the foreground service, and returns status.
     */
    fun start(config: Map<String, String>, result: MethodChannel.Result?) {
        if (isRunning) {
            result?.error("ALREADY_RUNNING", "Tunnel is already running", null)
            return
        }

        // Validate required config keys
        val privateKey = config["privateKey"] ?: run {
            result?.error("MISSING_KEY", "privateKey required", null)
            return
        }
        val peerPublicKey = config["peerPublicKey"] ?: run {
            result?.error("MISSING_KEY", "peerPublicKey required", null)
            return
        }
        val endpoint = config["endpoint"] ?: run {
            result?.error("MISSING_KEY", "endpoint required", null)
            return
        }

        // Build tunnel config with obfuscation parameters
        val tunnelCfg = WgConfigBuilder.TunnelConfig(
            privateKey = privateKey,
            peerPublicKey = peerPublicKey,
            peerEndpoint = endpoint,
            peerPresharedKey = config["presharedKey"],
            amneziaParams = buildAmneziaParams(config)
        )

        val wgConfigString = WgConfigBuilder.build(tunnelCfg)

        // Store config for boot reconnect
        ctx.getSharedPreferences("gateway_prefs", Context.MODE_PRIVATE).edit().apply {
            putString("privateKey", privateKey)
            putString("peerPublicKey", peerPublicKey)
            putString("endpoint", endpoint)
            apply()
        }

        // Start the foreground service with the config
        val intent = Intent(ctx, GatewayVpnService::class.java).apply {
            action = GatewayVpnService.ACTION_START
            putExtra(GatewayVpnService.EXTRA_CONFIG, wgConfigString)
        }
        ctx.startForegroundService(intent)

        isRunning = true
        result?.success(mapOf("status" to "starting"))
        eventSink?.success(mapOf("state" to "TOGGLING_UP"))
    }

    /**
     * Stop the tunnel.
     */
    fun stop(result: MethodChannel.Result?) {
        val intent = Intent(ctx, GatewayVpnService::class.java).apply {
            action = GatewayVpnService.ACTION_STOP
        }
        ctx.startService(intent)

        isRunning = false
        result?.success(mapOf("status" to "stopped"))
        eventSink?.success(mapOf("state" to "TOGGLING_DOWN"))
    }

    /**
     * Update configuration and restart tunnel.
     */
    fun updateConfig(config: Map<String, String>, result: MethodChannel.Result?) {
        stop(null)
        Thread.sleep(500)  // Wait for old tunnel to tear down
        start(config, result)
    }

    /**
     * Return current tunnel status.
     */
    fun statusMap(): Map<String, Any> = mapOf(
        "running" to isRunning,
        "tunnelName" to "mts0"
    )

    private fun buildAmneziaParams(config: Map<String, String>) = WgConfigBuilder.AmneziaParams(
        jc = config["jc"]?.toIntOrNull() ?: 4,
        jMin = config["jMin"]?.toIntOrNull() ?: 40,
        jMax = config["jMax"]?.toIntOrNull() ?: 70,
        h1 = config["h1"]?.toIntOrNull() ?: 2077975758,
        h2 = config["h2"]?.toIntOrNull() ?: 2376811283,
        h3 = config["h3"]?.toIntOrNull() ?: 857628902,
        h4 = config["h4"]?.toIntOrNull() ?: 2071262076,
        s1 = config["s1"]?.toIntOrNull() ?: 0,
        s2 = config["s2"]?.toIntOrNull() ?: 0
    )

    companion object {
        @Volatile
        private var instance: TunnelManager? = null

        fun getInstance(ctx: Context): TunnelManager =
            instance ?: synchronized(this) {
                instance ?: TunnelManager(ctx.applicationContext).also { instance = it }
            }

        fun notifyState(state: Tunnel.State) {
            instance?.eventSink?.success(mapOf("state" to state.name))
        }
    }
}
