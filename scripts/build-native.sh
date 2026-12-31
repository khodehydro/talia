#!/usr/bin/env bash
# talia — prebuild libtinyasr.a for all Android ABIs into native/prebuilt/<abi>/.
# Requires: Rust (rustup) + Android NDK (NDK_HOME or ANDROID_NDK_HOME set, or ndk in ~/Android/Sdk/ndk/*)
set -euo pipefail
cd "$(dirname "$0")/.."

if [ ! -d native/tinyasr/.git ]; then
    ./scripts/setup-native.sh
fi

# locate the NDK
NDK="${NDK_HOME:-${ANDROID_NDK_HOME:-}}"
if [ -z "$NDK" ]; then
    for cand in "$HOME/Android/Sdk/ndk/"* "$HOME/Library/Android/sdk/ndk/"*; do
        [ -d "$cand" ] && NDK="$cand" && break
    done
fi
if [ -z "$NDK" ] || [ ! -d "$NDK" ]; then
    echo "!! Android NDK not found. Set NDK_HOME."
    exit 1
fi
HOST_TAG="$(basename "$(dirname "$(dirname "$NDK/toolchains/llvm/prebuilt/"* | head -n1)")")"
TOOLCHAIN="$NDK/toolchains/llvm/prebuilt/$HOST_TAG/bin"
echo "==> NDK: $NDK ($HOST_TAG)"

declare -A TRIPLES=(
    [arm64-v8a]=aarch64-linux-android
    [armeabi-v7a]=armv7-linux-androideabi
    [x86_64]=x86_64-linux-android
    [x86]=i686-linux-android
)

export CARGO_TARGET_DIR="$(pwd)/native/cargo-target"
mkdir -p native/prebuilt

for abi in "${!TRIPLES[@]}"; do
    t="${TRIPLES[$abi]}"
    api=24
    linker="$TOOLCHAIN/${t}${api}-clang"
    [ -x "$linker" ] || linker="$TOOLCHAIN/${t}-clang"
    echo "==> building tinyasr for $abi ($t)"
    CARGO_TARGET_"${t^^}"_LINKER="$linker" \
        cargo build --release --manifest-path native/tinyasr/Cargo.toml --features c-api --target "$t"
    mkdir -p "native/prebuilt/$abi"
    cp "$CARGO_TARGET_DIR/$t/release/libtinyasr.a" "native/prebuilt/$abi/libtinyasr.a"
done

echo "==> done. Prebuilt libs:"
ls -la native/prebuilt/*/libtinyasr.a
