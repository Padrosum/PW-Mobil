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
}

/// Decodes JPEG/PNG/WebP bytes, applies optional rotation (0/90/180/270),
/// and downscales preserving aspect ratio so the longer edge fits `max_side`.
pub fn decode_and_prepare_rgb(
    encoded: &[u8],
    max_side: u32,
    rotation_degrees: i32,
) -> Result<PreparedRgb, MirageError> {
    if encoded.is_empty() {
        return Err(MirageError::InvalidInput("empty image bytes".into()));
    }

    let img = image::load_from_memory(encoded)
        .map_err(|e| MirageError::ImageDecode(e.to_string()))?;

    let rotated = apply_rotation(img, rotation_degrees);
    let source_width = rotated.width();
    let source_height = rotated.height();

    let target_max = if max_side == 0 {
        MIRAGE_CANVAS_SIZE
    } else {
        max_side
    };

    let resized = if source_width > target_max || source_height > target_max {
        // Triangle (bilinear) is fast on mobile and ideal for downscaling 12MP/50MP S25 captures to 512px.
        rotated.resize(target_max, target_max, FilterType::Triangle)
    } else {
        rotated
    };

    let rgb_img = resized.to_rgb8();
    let (width, height) = rgb_img.dimensions();
    Ok(PreparedRgb {
        rgb: rgb_img.into_raw(),
        width,
        height,
        source_width,
        source_height,
    })
}

fn apply_rotation(img: DynamicImage, rotation_degrees: i32) -> DynamicImage {
    match rotation_degrees.rem_euclid(360) {
        90 => img.rotate90(),
        180 => img.rotate180(),
        270 => img.rotate270(),
        _ => img,
    }
}

/// Fast zero-JPEG-overhead converter for CameraX `YUV_420_888` frames on Galaxy S25.
/// Performs fused nearest/box-sampled downscaling + rotation + BT.601 YUV->RGB24 directly
/// into the Mirage 512px target buffer.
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

    for dy in 0..dst_h {
        let ry = ((dy as u64 * rot_h as u64) / dst_h as u64) as u32;
        let row_offset = (dy as usize) * (dst_w as usize) * 3;
        for dx in 0..dst_w {
            let rx = ((dx as u64 * rot_w as u64) / dst_w as u64) as u32;

            // Map rotated coordinates back to source sensor coordinates
            let (sx, sy) = match rot {
                90 => (ry, src_h.saturating_sub(1).saturating_sub(rx)),
                180 => (
                    src_w.saturating_sub(1).saturating_sub(rx),
                    src_h.saturating_sub(1).saturating_sub(ry),
                ),
                270 => (src_w.saturating_sub(1).saturating_sub(ry), rx),
                _ => (rx, ry),
            };

            let y_idx = (sy as usize) * (y_row_stride as usize) + (sx as usize);
            let uv_idx = ((sy >> 1) as usize) * (uv_row_stride as usize)
                + ((sx >> 1) as usize) * (uv_pixel_stride as usize);

            let y_val = *y_plane.get(y_idx.min(y_len.saturating_sub(1))).unwrap_or(&0) as i32;
            let u_val = *u_plane.get(uv_idx.min(u_len.saturating_sub(1))).unwrap_or(&128) as i32 - 128;
            let v_val = *v_plane.get(uv_idx.min(v_len.saturating_sub(1))).unwrap_or(&128) as i32 - 128;

            // Integer BT.601 full-range YUV -> RGB
            let r = (y_val + ((359 * v_val) >> 8)).clamp(0, 255) as u8;
            let g = (y_val - ((88 * u_val + 183 * v_val) >> 8)).clamp(0, 255) as u8;
            let b = (y_val + ((454 * u_val) >> 8)).clamp(0, 255) as u8;

            let out_idx = row_offset + (dx as usize) * 3;
            rgb[out_idx] = r;
            rgb[out_idx + 1] = g;
            rgb[out_idx + 2] = b;
        }
    }

    Ok(PreparedRgb {
        rgb,
        width: dst_w,
        height: dst_h,
        source_width: rot_w,
        source_height: rot_h,
    })
}
