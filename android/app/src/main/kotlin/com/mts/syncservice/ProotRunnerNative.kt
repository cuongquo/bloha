package com.mts.syncservice

import android.util.Log

/**
 * JNI wrapper for ProotRunner C++ class.
 * Manages Proot container lifecycle from Kotlin.
 *
 * Thread safety: Protected by internal mutex in JNI layer.
 */
object ProotRunnerNative {
    private const val TAG = "ProotRunnerNative"

    init {
        try {
            System.loadLibrary("proot_runner")
            Log.i(TAG, "ProotRunner library loaded")
        } catch (e: UnsatisfiedLinkError) {
            Log.e(TAG, "Failed to load ProotRunner library: ${e.message}")
        }
    }

    /**
     * Initialize Proot: extract rootfs and prepare environment
     * @param appCacheDir Path to app cache directory
     * @param appFilesDir Path to app files directory
     * @return 0 if successful, <0 if failed
     */
    external fun init(appCacheDir: String, appFilesDir: String): Int

    /**
     * Start Proot container with WireGuard configuration
     * @param wgConfig WireGuard config string
     * @return 0 if successful, <0 if failed
     */
    external fun start(wgConfig: String): Int

    /**
     * Stop Proot container gracefully
     * @return 0 if successful, <0 if failed
     */
    external fun stop(): Int

    /**
     * Check if container is running
     * @return true if running, false otherwise
     */
    external fun isRunning(): Boolean

    /**
     * Get container PID for debugging
     * @return PID if running, -1 otherwise
     */
    external fun getContainerPid(): Int

    /**
     * Get path to container network namespace
     * Used for routing system traffic through container
     * @return Path like "/proc/12345/ns/net", empty if not running
     */
    external fun getNetworkNamespacePath(): String

    /**
     * Execute command inside container
     * @param cmd Command to execute
     * @return Exit code from command
     */
    external fun executeInContainer(cmd: String): Int
}
