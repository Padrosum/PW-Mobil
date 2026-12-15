#!/usr/bin/env bash
set -euo pipefail

# Builds `libvisionpsy.so` (llama.cpp + ggml-vulkan + libmtmd + JNI) for Samsung Galaxy S25 (arm64-v8a, 16KB page-aligned).
ROOT_DIR="$(cd "$(dirname "${BASH_SOURCE[0]}")/.." && pwd)"
LLAMA_DIR="${ROOT_DIR}/vendor/llama.cpp"
VULKAN_HEADERS_DIR="${ROOT_DIR}/vendor/Vulkan-Headers"
BUILD_DIR="${ROOT_DIR}/native/visionpsy/build/arm64-v8a"
OUT_DIR="${ROOT_DIR}/android/app/src/main/jniLibs/arm64-v8a"
NDK="${ANDROID_NDK_HOME:-${HOME}/Android/Sdk/ndk/27.2.12479018}"

if [ ! -d "${LLAMA_DIR}" ]; then
    echo "==> Cloning ggml-org/llama.cpp (shallow)"
    mkdir -p "${ROOT_DIR}/vendor"
    git clone --depth 1 https://github.com/ggml-org/llama.cpp.git "${LLAMA_DIR}"
fi

if [ ! -d "${VULKAN_HEADERS_DIR}" ]; then
    echo "==> Cloning KhronosGroup/Vulkan-Headers (shallow, for vulkan.hpp)"
    mkdir -p "${ROOT_DIR}/vendor"
    git clone --depth 1 https://github.com/KhronosGroup/Vulkan-Headers.git "${VULKAN_HEADERS_DIR}"
fi

cmake -S "${ROOT_DIR}/native/visionpsy" -B "${BUILD_DIR}" \
    -DCMAKE_TOOLCHAIN_FILE="${NDK}/build/cmake/android.toolchain.cmake" \
    -DANDROID_ABI=arm64-v8a \
    -DANDROID_PLATFORM=android-29 \
    -DCMAKE_BUILD_TYPE=Release \
    -DLLAMA_CPP_DIR="${LLAMA_DIR}" \
    -DGGML_CPU_ARM_ARCH="armv8.2-a+dotprod+i8mm" \
    -DGGML_VULKAN=ON \
    -DVulkan_INCLUDE_DIR="${VULKAN_HEADERS_DIR}/include" \
    -DVulkan_LIBRARY="${NDK}/toolchains/llvm/prebuilt/linux-x86_64/sysroot/usr/lib/aarch64-linux-android/29/libvulkan.so" \
    -DVulkan_GLSLC_EXECUTABLE="${NDK}/shader-tools/linux-x86_64/glslc"

cmake --build "${BUILD_DIR}" --target visionpsy -j"$(nproc)"

mkdir -p "${OUT_DIR}"
cp "${BUILD_DIR}/libvisionpsy.so" "${OUT_DIR}/libvisionpsy.so"
STRIP_BIN="${NDK}/toolchains/llvm/prebuilt/linux-x86_64/bin/llvm-strip"
if [ -x "${STRIP_BIN}" ]; then
    "${STRIP_BIN}" --strip-unneeded "${OUT_DIR}/libvisionpsy.so"
fi
ls -lh "${OUT_DIR}/libvisionpsy.so"
