#!/usr/bin/env bash
# Build llama-server for Android ARM64 (aarch64-linux-android) — size-optimized
# Outputs: src-tauri/gen/android/app/src/main/jniLibs/arm64-v8a/libllama_server.so
set -e

SCRIPT_DIR="$(cd "$(dirname "${BASH_SOURCE[0]}")" && pwd)"
DESKTOP_DIR="$(dirname "$SCRIPT_DIR")"
LLAMA_SRC="$DESKTOP_DIR/src-tauri/vendor/llama.cpp"
NDK_DIR="${ANDROID_NDK_HOME:-$HOME/Library/Android/sdk/ndk/27.0.11902837}"
ABI="arm64-v8a"
JNILIBS="$DESKTOP_DIR/src-tauri/gen/android/app/src/main/jniLibs/$ABI"
BUILD_DIR="$LLAMA_SRC/build-android-arm64"
STRIP="$NDK_DIR/toolchains/llvm/prebuilt/darwin-x86_64/bin/llvm-strip"

echo "=== Building llama-server for Android ARM64 (size-optimized) ==="
echo "NDK: $NDK_DIR"
echo "Output: $JNILIBS/libllama_server.so"

# Wipe old build dir to ensure fresh size-optimized build
rm -rf "$BUILD_DIR"
mkdir -p "$BUILD_DIR" "$JNILIBS"

cmake -S "$LLAMA_SRC" -B "$BUILD_DIR" \
    -DCMAKE_TOOLCHAIN_FILE="$NDK_DIR/build/cmake/android.toolchain.cmake" \
    -DANDROID_ABI="arm64-v8a" \
    -DANDROID_PLATFORM="android-28" \
    -DCMAKE_BUILD_TYPE=MinSizeRel \
    -DCMAKE_C_FLAGS_MINSIZEREL="-Oz -ffunction-sections -fdata-sections -fvisibility=hidden" \
    -DCMAKE_CXX_FLAGS_MINSIZEREL="-Oz -ffunction-sections -fdata-sections -fvisibility=hidden" \
    -DCMAKE_EXE_LINKER_FLAGS="-Wl,--gc-sections -Wl,--strip-all" \
    -DLLAMA_BUILD_SERVER=ON \
    -DLLAMA_BUILD_EXAMPLES=OFF \
    -DLLAMA_BUILD_TESTS=OFF \
    -DLLAMA_MTMD=OFF \
    -DGGML_NATIVE=OFF \
    -DGGML_OPENMP=OFF \
    -DGGML_CPU_ARM_ARCH="armv8-a" \
    -DBUILD_SHARED_LIBS=OFF \
    -DLLAMA_CURL=OFF

cmake --build "$BUILD_DIR" --target llama-server -j$(sysctl -n hw.physicalcpu)

# Strip ALL debug symbols with NDK's llvm-strip
echo "Stripping debug symbols..."
"$STRIP" --strip-all "$BUILD_DIR/bin/llama-server" -o "$JNILIBS/libllama_server.so"

echo ""
echo "✅ Done: $JNILIBS/libllama_server.so"
ls -lh "$JNILIBS/libllama_server.so"
