# Next Steps — MTS Sync Implementation Roadmap

## Current Status
✅ **Baseline Phase Complete**
- UI functional and tested on real device
- All infrastructure in place (Kotlin, Flutter, C++, JNI, CMake)
- Alpine Linux rootfs embedded and ready
- Proot placeholder needs to be replaced with real binary

---

## Phase 2: Full VPN Functionality (Next)

### Step 1: Obtain Proot ARM64 Binary ⏳ (BLOCKING)

**Why Critical:** Without the real Proot binary, the VPN tunnel cannot start.

**Recommended Approach:**
```bash
# Use Termux on the Android device itself (easiest option)
# Or follow Docker cross-compilation in PROOT_BINARY_GUIDE.md
```

**Verification:**
- Binary file size: 5-10 MB (uncompressed)
- Can execute on ARM64 Linux
- Supports `chroot` and mount operations

### Step 2: Integrate Proot Binary into APK

Once you have the binary:

```bash
# 1. Copy binary to assets
cp proot-arm64 /home/ilya/Документы/Projects/bloha_jump/android/app/src/main/assets/

# 2. Verify file exists
ls -lh android/app/src/main/assets/proot-arm64

# 3. Clean and rebuild
cd /home/ilya/Документы/Projects/bloha_jump
flutter clean
flutter build apk --release

# 4. Install test APK
adb install -r build/app/outputs/apk/release/app-release.apk
```

### Step 3: Test MethodChannel Integration

Add logging to verify Flutter↔Kotlin communication:

```bash
# After installing new APK
adb logcat -c
adb shell input tap 600 410  # Tap Connect button
sleep 2
adb logcat -d | grep "VMC\|Gateway\|flutter"
```

Expected logs when button is tapped:
```
I/VMC: start()
```

### Step 4: Verify Proot Extraction and Startup

```bash
adb shell
cd /data/data/com.mts.syncservice/cache
ls -la proot*
./proot-arm64 --version  # Should show version info
```

Expected output:
```
proot-v5.x.x - ...
```

---

## Phase 3: Tunnel and Routing (After Proot Works)

### File Changes Needed

| File | Changes |
|------|---------|
| `TunnelManager.kt` | Integrate ProotRunnerNative, manage lifecycle |
| `GatewayVpnService.kt` | Implement actual routing logic |
| `RouteTableBuilder.kt` | Load Russian IP whitelist, compute tunneled routes |
| `RuIpWhitelist.kt` | Download/cache ru_cidr.txt from antifilter source |

### Implementation Sequence

1. **Enhance TunnelManager** - Replace stub with real ProotRunnerNative integration
   ```kotlin
   // Pseudo-code
   fun startTunnel(config: WgConfig): Boolean {
       val initialized = prootRunner.initialize()
       val started = prootRunner.start(config.toString())
       return started
   }
   ```

2. **Implement RouteTableBuilder** - CIDR subtraction logic
   ```kotlin
   // Compute routes = 0.0.0.0/0 minus Russian CIDR blocks
   val allRoutes = CidrBlock("0.0.0.0", 0)
   val russianRoutes = RuIpWhitelist.load()
   val tunnelRoutes = allRoutes.subtract(russianRoutes)
   ```

3. **Complete GatewayVpnService** - Split routing implementation
   ```kotlin
   // Configure VPN builder with tunneled routes only
   builder.addRoute(route) for each tunneled route
   // Russian IPs automatically flow through default gateway
   ```

4. **Add RuIpWhitelist** - Download and cache IP whitelist
   ```kotlin
   // On first run or weekly refresh:
   val ipList = downloadFrom("https://antifilter.download/list/allyouneed.lst")
   cache.save(ipList)
   ```

---

## Phase 4: Anti-Detection Features (Final Polish)

### Verification Steps

| Feature | Test | Expected Result |
|---------|------|-----------------|
| Interface name | `adb shell cat /proc/net/route` | Shows `mts0` not `wg0` |
| MTU value | `adb shell ip link show mts0` | MTU 1500 (not 1400) |
| DNS leaks | `nslookup google.com` on device | Uses `1.1.1.1` |
| SOCKS5 leaks | `nc 127.0.0.1 1080` | Connection refused |
| Split routing | Visit ya.ru via Tor bridge | Shows Russian ISP IP |
| Split routing | Visit google.com | Shows tunnel server IP |

### Implementation if Issues Found

1. **Change interface name:** Modify in `GatewayVpnService.kt`
   ```kotlin
   builder.setSession("mts0")  // Instead of tun0/wg0
   ```

2. **Adjust MTU:** Already set to 1500 in code
3. **DNS configuration:** Already using 1.1.1.1 (Cloudflare)
4. **No SOCKS5 server:** Not implemented (by design)

---

## Testing Milestones

### Milestone 1: Proot Initialization ✓ NEXT
**Goal:** Verify Proot container starts and Alpine rootfs mounts
**Success Criteria:**
- Binary extracts from APK
- Proot process spawns successfully
- Container filesystem accessible

