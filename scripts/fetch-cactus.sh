#!/usr/bin/env bash
set -euo pipefail

# Downloads Cactus Compute 4.2.2 static runtime (libcactus.a + cactus.h)
# and Mirage 2-bit vision weights (mirage.cact, ~21.6 MB) from Hugging Face.
#
# Usage:
#   ./scripts/fetch-cactus.sh android-arm64
#   ./scripts/fetch-cactus.sh linux-x86_64

TARGET="${1:-android-arm64}"
CACTUS_VERSION="${CACTUS_VERSION:-4.2.2}"
ROOT_DIR="$(cd "$(dirname "${BASH_SOURCE[0]}")/.." && pwd)"
OUT_LIB_DIR="${ROOT_DIR}/vendor/cactus/${TARGET}"
OUT_MODEL_DIR="${ROOT_DIR}/vendor/cactus/models"

mkdir -p "${OUT_LIB_DIR}" "${OUT_MODEL_DIR}"

BASE_URL="https://huggingface.co/Cactus-Compute/cactus/resolve/main/releases/${CACTUS_VERSION}/${TARGET}"
MIRAGE_URL="https://huggingface.co/Cactus-Compute/mirage/resolve/main/mirage.cact"

echo "==> Fetching Cactus ${CACTUS_VERSION} (${TARGET}) -> ${OUT_LIB_DIR}"
curl -fL --retry 3 "${BASE_URL}/cactus.h" -o "${OUT_LIB_DIR}/cactus.h"
curl -fL --retry 3 "${BASE_URL}/libcactus.a" -o "${OUT_LIB_DIR}/libcactus.a"

if [ ! -f "${OUT_MODEL_DIR}/mirage.cact" ]; then
    echo "==> Fetching Mirage weights (~21.6 MB) -> ${OUT_MODEL_DIR}/mirage.cact"
    curl -fL --retry 3 "${MIRAGE_URL}" -o "${OUT_MODEL_DIR}/mirage.cact"
else
    echo "==> mirage.cact already exists, skipping download."
fi

ls -lh "${OUT_LIB_DIR}" "${OUT_MODEL_DIR}"
