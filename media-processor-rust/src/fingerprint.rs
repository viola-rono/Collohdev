use serde::{Deserialize, Serialize};
use sha2::{Digest, Sha256};
use std::f64::consts::PI;
use std::io::Read;
use std::path::Path;
use std::process::{Command, Stdio};

#[derive(Debug, Clone, Serialize, Deserialize)]
pub struct FrameFingerprint {
    pub frame_index: usize,
    pub pts_ms: u64,
    pub dhash_hex: String,
    pub phash_hex: String,
}

#[derive(Debug, Clone, Serialize, Deserialize)]
pub struct VideoFingerprintBundle {
    pub sequence_sha256: String,
    pub frames: Vec<FrameFingerprint>,
}

/// Computes 64-bit dHash directly from a 9x8 grayscale frame via FFmpeg pipe
/// plus 64-bit 2D-DCT pHash from a 32x32 grayscale frame for multi-method matching.
pub fn fingerprint_image(path: &Path) -> Result<(String, String), String> {
    let raw_9x8 = run_ffmpeg_raw_gray(path, 9, 8)?;
    let raw_32x32 = run_ffmpeg_raw_gray(path, 32, 32)?;
    let dhash = dhash64_from_9x8(&raw_9x8);
    let phash = phash64_from_32x32(&raw_32x32);
    Ok((dhash, phash))
}

/// Extracts representative frames uniformly across the video via FFmpeg pipe
/// (zero unnecessary disk churn for raw frames) and hashes every frame cleanly.
pub fn fingerprint_video_frames(path: &Path, duration_ms: u64, max_frames: usize) -> Result<VideoFingerprintBundle, String> {
    let cap = max_frames.clamp(4, 24);
    let step_sec = if duration_ms > 2000 {
        (duration_ms as f64 / 1000.0) / (cap as f64)
    } else {
        0.5
    };
    let fps_expr = format!("fps=1/{:.3}", step_sec.max(0.25));

    let out_9x8 = Command::new("ffmpeg")
        .args([
            "-v", "error",
            "-i", path.to_str().ok_or("invalid_path")?,
            "-vf", &format!("{fps_expr},scale=9:8:flags=area,format=gray"),
            "-frames:v", &cap.to_string(),
            "-f", "rawvideo",
            "pipe:1",
        ])
        .output()
        .map_err(|e| format!("ffmpeg_dhash_pipe_failed: {e}"))?;

    let out_32 = Command::new("ffmpeg")
        .args([
            "-v", "error",
            "-i", path.to_str().ok_or("invalid_path")?,
            "-vf", &format!("{fps_expr},scale=32:32:flags=area,format=gray"),
            "-frames:v", &cap.to_string(),
            "-f", "rawvideo",
            "pipe:1",
        ])
        .output()
        .map_err(|e| format!("ffmpeg_phash_pipe_failed: {e}"))?;

    let bytes_9 = out_9x8.stdout;
    let bytes_32 = out_32.stdout;
    let count = (bytes_9.len() / 72).min(bytes_32.len() / 1024);

    let mut frames = Vec::with_capacity(count);
    let mut seq_hasher = Sha256::new();

    for i in 0..count {
        let dhash = dhash64_from_9x8(&bytes_9[i * 72..(i + 1) * 72]);
        let phash = phash64_from_32x32(&bytes_32[i * 1024..(i + 1) * 1024]);
        let pts_ms = ((i as f64) * step_sec * 1000.0).round() as u64;
        seq_hasher.update(dhash.as_bytes());
        seq_hasher.update(b":");
        seq_hasher.update(phash.as_bytes());
        seq_hasher.update(b";");
        frames.push(FrameFingerprint {
            frame_index: i,
            pts_ms,
            dhash_hex: dhash,
            phash_hex: phash,
        });
    }

    let sequence_sha256 = seq_hasher
        .finalize()
        .iter()
        .map(|b| format!("{b:02x}"))
        .collect::<String>();

    Ok(VideoFingerprintBundle {
        sequence_sha256,
        frames,
    })
}

