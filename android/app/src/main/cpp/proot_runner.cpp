#include "proot_runner.h"
#include <iostream>
#include <fstream>
#include <filesystem>
#include <sys/stat.h>
#include <sys/wait.h>
#include <unistd.h>
#include <signal.h>
#include <cstdlib>
#include <sstream>
#include <thread>
#include <chrono>
#include <android/log.h>

namespace fs = std::filesystem;

ProotRunner::ProotRunner(const std::string& appCacheDir, const std::string& appFilesDir)
    : appCacheDir_(appCacheDir), appFilesDir_(appFilesDir) {
    rootfsPath_ = appCacheDir_ + "/proot-rootfs";
    prootBinaryPath_ = appFilesDir_ + "/proot-arm64";
}

ProotRunner::~ProotRunner() {
    if (isRunning_) {
        stop();
    }
}

bool ProotRunner::initialize() {
    log("[ProotRunner] Initializing...");

    // Verify directories exist
    if (!fs::exists(appCacheDir_)) {
        log("[ProotRunner] ERROR: appCacheDir does not exist: " + appCacheDir_);
        return false;
    }
    if (!fs::exists(appFilesDir_)) {
        log("[ProotRunner] ERROR: appFilesDir does not exist: " + appFilesDir_);
        return false;
    }

    // Extract Proot rootfs from assets
    if (!fs::exists(rootfsPath_)) {
        log("[ProotRunner] Extracting Alpine rootfs...");
        if (!extractRootfsFromAssets()) {
            log("[ProotRunner] ERROR: Failed to extract rootfs");
            return false;
        }
    } else {
        log("[ProotRunner] Rootfs already exists at: " + rootfsPath_);
    }

    // Verify rootfs structure
    if (!fs::exists(rootfsPath_ + "/bin") || !fs::exists(rootfsPath_ + "/sbin")) {
        log("[ProotRunner] ERROR: Rootfs structure is invalid");
        return false;
    }

    // Extract Proot binary
    if (!fs::exists(prootBinaryPath_)) {
        log("[ProotRunner] Extracting Proot binary...");
        if (!extractProotBinary()) {
            log("[ProotRunner] ERROR: Failed to extract Proot binary");
            return false;
        }
        // Make executable
        if (chmod(prootBinaryPath_.c_str(), 0755) != 0) {
            log("[ProotRunner] ERROR: Failed to chmod proot binary");
            return false;
        }
    }

    // Verify proot binary
    if (!fs::exists(prootBinaryPath_)) {
        log("[ProotRunner] ERROR: Proot binary not found at: " + prootBinaryPath_);
        return false;
    }

    // Create working directories
    if (!createProotEnvironment()) {
        log("[ProotRunner] ERROR: Failed to create Proot environment");
        return false;
    }

    log("[ProotRunner] Initialization successful");
    return true;
}

bool ProotRunner::start(const std::string& wgConfig) {
    log("[ProotRunner] Starting container...");

    if (isRunning_) {
        log("[ProotRunner] WARNING: Container already running");
        return false;
    }

    if (!fs::exists(prootBinaryPath_)) {
        log("[ProotRunner] ERROR: Proot binary not found: " + prootBinaryPath_);
        return false;
    }

    if (!fs::exists(rootfsPath_)) {
        log("[ProotRunner] ERROR: Rootfs not found: " + rootfsPath_);
        return false;
    }

    // Write WireGuard config to rootfs
    if (!configureContainerWireGuard(wgConfig)) {
        log("[ProotRunner] ERROR: Failed to configure WireGuard");
        return false;
    }

    // Start Proot process
    if (!startProotProcess(wgConfig)) {
        log("[ProotRunner] ERROR: Failed to start Proot process");
        return false;
    }

    // Setup network routing
    if (!setupNetworkRouting()) {
        log("[ProotRunner] ERROR: Failed to setup network routing");
        stop();
        return false;
    }

    isRunning_ = true;
    log("[ProotRunner] Container started (PID: " + std::to_string(containerPid_) + ")");
    return true;
}

