<p align="center">
  <img src="assets/icon.png" width="144" height="144" alt="Padros' Watcher App Icon" />
</p>

<h1 align="center">Padros' Watcher (PW-Mobil)</h1>

<p align="center">
  <strong>100% offline, on-device Android vision-to-JSON scanner powered by Rust and Cactus Compute Mirage — tuned for Samsung Galaxy S25.</strong>
</p>

<p align="center">
  <a href="https://github.com/Padrosum/PW-Mobil/releases/latest">
    <img src="https://img.shields.io/github/v/release/Padrosum/PW-Mobil?style=flat-square&color=34D399" alt="Latest Release" />
  </a>
  <a href="https://github.com/Padrosum/PW-Mobil/actions">
    <img src="https://img.shields.io/github/actions/workflow/status/Padrosum/PW-Mobil/android-apk.yml?style=flat-square&label=S25%20APK%20CI" alt="CI Status" />
  </a>
  <img src="https://img.shields.io/badge/Rust-mirage--core-orange?style=flat-square&logo=rust" alt="Rust" />
  <img src="https://img.shields.io/badge/Android-API%2035%20%7C%20arm64--v8a-38BDF8?style=flat-square&logo=android" alt="Android 15" />
  <a href="https://buymeacoffee.com/padrosum">
    <img src="https://img.shields.io/badge/Buy%20Me%20a%20Coffee-padrosum-FFDD00?style=flat-square&logo=buy-me-a-coffee&logoColor=black" alt="Buy Me a Coffee" />
  </a>
</p>

---

## What is Padros' Watcher?

**Padros' Watcher** turns your smartphone into a fast, private, zero-cloud visual perception tool. Point your camera at objects or pick any photo from your gallery, and it runs **[Cactus Compute Mirage](https://cactuscompute.com/blog/mirage)** (~21.6 MB, 2-bit quantized 51.3M-parameter Vision-Language Model) directly on your device to produce clean, structured **JSON** with:

- **Scene descriptions** — natural language summary of what is in frame
- **Object detection** — open-vocabulary labels, confidence scores, and normalized bounding boxes (`[ymin, xmin, ymax, xmax]` in `0..1000` space)
- **Grouped summary** — unique labels, per-object counts (`coffee mug ×2`), and top detection
- **OCR** — detected text lines with confidence scores
- **Spatial relations** — how objects relate to each other in the scene
- **Timing & telemetry metadata** — preprocess time, inference time, canvas size, and thread count

No API keys. No cloud latency. No photos ever leave your phone.

---

## Highlights

- **100% Offline APK (~26 MB):** `mirage.cact` (21.6 MB) is bundled uncompressed (`noCompress`) inside APK assets for instant local loading.
- **Camera, Gallery, Batch & Share Target:**
  - Take a high-speed single shot with CameraX
  - Pick photos from your gallery via Android Photo Picker (EXIF orientation auto-corrected)
  - **Batch Scan (`PickMultipleVisualMedia`):** scan up to 50 photos sequentially in Rust and export a single `.jsonl` dataset
  - **Share → Padros' Watcher (`ACTION_SEND`):** share any image directly from Gallery, WhatsApp, or Files
  - Toggle **Live Scan** for continuous real-time bounding boxes using zero-JPEG `YUV_420_888 → Rust` frame conversion
- **True "Watcher" Tracking & Target Alerts:**
  - On-device Rust **IoU + EMA tracker** assigns stable `#track_id`s, smooths live bounding boxes, and emits `entered` / `exited` JSON events
  - Optional vibration + HUD banner alerts when watched targets (e.g. `person, cat, keys`) enter the frame
- **Interactive 2-Pass Detail Crop:**
  - Tap any detected bounding box to focus its metadata and trigger a **Detail Crop** re-scan directly from the full-resolution source image for sharper small-object and OCR accuracy
- **JSON Schema / Form Presets (Mirage Constrained Extraction):**
  - Switch between *Standard*, *Item Card*, *Document / Label*, *Artifact / Catalog*, or a *Custom JSON Schema* right inside Settings
