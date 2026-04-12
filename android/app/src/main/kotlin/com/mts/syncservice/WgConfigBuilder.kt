package com.mts.syncservice

/**
 * Builds WireGuard configuration string with AmneziaWG 2.0 obfuscation parameters.
 * These parameters are passed to the GoBackend to configure the AWG client.
 */
object WgConfigBuilder {

    /**
     * AmneziaWG 2.0 obfuscation parameters.
     * These make the traffic look like something other than WireGuard.
     *
     * - Jc/Jmin/Jmax: Junk packet parameters (random extra packets to disguise handshakes)
     * - H1-H4: Custom header values (replace WireGuard's standard 0x01-0x04 message type bytes)
     * - S1-S2: Padding sizes for handshake packets
     */
    data class AmneziaParams(
        val jc: Int = 4,        // Junk packet count
        val jMin: Int = 40,     // Min junk packet size (bytes)
        val jMax: Int = 70,     // Max junk packet size (bytes)
        val h1: Long = 2077975758L,  // Custom header for message type 1
        val h2: Long = 2376811283L,  // Custom header for message type 2
        val h3: Long = 857628902L,   // Custom header for message type 3
        val h4: Long = 2071262076L,  // Custom header for message type 4
        val s1: Int = 0,        // Padding for S1 packet type
        val s2: Int = 0         // Padding for S2 packet type
    )

    /**
     * Complete tunnel configuration for AWG.
     */
    data class TunnelConfig(
        val privateKey: String,           // WireGuard private key (base64)
        val peerPublicKey: String,        // Server's public key (base64)
        val peerEndpoint: String,         // Server address "host:port"
        val peerPresharedKey: String? = null,  // Optional PSK (base64)
        val amneziaParams: AmneziaParams = AmneziaParams(),
        val listenPort: Int = 0           // 0 = ephemeral/random
    )

    /**
     * Build the WireGuard config string from tunnel configuration.
     * Format is the standard WireGuard config with additional AmneziaWG parameters.
     */
    fun build(cfg: TunnelConfig): String = buildString {
        appendLine("[Interface]")
        appendLine("PrivateKey = ${cfg.privateKey}")

        if (cfg.listenPort != 0) {
            appendLine("ListenPort = ${cfg.listenPort}")
        }

        // AmneziaWG 2.0 obfuscation parameters
        with(cfg.amneziaParams) {
            appendLine("Jc = $jc")
            appendLine("Jmin = $jMin")
            appendLine("Jmax = $jMax")
            appendLine("H1 = $h1")
            appendLine("H2 = $h2")
            appendLine("H3 = $h3")
            appendLine("H4 = $h4")
            appendLine("S1 = $s1")
            appendLine("S2 = $s2")
        }

        appendLine()
        appendLine("[Peer]")
        appendLine("PublicKey = ${cfg.peerPublicKey}")

        cfg.peerPresharedKey?.let {
            appendLine("PresharedKey = $it")
        }

        // AllowedIPs tells the peer to accept all traffic.
        // The VpnService.Builder.addRoute() calls in GatewayVpnService
        // determine which traffic actually goes through this tunnel.
        appendLine("AllowedIPs = 0.0.0.0/0, ::/0")
        appendLine("Endpoint = ${cfg.peerEndpoint}")

        // Keep tunnel alive; ISP/DPI may close idle connections
        appendLine("PersistentKeepalive = 25")
    }
}
