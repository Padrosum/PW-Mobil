#![cfg(target_os = "android")]

use jni::objects::{JByteArray, JClass, JString};
use jni::sys::{jboolean, jfloat, jint, jstring, JNI_FALSE, JNI_TRUE};
use jni::JNIEnv;

use crate::lan_server;
use crate::schema::DescribeConfig;
use crate::{
    describe_cropped_image, describe_encoded_image, describe_yuv420_frame, init_model_from_file,
    is_model_loaded, reset_engine, reset_tracker, set_threads,
};

fn init_logger_once() {
    use std::sync::Once;
    static INIT: Once = Once::new();
    INIT.call_once(|| {
        android_logger::init_once(
            android_logger::Config::default()
                .with_max_level(log::LevelFilter::Info)
                .with_tag("MirageCore"),
        );
    });
}

fn error_json(msg: &str) -> String {
    serde_json::json!({
        "error": msg
    })
    .to_string()
}

fn to_jstring(env: &mut JNIEnv, s: &str) -> jstring {
    env.new_string(s)
        .map(|js| js.into_raw())
        .unwrap_or(std::ptr::null_mut())
}

fn parse_config(env: &mut JNIEnv, config_json: JString) -> DescribeConfig {
    let raw: String = env
        .get_string(&config_json)
        .map(|s| s.into())
        .unwrap_or_default();
    if raw.trim().is_empty() {
        DescribeConfig::default()
    } else {
        serde_json::from_str(&raw).unwrap_or_default()
    }
}

#[no_mangle]
pub extern "system" fn Java_com_padros_miragelens_nativebridge_MirageBridge_nativeInitModel(
    mut env: JNIEnv,
    _class: JClass,
    model_path: JString,
    threads: jint,
) -> jstring {
    init_logger_once();
    let path: String = match env.get_string(&model_path) {
        Ok(s) => s.into(),
        Err(e) => return to_jstring(&mut env, &error_json(&format!("invalid path: {e}"))),
    };
    match init_model_from_file(&path, threads) {
        Ok(()) => {
            log::info!("Mirage model loaded from {path} with {threads} threads");
            to_jstring(
                &mut env,
                &serde_json::json!({ "ok": true, "threads": threads }).to_string(),
            )
        }
        Err(e) => {
            log::error!("Mirage init failed: {e}");
            to_jstring(&mut env, &error_json(&e.to_string()))
        }
    }
}

#[no_mangle]
pub extern "system" fn Java_com_padros_miragelens_nativebridge_MirageBridge_nativeSetThreads(
    _env: JNIEnv,
    _class: JClass,
    threads: jint,
) {
    set_threads(threads);
}

#[no_mangle]
pub extern "system" fn Java_com_padros_miragelens_nativebridge_MirageBridge_nativeIsLoaded(
    _env: JNIEnv,
    _class: JClass,
) -> jboolean {
    if is_model_loaded() {
        JNI_TRUE
    } else {
        JNI_FALSE
    }
}

#[no_mangle]
pub extern "system" fn Java_com_padros_miragelens_nativebridge_MirageBridge_nativeReset(
    _env: JNIEnv,
    _class: JClass,
) {
    reset_engine();
}

#[no_mangle]
pub extern "system" fn Java_com_padros_miragelens_nativebridge_MirageBridge_nativeResetTracker(
    _env: JNIEnv,
    _class: JClass,
) {
    reset_tracker();
}

#[no_mangle]
pub extern "system" fn Java_com_padros_miragelens_nativebridge_MirageBridge_nativeStartLanServer(
    _env: JNIEnv,
    _class: JClass,
    port: jint,
) -> jint {
    init_logger_once();
    match lan_server::start_server(port.clamp(0, 65535) as u16) {
        Ok(actual_port) => {
            log::info!("LAN JSON server started on port {actual_port}");
            actual_port as jint
        }
        Err(e) => {
            log::error!("LAN JSON server failed: {e}");
            -1
        }
    }
}

#[no_mangle]
pub extern "system" fn Java_com_padros_miragelens_nativebridge_MirageBridge_nativeStopLanServer(
    _env: JNIEnv,
    _class: JClass,
) {
    lan_server::stop_server();
}

