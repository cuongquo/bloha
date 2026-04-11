package com.mts.syncservice

import android.content.Context
import java.io.File

/**
 * Loads Russian IP CIDR blocks from bundled assets or cached update.
 * Provides fallback hardcoded list if both sources fail.
 */
object RuIpWhitelist {

    /**
     * Load Russian IP blocks. Tries cached update first, then bundled asset.
     */
    fun load(ctx: Context): List<CidrBlock> {
        return try {
            val cached = loadFromCache(ctx)
            if (cached.isNotEmpty()) cached else loadFromAssets(ctx)
        } catch (e: Exception) {
            FALLBACK_RU_CIDRS
        }
    }

    /**
     * Load from bundled asset file (ru_cidr.txt).
     */
    private fun loadFromAssets(ctx: Context): List<CidrBlock> {
        return try {
            ctx.assets.open("ru_cidr.txt").bufferedReader().useLines { lines ->
                lines.filter { it.isNotBlank() && !it.startsWith("#") }
                    .map { parseLine(it) }
                    .filterNotNull()
                    .toList()
            }
        } catch (e: Exception) {
            emptyList()
        }
    }

    /**
     * Load from cached file in filesDir (updated at runtime).
     * Only use cache if less than 7 days old.
     */
    private fun loadFromCache(ctx: Context): List<CidrBlock> {
        val cacheFile = File(ctx.filesDir, "ru_cidr_cache.txt")
        if (!cacheFile.exists()) return emptyList()

        // Cache valid for 7 days
        val age = System.currentTimeMillis() - cacheFile.lastModified()
        if (age > 7 * 86_400_000L) return emptyList()

        return try {
            cacheFile.readLines()
                .filter { it.isNotBlank() && !it.startsWith("#") }
                .mapNotNull { parseLine(it) }
        } catch (e: Exception) {
            emptyList()
        }
    }

    /**
     * Parse a CIDR line like "192.168.1.0/24".
     */
    private fun parseLine(line: String): CidrBlock? {
        val parts = line.trim().split("/")
        if (parts.size != 2) return null
        return try {
            CidrBlock(parts[0], parts[1].toInt())
        } catch (e: Exception) {
            null
        }
    }

    /**
     * Hardcoded fallback: major Russian ISP backbone ranges.
     * Used if asset or cache unavailable. Not comprehensive but prevents total failure.
     */
    private val FALLBACK_RU_CIDRS = listOf(
        CidrBlock("5.3.0.0", 16),
        CidrBlock("5.8.0.0", 16),
        CidrBlock("77.37.0.0", 16),
        CidrBlock("87.224.0.0", 12),
        CidrBlock("95.165.0.0", 16),
        CidrBlock("109.252.0.0", 14),
        CidrBlock("188.43.0.0", 16),
        CidrBlock("195.208.0.0", 14),
        CidrBlock("212.58.0.0", 15),
        CidrBlock("213.248.0.0", 13)
    )
}
