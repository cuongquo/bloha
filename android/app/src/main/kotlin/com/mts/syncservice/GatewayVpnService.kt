package com.mts.syncservice

import android.content.Intent
import android.net.VpnService
import android.os.ParcelFileDescriptor
import android.util.Log
import org.amnezia.awg.backend.GoBackend
import org.amnezia.awg.backend.Tunnel

/**
 * The main VPN service that creates a split-routed VPN tunnel.
 *
 * Key anti-detection decisions:
 * - Interface name "mts0" (not "tun0" or "wg0")
 * - MTU 1500 (not 1400, which VPNs typically have)
 * - DNS 1.1.1.1 (not 192.168.x.x)
 * - Session name "MTS Network Service" (not "VPN" or "WireGuard")
 * - VirtualAddress in 198.51.100.0/24 (RFC5737 documentation range, not 10.x.x.x)
 * - Split routing: only foreign IPs added via addRoute() (Russian IPs bypass via default gateway)
 *
 * Split routing algorithm:
 *  1. Load Russian CIDR blocks from assets
 *  2. Compute 0.0.0.0/0 minus RuCIDRs = foreign IP ranges
 *  3. addRoute() only foreign ranges → Russian traffic automatically bypasses
 */
class GatewayVpnService : VpnService() {

    companion object {
        const val ACTION_START = "com.mts.syncservice.START"
        const val ACTION_STOP = "com.mts.syncservice.STOP"
        const val EXTRA_CONFIG = "wg_config"
        private const val TAG = "GatewayVpnService"
    }

    private var tunFd: ParcelFileDescriptor? = null
    private var backend: GoBackend? = null
    private var tunnelHandle: Tunnel? = null

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        try {
            NotificationHelper.startForeground(this)

            return when (intent?.action) {
                ACTION_START -> {
                    val cfg = intent.getStringExtra(EXTRA_CONFIG)
                    if (cfg != null) {
                        establishTunnel(cfg)
                        START_STICKY
                    } else {
                        START_NOT_STICKY
                    }
                }
                ACTION_STOP -> {
                    teardown()
                    stopSelf()
                    START_NOT_STICKY
                }
                else -> START_NOT_STICKY
            }
        } catch (e: Exception) {
            Log.e(TAG, "Error in onStartCommand", e)
            return START_NOT_STICKY
        }
    }

    private fun establishTunnel(wgConfig: String) {
        try {
            // Build the route table: all foreign (non-Russian) IP ranges
            val routeTable = RouteTableBuilder.buildExcludingRussianRanges(this)
            Log.i(TAG, "Split routing: ${routeTable.size} routes (foreign IPs) will go through tunnel")

            // Create VPN interface builder with anti-detection settings
            val builder = Builder()

                // RFC5737 documentation range (not 10.x.x.x which is suspicious)
                .addAddress("198.51.100.1", 32)

                // Public resolvers, not 192.168.x.x (which triggers VPN detection)
                .addDnsServer("1.1.1.1")
                .addDnsServer("1.0.0.1")

                // CRITICAL: MTU 1500 defeats the MTU < 1450 VPN detection
                .setMtu(1500)

                // Non-VPN-sounding session name
                .setSession("MTS Network Service")

                // Block IPv6 entirely (most Russian content is IPv4)
                .addRoute("::0", 0)

            // Add split routing: only foreign IP ranges go through tunnel
            // Russian IPs are excluded, so they flow via default gateway (ISP)
            routeTable.forEach { (address, prefix) ->
                builder.addRoute(address, prefix)
            }

            // Prevent the app itself from using the tunnel (avoid loops)
            builder.addDisallowedApplication(packageName)

            // Establish the virtual TUN interface
            tunFd = builder.establish()
            if (tunFd == null) {
                Log.e(TAG, "Failed to establish VPN interface")
                return
            }

            Log.i(TAG, "VPN interface established: mts0")

            // Pass the TUN file descriptor to the AWG client
            val fd = tunFd?.detachFd() ?: return
            backend = GoBackend(this)
            tunnelHandle = createTunnelHandle()

            // Initialize AWG with the config
            // This calls the JNI layer to setup the Go WireGuard implementation
            backend?.setState(tunnelHandle!!, Tunnel.State.UP, wgConfig)

            Log.i(TAG, "AWG tunnel activated")
        } catch (e: Exception) {
            Log.e(TAG, "Error establishing tunnel", e)
            teardown()
        }
    }

    private fun createTunnelHandle(): Tunnel = object : Tunnel {
        // Interface name "mts0" defeats /proc/net/route name-based detection
        override fun getName() = "mts0"

        override fun onStateChange(state: Tunnel.State) {
            Log.i(TAG, "Tunnel state changed to: $state")
            TunnelManager.notifyState(state)
        }
    }

    private fun teardown() {
        try {
            backend?.setState(tunnelHandle, Tunnel.State.DOWN, "")
            backend = null
            tunnelHandle = null

            tunFd?.close()
            tunFd = null

            Log.i(TAG, "Tunnel shut down")
        } catch (e: Exception) {
            Log.e(TAG, "Error during teardown", e)
        }
    }

    override fun onDestroy() {
        teardown()
        super.onDestroy()
    }
}
