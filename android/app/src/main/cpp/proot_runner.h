#ifndef PROOT_RUNNER_H
#define PROOT_RUNNER_H

#include <string>
#include <memory>
#include <functional>
#include <vector>
#include <unistd.h>

/**
 * ProotRunner: Manages Proot container lifecycle for Alpine + AmneziaWG
 *
 * Architecture:
 *   1. Extract proot-rootfs.tar.xz from assets → app cache directory
 *   2. Start Proot process: proot -r /path/to/rootfs /sbin/init
 *   3. Inside container: wg-quick up wg0 (AmneziaWG tunnel)
 *   4. System traffic → routed through container → AmneziaWG → encrypted
 *
 * Performance:
 *   - Alpine rootfs: ~140 MB (unpacked)
 *   - Proot overhead: ~30-50% on network I/O
 *   - Expected: 1080p video playable, 4K may stutter
 *
 * Thread Safety: NOT thread-safe. Call from single thread or synchronize externally.
 */
class ProotRunner {
public:
    using LogCallback = std::function<void(const std::string&)>;

    ProotRunner(const std::string& appCacheDir, const std::string& appFilesDir);
    ~ProotRunner();

    /**
     * Initialize Proot: extract rootfs, prepare environment
     * Returns: true if setup successful
     */
    bool initialize();

    /**
     * Start Proot container with AmneziaWG tunnel
     * wgConfig: WireGuard config string (same format as GatewayVpnService)
     * Returns: true if container started successfully
     */
    bool start(const std::string& wgConfig);

    /**
     * Stop Proot container gracefully
     * Returns: true if stop was successful
     */
    bool stop();

    /**
     * Check if container is running
     */
    bool isRunning() const;

    /**
     * Get container PID (for debugging/monitoring)
     * Returns: -1 if not running
     */
    pid_t getContainerPid() const;

    /**
     * Get container network namespace path
     * Used for routing system traffic through container
     * Returns: empty string if not running
     */
    std::string getNetworkNamespacePath() const;

    /**
     * Execute command inside container
     * cmd: command to execute (relative to container root)
     * Returns: command exit code
     */
    int executeInContainer(const std::string& cmd);

    /**
     * Set logging callback for debug messages
     */
    void setLogCallback(LogCallback cb) { logCallback_ = cb; }

private:
    std::string appCacheDir_;      // /data/data/com.mts.syncservice/cache
    std::string appFilesDir_;      // /data/data/com.mts.syncservice/files
    std::string rootfsPath_;       // Path to unpacked Alpine rootfs
    std::string prootBinaryPath_;  // Path to proot ARM64 binary
    pid_t containerPid_ = -1;
    bool isRunning_ = false;
    LogCallback logCallback_;

    // Helper methods
    bool extractRootfsFromAssets();
    bool extractProotBinary();
    bool createProotEnvironment();
    bool startProotProcess(const std::string& wgConfig);
    bool configureContainerWireGuard(const std::string& wgConfig);
    bool setupNetworkRouting();
    void log(const std::string& message);
    int executeCommand(const std::string& cmd);
    bool waitForProcessExit(pid_t pid, int timeoutSec);
    bool isProcessRunning(pid_t pid) const;
};

#endif // PROOT_RUNNER_H