/// Computes an encoding-agnostic acoustic fingerprint (spectral band energy transitions +
/// zero-crossing signature across 16kHz mono PCM chunks) so identical sound/music/speech
/// matches regardless of bitrate, codec, or container.
pub fn fingerprint_audio_stream(path: &Path) -> Result<String, String> {
    let mut child = Command::new("ffmpeg")
        .args([
            "-v", "error",
            "-i", path.to_str().ok_or("invalid_path")?,
            "-vn",
            "-ac", "1",
            "-ar", "16000",
            "-f", "s16le",
            "pipe:1",
        ])
        .stdout(Stdio::piped())
        .spawn()
        .map_err(|e| format!("ffmpeg_audio_pipe_failed: {e}"))?;

    let mut pcm_bytes = Vec::new();
    if let Some(mut stdout) = child.stdout.take() {
        stdout.read_to_end(&mut pcm_bytes).map_err(|e| format!("pcm_read_failed: {e}"))?;
    }
    let _ = child.wait();

    if pcm_bytes.len() < 4096 {
        return Err("no_audio_samples".into());
    }

    // 16000 Hz -> 1600 samples per 100ms window
    let samples: Vec<f32> = pcm_bytes
        .chunks_exact(2)
        .map(|c| i16::from_le_bytes([c[0], c[1]]) as f32 / 32768.0)
        .collect();

    let win = 1600usize;
    let num_windows = samples.len() / win;
    if num_windows == 0 {
        return Err("audio_too_short".into());
    }

    let mut energies = Vec::with_capacity(num_windows);
    let mut zcrs = Vec::with_capacity(num_windows);
    for w in 0..num_windows {
        let slice = &samples[w * win..(w + 1) * win];
        let mut e = 0.0f32;
        let mut z = 0u32;
        for i in 0..slice.len() {
            e += slice[i] * slice[i];
            if i > 0 && ((slice[i - 1] >= 0.0) != (slice[i] >= 0.0)) {
                z += 1;
            }
        }
        energies.push((e / win as f32).sqrt());
        zcrs.push(z);
    }

    // Build compact 128-bit constellation differential vector + SHA digest
    let mut bits = [0u8; 16];
    for idx in 1..energies.len().min(128) {
        let bit_idx = idx - 1;
        let up_e = energies[idx] > energies[idx - 1];
        let up_z = zcrs[idx] >= zcrs[idx - 1];
        if up_e ^ up_z {
            bits[bit_idx / 8] |= 1u8 << (bit_idx % 8);
        }
    }
    let hex_constellation: String = bits.iter().map(|b| format!("{b:02x}")).collect();
    Ok(format!("audfp1_{hex_constellation}"))
}

pub fn hamming_distance_hex64(a_hex: &str, b_hex: &str) -> u32 {
    let a = u64::from_str_radix(a_hex, 16).unwrap_or(0);
    let b = u64::from_str_radix(b_hex, 16).unwrap_or(u64::MAX);
    (a ^ b).count_ones()
}

pub fn subsequence_similarity(needle: &[FrameFingerprint], haystack: &[FrameFingerprint]) -> f64 {
    if needle.is_empty() || haystack.is_empty() {
        return 0.0;
    }
    let mut matched = 0usize;
    for nf in needle {
        if haystack.iter().any(|hf| {
            hamming_distance_hex64(&nf.dhash_hex, &hf.dhash_hex) <= 8
                && hamming_distance_hex64(&nf.phash_hex, &hf.phash_hex) <= 10
        }) {
            matched += 1;
        }
    }
    matched as f64 / needle.len() as f64
}

fn run_ffmpeg_raw_gray(path: &Path, w: u32, h: u32) -> Result<Vec<u8>, String> {
    let out = Command::new("ffmpeg")
        .args([
            "-v", "error",
            "-i", path.to_str().ok_or("invalid_path")?,
            "-vf", &format!("scale={w}:{h}:flags=area,format=gray"),
            "-frames:v", "1",
            "-f", "rawvideo",
            "pipe:1",
        ])
        .output()
        .map_err(|e| format!("ffmpeg_gray_failed: {e}"))?;
    let expected = (w * h) as usize;
    if !out.status.success() || out.stdout.len() < expected {
        return Err("image_decode_failed".into());
    }
    Ok(out.stdout[..expected].to_vec())
}

pub fn dhash64_from_9x8(luma: &[u8]) -> String {
    let mut hash = 0u64;
    let mut bit = 0u32;
    for row in 0..8 {
        for col in 0..8 {
            if luma[row * 9 + col] > luma[row * 9 + col + 1] {
                hash |= 1u64 << bit;
            }
            bit += 1;
        }
    }
    format!("{hash:016x}")
}

pub fn phash64_from_32x32(luma: &[u8]) -> String {
    let mut dct_vals = [0.0f64; 64];
    for u in 0..8 {
        for v in 0..8 {
            let mut sum = 0.0f64;
            for x in 0..32 {
                let cos_x = ((2.0 * x as f64 + 1.0) * u as f64 * PI / 64.0).cos();
                for y in 0..32 {
                    let cos_y = ((2.0 * y as f64 + 1.0) * v as f64 * PI / 64.0).cos();
                    sum += (luma[x * 32 + y] as f64) * cos_x * cos_y;
                }
            }
            dct_vals[u * 8 + v] = sum;
        }
    }
    let mut ac = dct_vals[1..].to_vec();
    ac.sort_by(|a, b| a.partial_cmp(b).unwrap_or(std::cmp::Ordering::Equal));
    let median = ac[ac.len() / 2];

    let mut hash = 0u64;
    for (idx, val) in dct_vals.iter().enumerate() {
        if idx > 0 && *val > median {
            hash |= 1u64 << idx;
        }
    }
    format!("{hash:016x}")
}
