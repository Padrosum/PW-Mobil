#[cfg(cactus_linked)]
use std::ffi::{CStr, CString};
#[cfg(cactus_linked)]
use std::os::raw::{c_char, c_uchar, c_ulonglong};
use std::os::raw::c_int;

use crate::MirageError;

pub const CACTUS_VISION: c_int = 4;

#[cfg(cactus_linked)]
extern "C" {
    fn cactus_load(cact: *const c_uchar, n: c_ulonglong) -> c_int;
    fn cactus_models() -> c_int;
    fn cactus_last_error() -> *const c_char;
    fn cactus_set_threads(threads: c_int);
    fn cactus_reset();
    fn cactus_describe(
        rgb: *const c_uchar,
        width: c_int,
        height: c_int,
        options: *const c_char,
        language: *const c_char,
        keywords: *const c_char,
        out: *mut c_char,
        out_capacity: c_int,
    ) -> c_int;
}

#[cfg(cactus_linked)]
fn last_error_string() -> String {
    unsafe {
        let ptr = cactus_last_error();
        if ptr.is_null() {
            "unknown cactus error".to_string()
        } else {
            CStr::from_ptr(ptr).to_string_lossy().into_owned()
        }
    }
}

#[cfg(cactus_linked)]
pub fn load_model(bytes: &[u8]) -> Result<(), MirageError> {
    if bytes.is_empty() {
        return Err(MirageError::InvalidInput("empty .cact model buffer".into()));
    }
    let code = unsafe { cactus_load(bytes.as_ptr(), bytes.len() as c_ulonglong) };
    if code < 0 {
        return Err(MirageError::Engine(last_error_string()));
    }
    let mask = unsafe { cactus_models() };
    if (mask & CACTUS_VISION) == 0 {
        return Err(MirageError::Engine(
            "loaded archive does not contain a Mirage vision model (CACTUS_VISION bit missing)"
                .into(),
        ));
    }
    Ok(())
}

#[cfg(not(cactus_linked))]
pub fn load_model(bytes: &[u8]) -> Result<(), MirageError> {
    if bytes.is_empty() {
        return Err(MirageError::InvalidInput("empty .cact model buffer".into()));
    }
    Err(MirageError::NotLinked)
}

#[cfg(cactus_linked)]
pub fn set_threads(threads: i32) {
    let clamped = threads.clamp(1, 16);
    unsafe { cactus_set_threads(clamped as c_int) };
}

#[cfg(not(cactus_linked))]
pub fn set_threads(_threads: i32) {}

#[cfg(cactus_linked)]
pub fn reset() {
    unsafe { cactus_reset() };
}

#[cfg(not(cactus_linked))]
pub fn reset() {}

#[cfg(cactus_linked)]
pub fn describe_rgb(
    rgb: &[u8],
    width: u32,
    height: u32,
    options_json: &str,
    language: Option<&str>,
    keywords: Option<&str>,
    out_buf: &mut Vec<u8>,
) -> Result<String, MirageError> {
    let expected = (width as usize)
        .checked_mul(height as usize)
        .and_then(|px| px.checked_mul(3))
        .ok_or_else(|| MirageError::InvalidInput("image dimensions overflow".into()))?;
    if rgb.len() != expected {
        return Err(MirageError::InvalidInput(format!(
            "RGB buffer length mismatch: got {}, expected {} ({}x{}x3)",
            rgb.len(),
            expected,
            width,
            height
        )));
    }

    let c_options = CString::new(options_json)
        .map_err(|_| MirageError::InvalidInput("options JSON contains NUL byte".into()))?;
    let c_lang = match language.filter(|s| !s.trim().is_empty()) {
        Some(l) => Some(
            CString::new(l)
                .map_err(|_| MirageError::InvalidInput("language contains NUL byte".into()))?,
        ),
        None => None,
    };
    let c_keywords = match keywords.filter(|s| !s.trim().is_empty()) {
        Some(k) => Some(
            CString::new(k)
                .map_err(|_| MirageError::InvalidInput("keywords contains NUL byte".into()))?,
        ),
        None => None,
    };

    if out_buf.len() < 4 * 1024 * 1024 {
        out_buf.resize(4 * 1024 * 1024, 0);
    }
    out_buf[0] = 0;

    let code = unsafe {
        cactus_describe(
            rgb.as_ptr(),
            width as c_int,
            height as c_int,
            c_options.as_ptr(),
            c_lang.as_ref().map_or(std::ptr::null(), |s| s.as_ptr()),
            c_keywords
                .as_ref()
                .map_or(std::ptr::null(), |s| s.as_ptr()),
            out_buf.as_mut_ptr() as *mut c_char,
            out_buf.len() as c_int,
        )
    };

    if code < 0 {
        return Err(MirageError::Engine(last_error_string()));
    }

    let cstr = unsafe { CStr::from_ptr(out_buf.as_ptr() as *const c_char) };
    Ok(cstr.to_string_lossy().into_owned())
}

#[cfg(not(cactus_linked))]
pub fn describe_rgb(
    _rgb: &[u8],
    _width: u32,
    _height: u32,
    _options_json: &str,
    _language: Option<&str>,
    _keywords: Option<&str>,
    _out_buf: &mut Vec<u8>,
) -> Result<String, MirageError> {
    Err(MirageError::NotLinked)
}

pub const fn is_native_linked() -> bool {
    cfg!(cactus_linked)
}