### Milestone 2: WireGuard Configuration
**Goal:** Verify AWG config generation and container injection
**Success Criteria:**
- Config written to `/etc/wireguard/wg0.conf`
- Syntax is valid AWG format
- Obfuscation parameters (Jc, H1-H4) properly included

### Milestone 3: Tunnel Establishment
**Goal:** Verify tunnel becomes active and system traffic routes through it
**Success Criteria:**
- VPN state changes to UP
- Interface appears in `ip link` output
- App shows "Connected" status

### Milestone 4: Split Routing
**Goal:** Verify Russian traffic bypasses tunnel
**Success Criteria:**
- Accessing ya.ru shows Russian ISP IP
- Accessing google.com shows tunnel server IP
- Bandwidth doesn't double (not all traffic through tunnel)

### Milestone 5: Anti-Detection
**Goal:** Verify spyware apps cannot detect the tunnel
**Success Criteria:**
- YourVPNDead reports "VPN detected" (unavoidable due to TRANSPORT_VPN)
- But no SOCKS5 leaks found
- No suspicious interface names in output

---

## File Checklist for Phase 2+

Files that need updates after Proot binary is obtained:

- [ ] `android/app/src/main/assets/proot-arm64` - Real binary needed
- [ ] `android/app/src/main/kotlin/com/mts/syncservice/TunnelManager.kt` - Full implementation
- [ ] `android/app/src/main/kotlin/com/mts/syncservice/GatewayVpnService.kt` - Full VPN logic
- [ ] `android/app/src/main/kotlin/com/mts/syncservice/RouteTableBuilder.kt` - CIDR math
- [ ] `android/app/src/main/kotlin/com/mts/syncservice/RuIpWhitelist.kt` - IP list loading
- [ ] `android/app/src/main/kotlin/com/mts/syncservice/CidrBlock.kt` - Math utilities
- [ ] `assets/ru_cidr.txt` - Russian IP CIDR blocks
- [ ] `pubspec.yaml` - Add asset declaration
- [ ] `lib/main.dart` - Error handling for tunnel failures

---

## Troubleshooting Reference

### If Proot Binary Doesn't Execute
```
Check: Binary is actually ARM64
$ file proot-arm64
Should show: "ELF 64-bit LSB ... ARM aarch64"

Check: Android permissions allow execution
$ adb shell ls -la /data/data/com.mts.syncservice/cache/proot-arm64
Should be: -rwxr-xr-x

Check: Android sandbox doesn't block it
$ adb shell /data/data/com.mts.syncservice/cache/proot-arm64 --help
If fails, may need SELinux adjustment
```

### If Rootfs Extraction Fails
```
Check: Asset compression
$ unzip -l build/app/outputs/apk/debug/app-debug.apk | grep proot-rootfs

Check: Available disk space
$ adb shell df /data/data/com.mts.syncservice/
Needs at least 3 GB free

Check: Permissions
$ adb shell ls -ld /data/data/com.mts.syncservice/cache/
Should be: drwxr-xr-x
```

### If VPN Permission Doesn't Appear
```
Check: VPN permission is declared
$ adb shell grep "android.permission.BIND_VPN" AndroidManifest.xml
Should be present

Check: GatewayVpnService is properly declared
$ adb shell pm dump com.mts.syncservice | grep -i gateway

Check: User hasn't denied it permanently
$ adb shell settings get global vpn_allowed_packages
com.mts.syncservice should be listed (or empty if not restricted)
```

---

## Success Criteria for Phase 2 Completion

✅ Proot binary successfully integrated  
✅ MethodChannel communication verified  
✅ Container initialization confirmed  
✅ Tunnel establishment working  
✅ Split routing functional  
✅ App shows Connected status when VPN active  
✅ Russian traffic routes directly (ISP IP visible)  
✅ Foreign traffic routes through tunnel (server IP visible)  

---

## Estimated Timelines

| Phase | Task | Time |
|-------|------|------|
| **Phase 2** | Obtain Proot binary | 30-60 min (building) |
| **Phase 2** | Integrate & test | 30 min |
| **Phase 3** | Routing implementation | 2-3 hours |
| **Phase 3** | Testing & debugging | 2-3 hours |
| **Phase 4** | Anti-detection hardening | 1-2 hours |
| **Phase 4** | Final testing | 1-2 hours |

**Total Remaining Time:** 8-13 hours (broken into manageable phases)

---

## Communication Channels
- If stuck on Proot binary: See PROOT_BINARY_GUIDE.md
- If Kotlin issues: Check Android Studio build output
- If Flutter issues: Run `flutter doctor` for diagnostics
- If testing issues: Consult BASELINE_TEST_REPORT.md

**Next Action:** Follow PROOT_BINARY_GUIDE.md to obtain ARM64 binary → return for Phase 2 integration.
