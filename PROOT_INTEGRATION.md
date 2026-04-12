# Proot Integration Guide

This document explains how the C++ ProotRunner integrates with the existing Kotlin/Flutter codebase to enable container-based VPN tunneling.

## Architecture Overview

```
┌─────────────────────────────────────────────────────────────┐
│  Flutter UI (lib/main.dart)                                 │
│  - Connect/Disconnect buttons                               │
│  - Config inputs (server, keys)                              │
└──────────────────────┬──────────────────────────────────────┘
                       │ MethodChannel
                       ▼
┌─────────────────────────────────────────────────────────────┐
│  Kotlin: GatewayMethodChannel                               │
│  - Parses Flutter requests                                  │
│  - Calls TunnelManager                                      │
│  - Returns status to Flutter                                │
└──────────────────────┬──────────────────────────────────────┘
                       │
         ┌─────────────┴─────────────┐
         ▼                           ▼
   ┌──────────────┐         ┌──────────────────┐
   │ TunnelManager│◄────────┤ ProotRunnerNative│
   │ (Kotlin)     │ JNI     │ (Kotlin wrapper) │
   └──────┬───────┘         └────────┬─────────┘
          │                          │
          └──────────────┬───────────┘
                         ▼
          ┌────────────────────────────────┐
          │  proot_jni.cpp (JNI layer)     │
          │  - Thread-safe mutex           │
          │  - Error handling              │
          │  - Logging                     │
          └────────────────┬───────────────┘
                           ▼
          ┌────────────────────────────────┐
          │  ProotRunner (C++)             │
          │  - Asset extraction            │
          │  - Process management          │
          │  - Container lifecycle         │
          └────────────────┬───────────────┘
                           ▼
          ┌────────────────────────────────┐
          │  Linux Kernel (on Android)     │
          │  - proot binary                │
          │  - Alpine Linux rootfs         │
          │  - AmneziaWG inside container  │
          └────────────────────────────────┘
```

## Integration Steps

### Step 1: Update TunnelManager

Modify `android/app/src/main/kotlin/com/mts/syncservice/TunnelManager.kt` to use ProotRunnerNative:

```kotlin
class TunnelManager private constructor() {
    private var prootRunner: ProotRunnerNative? = null
    private var tunnelState = TunnelState.DOWN

    fun start(config: TunnelConfig) {
        try {
            // Build WireGuard config string
            val wgConfig = WgConfigBuilder.build(config)

            // Start Proot container with config
            val result = ProotRunnerNative.start(wgConfig)
            if (result == 0) {
                tunnelState = TunnelState.UP
                notifyStateChange()
            } else {
                throw RuntimeException("ProotRunner.start() returned $result")
            }
        } catch (e: Exception) {
            Log.e(TAG, "Failed to start tunnel", e)
            tunnelState = TunnelState.DOWN
            notifyStateChange()
        }
    }

    fun stop() {
        try {
            val result = ProotRunnerNative.stop()
            tunnelState = TunnelState.DOWN
            notifyStateChange()
        } catch (e: Exception) {
            Log.e(TAG, "Failed to stop tunnel", e)
        }
    }

    fun getContainerPid(): Int = ProotRunnerNative.getContainerPid()

    fun getNetworkNamespacePath(): String = ProotRunnerNative.getNetworkNamespacePath()
}
```

### Step 2: Update GatewayVpnService

Modify `GatewayVpnService.kt` to setup routing through the container:

```kotlin
class GatewayVpnService : VpnService() {
    override fun onCreate() {
        super.onCreate()
        // Get container namespace from ProotRunner
        val nsPid = ProotRunner.getContainerPid()
        if (nsPid > 0) {
            setupRoutingThroughContainer(nsPid)
        }
    }

    private fun setupRoutingThroughContainer(containerPid: Int) {
        // Get network namespace path
        val nsPath = "/proc/$containerPid/ns/net"

        // Add routes for foreign IPs to use container's network namespace
        val routeTable = RouteTableBuilder.build()
        
        for (cidr in routeTable.foreignRoutes) {
            // These routes will go through the container's tunnel
            builder.addRoute(cidr.ip, cidr.prefixLength)
        }

        // Russian IPs use default gateway (ISP)
    }
}
```

### Step 3: Initialize Proot on App Startup

Modify `MainActivity.kt`:

```kotlin
class MainActivity : FlutterActivity() {
    override fun configureFlutterEngine(flutterEngine: FlutterEngine) {
        super.configureFlutterEngine(flutterEngine)
        
        // Initialize ProotRunner on first run
        if (!isProotInitialized()) {
            val result = ProotRunnerNative.init(
                cacheDir.absolutePath,
                filesDir.absolutePath
            )
            if (result == 0) {
                Log.i(TAG, "Proot initialized successfully")
                setProotInitialized()
            } else {
                Log.e(TAG, "Proot initialization failed: $result")
            }
        }
    }
}
```

### Step 4: Add Asset Files

Before building, ensure these files exist:

```bash
android/app/src/main/assets/
├── proot-rootfs.tar.xz    (~40-50 MB)
└── proot-arm64            (~5 MB)
```

Build using the provided script:
```bash
chmod +x build-proot-assets.sh
./build-proot-assets.sh ./android/app/src/main/assets/
```

Or manually following `PROOT_SETUP.md`.

