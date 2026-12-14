<p align="center">
  <img src="assets/icon.png" width="128" height="128" alt="Padros' Watcher Icon" />
</p>

# Padros' Watcher (PW-Mobil · Galaxy S25 · Rust + Cactus Mirage)

Tamamen çevrimdışı (on-device) çalışan, kamera ve galeriden seçilen fotoğraflardaki eşyaları tanıyıp yapılandırılmış **JSON** çıktısı üreten Android uygulaması.

- **Model:** [Cactus-Compute/mirage](https://huggingface.co/Cactus-Compute/mirage) (~21.6 MB, 2-bit Cactus Quants, 51.3M parametre)
- **Motor:** Cactus Runtime 4.2.2 (`libcactus.a` + `cactus.h`)
- **Çekirdek:** Rust (`mirage-core`) — FFI, EXIF/rotasyon, hızlı 512px canvas boyutlandırma, CameraX `YUV_420_888` → RGB24 dönüştürücü, JSON şema normalizasyonu ve JNI köprüsü
- **Arayüz:** İnce Kotlin + Jetpack Compose + CameraX (AMOLED siyah tema, bounding box overlay, Canlı Tarama, Fotoğraf Çek / Galeri, Kopyala & Paylaş JSON paneli)

## Samsung Galaxy S25 (Snapdragon 8 Elite) Optimizasyonları

1. **Saf `arm64-v8a` + ARMv9 SIMD:** `RUSTFLAGS` içinde `+neon,+dotprod,+i8mm` etkin.
2. **Android 15 16KB Sayfa Hizalaması:** `-Wl,-z,max-page-size=16384` ve `extractNativeLibs="false"`.
3. **Snapdragon 8 Elite Thread Profili:** Tek kare yüksek hız için `6T`, Canlı Tarama termal/pil dengesi için otomatik `4T` (`cactus_set_threads`).
4. **Sıfır JPEG Kopyası (Canlı Tarama):** CameraX `YUV_420_888` kareleri doğrudan Rust'ta 512px Mirage canvas boyutuna indirilip RGB24'e çevrilir.
5. **%100 Çevrimdışı APK:** `mirage.cact` (21.6 MB) sıkıştırılmadan (`noCompress`) APK `assets/` içine gömülür; internet gerekmez.

## Örnek JSON Çıktısı

```json
{
  "scene": "A wooden desk with a coffee mug and a laptop.",
  "object_count": 2,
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

## GitHub Actions ile APK Alma (Lokalde Android SDK Kurmadan)

1. Bu klasörü bir GitHub deposuna push'la.
2. GitHub → **Actions** → **Build Padros' Watcher APK (Galaxy S25 arm64-v8a)** akışı otomatik çalışır.
3. Tamamlandığında **Artifacts** bölümünden `padros-watcher-s25-arm64.apk` dosyasını indirip Galaxy S25'e kur.

## Masaüstünde Rust Çekirdeğini Test Etme

```bash
# Birim testleri (harici kütüphane gerekmez)
cargo test --manifest-path rust/Cargo.toml

# Gerçek Mirage modeliyle Linux'ta CLI testi
./scripts/fetch-cactus.sh linux-x86_64
CACTUS_LIB_DIR=$PWD/vendor/cactus/linux-x86_64 \
  cargo run --release --manifest-path rust/Cargo.toml -p mirage-cli -- \
  vendor/cactus/models/mirage.cact foto.jpg
```
