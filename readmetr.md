<p align="center">
  <img src="assets/icon.png" width="144" height="144" alt="Padros' Watcher Uygulama İkonu" />
</p>

<h1 align="center">Padros' Watcher (PW-Mobil)</h1>

<p align="center">
  <strong>Rust, C++, Cactus Mirage ve llama.cpp (VisionPsy2) ile geliştirilmiş, %100 çevrimdışı çalışan Android görsel-JSON tarayıcısı — Samsung Galaxy S25 için optimize edildi.</strong>
</p>

<p align="center">
  <a href="README.md">English (README.md)</a> · <strong>Türkçe</strong>
</p>

<p align="center">
  <a href="https://github.com/Padrosum/PW-Mobil/releases/latest">
    <img src="https://img.shields.io/github/v/release/Padrosum/PW-Mobil?style=flat-square&color=FF4D00" alt="Son Sürüm" />
  </a>
  <a href="https://github.com/Padrosum/PW-Mobil/actions">
    <img src="https://img.shields.io/github/actions/workflow/status/Padrosum/PW-Mobil/android-apk.yml?style=flat-square&label=S25%20APK%20CI" alt="CI Durumu" />
  </a>
  <img src="https://img.shields.io/badge/Çekirdek-Rust%20%2B%20llama.cpp-orange?style=flat-square&logo=rust" alt="Rust + llama.cpp" />
  <img src="https://img.shields.io/badge/Android-API%2035%20%7C%20arm64--v8a%20%7C%2016KB-38BDF8?style=flat-square&logo=android" alt="Android 15" />
  <a href="LICENSE">
    <img src="https://img.shields.io/badge/License-MIT-blue?style=flat-square" alt="MIT Lisansı" />
  </a>
  <a href="https://buymeacoffee.com/padrosum">
    <img src="https://img.shields.io/badge/Buy%20Me%20a%20Coffee-padrosum-FFDD00?style=flat-square&logo=buy-me-a-coffee&logoColor=black" alt="Buy Me a Coffee" />
  </a>
</p>

---

## Neden Padros' Watcher?

Çoğu mobil görsel tanıma uygulaması fotoğrafları uzak bulut sunucularına yükler, API maliyeti çıkarır, internet yokken çalışmaz ve otomasyona sokması zor serbest metin paragrafları döndürür.

**Padros' Watcher** tam tersini yapar:
- **%100 Cihaz İçi ve Gizli:** Her kare doğrudan telefonun ARM64 CPU/SIMD donanımında işlenir. API anahtarı, abonelik veya buluta veri yükleme yok.
- **JSON Odaklı Çıktı:** Her tarama `scene`, `objects`, `summary`, `text`, `relations`, `events`, `form` ve `meta` alanlarıyla doğrudan script'lerde, envanterde, kataloglamada veya yapay zekâ ajanlarında kullanılabilecek temiz JSON üretir.
- **Çoklu Yerel Model Desteği:** APK içine gömülü 22 MB'lık **Cactus Mirage** ile kutudan çıktığı an ~90 ms hızla çalışır; dilersen Ayarlar'dan tek tıkla **`llama.cpp` GGUF** tabanlı **VisionPsy2-490M** veya **VisionPsy2-850M** modellerini indirip geçiş yapabilirsin.

---

## Çoklu Model Motorları

Modeller arasında **Ayarlar → Vision Modeli** bölümünden tek tıkla geçiş yapılır:

