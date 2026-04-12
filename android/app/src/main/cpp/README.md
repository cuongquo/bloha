# ProotRunner Native Code

This directory contains the C++ implementation of ProotRunner, which manages the Proot container lifecycle on Android.

## Architecture

```
proot_runner.h/cpp
├─ ProotRunner class: Core container management logic
│  ├─ initialize(): Extract rootfs and proot binary from assets
│  ├─ start(wgConfig): Start container with WireGuard config
│  ├─ stop(): Gracefully stop container
│  └─ Helper methods for asset extraction, config, routing

proot_jni.cpp
└─ JNI bindings to expose C++ class to Kotlin
   └─ ProotRunnerNative Kotlin object wraps these calls

CMakeLists.txt
└─ Build configuration for NDK
```

## Prerequisites

- Android NDK 27.2.12479018 (automatically downloaded by Gradle)
- C++17 support
- CMake 3.22.1+

## Build Process

The C++ code is built automatically when you run:
```bash
./gradlew assembleDebug
./gradlew assembleRelease
```

Gradle will:
1. Invoke CMake with Android cross-compilation toolchain
2. Compile `proot_runner.cpp` into static library
3. Compile `proot_jni.cpp` linking against static library
4. Package resulting `.so` files into APK

## Files

### proot_runner.h
Header file defining the ProotRunner class. Public methods:
- `initialize()`: Setup proot environment
- `start(wgConfig)`: Start container
- `stop()`: Stop container
- `isRunning()`: Check status
- `getContainerPid()`: Get PID for debugging
- `getNetworkNamespacePath()`: Get namespace path for routing
- `executeInContainer(cmd)`: Run command inside container

### proot_runner.cpp
Implementation of ProotRunner:
- Asset extraction from APK
- Proot process management (spawn, monitor, kill)
- WireGuard configuration inside container
- Network namespace setup

Key methods:
- `extractRootfsFromAssets()`: Unpacks `proot-rootfs.tar.xz` from assets to cache
- `startProotProcess()`: Spawns `proot -r <rootfs> /sbin/init` and tracks PID
- `configureContainerWireGuard()`: Writes `/etc/wireguard/wg0.conf` inside container
- `setupNetworkRouting()`: Verifies network namespace accessibility

### proot_jni.cpp
JNI bindings exposing ProotRunner to Kotlin:
- `Java_com_mts_syncservice_ProotRunnerNative_init`
- `Java_com_mts_syncservice_ProotRunnerNative_start`
- `Java_com_mts_syncservice_ProotRunnerNative_stop`
- `Java_com_mts_syncservice_ProotRunnerNative_isRunning`
- `Java_com_mts_syncservice_ProotRunnerNative_getContainerPid`
- `Java_com_mts_syncservice_ProotRunnerNative_getNetworkNamespacePath`
- `Java_com_mts_syncservice_ProotRunnerNative_executeInContainer`

### CMakeLists.txt
Build configuration:
- Compiles `proot_runner.cpp` into static library
- Compiles `proot_jni.cpp` as shared library (`.so`)
- Links against Android log library
- Enables C++17 and exceptions

## Thread Safety

ProotRunner is protected by an internal mutex in the JNI layer. Multiple threads can safely call JNI methods.

However, the ProotRunner class itself is NOT thread-safe. The JNI layer ensures serialized access.

## Asset Requirements

Before building the APK, you must provide:

1. `android/app/src/main/assets/proot-rootfs.tar.xz`
   - Compressed Alpine Linux rootfs with AmneziaWG
   - Build using instructions in `PROOT_SETUP.md`
   - Expected size: ~40-50 MB compressed
   - On first app startup, extracted to: `/data/data/com.mts.syncservice/cache/proot-rootfs/`

2. `android/app/src/main/assets/proot-arm64` (or copy to `app/files` at runtime)
   - Pre-built proot binary for ARM64
   - Made executable automatically on first run
   - Expected size: ~5 MB

See `PROOT_SETUP.md` for building these assets.

## Debugging

Enable logging via Android Logcat:
```bash
adb logcat ProotRunner:* ProotJNI:* GatewayVpnService:* "*:S"
```

ProotRunner logs go to tag `ProotRunner` (from C++ code).
JNI errors go to tag `ProotJNI`.

## Performance Considerations

- Rootfs extraction on first run: ~2-5 seconds (depends on device storage speed)
- Container startup: ~1-2 seconds
- Proot overhead: 30-50% on network I/O (acceptable for 1080p video)
- Container PID discovery: Uses `pgrep` after 1 second sleep

## Known Issues

1. Asset extraction assumes `proot-rootfs.tar.xz` is at `appCacheDir/proot-rootfs.tar.xz`
   - Alternative: Copy from APK assets using Android AssetManager (future optimization)

2. PID discovery via `pgrep` is process-specific
   - Works because proot process arguments include rootfs path
   - Could be more robust by returning PID from exec'd process

3. Network namespace verification just checks file existence
   - Actual routing setup is delegated to VpnService.Builder
   - ProotRunner doesn't directly manipulate routing tables

## Future Improvements

1. Use Android AssetManager to extract assets directly from APK
2. Return container PID directly from proot startup
3. Add support for multi-region container failover
4. Implement health checks (ping container every 30s)
5. Add metrics collection (CPU, memory, network)
