package com.mts.syncservice

import java.net.InetAddress

/**
 * Represents an IPv4 CIDR block (address/prefix).
 * Supports CIDR math operations: subtraction, range-to-CIDR conversion.
 */
data class CidrBlock(val address: String, val prefix: Int) {
    val startInt: Long by lazy { inetToLong(InetAddress.getByName(address)) }
    val endInt:   Long by lazy { startInt + (1L shl (32 - prefix)) - 1 }

    /**
     * Subtract another CIDR block from this block.
     * Returns the list of CIDR blocks that represent this block minus the other.
     * If there is no overlap, returns [this] unchanged.
     */
    fun subtract(other: CidrBlock): List<CidrBlock> {
        // If no overlap, return self unchanged
        if (other.startInt > endInt || other.endInt < startInt) return listOf(this)

        // Compute the non-overlapping ranges and convert back to CIDRs
        val result = mutableListOf<CidrBlock>()

        // Add the range before the removed block
        if (other.startInt > startInt) {
            result.addAll(rangeToCidrs(startInt, other.startInt - 1))
        }

        // Add the range after the removed block
        if (other.endInt < endInt) {
            result.addAll(rangeToCidrs(other.endInt + 1, endInt))
        }

        return result
    }

    companion object {
        /**
         * Convert an InetAddress to a Long for CIDR math.
         */
        fun inetToLong(addr: InetAddress): Long {
            var result = 0L
            for (b in addr.address) {
                result = (result shl 8) or (b.toLong() and 0xFF)
            }
            return result
        }

        /**
         * Convert a Long back to an IPv4 address string (dotted quad).
         */
        fun longToInet(n: Long): String {
            return "${(n shr 24) and 0xFF}.${(n shr 16) and 0xFF}.${(n shr 8) and 0xFF}.${n and 0xFF}"
        }

        /**
         * Convert a range of IP addresses (as Longs) to minimal CIDR blocks.
         * This is used during CIDR subtraction to convert gaps back to CIDR notation.
         */
        fun rangeToCidrs(start: Long, end: Long): List<CidrBlock> {
            val out = mutableListOf<CidrBlock>()
            var s = start

            while (s <= end) {
                // Find the largest prefix (smallest prefix length) that fits in the range
                var prefix = 32
                while (prefix > 0) {
                    val blockSize = 1L shl (32 - prefix + 1)
                    val mask = blockSize - 1

                    // Check if this prefix is aligned at s and fits in the range
                    if ((s and mask) != 0L) break  // Not aligned
                    if (s + blockSize - 1 > end) break  // Doesn't fit

                    prefix--
                }

                val blockSize = 1L shl (32 - prefix)
                out.add(CidrBlock(longToInet(s), prefix))
                s += blockSize
            }

            return out
        }
    }
}
