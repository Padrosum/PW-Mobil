<p align="center">
  <img src="assets/icon.png" width="144" height="144" alt="Padros' Watcher App Icon" />
</p>

<h1 align="center">Padros' Watcher (PW-Mobil)</h1>

<p align="center">
  <strong>Offline, on-device Android vision-to-JSON scanner built with Rust, C++, Cactus Mirage, and llama.cpp (VisionPsy2) — tuned for Samsung Galaxy S25.</strong>
</p>

<p align="center">
  <a href="https://github.com/Padrosum/PW-Mobil/releases/latest">
    <img src="https://img.shields.io/github/v/release/Padrosum/PW-Mobil?style=flat-square&color=FF4D00" alt="Latest Release" />
  </a>
  <a href="https://github.com/Padrosum/PW-Mobil/actions">
    <img src="https://img.shields.io/github/actions/workflow/status/Padrosum/PW-Mobil/android-apk.yml?style=flat-square&label=S25%20APK%20CI" alt="CI Status" />
  </a>
  <img src="https://img.shields.io/badge/Core-Rust%20%2B%20llama.cpp-orange?style=flat-square&logo=rust" alt="Rust + llama.cpp" />
  <img src="https://img.shields.io/badge/Android-API%2035%20%7C%20arm64--v8a%20%7C%2016KB-38BDF8?style=flat-square&logo=android" alt="Android 15" />
  <a href="https://buymeacoffee.com/padrosum">
    <img src="https://img.shields.io/badge/Buy%20Me%20a%20Coffee-padrosum-FFDD00?style=flat-square&logo=buy-me-a-coffee&logoColor=black" alt="Buy Me a Coffee" />
  </a>
</p>

---

## Overview

**Padros' Watcher** turns an Android phone into a private, zero-cloud visual perception and structured-data tool. Point the camera at objects, pick photos from your gallery, run a batch of 50 images, or share an image from any app — everything executes locally on ARM64 and returns clean, typed **JSON**.

No API keys. No cloud bills. No images ever leave your device.

---

## Multi-Model On-Device Architecture

Switch vision engines directly inside **Settings → Vision Modeli**:

