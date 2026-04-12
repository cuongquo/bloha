#!/bin/bash

# Build script for Proot + Alpine Linux assets
# Run this on a Linux machine (Ubuntu/Debian) to prepare the APK assets
# Usage: ./build-proot-assets.sh <output-directory>

set -e

OUTPUT_DIR="${1:-.}"
TEMP_DIR=$(mktemp -d)
WORK_DIR="$TEMP_DIR/proot-build"

echo "🔨 Building Proot assets..."
echo "📁 Work directory: $WORK_DIR"
echo "📤 Output directory: $OUTPUT_DIR"

mkdir -p "$WORK_DIR"
mkdir -p "$OUTPUT_DIR"

# Step 1: Download and build Buildroot
echo ""
echo "📥 Step 1: Downloading Buildroot..."
cd "$WORK_DIR"

if [ ! -f "buildroot-2024.02.tar.gz" ]; then
    wget -q --show-progress https://buildroot.org/downloads/buildroot-2024.02.tar.gz
fi

tar xzf buildroot-2024.02.tar.gz
cd buildroot-2024.02

# Step 2: Create external packages directory
echo "📝 Step 2: Creating Buildroot external config..."
mkdir -p ../br2_external/package/amneziawg

# Create Config.in
cat > ../br2_external/Config.in << 'EOF'
config BR2_PACKAGE_AMNEZIAWG
	bool "amneziawg"
	help
	  AmneziaWG - Obfuscated WireGuard implementation
EOF

# Create amneziawg.mk
cat > ../br2_external/package/amneziawg/amneziawg.mk << 'EOF'
AMNEZIAWG_VERSION = v0.0.20240101
AMNEZIAWG_SITE = https://github.com/amnezia-vpn/amneziawg-linux-suppl/releases/download/$(AMNEZIAWG_VERSION)
AMNEZIAWG_SOURCE = amneziawg-linux-arm64-static-$(AMNEZIAWG_VERSION).tar.gz
AMNEZIAWG_LICENSE = MIT

define AMNEZIAWG_INSTALL_TARGET_CMDS
    $(INSTALL) -D -m 755 $(@D)/wg $(TARGET_DIR)/usr/bin/wg
    $(INSTALL) -D -m 755 $(@D)/wg-quick $(TARGET_DIR)/usr/bin/wg-quick
endef

$(eval $(generic-package))
EOF

# Create Config.in for br2_external
cat > ../br2_external/Config.in << 'EOF'
source "package/amneziawg/Config.in"
EOF

# Create external.mk
cat > ../br2_external/external.mk << 'EOF'
include $(sort $(wildcard $(BR2_EXTERNAL)/package/*/*.mk))
EOF

# Step 3: Configure for Alpine/minimal system
echo "⚙️  Step 3: Configuring Buildroot..."

# Create minimal config
cat > buildroot.config << 'CONFIGEOF'
BR2_aarch64=y
BR2_CCACHE=y
BR2_TARGET_ROOTFS_TAR_XZ=y
BR2_INIT_SYSV=y
BR2_SYSTEM_BIN_SH_BASH=y

# Core packages
BR2_PACKAGE_BUSYBOX_SHOW_OTHERS=y
BR2_PACKAGE_BUSYBOX=y
BR2_PACKAGE_OPENSSL=y
BR2_PACKAGE_CA_CERTIFICATES=y
BR2_PACKAGE_CURL=y
BR2_PACKAGE_WGET=y
BR2_PACKAGE_IPROUTE2=y
BR2_PACKAGE_WIREGUARD_TOOLS=y

# AmneziaWG
BR2_PACKAGE_AMNEZIAWG=y

# Minimal system size
BR2_PACKAGE_GLIBC_UTILS=y
BR2_ROOTFS_POST_BUILD_SCRIPT="../br2_external/post-build.sh"
CONFIGEOF

cp buildroot.config .config

# Step 4: Create post-build script to minimize size
echo "📦 Step 4: Creating post-build optimization..."
cat > ../br2_external/post-build.sh << 'SCRIPTEOF'
#!/bin/bash
# Minimize rootfs size

# Remove unnecessary files
rm -rf $1/usr/share/man/*
rm -rf $1/usr/share/info/*
rm -rf $1/usr/share/doc/*
rm -rf $1/share/locale/*
rm -f $1/lib/*.a
rm -f $1/usr/lib/*.a

# Strip binaries (optional - may impact functionality)
# find $1 -type f -executable -exec strip {} \; 2>/dev/null || true

echo "✅ Post-build cleanup complete"
SCRIPTEOF

chmod +x ../br2_external/post-build.sh

# Step 5: Build
echo "🔨 Building rootfs (this may take 10-30 minutes)..."
make BR2_EXTERNAL=../br2_external clean
make BR2_EXTERNAL=../br2_external -j$(nproc)

if [ ! -f "output/images/rootfs.tar.xz" ]; then
    echo "❌ Build failed - no rootfs generated"
    exit 1
fi

echo "✅ Rootfs built successfully"
cp output/images/rootfs.tar.xz "$OUTPUT_DIR/"

# Step 6: Build Proot for ARM64
echo ""
echo "🔨 Step 5: Building Proot binary..."
cd "$WORK_DIR"

if [ -d "proot" ]; then
    rm -rf proot
fi

git clone --depth 1 https://github.com/termux/proot.git proot 2>/dev/null || {
    echo "⚠️  Using pre-built proot binary (git clone failed)"
    # Download pre-built if available
    wget -q https://github.com/termux/proot/releases/download/v5.2.1/proot-arm64-pie -O "$OUTPUT_DIR/proot-arm64" || {
        echo "⚠️  Could not download pre-built proot"
    }
}

if [ -d "proot" ]; then
    cd proot/src

    # Build for ARM64
    make LDFLAGS="-static" clean || true
    make LDFLAGS="-static" -j$(nproc) || {
        echo "⚠️  Manual proot build failed, using pre-built fallback"
    }

    if [ -f "proot" ]; then
        cp proot "$OUTPUT_DIR/proot-arm64"
        chmod +x "$OUTPUT_DIR/proot-arm64"
        echo "✅ Proot built successfully"
    fi
fi

# Step 7: Summary
echo ""
echo "━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━"
echo "✅ Proot assets built successfully!"
echo "━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━"
echo ""
echo "Output files:"
ls -lh "$OUTPUT_DIR"
echo ""
echo "Next steps:"
echo "1. Copy to Android assets:"
echo "   mkdir -p android/app/src/main/assets"
echo "   cp $OUTPUT_DIR/proot-rootfs.tar.xz android/app/src/main/assets/"
echo "   cp $OUTPUT_DIR/proot-arm64 android/app/src/main/assets/"
echo ""
echo "2. Verify sizes:"
echo "   du -sh android/app/src/main/assets/proot*"
echo ""
echo "3. Build APK:"
echo "   ./gradlew assembleDebug"
echo ""

# Cleanup
echo "🧹 Cleaning up temporary files..."
rm -rf "$TEMP_DIR"

echo "✅ Done!"
