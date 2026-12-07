use serde::{Deserialize, Serialize};
use sha2::{Digest, Sha256};
use std::fs;
use std::io::Read;
use std::path::Path;
use std::process::Command;

pub const MAX_IMAGE_BYTES: u64 = 10 * 1024 * 1024;
pub const MAX_VIDEO_BYTES: u64 = 200 * 1024 * 1024;
pub const MAX_SUBTITLE_BYTES: u64 = 2 * 1024 * 1024;

#[derive(Debug, Clone, Serialize, Deserialize, PartialEq, Eq)]
#[serde(rename_all = "snake_case")]
pub enum MediaKind {
    Image,
    Video,
    Audio,
    Subtitle,
}

#[derive(Debug, Clone, Serialize, Deserialize)]
pub struct InspectionResult {
    pub kind: MediaKind,
    pub detected_mime: String,
    pub original_ext: String,
    pub container_format: String,
    pub sha256_hex: String,
    pub byte_size: u64,
    pub width: u32,
    pub height: u32,
    pub duration_ms: u64,
    pub fps: f64,
    pub bitrate_bps: u64,
    pub video_codec: Option<String>,
    pub audio_codec: Option<String>,
    pub audio_sample_rate: u32,
    pub audio_channels: u8,
    pub embedded_subtitle_indices: Vec<u32>,
}

#[derive(Debug, Deserialize)]
struct FfprobeOutput {
    format: Option<FfprobeFormat>,
    streams: Option<Vec<FfprobeStream>>,
}

#[derive(Debug, Deserialize)]
struct FfprobeFormat {
    format_name: Option<String>,
    duration: Option<String>,
    bit_rate: Option<String>,
}

#[derive(Debug, Deserialize)]
struct FfprobeStream {
    index: Option<u32>,
    codec_type: Option<String>,
    codec_name: Option<String>,
    width: Option<u32>,
    height: Option<u32>,
    r_frame_rate: Option<String>,
    sample_rate: Option<String>,
    channels: Option<u8>,
}

pub fn sha256_file(path: &Path) -> Result<(String, u64), String> {
    let mut file = fs::File::open(path).map_err(|e| format!("open_failed: {e}"))?;
    let meta = file.metadata().map_err(|e| format!("stat_failed: {e}"))?;
    let mut hasher = Sha256::new();
    let mut buf = [0u8; 65536];
    loop {
        let n = file.read(&mut buf).map_err(|e| format!("read_failed: {e}"))?;
        if n == 0 {
            break;
        }
        hasher.update(&buf[..n]);
    }
    let hex = hasher
        .finalize()
        .iter()
        .map(|b| format!("{b:02x}"))
        .collect::<String>();
    Ok((hex, meta.len()))
}

pub fn detect_magic_mime(header: &[u8], claimed_ext: &str) -> Result<(MediaKind, String, String), String> {
    let ext = claimed_ext.trim().trim_start_matches('.').to_ascii_lowercase();
    if header.len() >= 3 && header[0] == 0xFF && header[1] == 0xD8 && header[2] == 0xFF {
        if !matches!(ext.as_str(), "" | "jpg" | "jpeg") {
            return Err("extension_magic_mismatch".into());
        }
        return Ok((MediaKind::Image, "image/jpeg".into(), ".jpg".into()));
    }
    if header.len() >= 8 && header[..8] == [0x89, 0x50, 0x4E, 0x47, 0x0D, 0x0A, 0x1A, 0x0A] {
        if !matches!(ext.as_str(), "" | "png") {
            return Err("extension_magic_mismatch".into());
        }
        return Ok((MediaKind::Image, "image/png".into(), ".png".into()));
    }
    if header.len() >= 12 && &header[0..4] == b"RIFF" && &header[8..12] == b"WEBP" {
        if !matches!(ext.as_str(), "" | "webp") {
            return Err("extension_magic_mismatch".into());
        }
        return Ok((MediaKind::Image, "image/webp".into(), ".webp".into()));
    }
    if header.len() >= 12 && &header[4..8] == b"ftyp" {
        if matches!(ext.as_str(), "m4a" | "aac") {
            return Ok((MediaKind::Audio, "audio/mp4".into(), ".m4a".into()));
        }
        return Ok((MediaKind::Video, "video/mp4".into(), ".mp4".into()));
    }
    if header.len() >= 4 && header[..4] == [0x1A, 0x45, 0xDF, 0xA3] {
        let mime = if ext == "webm" { "video/webm" } else { "video/x-matroska" };
        let canonical = if ext == "webm" { ".webm" } else { ".mkv" };
        return Ok((MediaKind::Video, mime.into(), canonical.into()));
    }
    if header.len() >= 12 && &header[0..4] == b"RIFF" && &header[8..12] == b"AVI " {
        return Ok((MediaKind::Video, "video/x-msvideo".into(), ".avi".into()));
    }
    if header.len() >= 3 && (&header[0..3] == b"ID3" || (header[0] == 0xFF && (header[1] & 0xE0) == 0xE0)) {
        return Ok((MediaKind::Audio, "audio/mpeg".into(), ".mp3".into()));
    }
    if header.len() >= 12 && &header[0..4] == b"RIFF" && &header[8..12] == b"WAVE" {
        return Ok((MediaKind::Audio, "audio/wav".into(), ".wav".into()));
    }
    if header.len() >= 4 && &header[0..4] == b"fLaC" {
        return Ok((MediaKind::Audio, "audio/flac".into(), ".flac".into()));
    }
    if header.len() >= 4 && &header[0..4] == b"OggS" {
        return Ok((MediaKind::Audio, "audio/ogg".into(), ".ogg".into()));
    }
    if let Ok(txt) = std::str::from_utf8(header) {
        let trimmed = txt.trim_start_matches('\u{feff}').trim_start();
        if trimmed.starts_with("WEBVTT") {
            return Ok((MediaKind::Subtitle, "text/vtt".into(), ".vtt".into()));
        }
        if matches!(ext.as_str(), "srt") && trimmed.starts_with('1') && trimmed.contains("-->") {
            return Ok((MediaKind::Subtitle, "application/x-subrip".into(), ".srt".into()));
        }
    }
    Err("malicious_or_unsupported_media".into())
}

