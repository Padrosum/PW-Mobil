<p align="center">
  <img src="assets/icon.png" width="144" height="144" alt="Padros' Watcher App Icon" />
</p>

<h1 align="center">Padros' Watcher (PW-Mobil)</h1>

<p align="center">
  <strong>Offline, on-device Android vision-to-JSON scanner built with Rust, C++, Cactus Mirage, and llama.cpp (VisionPsy2) — tuned for Samsung Galaxy S25.</strong>
</p>

<p align="center">
  <strong>English</strong> · <a href="readmetr.md">Türkçe (readmetr.md)</a>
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
  <a href="LICENSE">
    <img src="https://img.shields.io/badge/License-MIT-blue?style=flat-square" alt="MIT License" />
  </a>
  <a href="https://buymeacoffee.com/padrosum">
    <img src="https://img.shields.io/badge/Buy%20Me%20a%20Coffee-padrosum-FFDD00?style=flat-square&logo=buy-me-a-coffee&logoColor=black" alt="Buy Me a Coffee" />
  </a>
</p>

---

## Why Padros' Watcher?

Most mobile vision apps send your camera frames to remote cloud APIs, burn tokens, fail without signal, and return unstructured chat paragraphs that are painful to automate.

**Padros' Watcher** takes the opposite approach:
- **100% On-Device & Private:** Every pixel is processed locally on your phone's ARM64 CPU/SIMD hardware. No API keys, no subscriptions, no cloud uploads.
- **JSON-First Output:** Every scan produces a predictable, typed JSON record (`scene`, `objects`, `summary`, `text`, `relations`, `events`, `form`, `meta`) ready for scripts, cataloging, inventory, or downstream AI agents.
- **Multi-Model Flexibility:** Ships ready to use out of the box with a 22 MB bundled vision model (**Cactus Mirage**) for sub-100 ms live tracking, plus one-tap in-app downloads for larger **`llama.cpp` GGUF** vision models (**VisionPsy2-490M** and **VisionPsy2-850M**).

---

## Multi-Model On-Device Engines

Switch models anytime under **Settings → Vision Modeli**:

