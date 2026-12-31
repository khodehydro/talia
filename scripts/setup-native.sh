#!/usr/bin/env bash
# talia — the tinyasr Rust sources are VENDORED in native/tinyasr, so this
# script is usually unnecessary. It only installs the Rust Android targets
# (and clones tinyasr if the vendored copy is missing).
set -euo pipefail
cd "$(dirname "$0")/.."

if [ ! -d native/tinyasr/.git ] && [ ! -f native/tinyasr/Cargo.toml ]; then
    echo "==> vendored tinyasr missing; cloning (dkaraush/tinyasr, Apache-2.0)"
    mkdir -p native
    git clone --depth 1 https://github.com/dkaraush/tinyasr.git native/tinyasr
else
    echo "==> vendored tinyasr sources found"
fi

if ! command -v cargo >/dev/null 2>&1; then
    echo "!! cargo not found. Install Rust 1.85+ (edition 2024): https://rustup.rs"
    exit 1
fi

echo "==> adding Rust Android targets"
for t in aarch64-linux-android armv7-linux-androideabi x86_64-linux-android i686-linux-android; do
    rustup target add "$t"
done

echo "==> done. Build with Android Studio or: ./gradlew :app:assembleDebug"
