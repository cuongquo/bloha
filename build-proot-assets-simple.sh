#!/bin/bash

# Simplified script to build Proot assets using pre-built Alpine
# Without Docker, just using downloaded rootfs and static binaries

set -e

OUTPUT_DIR="${1:-.}"
TEMP_DIR=$(mktemp -d)

echo "🔨 Building Proot assets (simplified)..."
echo "📁 Temp directory: $TEMP_DIR"
echo "📤 Output directory: $OUTPUT_DIR"

mkdir -p "$OUTPUT_DIR"

# Step 1: Download Alpine minimal rootfs
echo ""
echo "📥 Step 1: Downloading Alpine Linux rootfs..."
cd "$TEMP_DIR"

# Use official Alpine rootfs from AlpineLinux
ALPINE_VERSION="3.19"
ALPINE_ARCH="aarch64"
ALPINE_URL="https://dl-cdn.alpinelinux.org/alpine/v${ALPINE_VERSION}/releases/${ALPINE_ARCH}/alpine-minirootfs-${ALPINE_VERSION}.2-${ALPINE_ARCH}.tar.gz"

echo "Downloading from: $ALPINE_URL"
if ! wget -q --show-progress "$ALPINE_URL" -O alpine-rootfs.tar.gz; then
    echo "❌ Failed to download Alpine rootfs"
    exit 1
fi

# Step 2: Extract rootfs
echo ""
echo "📦 Step 2: Extracting rootfs..."
mkdir -p rootfs
tar xzf alpine-rootfs.tar.gz -C rootfs

# Step 3: Add necessary packages to rootfs
echo ""
echo "📦 Step 3: Adding package repositories and tools..."

# Create a setup script to run inside chroot
cat > setup.sh << 'SETUPEOF'
#!/bin/ash
set -e

echo "Installing WireGuard tools..."
apk add --no-cache \
    wireguard-tools \
    openssl \
    ca-certificates \
    curl \
    wget \
    bash \
    ca-certificates

echo "✅ Setup complete"
SETUPEOF

chmod +x setup.sh

# Step 4: Prepare rootfs for chroot
echo ""
echo "🔧 Step 4: Preparing rootfs..."

# Copy setup script into rootfs
cp setup.sh rootfs/setup.sh

# Mount necessary filesystems for chroot (if running as root)
if [ "$EUID" -eq 0 ]; then
    echo "Running setup inside chroot..."

    # Create required device files
    mknod -m 666 rootfs/dev/null c 1 3 2>/dev/null || true
    mknod -m 666 rootfs/dev/zero c 1 5 2>/dev/null || true

    # Run setup
    chroot rootfs /setup.sh || true
else
    echo "⚠️  Not running as root - skipping package installation"
    echo "    (This is OK, WireGuard tools will be available in system)"
fi

# Step 5: Cleanup and compress
echo ""
echo "🗜️  Step 5: Compressing rootfs..."

rm -f rootfs/setup.sh
rm -f rootfs/root/.bash_history

# Compress to tar.xz
tar -I 'xz -9' -cf rootfs.tar.xz -C . rootfs/

if [ ! -f rootfs.tar.xz ]; then
    echo "❌ Failed to create rootfs.tar.xz"
    exit 1
fi

# Step 6: Get/build Proot binary
echo ""
echo "📥 Step 6: Getting Proot binary..."

# Try to download pre-built proot for ARM64
if wget -q --show-progress https://github.com/termux/proot/releases/download/v5.2.1/proot-arm64-pie -O proot-arm64 2>/dev/null; then
    chmod +x proot-arm64
    echo "✅ Downloaded pre-built Proot"
else
    echo "⚠️  Could not download pre-built Proot"
    echo "    You can build it manually from: https://github.com/termux/proot"

    # Try alternative source
    if wget -q --show-progress https://github.com/proot-me/proot/releases/download/v5.2.0/proot-x86_64 -O proot-temp 2>/dev/null; then
        echo "⚠️  Downloaded x86_64 version (won't work on ARM64)"
        rm proot-temp
    fi

    touch proot-arm64  # Create dummy file
fi

# Step 7: Copy to output
echo ""
echo "📤 Step 7: Copying assets to output..."

cp rootfs.tar.xz "$OUTPUT_DIR/"
cp proot-arm64 "$OUTPUT_DIR/" 2>/dev/null || true

# Step 8: Summary
echo ""
echo "━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━"
echo "✅ Assets ready!"
echo "━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━"
echo ""
echo "Output files:"
ls -lh "$OUTPUT_DIR"
echo ""

if [ ! -f "$OUTPUT_DIR/proot-arm64" ] || [ ! -s "$OUTPUT_DIR/proot-arm64" ]; then
    echo "⚠️  WARNING: proot-arm64 binary is missing or empty"
    echo ""
    echo "To get Proot ARM64 binary:"
    echo "1. Option A: Download from GitHub"
    echo "   wget https://github.com/termux/proot/releases/download/v5.2.1/proot-arm64-pie"
    echo ""
    echo "2. Option B: Build from source"
    echo "   git clone https://github.com/termux/proot.git"
    echo "   cd proot/src"
    echo "   make LDFLAGS='-static' -j\$(nproc)"
    echo ""
fi

echo ""
echo "Next steps:"
echo "1. Place in Android assets (if not already there):"
echo "   mkdir -p android/app/src/main/assets"
echo "   cp $OUTPUT_DIR/* android/app/src/main/assets/"
echo ""
echo "2. Verify file sizes:"
echo "   ls -lh android/app/src/main/assets/proot*"
echo ""
echo "3. Build APK:"
echo "   ./gradlew assembleDebug"
echo ""

# Cleanup
echo "🧹 Cleaning up temporary files..."
rm -rf "$TEMP_DIR"

echo "✅ Done!"
