use image::imageops::FilterType;
use image::DynamicImage;

use crate::MirageError;

/// Mirage native encoder canvas size (from Cactus-Compute/mirage config.json: "canvas": 512).
pub const MIRAGE_CANVAS_SIZE: u32 = 512;

#[derive(Debug, Clone)]
pub struct PreparedRgb {
    pub rgb: Vec<u8>,
    pub width: u32,
    pub height: u32,
    pub source_width: u32,
    pub source_height: u32,
    pub sharpness: f32,
}

/// Decodes and applies rotation once so SAHI tiles & Auto-Refine can crop without re-decoding JPEG.
pub fn decode_and_rotate(encoded: &[u8], rotation_degrees: i32) -> Result<DynamicImage, MirageError> {
    if encoded.is_empty() {
        return Err(MirageError::InvalidInput("empty image bytes".into()));
    }
    let img = image::load_from_memory(encoded)
        .map_err(|e| MirageError::ImageDecode(e.to_string()))?;
    Ok(apply_rotation(img, rotation_degrees))
}

/// Prepares a `DynamicImage` for Mirage's 512px canvas using high-quality CatmullRom downscaling
/// and optional auto-contrast + mild unsharp sharpening for crisper OCR and small-object edges.
pub fn prepare_dynamic_image(img: &DynamicImage, max_side: u32, enhance: bool) -> PreparedRgb {
    let source_width = img.width();
    let source_height = img.height();

    let target_max = if max_side == 0 {
        MIRAGE_CANVAS_SIZE
    } else {
        max_side
    };

    let resized = if source_width > target_max || source_height > target_max {
        // CatmullRom preserves fine edges & small text far better than bilinear Triangle
        img.resize(target_max, target_max, FilterType::CatmullRom)
    } else {
        img.clone()
    };

    let rgb_img = resized.to_rgb8();
    let (width, height) = rgb_img.dimensions();
    let mut rgb = rgb_img.into_raw();

    let sharpness = compute_sharpness_score(&rgb, width, height);
    if enhance {
        auto_enhance_rgb(&mut rgb, width, height);
    }

    PreparedRgb {
        rgb,
        width,
        height,
        source_width,
        source_height,
        sharpness,
    }
}

/// Crops a normalized `[ymin, xmin, ymax, xmax]` (0.0..=1.0) region from a decoded image
/// and prepares it for Mirage's 512px canvas.
#[allow(clippy::too_many_arguments)]
pub fn crop_norm_and_prepare(
    img: &DynamicImage,
    ymin: f32,
    xmin: f32,
    ymax: f32,
    xmax: f32,
    pad_fraction: f32,
    max_side: u32,
    enhance: bool,
) -> PreparedRgb {
    let full_w = img.width();
    let full_h = img.height();

    let pad_h = (ymax - ymin).max(0.02) * pad_fraction;
    let pad_w = (xmax - xmin).max(0.02) * pad_fraction;

    let x0 = (((xmin - pad_w).clamp(0.0, 1.0)) * full_w as f32).floor() as u32;
    let y0 = (((ymin - pad_h).clamp(0.0, 1.0)) * full_h as f32).floor() as u32;
    let x1 = (((xmax + pad_w).clamp(0.0, 1.0)) * full_w as f32).ceil() as u32;
    let y1 = (((ymax + pad_h).clamp(0.0, 1.0)) * full_h as f32).ceil() as u32;

    let crop_w = x1.saturating_sub(x0).max(8).min(full_w.saturating_sub(x0).max(1));
    let crop_h = y1.saturating_sub(y0).max(8).min(full_h.saturating_sub(y0).max(1));

    let cropped = img.crop_imm(x0, y0, crop_w, crop_h);
    prepare_dynamic_image(&cropped, max_side, enhance)
}

/// Decodes JPEG/PNG/WebP bytes, applies optional rotation (0/90/180/270),
/// and downscales preserving aspect ratio so the longer edge fits `max_side`.
pub fn decode_and_prepare_rgb(
    encoded: &[u8],
    max_side: u32,
    rotation_degrees: i32,
) -> Result<PreparedRgb, MirageError> {
    let rotated = decode_and_rotate(encoded, rotation_degrees)?;
    Ok(prepare_dynamic_image(&rotated, max_side, true))
}

/// 2-Pass Detail Scan: decodes the original full-resolution image, rotates it,
/// crops the normalized `[ymin, xmin, ymax, xmax]` (0..1000) bounding box with 12% padding,
/// and resizes the cropped region to Mirage's native 512px canvas for high-detail re-inspection.
pub fn decode_crop_and_prepare_rgb(
    encoded: &[u8],
    bbox_norm: [f32; 4],
    max_side: u32,
    rotation_degrees: i32,
) -> Result<PreparedRgb, MirageError> {
    let rotated = decode_and_rotate(encoded, rotation_degrees)?;
    Ok(crop_norm_and_prepare(
        &rotated,
        (bbox_norm[0] / 1000.0).clamp(0.0, 1.0),
        (bbox_norm[1] / 1000.0).clamp(0.0, 1.0),
        (bbox_norm[2] / 1000.0).clamp(0.0, 1.0),
        (bbox_norm[3] / 1000.0).clamp(0.0, 1.0),
        0.12,
        max_side,
        true,
    ))
}

