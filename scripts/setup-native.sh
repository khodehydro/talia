#!/usr/bin/env bash
# talia — fetch tinyasr sources + install Rust Android targets.
# Run once before building the app:
#   ./scripts/setup-native.sh
set -euo pipefail
cd "$(dirname "$0")/.."

mkdir -p native

if [ ! -d native/tinyasr/.git ]; then
    echo "==> cloning tinyasr (dkaraush/tinyasr, Apache-2.0)"
    git clone --depth 1 https://github.com/dkaraush/tinyasr.git native/tinyasr
else
    echo "==> tinyasr already cloned"
fi

if ! command -v cargo >/dev/null 2>&1; then
    echo "!! cargo not found. Install Rust first:  curl --proto '=https' --tlsv1.2 -sSf https://sh.rustup.rs | sh"
    exit 1
fi

echo "==> adding Rust Android targets"
for t in aarch64-linux-android armv7-linux-androideabi x86_64-linux-android i686-linux-android; do
    rustup target add "$t"
done

echo "==> done. You can now build with Android Studio or: ./gradlew :app:assembleDebug"
echo "    (optional, faster incremental builds: ./scripts/build-native.sh)"
