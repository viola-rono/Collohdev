mod fingerprint;
mod inspector;
mod processor;

use serde::Serialize;
use std::env;
use std::path::PathBuf;

#[derive(Serialize)]
struct CliError {
    ok: bool,
    error: String,
}

#[derive(Serialize)]
struct CliSuccess<T: Serialize> {
    ok: bool,
    result: T,
}

#[tokio::main]
async fn main() {
    let args: Vec<String> = env::args().collect();
    if args.len() < 2 {
        eprintln!("{{\"ok\":false,\"error\":\"missing_subcommand\"}}");
        std::process::exit(2);
    }

    match args[1].as_str() {
        "process" => {
            if args.len() < 5 {
                print_err("usage: process <input_path> <claimed_ext> <storage_dir> [trim_start_ms] [trim_end_ms] [reuse_audio] [reuse_video]");
                std::process::exit(2);
            }
            let input_path = PathBuf::from(&args[2]);
            let claimed_ext = &args[3];
            let storage_dir = PathBuf::from(&args[4]);
            let trim_start = args.get(5).and_then(|v| v.parse::<u64>().ok());
            let trim_end = args.get(6).and_then(|v| v.parse::<u64>().ok());
            let reuse_audio = args.get(7).map(|v| v == "1" || v == "true").unwrap_or(false);
            let reuse_video = args.get(8).map(|v| v == "1" || v == "true").unwrap_or(false);

            match processor::process_asset(
                &input_path,
                claimed_ext,
                &storage_dir,
                trim_start,
                trim_end,
                reuse_audio,
                reuse_video,
            ) {
                Ok(out) => {
                    println!("{}", serde_json::to_string(&CliSuccess { ok: true, result: out }).unwrap());
                }
                Err(err) => {
                    print_err(&err);
                    std::process::exit(1);
                }
            }
        }
        "recombine" => {
            if args.len() < 5 {
                print_err("usage: recombine <video_path> <audio_path> <storage_dir>");
                std::process::exit(2);
            }
            let v = PathBuf::from(&args[2]);
            let a = PathBuf::from(&args[3]);
            let s = PathBuf::from(&args[4]);
            match processor::recombine_streams(&v, &a, &s) {
                Ok(filename) => {
                    println!("{}", serde_json::to_string(&CliSuccess { ok: true, result: filename }).unwrap());
                }
                Err(err) => {
                    print_err(&err);
                    std::process::exit(1);
                }
            }
        }
        _ => {
            print_err("unknown_subcommand");
            std::process::exit(2);
        }
    }
}

fn print_err(msg: &str) {
    let payload = CliError {
        ok: false,
        error: msg.to_string(),
    };
    eprintln!("{}", serde_json::to_string(&payload).unwrap());
}