| Engine / Model | Delivery | Size | Typical Speed (S25) | Best For |
| :--- | :--- | :--- | :--- | :--- |
| **[Cactus Mirage](https://cactuscompute.com/blog/mirage)** | Bundled in APK | 22 MB | ~90 ms | Instant shots, real-time **Live Scan**, bounding boxes, 2×2 SAHI Deep Scan, Auto-Refine, constrained `form` schemas |
| **[LiquidAI/LFM2.5-VL-450M](https://huggingface.co/LiquidAI/LFM2.5-VL-450M-GGUF)** | In-app download (`Q4_K_M` + `mmproj`) | ~317 MB | ~1–2 s | Ultra-fast hybrid conv+attention VLM ideal for block-by-block captioning & OCR |
| **[qvac/VisionPsy2-490M](https://huggingface.co/qvac/VisionPsy2-490M-GGUF)** | In-app download (`Q4_K_M` + `mmproj`) | ~341 MB | ~2–3 s | Fast sub-1 GB RAM VLM reasoning via native `llama.cpp` (`libmtmd`) |
| **[qvac/VisionPsy2-850M](https://huggingface.co/qvac/VisionPsy2-850M-GGUF)** | In-app download (`Q4_K_M` + `mmproj`) | ~550 MB | ~3–4 s | Richer scene & object understanding via native `llama.cpp` (`libmtmd`) |
| **[openbmb/MiniCPM-OCR-1.0](https://huggingface.co/openbmb/MiniCPM-OCR-1.0-gguf)** | In-app download (`Q4_K_M` + `mmproj`) | ~1.36 GB | ~3–5 s | Specialized document parsing, tables, formulas & high-accuracy OCR |

> **Tip:** Enable **Hibrit Tarama (Mirage Kutu + VLM)** and **Vulkan GPU (Adreno 830)** in Settings to combine Mirage's ~90 ms bounding boxes with GPU-accelerated VisionPsy2 scene & OCR reasoning in one unified JSON output. **Live Scan** always stays on Cactus Mirage for continuous speed.

---

## Usage Guide

### 1. Single Shot, Gallery & Share Target
- **Shutter button:** Captures a low-latency frame via CameraX, runs preprocessing + inference in Rust/C++, draws bounding boxes, and opens the results drawer.
- **Gallery button:** Uses Android's native Photo Picker (no broad storage permissions required) with automatic EXIF orientation correction.
- **Share from any app (`ACTION_SEND`):** From Samsung Gallery, WhatsApp, or Files, tap **Share → Padros' Watcher** to analyze an image immediately.

### 2. Interactive 2-Pass Detail Crop
Wide-angle phone photos pack tiny objects and labels into a small region of a 512 px canvas.
- Tap **any bounding box** on screen to select it.
- Tap **Yakından Tara (2-Pass Detay)** inside the result card to crop that exact region from the **original full-resolution photo** (with 12% padding) and re-run Mirage at full detail.

### 3. Real-Time Live Watcher & Target Alerts
- Tap the **Sensors** icon in the top HUD to toggle **Live Scan**.
- CameraX streams `YUV_420_888` frames straight into Rust (`2×2` box-averaged luma → RGB24, zero JPEG overhead).
- The built-in **IoU + EMA tracker** assigns persistent `#track_id`s, stabilizes boxes, and emits `entered` / `exited` events in JSON.
- Set **Canlı Alarm Hedefleri** in Settings (e.g. `person, cat, keys`) to trigger haptic vibration and a live banner whenever a matching target enters the frame.

### 4. Batch Scan (`.jsonl` Dataset Export)
- Tap the **Batch (Collections)** icon to pick up to **50 photos** at once.
- Padros' Watcher analyzes each image sequentially on-device and exports a single `.jsonl` file (one JSON object per line with `batch_index` and `source_uri`), ideal for cataloging or dataset creation.

### 5. JSON Schema / Form Presets
Open **Settings → JSON Şema Profili** to constrain Mirage into structured extraction:
- **Standart:** Free scene + objects + OCR + relations
- **Eşya Kartı:** `category`, `material`, `condition`
- **Belge / Etiket:** `doc_type`, `has_price`, `language`
- **Buluntu / Katalog:** `artifact_type`, `material`, `intact`, `has_inscription`
- **Özel JSON:** Supply your own Mirage form schema JSON directly

### 6. S25 → PC LAN JSON Bridge (HTTP & SSE)
Enable **LAN JSON Köprüsü (PC)** in Settings to start a zero-dependency Rust server on your phone over local Wi-Fi (`port 8765`). Your phone acts as a live visual sensor for desktop scripts or AI agents:

```bash
# Fetch the latest scan JSON once
curl -s http://<S25-IP>:8765/latest | jq .

# Subscribe to live Server-Sent Events (SSE) JSON stream
curl -N http://<S25-IP>:8765/stream
```

```python
# Minimal Python listener for live Padros' Watcher events
import json, urllib.request

with urllib.request.urlopen("http://<S25-IP>:8765/stream") as resp:
    for raw in resp:
        line = raw.decode("utf-8", "ignore").strip()
        if line.startswith("data: "):
            payload = json.loads(line[6:])
            print(payload.get("scene"), [o["name"] for o in payload.get("objects", [])])
```

---

## Accuracy & Performance Settings Explained

| Setting | Default | What It Does |
| :--- | :--- | :--- |
| **Görüntü İyileştirme** | `ON` | Uses **CatmullRom** downscaling, adaptive low-light gamma/contrast lift, and mild unsharp sharpening for crisper OCR and small-object edges. |
| **Auto-Refine (2. Geçiş)** | `ON` | Automatically crops borderline (`18%–48%`) or small (`<6%` area) detections from the full-res source and re-checks them — boosting real hits and pruning hallucinations. |
| **Derin Tarama (2×2 SAHI)** | `OFF` | Runs `1 full frame + 4 overlapping 2×2 quadrants` (~0.5 s on S25), projects detections & OCR back to full coordinates, and fuses duplicates with confidence-weighted NMS. |
| **Güven Eşiği (`conf`)** | `25%` | Minimum confidence required for objects to appear in the UI and JSON output. |
| **S25 Thread Profili** | `6T` | `4T` Cool (battery/thermal), `6T` Fast (Snapdragon 8 Elite sweet spot), `8T` Max. |

---

## Galaxy S25 (Snapdragon 8 Elite) Optimizations

- **Pure `arm64-v8a` + ARMv9 SIMD:** Both `libmirage_core.so` (Rust) and `libvisionpsy.so` (C++ `llama.cpp`) are compiled with `+neon,+dotprod,+i8mm`.
- **Android 15 16 KB Page-Size Alignment:** Linked with `-Wl,-z,max-page-size=16384`, `useLegacyPackaging = false`, and verified with `zipalign -c -v -P 16 4`.
- **Full-Screen Frosted-Glass Camera UI:** Edge-to-edge CameraX preview with **Haze 1.5** GPU RenderEffect blur, **Compose Unstyled** bottom sheets, tap-to-focus (`FocusMeteringAction`), `1× / 2× / 3×` optical zoom, and torch control.

---

## Download & Install

Grab the latest release APK (`arm64-v8a`, ~35 MB, 16 KB aligned):

- **Release Page:** [github.com/Padrosum/PW-Mobil/releases/latest](https://github.com/Padrosum/PW-Mobil/releases/latest)
- **Direct APK:** [`padros-watcher-s25-arm64.apk`](https://github.com/Padrosum/PW-Mobil/releases/latest/download/padros-watcher-s25-arm64.apk)

Install via ADB:

```bash
adb install -r padros-watcher-s25-arm64.apk
```

---

## Architecture & Project Layout

```text
PW-Mobil/
├── rust/
│   ├── mirage-core/src/
│   │   ├── ffi.rs            # Cactus Runtime 4.2.2 C FFI (cactus_load, cactus_describe)
│   │   ├── preprocess.rs     # CatmullRom, low-light enhance, unsharp, 2x2 YUV, crop, sharpness
│   │   ├── fusion.rs         # 2x2 SAHI tile projection, weighted NMS & OCR deduplication
│   │   ├── tracker.rs        # IoU + EMA box smoothing, stable track IDs & enter/exit events
│   │   ├── lan_server.rs     # Zero-dependency local HTTP (/latest) & SSE (/stream) server
│   │   ├── schema.rs         # Strongly-typed JSON normalization, summary & form options
│   │   └── jni_bridge.rs     # Android JNI exports (libmirage_core.so)
│   └── mirage-cli/           # Desktop CLI for local image testing
├── native/visionpsy/         # C++ llama.cpp + libmtmd JNI bridge (libvisionpsy.so)
├── android/app/src/main/     # Kotlin + Jetpack Compose + CameraX + Haze + Compose Unstyled
├── scripts/
│   ├── fetch-cactus.sh       # Downloads Cactus 4.2.2 static libs & mirage.cact
│   └── build-llama-android.sh# Cross-compiles & strips libvisionpsy.so for arm64-v8a
└── .github/workflows/        # Automated GitHub Actions APK CI
```

---

## JSON Schema Reference

```json
{
  "scene": "A wooden desk with a coffee mug and a laptop.",
  "object_count": 2,
  "summary": {
    "unique_labels": ["laptop", "coffee mug"],
    "label_counts": { "coffee mug": 1, "laptop": 1 },
    "top_object": "laptop",
    "has_text": true
  },
  "objects": [
    { "track_id": 1, "name": "laptop", "score": 0.96, "bbox": [100.0, 300.0, 800.0, 900.0] },
    { "track_id": 2, "name": "coffee mug", "score": 0.91, "bbox": [400.0, 120.0, 700.0, 320.0] }
  ],
  "text": [
    { "line": "SAMSUNG", "confidence": 0.95, "bbox": [120.0, 340.0, 160.0, 460.0] }
  ],
  "relations": [
    { "subject": "coffee mug", "relation": "to the left of", "object": "laptop" }
  ],
  "events": [
    { "kind": "entered", "track_id": 1, "name": "laptop", "score": 0.96 }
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

- `bbox`: `[ymin, xmin, ymax, xmax]` normalized to `0..1000`.
- `meta.sharpness`: Laplacian luminance variance (higher = sharper capture).
- `meta.passes`: Number of inference passes (`1` standard, `2–4` Auto-Refine, `5` 2×2 SAHI Deep Scan).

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

---

## FAQ

- **Does it work completely without internet?**
  Yes. Cactus Mirage (22 MB) is embedded inside the APK. Internet is only needed if you choose to download optional `VisionPsy2` GGUF models from Settings.
- **Does it work on Android phones other than Galaxy S25?**
  Yes — any `arm64-v8a` Android 10+ (API 29+) phone with ARMv8.2+ `dotprod`/`i8mm` support (most modern Snapdragon/Dimensity/Exynos flagships).
- **Where are downloaded models and scan history stored?**
  Inside app-private internal storage (`filesDir/gguf_models/` and `filesDir/scan_history.json`). You can delete any downloaded model or clear history directly from the app.

---

## License

Padros' Watcher source in this repository is [MIT](LICENSE), Copyright (c) 2026 Adrian Padros.

Build-time dependencies keep their own licenses: llama.cpp (MIT), Vulkan-Headers (Apache-2.0 OR MIT), and the Cactus Compute runtime plus Mirage weights (Cactus Compute's terms). In-app GGUF models are not part of this repo and follow each model's license.

---

## Support

If you find **Padros' Watcher** useful and want to support further open-source work, you can buy me a coffee:

<p>
  <a href="https://buymeacoffee.com/padrosum">
    <img src="https://cdn.buymeacoffee.com/buttons/v2/default-yellow.png" alt="Buy Me A Coffee" height="44" />
  </a>
</p>