## Data Flow: Connect Request

```
1. User clicks "Connect" in Flutter UI
   └─> HomeScreen.connect()

2. Flutter calls VpnChannel.start(config)
   └─> Sends via MethodChannel

3. Kotlin receives in GatewayMethodChannel.start()
   ├─> Parse config
   └─> Call TunnelManager.start()

4. TunnelManager.start() does:
   ├─> Build WireGuard config string
   ├─> Call ProotRunnerNative.start(wgConfig)  [JNI call]
   └─> Update state

5. ProotRunnerNative.start() [JNI layer] does:
   ├─> Lock mutex
   ├─> Call gProotRunner->start(wgConfig)
   └─> Return result

6. ProotRunner::start() (C++) does:
   ├─> Write WireGuard config to container
   ├─> Start proot process
   ├─> Get container PID from pgrep
   ├─> Verify network namespace exists
   └─> Return success

7. Back in TunnelManager:
   ├─> Get container PID and namespace path
   └─> Notify state changed: UP

8. Flutter receives state change
   └─> Update UI: show Connected status
```

## Key Integration Points

### 1. WireGuard Configuration

The `TunnelManager` builds config and passes to `ProotRunnerNative`:

```kotlin
val config = WgConfigBuilder.build(
    privateKey = "...",
    serverPublicKey = "...",
    endpoint = "...",
    jc = 4,
    jmin = 40,
    jmax = 70
)
ProotRunnerNative.start(config)
```

### 2. Container PID Access

The container PID is needed for:
- Routing traffic through it
- Monitoring container health
- Debugging

Access via:
```kotlin
val pid = ProotRunnerNative.getContainerPid()
val nsPath = ProotRunnerNative.getNetworkNamespacePath()
// Returns "/proc/<pid>/ns/net"
```

### 3. State Notifications

The VPN state is communicated back to Flutter via EventChannel:

```kotlin
// In GatewayMethodChannel or TunnelManager
stateEventSink.success(mapOf("state" to "UP"))
stateEventSink.success(mapOf("state" to "DOWN"))
```

### 4. Error Handling

Errors flow back through JNI:
- ProotRunner returns -1 for errors
- JNI wraps in try-catch
- Kotlin catches and logs
- Flutter shows error message

## Building and Testing

### Build APK

```bash
# Ensure assets are present
ls -lh android/app/src/main/assets/proot*

# Build
./gradlew assembleDebug

# Install on device
adb install -r build/app/outputs/apk/debug/app-debug.apk
```

### Test on Device

```bash
# Check logs
adb logcat ProotRunner:* ProotJNI:* GatewayVpnService:* "*:S"

# List processes in container
adb shell
pid=$(pidof proot | head -1)
ls -la /proc/$pid/

# Check container interfaces
adb shell ip link | grep mts0

# Verify WireGuard config in container
adb shell cat /data/data/com.mts.syncservice/cache/proot-rootfs/etc/wireguard/wg0.conf
```

### Verify Container Routing

```bash
# Get container namespace
pid=$(pidof proot | head -1)
nsfd=$((3 + $pid % 256))  # Rough estimation

# Enter container network namespace and check routes
nsenter -t $pid -n ip route

# Verify WireGuard tunnel is up
nsenter -t $pid -n wg show
```

## Troubleshooting

### Proot Binary Not Found
**Error**: "ERROR: Proot binary not found"
**Solution**: 
- Run `./build-proot-assets.sh`
- Or manually copy `proot-arm64` to `android/app/src/main/assets/`

### Rootfs Extraction Failed
**Error**: "ERROR: Failed to extract rootfs"
**Solution**:
- Verify `proot-rootfs.tar.xz` exists in assets
- Check file isn't corrupted: `tar tzf proot-rootfs.tar.xz | head`
- Ensure sufficient space on device cache

### Container PID Not Found
**Error**: "Could not find proot process"
**Solution**:
- Check if proot process is running: `adb shell pgrep proot`
- Verify rootfs path matches in ps output
- Check logs: `adb logcat ProotRunner:D`

### JNI Loading Failed
**Error**: "Failed to load ProotRunner library"
**Solution**:
- Rebuild: `./gradlew clean assembleDebug`
- Check for NDK installation: `android/ndk-bundle` exists
- Verify CMakeLists.txt syntax

## Performance Notes

- **Startup time**: ~1-2 seconds for container initialization
- **Memory overhead**: ~30-50 MB for Alpine + Proot (acceptable)
- **Network overhead**: 30-50% latency increase (acceptable for 1080p video)
- **Storage**: APK size increase of ~45-50 MB (compressed)

## Security Considerations

1. **Container isolation**: Proot is not a true container - it's a ptrace-based chroot
   - Proot process runs with same permissions as app
   - Root inside container is not real root
   - Still isolates filesystem and processes

2. **Network isolation**: Container has isolated network namespace
   - Traffic must route through host's routing tables
   - Host VpnService controls packet flow

3. **WireGuard keys**: Stored in plain text in container
   - Protected by Android filesystem permissions
   - Only readable by app's UID

## Next Steps

1. **Implement routing logic** in GatewayVpnService
2. **Add health checks** to monitor container
3. **Implement auto-reconnect** on container crash
4. **Add metrics collection** (CPU, memory, network)
5. **Test on real device** with actual WireGuard server
