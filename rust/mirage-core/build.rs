use std::env;
use std::path::PathBuf;

fn main() {
    println!("cargo:rerun-if-env-changed=CACTUS_LIB_DIR");

    if let Ok(lib_dir) = env::var("CACTUS_LIB_DIR") {
        let dir = PathBuf::from(&lib_dir);
        let static_lib = dir.join("libcactus.a");
        if static_lib.exists() {
            println!("cargo:rustc-link-search=native={}", dir.display());
            println!("cargo:rustc-link-lib=static=cactus");
            println!("cargo:rustc-cfg=cactus_linked");

            let target_os = env::var("CARGO_CFG_TARGET_OS").unwrap_or_default();
            match target_os.as_str() {
                "android" => {
                    println!("cargo:rustc-link-lib=c++_static");
                    println!("cargo:rustc-link-lib=c++abi");
                    println!("cargo:rustc-link-lib=log");
                    println!("cargo:rustc-link-lib=m");
                }
                "linux" => {
                    println!("cargo:rustc-link-lib=c++");
                    println!("cargo:rustc-link-lib=c++abi");
                    println!("cargo:rustc-link-lib=m");
                    println!("cargo:rustc-link-lib=pthread");
                    println!("cargo:rustc-link-lib=dl");
                }
                "macos" | "ios" => {
                    println!("cargo:rustc-link-lib=c++");
                }
                _ => {}
            }
        } else {
            println!(
                "cargo:warning=CACTUS_LIB_DIR set to {}, but libcactus.a was not found; building without native cactus link",
                dir.display()
            );
        }
    }

    println!("cargo::rustc-check-cfg=cfg(cactus_linked)");
}