fn apply_rotation(img: DynamicImage, rotation_degrees: i32) -> DynamicImage {
    match rotation_degrees.rem_euclid(360) {
        90 => img.rotate90(),
        180 => img.rotate180(),
        270 => img.rotate270(),
        _ => img,
    }
}

/// Computes a fast Laplacian variance sharpness score on luminance (higher = sharper).
pub fn compute_sharpness_score(rgb: &[u8], width: u32, height: u32) -> f32 {
    let w = width as usize;
    let h = height as usize;
    if w < 3 || h < 3 || rgb.len() < w * h * 3 {
        return 0.0;
    }

    let luma = |x: usize, y: usize| -> f32 {
        let idx = (y * w + x) * 3;
        0.299 * rgb[idx] as f32 + 0.587 * rgb[idx + 1] as f32 + 0.114 * rgb[idx + 2] as f32
    };

    let mut sum = 0.0f64;
    let mut sum_sq = 0.0f64;
    let mut count = 0u64;

    // Sample every 2nd pixel for speed (<1ms on mobile)
    let mut y = 1;
    while y + 1 < h {
        let mut x = 1;
        while x + 1 < w {
            let lap = (4.0 * luma(x, y)
                - luma(x - 1, y)
                - luma(x + 1, y)
                - luma(x, y - 1)
                - luma(x, y + 1)) as f64;
            sum += lap;
            sum_sq += lap * lap;
            count += 1;
            x += 2;
        }
        y += 2;
    }

    if count == 0 {
        return 0.0;
    }
    let mean = sum / count as f64;
    let var = (sum_sq / count as f64 - mean * mean).max(0.0);
    (var as f32).sqrt()
}

/// Applies gentle adaptive low-light gamma/contrast lift + mild unsharp sharpening.
/// Leaves well-exposed images virtually untouched while making dark/shadowed objects and fine text pop.
pub fn auto_enhance_rgb(rgb: &mut [u8], width: u32, height: u32) {
    let w = width as usize;
    let h = height as usize;
    if w < 3 || h < 3 || rgb.len() < w * h * 3 {
        return;
    }

    // 1. Estimate mean luma and 2%..98% dynamic range via 256-bin histogram
    let mut hist = [0u32; 256];
    let mut luma_sum = 0u64;
    let px_count = (w * h) as u64;
    let mut idx = 0usize;
    while idx + 2 < rgb.len() {
        let l = ((77 * rgb[idx] as u32 + 150 * rgb[idx + 1] as u32 + 29 * rgb[idx + 2] as u32) >> 8)
            .min(255) as usize;
        hist[l] += 1;
        luma_sum += l as u64;
        idx += 3;
    }
    let mean_luma = (luma_sum as f32) / (px_count.max(1) as f32);

    // Find 2nd and 98th percentiles
    let lo_target = (px_count / 50) as u32;
    let hi_target = (px_count - px_count / 50) as u32;
    let mut acc = 0u32;
    let mut p_lo = 0u8;
    let mut p_hi = 255u8;
    for (val, &cnt) in hist.iter().enumerate() {
        acc += cnt;
        if acc <= lo_target {
            p_lo = val as u8;
        }
        if acc <= hi_target {
            p_hi = val as u8;
        }
    }

    // Build 256-entry LUT combining gentle contrast stretch + low-light gamma lift
    let need_gamma = mean_luma < 92.0;
    let gamma = if need_gamma {
        (0.72 + (mean_luma / 92.0) * 0.28).clamp(0.72, 1.0)
    } else {
        1.0
    };
    let span = (p_hi.saturating_sub(p_lo)) as f32;
    let need_stretch = span > 25.0 && span < 210.0;

    if need_gamma || need_stretch {
        let mut lut = [0u8; 256];
        for (i, slot) in lut.iter_mut().enumerate() {
            let mut v = i as f32 / 255.0;
            if need_stretch {
                // Blend 50% stretched with 50% original to prevent harsh clipping
                let stretched = ((i as f32 - p_lo as f32) / span).clamp(0.0, 1.0);
                v = 0.5 * v + 0.5 * stretched;
            }
            if need_gamma {
                v = v.powf(gamma);
            }
            *slot = (v * 255.0).round().clamp(0.0, 255.0) as u8;
        }
        for b in rgb.iter_mut() {
            *b = lut[*b as usize];
        }
    }

    // 2. Mild unsharp mask (3x3 box blur subtraction, amount = 0.32) for crisp OCR & small edges
    let orig = rgb.to_vec();
    let amount = 0.32f32;
    for y in 1..(h - 1) {
        for x in 1..(w - 1) {
            let center = (y * w + x) * 3;
            let up = ((y - 1) * w + x) * 3;
            let down = ((y + 1) * w + x) * 3;
            let left = (y * w + (x - 1)) * 3;
            let right = (y * w + (x + 1)) * 3;

            for c in 0..3 {
                let c_val = orig[center + c] as f32;
                let blur = (c_val * 2.0
                    + orig[up + c] as f32
                    + orig[down + c] as f32
                    + orig[left + c] as f32
                    + orig[right + c] as f32)
                    / 6.0;
                let sharp = c_val + amount * (c_val - blur);
                rgb[center + c] = sharp.round().clamp(0.0, 255.0) as u8;
            }
        }
    }
}