| Engine / Model | Delivery | Size | Best For |
| :--- | :--- | :--- | :--- |
| **[Cactus Mirage](https://cactuscompute.com/blog/mirage)** | Bundled in APK | 22 MB | Instant shots, real-time **Live Scan** (~90 ms), bounding boxes, 2×2 SAHI Deep Scan, Auto-Refine |
| **[qvac/VisionPsy2-490M](https://huggingface.co/qvac/VisionPsy2-490M-GGUF)** | In-app download (`Q4_K_M` + `mmproj`) | ~341 MB | Fast sub-1 GB RAM VLM reasoning via native `llama.cpp` (`libmtmd`) |
| **[qvac/VisionPsy2-850M](https://huggingface.co/qvac/VisionPsy2-850M-GGUF)** | In-app download (`Q4_K_M` + `mmproj`) | ~550 MB | Higher-quality scene & object understanding via native `llama.cpp` (`libmtmd`) |

All engines normalize into the same application JSON schema (`scene`, `object_count`, `summary`, `objects`, `text`, `relations`, `events`, `form`, `meta`), so History, `.json` export, Copy, Share, and the LAN bridge work identically across every model.

---

## Key Features

### Accuracy & Vision Pipeline (`mirage-core` in Rust)
- **Deep Scan (`2×2` Overlapping SAHI + NMS):** Splits high-resolution photos into 1 full frame + 4 overlapping quadrants, projects tile detections and OCR back to full-image coordinates, and merges duplicates with confidence-weighted NMS.
- **Auto-Refine (2nd Pass Verification):** Automatically crops borderline (`18%–48%`) or small (`<6%` area) detections from the full-resolution source image and re-verifies them to upgrade labels/scores or prune false positives.
- **Image Enhancement & Sharpness Telemetry:** CatmullRom downscaling, adaptive low-light gamma/contrast lift, mild unsharp sharpening, 2×2 box-averaged `YUV_420_888 → RGB24` for Live Scan, and a Laplacian sharpness score (`meta.sharpness`).
- **Interactive 2-Pass Detail Crop:** Tap any detected bounding box on screen to inspect its coordinates and trigger a zoomed re-scan directly from the original full-resolution photo.
- **JSON Schema / Form Presets:** Switch between *Standard*, *Item Card*, *Document / Label*, *Artifact / Catalog*, or a *Custom JSON Schema* for constrained Mirage extraction.

### Real-Time Watcher & Workflows
- **IoU + EMA Object Tracker:** Assigns stable `#track_id`s in Live Scan, smooths box jitter, emits `entered` / `exited` JSON events, and triggers haptic vibration + on-screen alerts when watched target labels (e.g. `person, cat, keys`) appear.
- **Batch Scan (`.jsonl`) & Share Target (`ACTION_SEND`):** Scan up to 50 gallery photos sequentially into a single `.jsonl` dataset, or share any image directly from Gallery, WhatsApp, or Files into **Padros' Watcher**.
- **S25 → PC LAN JSON Bridge:** Built-in zero-dependency Rust HTTP/SSE server (`GET /latest`, `GET /stream`, `GET /health`) over local Wi-Fi so desktop scripts or AI agents can consume live detections from your phone.
- **Full-Screen Frosted-Glass Camera UI:** Edge-to-edge CameraX viewfinder with **Haze** GPU RenderEffect frosted-glass HUD, tap-to-focus, optical `1× / 2× / 3×` zoom, torch toggle, syntax-highlighted JSON inspector, and on-device scan history (last 50 scans).

### Tuned for Samsung Galaxy S25 (Snapdragon 8 Elite)
- Pure `arm64-v8a` native binaries compiled with ARMv8.2+/ARMv9 SIMD (`+neon,+dotprod,+i8mm`)
- Android 15 **16 KB page-size aligned** (`libmirage_core.so` 2.1 MB + `libvisionpsy.so` 9.0 MB, `zipalign -P 16` verified)
- Adaptive thread profiles (`4T` Cool / `6T` Fast / `8T` Max; auto-scales to `4T` in Live Scan)

---

## Download & Install

Download the ready-to-install APK from the **[Latest Release](https://github.com/Padrosum/PW-Mobil/releases/latest)**:

- Direct APK (`arm64-v8a`, ~35 MB): [`padros-watcher-s25-arm64.apk`](https://github.com/Padrosum/PW-Mobil/releases/latest/download/padros-watcher-s25-arm64.apk)

Or install via ADB:

```bash
adb install -r padros-watcher-s25-arm64.apk
```

---

## Architecture

```text
Android (Kotlin + Jetpack Compose + CameraX + Haze 1.5 + Compose Unstyled)
  ├── Full-Screen Viewfinder, Tap-to-Focus, 1x/2x/3x Zoom, Torch
  ├── Photo Capture, Photo Picker, Batch Picker (.jsonl), ACTION_SEND Share Target
  ├── In-App GGUF Model Downloader (VisionPsy2-490M / VisionPsy2-850M)
  └── Native JNI Bridges
          │
          ├──▶ Rust Core (libmirage_core.so — 2.1 MB)
          │      ├── preprocess.rs  ── CatmullRom, low-light enhance, unsharp, 2x2 YUV, crop
          │      ├── fusion.rs      ── 2x2 SAHI tile projection, NMS merge & OCR dedup
          │      ├── tracker.rs     ── IoU + EMA smoothing, track IDs & enter/exit events
          │      ├── lan_server.rs  ── Local HTTP (/latest) & SSE (/stream) JSON bridge
          │      └── ffi.rs         ── Cactus Runtime 4.2.2 (libcactus.a) + Mirage (22 MB)
          │
          └──▶ C++ Vision Engine (libvisionpsy.so — 9.0 MB)
                 └── visionpsy_jni.cpp ── llama.cpp + libmtmd (GGUF + mmproj)
```

---

## Example JSON Output

```json
{
  "scene": "A wooden desk with a coffee mug and a laptop.",
  "object_count": 2,
  "summary": {
    "unique_labels": ["laptop", "coffee mug"],
    "label_counts": {
      "coffee mug": 1,
      "laptop": 1
    },
    "top_object": "laptop",
    "has_text": true
  },
  "objects": [
    {
      "name": "laptop",
      "score": 0.96,
      "bbox": [100.0, 300.0, 800.0, 900.0]
    },
    {
      "name": "coffee mug",
      "score": 0.91,
      "bbox": [400.0, 120.0, 700.0, 320.0]
    }
  ],
  "text": [
    {
      "line": "SAMSUNG",
      "confidence": 0.95,
      "bbox": [120.0, 340.0, 160.0, 460.0]
    }
  ],
  "relations": [
    {
      "subject": "coffee mug",
      "relation": "to the left of",
      "object": "laptop"
    }
  ],
  "meta": {
    "model": "Cactus-Compute/mirage",
    "engine": "cactus-4.2.2",
    "inference_ms": 85,
    "preprocess_ms": 8,
    "total_ms": 93,
    "input_width": 512,
    "input_height": 384,
    "source_width": 4000,
    "source_height": 3000,
    "threads": 6,
    "sharpness": 42.5,
    "passes": 1
  }
}
```

---

## Building from Source

```bash
# 1. Run Rust unit tests & clippy
cargo test --manifest-path rust/Cargo.toml
cargo clippy --manifest-path rust/Cargo.toml --all-targets -- -D warnings

# 2. Fetch Cactus 4.2.2 (android-arm64) + Mirage weights
./scripts/fetch-cactus.sh android-arm64
mkdir -p android/app/src/main/assets
cp vendor/cactus/models/mirage.cact android/app/src/main/assets/mirage.cact

# 3. Build Rust JNI core (16KB page-aligned + ARMv9 SIMD)
cd rust
CACTUS_LIB_DIR="$PWD/../vendor/cactus/android-arm64" \
RUSTFLAGS="-C link-arg=-Wl,-z,max-page-size=16384 -C target-feature=+neon,+dotprod,+i8mm" \
  cargo ndk -t arm64-v8a --platform 29 -o ../android/app/src/main/jniLibs build --release -p mirage-core
cd ..

# 4. Build llama.cpp libmtmd JNI engine (for VisionPsy2-490M / 850M)
./scripts/build-llama-android.sh

# 5. Assemble Release APK
cd android
gradle :app:assembleRelease --no-daemon
```

> Every push to `main` also builds and uploads `padros-watcher-s25-arm64.apk` automatically via [GitHub Actions](.github/workflows/android-apk.yml).

---

## Support

If you find **Padros' Watcher** useful and want to support further open-source work, you can buy me a coffee:

<p>
  <a href="https://buymeacoffee.com/padrosum">
    <img src="https://cdn.buymeacoffee.com/buttons/v2/default-yellow.png" alt="Buy Me A Coffee" height="44" />
  </a>
</p>