- **S25 → PC LAN JSON Bridge (Zero-Dependency Rust HTTP/SSE):**
  - Toggle the built-in local server (`http://<S25-IP>:8765/latest` and `/stream`) to pipe live JSON detections over Wi-Fi to desktop scripts or AI agents
- **Galaxy S25 (Snapdragon 8 Elite) Optimizations:**
  - Pure `arm64-v8a` build with ARMv9 SIMD (`+neon,+dotprod,+i8mm`)
  - Android 15 **16 KB page-size alignment** (`-Wl,-z,max-page-size=16384`, `zipalign -P 16` verified)
  - Adaptive thread profiles (`4T` Cool / `6T` Fast / `8T` Max; auto-switches to `4T` in Live Scan)
  - Quick **1x / 2x / 3x** optical zoom selector and **Torch** toggle for low-light scanning
  - Pure `#000000` AMOLED UI tailored for Dynamic AMOLED 2X displays
- **JSON Inspector, History & Export:**
  - Copy formatted JSON to clipboard, share via Android Share Sheet, or save directly as a `.json` file
  - On-device **Scan History** (last 50 scans stored locally)
  - Live **Settings** dialog: confidence threshold slider (`10%–85%`), thread profile, language (`Auto / EN / TR`), OCR/Relations toggles, and custom keyword hints

---

## Download & Install (Galaxy S25 / Android `arm64-v8a`)

Grab the ready-to-install APK from the **[Latest Release](https://github.com/Padrosum/PW-Mobil/releases/latest)**:

- Direct APK: [`padros-watcher-s25-arm64.apk`](https://github.com/Padrosum/PW-Mobil/releases/latest/download/padros-watcher-s25-arm64.apk)

Or install via ADB:

```bash
adb install -r padros-watcher-s25-arm64.apk
```

---

## Architecture

```text
Android (Kotlin + Jetpack Compose + CameraX)
  ├── Photo Capture / Photo Picker (JPEG/PNG/WebP + EXIF)
  ├── Live Scan (CameraX ImageAnalysis YUV_420_888)
  └── JNI Bridge (MirageBridge.kt)
          │
          ▼
Rust Core (libmirage_core.so)
  ├── preprocess.rs  ── Fast 512px canvas resize, 2-pass bbox crop & fused YUV420→RGB24
  ├── tracker.rs     ── IoU + EMA box smoothing, stable track IDs & enter/exit events
  ├── lan_server.rs  ── Zero-dependency local HTTP (/latest) & SSE (/stream) bridge
  ├── ffi.rs         ── Direct C FFI to Cactus Runtime 4.2.2 (libcactus.a)
  └── schema.rs      ── Typed JSON normalization, summary counts & Mirage form support
          │
          ▼
Cactus Engine 4.2.2 + Mirage (mirage.cact, 2-bit ~21.6 MB)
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
    "preprocess_ms": 6,
    "total_ms": 91,
    "input_width": 512,
    "input_height": 384,
    "source_width": 4000,
    "source_height": 3000,
    "threads": 6
  }
}
```

---

## Building from Source

### 1. Run Rust Unit Tests & Clippy
```bash
cargo test --manifest-path rust/Cargo.toml
cargo clippy --manifest-path rust/Cargo.toml --all-targets -- -D warnings
```

### 2. Build Galaxy S25 `arm64-v8a` APK
```bash
# Fetch Cactus 4.2.2 (android-arm64) runtime + Mirage 2-bit weights
./scripts/fetch-cactus.sh android-arm64
mkdir -p android/app/src/main/assets
cp vendor/cactus/models/mirage.cact android/app/src/main/assets/mirage.cact

# Compile Rust JNI library (16KB page-aligned + ARMv9 SIMD)
cd rust
CACTUS_LIB_DIR="$PWD/../vendor/cactus/android-arm64" \
RUSTFLAGS="-C link-arg=-Wl,-z,max-page-size=16384 -C target-feature=+neon,+dotprod,+i8mm" \
  cargo ndk -t arm64-v8a --platform 29 -o ../android/app/src/main/jniLibs build --release -p mirage-core

# Assemble Release APK
cd ../android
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
