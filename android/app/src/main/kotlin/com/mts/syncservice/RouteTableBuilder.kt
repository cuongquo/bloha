package com.mts.syncservice

import android.content.Context

/**
 * Builds the split-routing table for VpnService.addRoute().
 *
 * The goal: only foreign (non-Russian) traffic goes through the AWG tunnel.
 * Russian traffic bypasses the VPN and goes directly through ISP.
 *
 * Algorithm:
 *   1. Start with all IPv4 space: 0.0.0.0/0
 *   2. Load Russian CIDR blocks from RuIpWhitelist
 *   3. Subtract Russian CIDRs from the universe
 *   4. The result is a list of CIDR blocks covering all non-Russian IPv4
 *   5. Only these blocks are added to VpnService.Builder.addRoute()
 */
object RouteTableBuilder {

    /**
     * Build the list of (address, prefixLength) pairs that represent
     * all IPv4 space EXCEPT the Russian IP blocks.
     * These are the routes that will be routed THROUGH the AWG tunnel.
     * Russian IPs automatically bypass because they're not in this list.
     */
    fun buildExcludingRussianRanges(ctx: Context): List<Pair<String, Int>> {
        val ruBlocks = RuIpWhitelist.load(ctx)
        val allIPv4 = listOf(CidrBlock("0.0.0.0", 0))
        val foreignCidrs = subtractCidrs(allIPv4, ruBlocks)
        return foreignCidrs.map { Pair(it.address, it.prefix) }
    }

    /**
     * CIDR subtraction: returns (universe - toRemove) as a minimal list.
     *
     * For each block to remove, we split universe entries that overlap it
     * into their non-overlapping sub-blocks, then filter out the removed one.
     */
    private fun subtractCidrs(
        universe: List<CidrBlock>,
        toRemove: List<CidrBlock>
    ): List<CidrBlock> {
        var result = universe.toMutableList()
        for (rm in toRemove) {
            result = result.flatMap { it.subtract(rm) }.toMutableList()
        }
        return result
    }
}