#[no_mangle]
pub extern "system" fn Java_com_padros_miragelens_nativebridge_MirageBridge_nativeIsLanServerRunning(
    _env: JNIEnv,
    _class: JClass,
) -> jboolean {
    if lan_server::is_running() {
        JNI_TRUE
    } else {
        JNI_FALSE
    }
}

#[no_mangle]
#[allow(clippy::too_many_arguments)]
pub extern "system" fn Java_com_padros_miragelens_nativebridge_MirageBridge_nativeDescribeCrop(
    mut env: JNIEnv,
    _class: JClass,
    image_bytes: JByteArray,
    rotation_degrees: jint,
    ymin: jfloat,
    xmin: jfloat,
    ymax: jfloat,
    xmax: jfloat,
    config_json: JString,
) -> jstring {
    init_logger_once();
    let bytes = match env.convert_byte_array(&image_bytes) {
        Ok(b) => b,
        Err(e) => return to_jstring(&mut env, &error_json(&format!("byte array error: {e}"))),
    };
    let config = parse_config(&mut env, config_json);

    match describe_cropped_image(&bytes, rotation_degrees, [ymin, xmin, ymax, xmax], &config) {
        Ok(result) => match serde_json::to_string_pretty(&result) {
            Ok(json_str) => to_jstring(&mut env, &json_str),
            Err(e) => to_jstring(&mut env, &error_json(&format!("serialize error: {e}"))),
        },
        Err(e) => to_jstring(&mut env, &error_json(&e.to_string())),
    }
}

#[no_mangle]
pub extern "system" fn Java_com_padros_miragelens_nativebridge_MirageBridge_nativeDescribeImage(
    mut env: JNIEnv,
    _class: JClass,
    image_bytes: JByteArray,
    rotation_degrees: jint,
    config_json: JString,
) -> jstring {
    init_logger_once();
    let bytes = match env.convert_byte_array(&image_bytes) {
        Ok(b) => b,
        Err(e) => return to_jstring(&mut env, &error_json(&format!("byte array error: {e}"))),
    };
    let config = parse_config(&mut env, config_json);

    match describe_encoded_image(&bytes, rotation_degrees, &config) {
        Ok(result) => match serde_json::to_string_pretty(&result) {
            Ok(json_str) => to_jstring(&mut env, &json_str),
            Err(e) => to_jstring(&mut env, &error_json(&format!("serialize error: {e}"))),
        },
        Err(e) => to_jstring(&mut env, &error_json(&e.to_string())),
    }
}

#[no_mangle]
#[allow(clippy::too_many_arguments)]
pub extern "system" fn Java_com_padros_miragelens_nativebridge_MirageBridge_nativeDescribeYuv(
    mut env: JNIEnv,
    _class: JClass,
    y_plane: JByteArray,
    u_plane: JByteArray,
    v_plane: JByteArray,
    width: jint,
    height: jint,
    y_row_stride: jint,
    uv_row_stride: jint,
    uv_pixel_stride: jint,
    rotation_degrees: jint,
    config_json: JString,
) -> jstring {
    init_logger_once();
    let y = match env.convert_byte_array(&y_plane) {
        Ok(b) => b,
        Err(e) => return to_jstring(&mut env, &error_json(&format!("y_plane error: {e}"))),
    };
    let u = match env.convert_byte_array(&u_plane) {
        Ok(b) => b,
        Err(e) => return to_jstring(&mut env, &error_json(&format!("u_plane error: {e}"))),
    };
    let v = match env.convert_byte_array(&v_plane) {
        Ok(b) => b,
        Err(e) => return to_jstring(&mut env, &error_json(&format!("v_plane error: {e}"))),
    };
    let config = parse_config(&mut env, config_json);

    match describe_yuv420_frame(
        &y,
        &u,
        &v,
        width.max(0) as u32,
        height.max(0) as u32,
        y_row_stride.max(0) as u32,
        uv_row_stride.max(0) as u32,
        uv_pixel_stride.max(0) as u32,
        rotation_degrees,
        &config,
    ) {
        Ok(result) => match serde_json::to_string(&result) {
            Ok(json_str) => to_jstring(&mut env, &json_str),
            Err(e) => to_jstring(&mut env, &error_json(&format!("serialize error: {e}"))),
        },
        Err(e) => to_jstring(&mut env, &error_json(&e.to_string())),
    }
}