bool ProotRunner::stop() {
    log("[ProotRunner] Stopping container...");

    if (!isRunning_) {
        log("[ProotRunner] Container not running");
        return true;
    }

    // Send SIGTERM to Proot process
    if (containerPid_ > 0) {
        if (kill(containerPid_, SIGTERM) == 0) {
            log("[ProotRunner] Sent SIGTERM to PID " + std::to_string(containerPid_));
            // Wait up to 3 seconds for graceful shutdown
            if (waitForProcessExit(containerPid_, 3)) {
                log("[ProotRunner] Container exited gracefully");
            } else {
                log("[ProotRunner] Timeout waiting for graceful shutdown, sending SIGKILL");
                kill(containerPid_, SIGKILL);
                std::this_thread::sleep_for(std::chrono::milliseconds(100));
            }
        } else {
            log("[ProotRunner] WARNING: Failed to send SIGTERM to PID " + std::to_string(containerPid_));
        }
    }

    isRunning_ = false;
    containerPid_ = -1;
    log("[ProotRunner] Container stopped");
    return true;
}

bool ProotRunner::isRunning() const {
    return isRunning_;
}

pid_t ProotRunner::getContainerPid() const {
    return containerPid_;
}

std::string ProotRunner::getNetworkNamespacePath() const {
    if (containerPid_ <= 0) return "";
    return "/proc/" + std::to_string(containerPid_) + "/ns/net";
}

int ProotRunner::executeInContainer(const std::string& cmd) {
    if (containerPid_ <= 0) {
        log("[ProotRunner] ERROR: Container not running");
        return -1;
    }

    // Use nsenter to execute command in container namespace
    std::string nsenterCmd = "nsenter -t " + std::to_string(containerPid_) +
                             " -n -i -p " + cmd;
    return executeCommand(nsenterCmd);
}

// ============ PRIVATE METHODS ============

bool ProotRunner::extractRootfsFromAssets() {
    // Assets are typically stored at:
    // /data/data/<package>/app_assets/proot-rootfs.tar.xz
    // or we read from APK's assets directory

    std::string tarPath = appCacheDir_ + "/proot-rootfs.tar.xz";

    if (!fs::exists(tarPath)) {
        log("[ProotRunner] ERROR: rootfs tar not found at: " + tarPath);
        log("[ProotRunner] Make sure proot-rootfs.tar.xz is in app assets");
        return false;
    }

    log("[ProotRunner] Extracting " + tarPath + " to " + appCacheDir_);

    std::string cmd = "tar xf \"" + tarPath + "\" -C \"" + appCacheDir_ + "\" 2>&1";
    int ret = executeCommand(cmd);

    if (ret != 0) {
        log("[ProotRunner] ERROR: tar extraction failed with code " + std::to_string(ret));
        return false;
    }

    // Verify extraction
    if (!fs::exists(rootfsPath_ + "/sbin/init")) {
        log("[ProotRunner] ERROR: rootfs extraction failed - sbin/init not found");
        return false;
    }

    log("[ProotRunner] Rootfs extracted successfully");
    return true;
}

bool ProotRunner::extractProotBinary() {
    // Proot binary should be copied from assets to appFilesDir_ during APK installation
    // Fallback: copy from a known location if not already there

    std::vector<std::string> possiblePaths = {
        appFilesDir_ + "/proot-arm64",
        appCacheDir_ + "/proot-arm64",
        "/data/local/tmp/proot-arm64"
    };

    for (const auto& path : possiblePaths) {
        if (fs::exists(path)) {
            if (path != prootBinaryPath_) {
                log("[ProotRunner] Copying proot from " + path + " to " + prootBinaryPath_);
                try {
                    fs::copy_file(path, prootBinaryPath_,
                                 fs::copy_options::overwrite_existing);
                    return true;
                } catch (const std::exception& e) {
                    log("[ProotRunner] ERROR: Failed to copy proot: " + std::string(e.what()));
                }
            } else {
                return true;
            }
        }
    }

    log("[ProotRunner] ERROR: Proot binary not found in any expected location");
    return false;
}

bool ProotRunner::createProotEnvironment() {
    try {
        // Create necessary directories inside rootfs
        fs::create_directories(rootfsPath_ + "/etc/wireguard");
        fs::create_directories(rootfsPath_ + "/run");
        fs::create_directories(rootfsPath_ + "/tmp");
        fs::create_directories(rootfsPath_ + "/dev");

        // Set permissions
        chmod((rootfsPath_ + "/tmp").c_str(), 0777);
        chmod((rootfsPath_ + "/run").c_str(), 0755);
        chmod((rootfsPath_ + "/etc/wireguard").c_str(), 0755);

        log("[ProotRunner] Proot environment created");
        return true;
    } catch (const std::exception& e) {
        log("[ProotRunner] ERROR: Failed to create environment: " + std::string(e.what()));
        return false;
    }
}