| Motor / Model | Dağıtım | Boyut | Ortalama Hız (S25) | En İyi Kullanım Alanı |
| :--- | :--- | :--- | :--- | :--- |
| **[Cactus Mirage](https://cactuscompute.com/blog/mirage)** | APK'ya gömülü | 22 MB | ~90 ms | Anlık çekim, gerçek zamanlı **Canlı Tarama**, nesne kutuları (`bbox`), 2×2 SAHI Derin Tarama, Auto-Refine, özel `form` şemaları |
| **[LiquidAI/LFM2.5-VL-450M](https://huggingface.co/LiquidAI/LFM2.5-VL-450M-GGUF)** | Uygulama içi indirme (`Q4_K_M` + `mmproj`) | ~317 MB | ~1–2 sn | Çok hızlı hibrit VLM; blok bazlı açıklama ve OCR için ideal (`llama.cpp` / `libmtmd`) |
| **[qvac/VisionPsy2-490M](https://huggingface.co/qvac/VisionPsy2-490M-GGUF)** | Uygulama içi indirme (`Q4_K_M` + `mmproj`) | ~341 MB | ~2–3 sn | 1 GB altı RAM ile hızlı VLM sahne ve eşya analizi (`llama.cpp` / `libmtmd`) |
| **[qvac/VisionPsy2-850M](https://huggingface.co/qvac/VisionPsy2-850M-GGUF)** | Uygulama içi indirme (`Q4_K_M` + `mmproj`) | ~550 MB | ~3–4 sn | Daha yüksek kaliteli sahne ve eşya tanımlama (`llama.cpp` / `libmtmd`) |
| **[openbmb/MiniCPM-OCR-1.0](https://huggingface.co/openbmb/MiniCPM-OCR-1.0-gguf)** | Uygulama içi indirme (`Q4_K_M` + `mmproj`) | ~1.36 GB | ~3–5 sn | Belge ayrıştırma, tablo, formül ve yüksek doğruluklu OCR uzmanı |

> **İpucu:** Ayarlar'dan **Hibrit Tarama (Mirage Kutu + VLM)** ve **Vulkan GPU (Adreno 830)** seçenekleri açıkken, Mirage ~90 ms'de nesne kutularını (`bbox`) çıkarır; seçili VisionPsy2 modeli ise Vulkan GPU üzerinde sahne, OCR ve ilişkileri derinleştirip tek JSON'da birleştirir. **Canlı Tarama** hız ve ısı dengesi için otomatik olarak Cactus Mirage ile devam eder.

---

## Kullanım Rehberi

### 1. Tek Kare Çekim, Galeri ve Paylaşım Hedefi
- **Deklanşör:** CameraX ile düşük gecikmeli fotoğraf çeker, Rust/C++ çekirdeğinde analiz eder, nesne kutularını çizer ve sonuç çekmecesini açar.
- **Galeri:** Android Photo Picker kullanır (geniş depolama izni istemez) ve EXIF yönelimini otomatik düzeltir.
- **Her Uygulamadan Paylaş (`ACTION_SEND`):** Galeri, WhatsApp veya Dosyalar içinden herhangi bir fotoğrafı **Paylaş → Padros' Watcher** ile doğrudan analiz edebilirsin.

### 2. İnteraktif 2-Pass Detay Kırpma
Geniş açılı fotoğraflarda küçük eşyalar ve ince yazılar 512 px tuvalde küçülebilir.
- Ekranda algılanan **herhangi bir kutuya dokun**.
- Sonuç kartındaki **Yakından Tara (2-Pass Detay)** düğmesine bas; Rust o bölgeyi **orijinal yüksek çözünürlüklü fotoğraftan** (%12 payla) kırpıp Mirage'a tam detayda tekrar sokar.

### 3. Gerçek Zamanlı Canlı Watcher ve Hedef Alarmı
- Üst HUD'daki **Sensör** düğmesine dokunarak **Canlı Tarama**'yı aç.
- CameraX `YUV_420_888` karelerini ara JPEG olmadan doğrudan Rust'a (`2×2` ortalamalı YUV → RGB24) gönderir.
- Dahili **IoU + EMA takipçisi** nesnelere kalıcı `#track_id` verir, kutu titremesini yumuşatır ve JSON içine `entered` / `exited` olaylarını ekler.
- Ayarlar'dan **Canlı Alarm Hedefleri** (ör. `person, cat, keys`) tanımlarsan, eşleşen nesne kadraja girdiğinde telefon titrer ve üstte alarm rozeti çıkar.

### 4. Toplu Tarama (`.jsonl` Veri Seti Dışa Aktarma)
- Alt şeritteki **Toplu Tarama** simgesiyle tek seferde **50 fotoğrafa kadar** seçebilirsin.
- Uygulama tüm fotoğrafları sırayla cihaz içinde analiz edip tek bir `.jsonl` dosyası (her satırda `batch_index` ve `source_uri` içeren geçerli JSON) olarak kaydeder.

### 5. JSON Şema / Form Profilleri
**Ayarlar → JSON Şema Profili** altından Mirage'ı belirli alanları doldurmaya yönlendirebilirsin:
- **Standart:** Serbest sahne + eşyalar + OCR + ilişkiler
- **Eşya Kartı:** `category`, `material`, `condition`
- **Belge / Etiket:** `doc_type`, `has_price`, `language`
- **Buluntu / Katalog:** `artifact_type`, `material`, `intact`, `has_inscription`
- **Özel JSON:** Kendi Mirage form şemanı doğrudan yazabilirsin

### 6. S25 → PC Yerel LAN JSON Köprüsü (HTTP & SSE)
Ayarlar'dan **LAN JSON Köprüsü (PC)** anahtarını açtığında telefon aynı Wi-Fi ağında sıfır bağımlılıklı bir Rust sunucusu (`port 8765`) başlatır. Böylece telefonun doğrudan bilgisayarındaki script'lere veya yapay zekâ ajanlarına canlı göz olur:

```bash
# Son tarama JSON'unu tek seferde çek
curl -s http://<S25-IP>:8765/latest | jq .

# Canlı Server-Sent Events (SSE) JSON akışını dinle
curl -N http://<S25-IP>:8765/stream
```

```python
# Canlı Padros' Watcher akışını dinleyen basit Python örneği
import json, urllib.request

with urllib.request.urlopen("http://<S25-IP>:8765/stream") as resp:
    for raw in resp:
        line = raw.decode("utf-8", "ignore").strip()
        if line.startswith("data: "):
            payload = json.loads(line[6:])
            print(payload.get("scene"), [o["name"] for o in payload.get("objects", [])])
```

---

## Doğruluk ve Performans Ayarları

| Ayar | Varsayılan | Ne İşe Yarar? |
| :--- | :--- | :--- |
| **Görüntü İyileştirme** | `Açık` | **CatmullRom** ölçekleme, düşük ışıkta otomatik gamma/kontrast dengeleme ve hafif unsharp keskinleştirme ile OCR ve küçük kenarları belirginleştirir. |
| **Auto-Refine (2. Geçiş)** | `Açık` | İlk geçişte güveni arada kalan (`%18–%48`) veya alanı küçük (`<%6`) kutuları orijinal fotoğraftan kırpıp tekrar doğrular; gerçek eşyayı güçlendirir, yanlış alarmı eler. |
| **Derin Tarama (2×2 SAHI)** | `Kapalı` | Görüntüyü `1 tam kare + 4 örtüşen 2×2 kadran` olarak tarar (~0.5 sn), koordinatları geri projekte eder ve güven ağırlıklı NMS ile birleştirir. |
| **Güven Eşiği (`conf`)** | `%25` | Eşyaların ekranda ve JSON'da gösterilmesi için gereken alt güven eşiği. |
| **S25 Thread Profili** | `6T` | `4T` Serin (pil/ısı), `6T` Hızlı (Snapdragon 8 Elite optimumu), `8T` Maksimum. |

---

## Samsung Galaxy S25 (Snapdragon 8 Elite) Optimizasyonları

- **Saf `arm64-v8a` + ARMv9 SIMD:** Hem `libmirage_core.so` (Rust) hem `libvisionpsy.so` (C++ `llama.cpp`) `+neon,+dotprod,+i8mm` ile derlenmiştir.
- **Android 15 16 KB Sayfa Hizalaması:** `-Wl,-z,max-page-size=16384` ve `useLegacyPackaging = false` ile paketlenmiş, `zipalign -c -v -P 16 4` ile doğrulanmıştır.
- **Tam Ekran Buzlu Cam Kamera Arayüzü:** Uçtan uca CameraX vizörü, **Haze 1.5** GPU RenderEffect bulanıklığı, **Compose Unstyled** alt çekmeceler, dokunarak odaklama (`FocusMeteringAction`), `1× / 2× / 3×` optik zoom ve fener kontrolü.

---

## İndir ve Kur

Hazır derlenmiş `arm64-v8a` APK'yı (~35 MB, 16 KB hizalı) **[Son Sürüm](https://github.com/Padrosum/PW-Mobil/releases/latest)** sayfasından indir:

- **Doğrudan APK:** [`padros-watcher-s25-arm64.apk`](https://github.com/Padrosum/PW-Mobil/releases/latest/download/padros-watcher-s25-arm64.apk)

ADB ile kurulum:

```bash
adb install -r padros-watcher-s25-arm64.apk
```

---

## Mimari ve Proje Yapısı

```text
PW-Mobil/
├── rust/
│   ├── mirage-core/src/
│   │   ├── ffi.rs            # Cactus Runtime 4.2.2 C FFI (cactus_load, cactus_describe)
│   │   ├── preprocess.rs     # CatmullRom, düşük ışık iyileştirme, unsharp, 2x2 YUV, crop
│   │   ├── fusion.rs         # 2x2 SAHI karo projeksiyonu, ağırlıklı NMS ve OCR tekilleştirme
│   │   ├── tracker.rs        # IoU + EMA kutu yumuşatma, kalıcı ID ve giriş/çıkış olayları
│   │   ├── lan_server.rs     # Sıfır bağımlılıklı yerel HTTP (/latest) ve SSE (/stream) sunucusu
│   │   ├── schema.rs         # Tipli JSON normalizasyonu, özet sayacı ve form desteği
│   │   └── jni_bridge.rs     # Android JNI uçları (libmirage_core.so)
│   └── mirage-cli/           # Masaüstünde yerel test için CLI
├── native/visionpsy/         # C++ llama.cpp + libmtmd JNI köprüsü (libvisionpsy.so)
├── android/app/src/main/     # Kotlin + Jetpack Compose + CameraX + Haze + Compose Unstyled
├── scripts/
│   ├── fetch-cactus.sh       # Cactus 4.2.2 kütüphanelerini ve mirage.cact'i indirir
│   └── build-llama-android.sh# arm64-v8a için libvisionpsy.so derler ve strip eder
└── .github/workflows/        # Otomatik GitHub Actions APK CI akışı
```

---

## JSON Şema Referansı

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

- `bbox`: `0..1000` aralığında normalize `[ymin, xmin, ymax, xmax]`.
- `meta.sharpness`: Laplacian parlaklık varyansı (yüksek değer = daha net kare).
- `meta.passes`: Yapılan çıkarım geçiş sayısı (`1` standart, `2–4` Auto-Refine, `5` 2×2 SAHI Derin Tarama).

---

## Kaynaktan Derleme

```bash
# 1. Rust birim testleri ve clippy
cargo test --manifest-path rust/Cargo.toml
cargo clippy --manifest-path rust/Cargo.toml --all-targets -- -D warnings

# 2. Cactus 4.2.2 (android-arm64) ve Mirage ağırlıklarını indir
./scripts/fetch-cactus.sh android-arm64
mkdir -p android/app/src/main/assets
cp vendor/cactus/models/mirage.cact android/app/src/main/assets/mirage.cact

# 3. Rust JNI çekirdeğini derle (16KB hizalı + ARMv9 SIMD)
cd rust
CACTUS_LIB_DIR="$PWD/../vendor/cactus/android-arm64" \
RUSTFLAGS="-C link-arg=-Wl,-z,max-page-size=16384 -C target-feature=+neon,+dotprod,+i8mm" \
  cargo ndk -t arm64-v8a --platform 29 -o ../android/app/src/main/jniLibs build --release -p mirage-core
cd ..

# 4. llama.cpp libmtmd JNI motorunu derle (VisionPsy2-490M / 850M için)
./scripts/build-llama-android.sh

# 5. Release APK paketle
cd android
gradle :app:assembleRelease --no-daemon
```

---

## Sıkça Sorulan Sorular

- **İnternet olmadan tamamen çalışıyor mu?**
  Evet. Cactus Mirage (22 MB) APK içine gömülüdür. İnternet yalnızca Ayarlar'dan isteğe bağlı `VisionPsy2` GGUF modellerini indirmek istersen gerekir.
- **Galaxy S25 dışındaki Android telefonlarda çalışır mı?**
  Evet — ARMv8.2+ `dotprod`/`i8mm` destekleyen tüm `arm64-v8a` Android 10+ (API 29+) cihazlarda çalışır.
- **İndirilen modeller ve tarama geçmişi nerede tutulur?**
  Uygulamanın kendi özel depolama alanında (`filesDir/gguf_models/` ve `filesDir/scan_history.json`). Uygulama içinden tek tıkla silebilir veya temizleyebilirsin.

---

## Lisans

Bu depodaki Padros' Watcher kaynak kodu [MIT](LICENSE) lisanslıdır. Telif: Copyright (c) 2026 Adrian Padros.

Derleme sırasında çekilen bağımlılıklar kendi lisanslarında kalır: llama.cpp (MIT), Vulkan-Headers (Apache-2.0 OR MIT), Cactus Compute çalışma zamanı ve Mirage ağırlıkları (Cactus Compute'un kendi koşulları). Uygulama içinden indirilen GGUF modelleri bu deponun parçası değildir; her model kendi lisansına tabidir.

---

## Destek

**Padros' Watcher** işine yaradıysa ve açık kaynak geliştirme sürecine destek olmak istersen bir kahve ısmarlayabilirsin:

<p>
  <a href="https://buymeacoffee.com/padrosum">
    <img src="https://cdn.buymeacoffee.com/buttons/v2/default-yellow.png" alt="Buy Me A Coffee" height="44" />
  </a>
</p>
