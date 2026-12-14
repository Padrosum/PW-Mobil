use std::env;
use std::fs;
use std::process;

use mirage_core::schema::DescribeConfig;
use mirage_core::{describe_encoded_image, init_model_from_file, S25_DEFAULT_THREADS};

fn main() {
    let args: Vec<String> = env::args().collect();
    if args.len() < 3 {
        eprintln!("Usage: mirage-cli <path/to/mirage.cact> <path/to/image.(jpg|png|webp)> [threads]");
        process::exit(2);
    }

    let model_path = &args[1];
    let image_path = &args[2];
    let threads: i32 = args
        .get(3)
        .and_then(|s| s.parse().ok())
        .unwrap_or(S25_DEFAULT_THREADS);

    if let Err(e) = init_model_from_file(model_path, threads) {
        eprintln!("Failed to load Mirage model: {e}");
        process::exit(1);
    }

    let img_bytes = match fs::read(image_path) {
        Ok(b) => b,
        Err(e) => {
            eprintln!("Failed to read image {image_path}: {e}");
            process::exit(1);
        }
    };

    let config = DescribeConfig::default();
    match describe_encoded_image(&img_bytes, 0, &config) {
        Ok(result) => {
            println!("{}", serde_json::to_string_pretty(&result).unwrap());
        }
        Err(e) => {
            eprintln!("Inference failed: {e}");
            process::exit(1);
        }
    }
}