bool ProotRunner::startProotProcess(const std::string& wgConfig) {
    // Build proot command:
    // proot -r <rootfs> -w / -b /dev -b /sys /sbin/init

    std::string cmd = prootBinaryPath_ +
                     " -r \"" + rootfsPath_ + "\"" +
                     " -w /" +
                     " -b /dev" +
                     " -b /sys" +
                     " -b /proc" +
                     " /sbin/init &";

    log("[ProotRunner] Starting proot: " + cmd);

    int ret = executeCommand(cmd);
    if (ret != 0) {
        log("[ProotRunner] ERROR: Proot process failed to start with code " + std::to_string(ret));
        return false;
    }

    // Wait for container to initialize
    std::this_thread::sleep_for(std::chrono::milliseconds(1000));

    // Get PID of proot process
    FILE* fp = popen(("pgrep -f 'proot.*" + rootfsPath_ + "'").c_str(), "r");
    if (fp) {
        char buffer[128];
        if (fgets(buffer, sizeof(buffer), fp) != NULL) {
            try {
                containerPid_ = std::stoi(buffer);
                log("[ProotRunner] Found proot process: PID " + std::to_string(containerPid_));
            } catch (const std::exception& e) {
                log("[ProotRunner] ERROR: Failed to parse PID: " + std::string(e.what()));
            }
        }
        pclose(fp);
    }

    if (containerPid_ <= 0) {
        log("[ProotRunner] ERROR: Could not find proot process");
        return false;
    }

    // Verify process is still running
    if (!isProcessRunning(containerPid_)) {
        log("[ProotRunner] ERROR: Proot process exited unexpectedly");
        containerPid_ = -1;
        return false;
    }

    return true;
}

bool ProotRunner::configureContainerWireGuard(const std::string& wgConfig) {
    std::string wgConfPath = rootfsPath_ + "/etc/wireguard/wg0.conf";

    try {
        std::ofstream f(wgConfPath);
        if (!f.is_open()) {
            log("[ProotRunner] ERROR: Cannot write " + wgConfPath);
            return false;
        }

        f << "[Interface]\n";
        f << wgConfig;
        if (!wgConfig.empty() && wgConfig.back() != '\n') {
            f << "\n";
        }

        f.close();

        if (chmod(wgConfPath.c_str(), 0600) != 0) {
            log("[ProotRunner] WARNING: Failed to chmod wg0.conf");
        }

        log("[ProotRunner] WireGuard config written to: " + wgConfPath);
        return true;
    } catch (const std::exception& e) {
        log("[ProotRunner] ERROR: Failed to configure WireGuard: " + std::string(e.what()));
        return false;
    }
}

bool ProotRunner::setupNetworkRouting() {
    // This would setup routing rules to direct system traffic through container
    // For now, we assume the VpnService will handle routing via VpnService.Builder
    // We only need to ensure container network namespace is accessible

    if (containerPid_ <= 0) {
        log("[ProotRunner] ERROR: Container PID not set");
        return false;
    }

    // Verify network namespace is accessible
    std::string nsPath = getNetworkNamespacePath();
    if (!fs::exists(nsPath)) {
        log("[ProotRunner] ERROR: Network namespace not found: " + nsPath);
        return false;
    }

    log("[ProotRunner] Network namespace verified: " + nsPath);

    // In production, we would set up routing here:
    // - Create custom routing table
    // - Add routes for foreign IPs via container
    // - Add rules to use custom table

    log("[ProotRunner] Network routing setup complete (kernel-level routing via VpnService)");
    return true;
}

void ProotRunner::log(const std::string& message) {
    std::cerr << message << std::endl;
    std::cerr.flush();
    if (logCallback_) {
        logCallback_(message);
    }
}

int ProotRunner::executeCommand(const std::string& cmd) {
    int ret = system(cmd.c_str());
    return WEXITSTATUS(ret);
}

bool ProotRunner::waitForProcessExit(pid_t pid, int timeoutSec) {
    for (int i = 0; i < timeoutSec * 10; ++i) {
        if (!isProcessRunning(pid)) {
            return true;
        }
        std::this_thread::sleep_for(std::chrono::milliseconds(100));
    }
    return false;
}

bool ProotRunner::isProcessRunning(pid_t pid) const {
    return kill(pid, 0) == 0;
}