/// Fast zero-JPEG-overhead converter for CameraX `YUV_420_888` frames on Galaxy S25.
/// Uses 2x2 luma box-averaging during downscale + rotation + BT.601 YUV->RGB24 directly
/// into the Mirage 512px target buffer to reduce aliasing and live box jitter.
#[allow(clippy::too_many_arguments)]
pub fn yuv420_to_rgb_resized(
    y_plane: &[u8],
    u_plane: &[u8],
    v_plane: &[u8],
    src_w: u32,
    src_h: u32,
    y_row_stride: u32,
    uv_row_stride: u32,
    uv_pixel_stride: u32,
    rotation_degrees: i32,
    max_side: u32,
) -> Result<PreparedRgb, MirageError> {
    if src_w == 0 || src_h == 0 {
        return Err(MirageError::InvalidInput("zero YUV frame dimensions".into()));
    }
    if uv_pixel_stride == 0 {
        return Err(MirageError::InvalidInput("uv_pixel_stride cannot be 0".into()));
    }

    let rot = rotation_degrees.rem_euclid(360);
    let (rot_w, rot_h) = match rot {
        90 | 270 => (src_h, src_w),
        _ => (src_w, src_h),
    };

    let target_max = if max_side == 0 {
        MIRAGE_CANVAS_SIZE
    } else {
        max_side
    };

    let (dst_w, dst_h) = if rot_w > target_max || rot_h > target_max {
        if rot_w >= rot_h {
            let h = ((rot_h as u64 * target_max as u64) / rot_w as u64).max(1) as u32;
            (target_max, h)
        } else {
            let w = ((rot_w as u64 * target_max as u64) / rot_h as u64).max(1) as u32;
            (w, target_max)
        }
    } else {
        (rot_w, rot_h)
    };

    let mut rgb = vec![0u8; (dst_w as usize) * (dst_h as usize) * 3];

    let y_len = y_plane.len();
    let u_len = u_plane.len();
    let v_len = v_plane.len();
    let max_sx = src_w.saturating_sub(1);
    let max_sy = src_h.saturating_sub(1);

    let sample_y = |sx: u32, sy: u32| -> i32 {
        let idx = (sy as usize) * (y_row_stride as usize) + (sx as usize);
        *y_plane.get(idx.min(y_len.saturating_sub(1))).unwrap_or(&0) as i32
    };

    for dy in 0..dst_h {
        let ry = ((dy as u64 * rot_h as u64) / dst_h as u64) as u32;
        let row_offset = (dy as usize) * (dst_w as usize) * 3;
        for dx in 0..dst_w {
            let rx = ((dx as u64 * rot_w as u64) / dst_w as u64) as u32;

            let (sx, sy) = match rot {
                90 => (ry, max_sy.saturating_sub(rx)),
                180 => (max_sx.saturating_sub(rx), max_sy.saturating_sub(ry)),
                270 => (max_sx.saturating_sub(ry), rx),
                _ => (rx, ry),
            };

            // 2x2 box-averaged luma reduces aliasing & flicker in Live Scan
            let sx1 = (sx + 1).min(max_sx);
            let sy1 = (sy + 1).min(max_sy);
            let y_val = (sample_y(sx, sy)
                + sample_y(sx1, sy)
                + sample_y(sx, sy1)
                + sample_y(sx1, sy1)
                + 2)
                >> 2;

            let uv_idx = ((sy >> 1) as usize) * (uv_row_stride as usize)
                + ((sx >> 1) as usize) * (uv_pixel_stride as usize);

            let u_val = *u_plane.get(uv_idx.min(u_len.saturating_sub(1))).unwrap_or(&128) as i32 - 128;
            let v_val = *v_plane.get(uv_idx.min(v_len.saturating_sub(1))).unwrap_or(&128) as i32 - 128;

            let r = (y_val + ((359 * v_val) >> 8)).clamp(0, 255) as u8;
            let g = (y_val - ((88 * u_val + 183 * v_val) >> 8)).clamp(0, 255) as u8;
            let b = (y_val + ((454 * u_val) >> 8)).clamp(0, 255) as u8;

            let out_idx = row_offset + (dx as usize) * 3;
            rgb[out_idx] = r;
            rgb[out_idx + 1] = g;
            rgb[out_idx + 2] = b;
        }
    }

    let sharpness = compute_sharpness_score(&rgb, dst_w, dst_h);
    Ok(PreparedRgb {
        rgb,
        width: dst_w,
        height: dst_h,
        source_width: rot_w,
        source_height: rot_h,
        sharpness,
    })
}