pub fn inspect_media(path: &Path, claimed_ext: &str) -> Result<InspectionResult, String> {
    let mut header = [0u8; 512];
    let n = {
        let mut f = fs::File::open(path).map_err(|e| format!("open_failed: {e}"))?;
        f.read(&mut header).map_err(|e| format!("read_failed: {e}"))?
    };
    let (kind, mime, canonical_ext) = detect_magic_mime(&header[..n], claimed_ext)?;
    let (sha256_hex, byte_size) = sha256_file(path)?;
    if byte_size == 0 {
        return Err("empty_file".into());
    }
    match kind {
        MediaKind::Image if byte_size > MAX_IMAGE_BYTES => return Err("image_too_large".into()),
        MediaKind::Video if byte_size > MAX_VIDEO_BYTES => return Err("video_too_large".into()),
        MediaKind::Subtitle if byte_size > MAX_SUBTITLE_BYTES => return Err("subtitle_too_large".into()),
        _ => {}
    }

    if kind == MediaKind::Subtitle {
        return Ok(InspectionResult {
            kind,
            detected_mime: mime,
            original_ext: canonical_ext,
            container_format: "subtitle_text".into(),
            sha256_hex,
            byte_size,
            width: 0,
            height: 0,
            duration_ms: 0,
            fps: 0.0,
            bitrate_bps: 0,
            video_codec: None,
            audio_codec: None,
            audio_sample_rate: 0,
            audio_channels: 0,
            embedded_subtitle_indices: Vec::new(),
        });
    }

    let output = Command::new("ffprobe")
        .args([
            "-v", "error",
            "-print_format", "json",
            "-show_format",
            "-show_streams",
            path.to_str().ok_or("invalid_path")?,
        ])
        .output()
        .map_err(|e| format!("ffprobe_exec_failed: {e}"))?;

    if !output.status.success() {
        return Err("corrupted_media_container".into());
    }

    let parsed: FfprobeOutput =
        serde_json::from_slice(&output.stdout).map_err(|e| format!("ffprobe_parse_failed: {e}"))?;
    let fmt = parsed.format.unwrap_or(FfprobeFormat {
        format_name: None,
        duration: None,
        bit_rate: None,
    });
    let streams = parsed.streams.unwrap_or_default();

    let mut width = 0u32;
    let mut height = 0u32;
    let mut fps = 0.0f64;
    let mut video_codec = None;
    let mut audio_codec = None;
    let mut sample_rate = 0u32;
    let mut channels = 0u8;
    let mut sub_indices = Vec::new();

    for s in streams {
        match s.codec_type.as_deref() {
            Some("video") if video_codec.is_none() => {
                width = s.width.unwrap_or(0);
                height = s.height.unwrap_or(0);
                video_codec = s.codec_name;
                if let Some(rate_str) = s.r_frame_rate {
                    fps = parse_fraction(&rate_str);
                }
            }
            Some("audio") if audio_codec.is_none() => {
                audio_codec = s.codec_name;
                sample_rate = s.sample_rate.and_then(|v| v.parse().ok()).unwrap_or(0);
                channels = s.channels.unwrap_or(0);
            }
            Some("subtitle") => {
                if let Some(idx) = s.index {
                    sub_indices.push(idx);
                }
            }
            _ => {}
        }
    }

    let duration_sec: f64 = fmt.duration.and_then(|d| d.parse().ok()).unwrap_or(0.0);
    let duration_ms = (duration_sec * 1000.0).round() as u64;
    let bitrate_bps: u64 = fmt.bit_rate.and_then(|b| b.parse().ok()).unwrap_or(0);

    if (kind == MediaKind::Image || kind == MediaKind::Video) && (width == 0 || height == 0) {
        return Err("missing_visual_dimensions".into());
    }

    Ok(InspectionResult {
        kind,
        detected_mime: mime,
        original_ext: canonical_ext,
        container_format: fmt.format_name.unwrap_or_else(|| "unknown".into()),
        sha256_hex,
        byte_size,
        width,
        height,
        duration_ms,
        fps,
        bitrate_bps,
        video_codec,
        audio_codec,
        audio_sample_rate: sample_rate,
        audio_channels: channels,
        embedded_subtitle_indices: sub_indices,
    })
}

fn parse_fraction(s: &str) -> f64 {
    if let Some((num, den)) = s.split_once('/') {
        let n: f64 = num.parse().unwrap_or(0.0);
        let d: f64 = den.parse().unwrap_or(1.0);
        if d > 0.0 {
            return (n / d * 100.0).round() / 100.0;
        }
    }
    s.parse().unwrap_or(0.0)
}
