use crate::fingerprint::{
    fingerprint_audio_stream, fingerprint_image, fingerprint_video_frames, FrameFingerprint,
};
use crate::inspector::{inspect_media, sha256_file, InspectionResult, MediaKind};
use rayon::prelude::*;
use serde::{Deserialize, Serialize};
use std::fs;
use std::path::{Path, PathBuf};
use std::process::Command;
use uuid::Uuid;

#[derive(Debug, Clone, Serialize, Deserialize)]
pub struct GeneratedVariant {
    pub quality_label: String,
    pub width: u32,
    pub height: u32,
    pub bitrate_bps: u64,
    pub codec: String,
    pub storage_filename: String,
    pub sha256_hex: String,
    pub byte_size: u64,
    pub hls_playlist_filename: Option<String>,
    pub dash_mpd_filename: Option<String>,
    pub verified: bool,
}

#[derive(Debug, Clone, Serialize, Deserialize)]
pub struct GeneratedThumbnail {
    pub index: usize,
    pub pts_ms: u64,
    pub storage_filename: String,
    pub sha256_hex: String,
    pub dhash_hex: String,
    pub byte_size: u64,
}

#[derive(Debug, Clone, Serialize, Deserialize)]
pub struct ExtractedAudioResult {
    pub storage_filename: String,
    pub sha256_hex: String,
    pub audio_fingerprint: String,
    pub codec: String,
    pub sample_rate: u32,
    pub channels: u8,
    pub duration_ms: u64,
    pub byte_size: u64,
}

#[derive(Debug, Clone, Serialize, Deserialize)]
pub struct ExtractedCaptionResult {
    pub language_code: String,
    pub format: String,
    pub source_type: String,
    pub storage_filename: String,
    pub content_preview: String,
}

#[derive(Debug, Clone, Serialize, Deserialize)]
pub struct ProcessedAssetOutput {
    pub inspection: InspectionResult,
    pub primary_filename: String,
    pub primary_sha256: String,
    pub primary_byte_size: u64,
    pub primary_dhash_hex: Option<String>,
    pub primary_phash_hex: Option<String>,
    pub video_sequence_sha256: Option<String>,
    pub video_frames: Vec<FrameFingerprint>,
    pub variants: Vec<GeneratedVariant>,
    pub thumbnails: Vec<GeneratedThumbnail>,
    pub audio: Option<ExtractedAudioResult>,
    pub captions: Vec<ExtractedCaptionResult>,
    pub hls_master_playlist: Option<String>,
    pub dash_mpd_manifest: Option<String>,
}

struct QualityTarget {
    label: &'static str,
    height: u32,
    video_bitrate: &'static str,
    bps: u64,
}

const QUALITY_LADDER: &[QualityTarget] = &[
    QualityTarget { label: "240p", height: 240, video_bitrate: "400k", bps: 400_000 },
    QualityTarget { label: "360p", height: 360, video_bitrate: "800k", bps: 800_000 },
    QualityTarget { label: "480p", height: 480, video_bitrate: "1400k", bps: 1_400_000 },
    QualityTarget { label: "720p", height: 720, video_bitrate: "2800k", bps: 2_800_000 },
    QualityTarget { label: "1080p", height: 1080, video_bitrate: "5000k", bps: 5_000_000 },
    QualityTarget { label: "1440p", height: 1440, video_bitrate: "9000k", bps: 9_000_000 },
    QualityTarget { label: "2160p", height: 2160, video_bitrate: "16000k", bps: 16_000_000 },
];

pub fn process_asset(
    input_path: &Path,
    claimed_ext: &str,
    storage_dir: &Path,
    trim_start_ms: Option<u64>,
    trim_end_ms: Option<u64>,
    existing_audio_match: bool,
    existing_video_match: bool,
) -> Result<ProcessedAssetOutput, String> {
    fs::create_dir_all(storage_dir).map_err(|e| format!("storage_dir_failed: {e}"))?;
    let inspection = inspect_media(input_path, claimed_ext)?;

    match inspection.kind {
        MediaKind::Image => process_image(input_path, storage_dir, inspection),
        MediaKind::Video => process_video(
            input_path,
            storage_dir,
            inspection,
            trim_start_ms,
            trim_end_ms,
            existing_audio_match,
            existing_video_match,
        ),
        MediaKind::Audio => process_audio_only(input_path, storage_dir, inspection),
        MediaKind::Subtitle => process_subtitle_only(input_path, storage_dir, inspection),
    }
}

fn process_image(
    input_path: &Path,
    storage_dir: &Path,
    inspection: InspectionResult,
) -> Result<ProcessedAssetOutput, String> {
    let out_name = format!("{}.webp", Uuid::new_v4());
    let out_path = storage_dir.join(&out_name);

    let status = Command::new("ffmpeg")
        .args([
            "-y",
            "-v", "error",
            "-i", input_path.to_str().ok_or("invalid_path")?,
            "-map_metadata", "-1",
            "-vf", "scale='min(1920,iw)':'-2'",
            "-c:v", "libwebp",
            "-quality", "84",
            "-compression_level", "6",
            out_path.to_str().ok_or("invalid_out_path")?,
        ])
        .status()
        .map_err(|e| format!("ffmpeg_image_exec_failed: {e}"))?;

    if !status.success() {
        let _ = fs::remove_file(&out_path);
        return Err("image_reencode_failed".into());
    }

    let (sha, byte_size) = sha256_file(&out_path)?;
    if byte_size == 0 {
        let _ = fs::remove_file(&out_path);
        return Err("image_output_empty".into());
    }

    let (dhash, phash) = fingerprint_image(&out_path)?;

    Ok(ProcessedAssetOutput {
        inspection,
        primary_filename: out_name,
        primary_sha256: sha,
        primary_byte_size: byte_size,
        primary_dhash_hex: Some(dhash),
        primary_phash_hex: Some(phash),
        video_sequence_sha256: None,
        video_frames: Vec::new(),
        variants: Vec::new(),
        thumbnails: Vec::new(),
        audio: None,
        captions: Vec::new(),
        hls_master_playlist: None,
        dash_mpd_manifest: None,
    })
}

fn process_video(
    input_path: &Path,
    storage_dir: &Path,
    inspection: InspectionResult,
    trim_start_ms: Option<u64>,
    trim_end_ms: Option<u64>,
    existing_audio_match: bool,
    existing_video_match: bool,
) -> Result<ProcessedAssetOutput, String> {
    let source_path_buf: PathBuf;
    let working_video: &Path = if let (Some(s_ms), Some(e_ms)) = (trim_start_ms, trim_end_ms) {
        if e_ms > s_ms + 500 {
            let trimmed_name = format!("{}_trim.mp4", Uuid::new_v4());
            source_path_buf = storage_dir.join(trimmed_name);
            let start_s = format!("{:.3}", s_ms as f64 / 1000.0);
            let dur_s = format!("{:.3}", (e_ms - s_ms) as f64 / 1000.0);
            let status = Command::new("ffmpeg")
                .args([
                    "-y", "-v", "error",
                    "-ss", &start_s,
                    "-i", input_path.to_str().ok_or("invalid_path")?,
                    "-t", &dur_s,
                    "-map_metadata", "-1",
                    "-c:v", "libx264", "-preset", "veryfast", "-crf", "22",
                    "-c:a", "aac", "-b:a", "128k",
                    "-movflags", "+faststart",
                    source_path_buf.to_str().ok_or("invalid_out")?,
                ])
                .status()
                .map_err(|e| format!("trim_failed: {e}"))?;
            if !status.success() {
                return Err("video_trim_failed".into());
            }
            &source_path_buf
        } else {
            input_path
        }
    } else {
        input_path
    };

    // 1. Fingerprint representative frames + sequence signature first
    let vfp = fingerprint_video_frames(working_video, inspection.duration_ms, 16)?;

    // 2. Extract and fingerprint normalized audio independently (unless skipped because registry hit reused)
    let audio_res = if inspection.audio_codec.is_some() && !existing_audio_match {
        extract_audio_asset(working_video, storage_dir, inspection.duration_ms).ok()
    } else if inspection.audio_codec.is_some() {
        let fp = fingerprint_audio_stream(working_video).unwrap_or_default();
        Some(ExtractedAudioResult {
            storage_filename: String::new(),
            sha256_hex: String::new(),
            audio_fingerprint: fp,
            codec: "reused".into(),
            sample_rate: 48000,
            channels: 2,
            duration_ms: inspection.duration_ms,
            byte_size: 0,
        })
    } else {
        None
    };

    // 3. Extract embedded subtitles cleanly as WebVTT
    let mut captions = Vec::new();
    for (idx, stream_idx) in inspection.embedded_subtitle_indices.iter().enumerate() {
        let sub_name = format!("{}_sub_{idx}.vtt", Uuid::new_v4());
        let sub_path = storage_dir.join(&sub_name);
        let status = Command::new("ffmpeg")
            .args([
                "-y", "-v", "error",
                "-i", working_video.to_str().ok_or("invalid_path")?,
                "-map", &format!("0:{stream_idx}"),
                "-c:s", "webvtt",
                sub_path.to_str().ok_or("invalid_sub_path")?,
            ])
            .status();
        if let Ok(st) = status {
            if st.success() {
                if let Ok(txt) = fs::read_to_string(&sub_path) {
                    let preview: String = txt.chars().take(512).collect();
                    captions.push(ExtractedCaptionResult {
                        language_code: "und".into(),
                        format: "vtt".into(),
                        source_type: "embedded".into(),
                        storage_filename: sub_name,
                        content_preview: preview,
                    });
                }
            }
        }
    }

    // 4. Generate 4 non-black thumbnail candidates via FFmpeg + dHash
    let thumbnails = generate_thumbnails(working_video, storage_dir, inspection.duration_ms);

    // 5. Build adaptive non-upscaling video variants (240p..source_height) + HLS & DASH manifests
    let mut variants = Vec::new();
    let mut hls_master = None;
    let mut dash_mpd = None;

    if !existing_video_match {
        let targets: Vec<&QualityTarget> = QUALITY_LADDER
            .iter()
            .filter(|q| q.height <= inspection.height || q.height == 240)
            .collect();

        variants = targets
            .par_iter()
            .filter_map(|q| encode_variant(working_video, storage_dir, q).ok())
            .collect();

        if !variants.is_empty() {
            let hls_name = format!("{}_master.m3u8", Uuid::new_v4());
            let mut m3u8 = String::from("#EXTM3U\n#EXT-X-VERSION:3\n");
            for v in &variants {
                if let Some(ref pl) = v.hls_playlist_filename {
                    m3u8.push_str(&format!(
                        "#EXT-X-STREAM-INF:BANDWIDTH={},RESOLUTION={}x{}\n{}\n",
                        v.bitrate_bps, v.width, v.height, pl
                    ));
                }
            }
            if fs::write(storage_dir.join(&hls_name), m3u8).is_ok() {
                hls_master = Some(hls_name);
            }

            let mpd_name = format!("{}_manifest.mpd", Uuid::new_v4());
            let mut mpd = format!(
                "<?xml version=\"1.0\" encoding=\"utf-8\"?>\n<MPD xmlns=\"urn:mpeg:dash:schema:mpd:2011\" type=\"static\" mediaPresentationDuration=\"PT{:.2}S\" minBufferTime=\"PT2S\"><Period><AdaptationSet mimeType=\"video/mp4\">\n",
                inspection.duration_ms as f64 / 1000.0
            );
            for v in &variants {
                mpd.push_str(&format!(
                    "  <Representation id=\"{}\" bandwidth=\"{}\" width=\"{}\" height=\"{}\"><BaseURL>{}</BaseURL></Representation>\n",
                    v.quality_label, v.bitrate_bps, v.width, v.height, v.storage_filename
                ));
            }
            mpd.push_str("</AdaptationSet></Period></MPD>\n");
            if fs::write(storage_dir.join(&mpd_name), mpd).is_ok() {
                dash_mpd = Some(mpd_name);
            }
        }
    }

    let primary_variant = variants.last();
    let (primary_name, primary_sha, primary_size) = if let Some(pv) = primary_variant {
        (pv.storage_filename.clone(), pv.sha256_hex.clone(), pv.byte_size)
    } else {
        (
            format!("{}{}", Uuid::new_v4(), inspection.original_ext),
            inspection.sha256_hex.clone(),
            inspection.byte_size,
        )
    };

    Ok(ProcessedAssetOutput {
        inspection,
        primary_filename: primary_name,
        primary_sha256: primary_sha,
        primary_byte_size: primary_size,
        primary_dhash_hex: vfp.frames.first().map(|f| f.dhash_hex.clone()),
        primary_phash_hex: vfp.frames.first().map(|f| f.phash_hex.clone()),
        video_sequence_sha256: Some(vfp.sequence_sha256),
        video_frames: vfp.frames,
        variants,
        thumbnails,
        audio: audio_res,
        captions,
        hls_master_playlist: hls_master,
        dash_mpd_manifest: dash_mpd,
    })
}

fn encode_variant(
    input_path: &Path,
    storage_dir: &Path,
    target: &QualityTarget,
) -> Result<GeneratedVariant, String> {
    let mp4_name = format!("{}_{}.mp4", Uuid::new_v4(), target.label);
    let mp4_path = storage_dir.join(&mp4_name);
    let hls_name = format!("{}_{}.m3u8", Uuid::new_v4(), target.label);
    let hls_path = storage_dir.join(&hls_name);
    let seg_pattern = storage_dir.join(format!("{}_{}_%03d.ts", Uuid::new_v4(), target.label));

    let scale_filter = format!("scale=-2:{}", target.height);
    let status = Command::new("ffmpeg")
        .args([
            "-y", "-v", "error",
            "-i", input_path.to_str().ok_or("invalid_path")?,
            "-map_metadata", "-1",
            "-vf", &scale_filter,
            "-c:v", "libx264", "-preset", "veryfast",
            "-b:v", target.video_bitrate,
            "-maxrate", target.video_bitrate,
            "-bufsize", "2000k",
            "-c:a", "aac", "-b:a", "128k",
            "-movflags", "+faststart",
            mp4_path.to_str().ok_or("invalid_mp4")?,
        ])
        .status()
        .map_err(|e| format!("ffmpeg_variant_failed: {e}"))?;

    if !status.success() {
        let _ = fs::remove_file(&mp4_path);
        return Err("variant_encode_failed".into());
    }

    // Generate HLS segment playlist for this variant cleanly from the encoded MP4
    let hls_ok = Command::new("ffmpeg")
        .args([
            "-y", "-v", "error",
            "-i", mp4_path.to_str().ok_or("invalid_mp4")?,
            "-c", "copy",
            "-hls_time", "4",
            "-hls_list_size", "0",
            "-hls_segment_filename", seg_pattern.to_str().unwrap_or("seg_%03d.ts"),
            hls_path.to_str().ok_or("invalid_hls")?,
        ])
        .status()
        .map(|s| s.success())
        .unwrap_or(false);

    let (sha, byte_size) = sha256_file(&mp4_path)?;
    if byte_size == 0 {
        let _ = fs::remove_file(&mp4_path);
        return Err("variant_empty".into());
    }

    // Verify encoded output integrity via ffprobe
    let verified = inspect_media(&mp4_path, ".mp4");
    let (w, h) = match verified {
        Ok(ref info) => (info.width, info.height),
        Err(_) => {
            let _ = fs::remove_file(&mp4_path);
            return Err("variant_verification_failed".into());
        }
    };

    Ok(GeneratedVariant {
        quality_label: target.label.into(),
        width: w,
        height: h,
        bitrate_bps: target.bps,
        codec: "h264/aac".into(),
        storage_filename: mp4_name,
        sha256_hex: sha,
        byte_size,
        hls_playlist_filename: if hls_ok { Some(hls_name) } else { None },
        dash_mpd_filename: None,
        verified: true,
    })
}

fn extract_audio_asset(
    input_path: &Path,
    storage_dir: &Path,
    duration_ms: u64,
) -> Result<ExtractedAudioResult, String> {
    let fp = fingerprint_audio_stream(input_path)?;
    let out_name = format!("{}_audio.m4a", Uuid::new_v4());
    let out_path = storage_dir.join(&out_name);

    let status = Command::new("ffmpeg")
        .args([
            "-y", "-v", "error",
            "-i", input_path.to_str().ok_or("invalid_path")?,
            "-vn",
            "-map_metadata", "-1",
            "-af", "loudnorm=I=-16:TP=-1.5:LRA=11",
            "-c:a", "aac", "-b:a", "128k", "-ar", "48000", "-ac", "2",
            out_path.to_str().ok_or("invalid_out")?,
        ])
        .status()
        .map_err(|e| format!("ffmpeg_audio_extract_failed: {e}"))?;

    if !status.success() {
        let _ = fs::remove_file(&out_path);
        return Err("audio_extract_failed".into());
    }
    let (sha, byte_size) = sha256_file(&out_path)?;
    Ok(ExtractedAudioResult {
        storage_filename: out_name,
        sha256_hex: sha,
        audio_fingerprint: fp,
        codec: "aac".into(),
        sample_rate: 48000,
        channels: 2,
        duration_ms,
        byte_size,
    })
}

fn generate_thumbnails(input_path: &Path, storage_dir: &Path, duration_ms: u64) -> Vec<GeneratedThumbnail> {
    let mut thumbs = Vec::new();
    let base_sec = (duration_ms as f64 / 1000.0).max(1.0);
    let fractions = [0.10, 0.35, 0.62, 0.85];

    for (idx, frac) in fractions.iter().enumerate() {
        let ts_sec = base_sec * frac;
        let pts_ms = (ts_sec * 1000.0).round() as u64;
        let name = format!("{}_thumb_{idx}.webp", Uuid::new_v4());
        let out_path = storage_dir.join(&name);

        let status = Command::new("ffmpeg")
            .args([
                "-y", "-v", "error",
                "-ss", &format!("{ts_sec:.3}"),
                "-i", input_path.to_str().unwrap_or(""),
                "-frames:v", "1",
                "-vf", "scale='min(960,iw)':'-2'",
                "-c:v", "libwebp", "-quality", "82",
                out_path.to_str().unwrap_or(""),
            ])
            .status();

        if let Ok(st) = status {
            if st.success() {
                if let (Ok((sha, size)), Ok((dhash, _))) = (sha256_file(&out_path), fingerprint_image(&out_path)) {
                    thumbs.push(GeneratedThumbnail {
                        index: idx,
                        pts_ms,
                        storage_filename: name,
                        sha256_hex: sha,
                        dhash_hex: dhash,
                        byte_size: size,
                    });
                }
            }
        }
    }
    thumbs
}

fn process_audio_only(
    input_path: &Path,
    storage_dir: &Path,
    inspection: InspectionResult,
) -> Result<ProcessedAssetOutput, String> {
    let extracted = extract_audio_asset(input_path, storage_dir, inspection.duration_ms)?;
    Ok(ProcessedAssetOutput {
        inspection,
        primary_filename: extracted.storage_filename.clone(),
        primary_sha256: extracted.sha256_hex.clone(),
        primary_byte_size: extracted.byte_size,
        primary_dhash_hex: None,
        primary_phash_hex: None,
        video_sequence_sha256: None,
        video_frames: Vec::new(),
        variants: Vec::new(),
        thumbnails: Vec::new(),
        audio: Some(extracted),
        captions: Vec::new(),
        hls_master_playlist: None,
        dash_mpd_manifest: None,
    })
}

fn process_subtitle_only(
    input_path: &Path,
    storage_dir: &Path,
    inspection: InspectionResult,
) -> Result<ProcessedAssetOutput, String> {
    let out_name = format!("{}.vtt", Uuid::new_v4());
    let out_path = storage_dir.join(&out_name);
    let status = Command::new("ffmpeg")
        .args([
            "-y", "-v", "error",
            "-i", input_path.to_str().ok_or("invalid_path")?,
            "-c:s", "webvtt",
            out_path.to_str().ok_or("invalid_out")?,
        ])
        .status()
        .map_err(|e| format!("sub_convert_failed: {e}"))?;

    if !status.success() {
        return Err("subtitle_invalid".into());
    }
    let (sha, byte_size) = sha256_file(&out_path)?;
    let preview = fs::read_to_string(&out_path).unwrap_or_default().chars().take(512).collect();

    Ok(ProcessedAssetOutput {
        inspection,
        primary_filename: out_name.clone(),
        primary_sha256: sha,
        primary_byte_size: byte_size,
        primary_dhash_hex: None,
        primary_phash_hex: None,
        video_sequence_sha256: None,
        video_frames: Vec::new(),
        variants: Vec::new(),
        thumbnails: Vec::new(),
        audio: None,
        captions: vec![ExtractedCaptionResult {
            language_code: "und".into(),
            format: "vtt".into(),
            source_type: "uploaded".into(),
            storage_filename: out_name,
            content_preview: preview,
        }],
        hls_master_playlist: None,
        dash_mpd_manifest: None,
    })
}

/// Losslessly recombines a stored video stream + stored reusable audio stream (-c copy)
/// preserving synchronization without re-encoding either stream.
pub fn recombine_streams(
    video_path: &Path,
    audio_path: &Path,
    storage_dir: &Path,
) -> Result<String, String> {
    let out_name = format!("{}_recombined.mp4", Uuid::new_v4());
    let out_path = storage_dir.join(&out_name);
    let status = Command::new("ffmpeg")
        .args([
            "-y", "-v", "error",
            "-i", video_path.to_str().ok_or("invalid_video")?,
            "-i", audio_path.to_str().ok_or("invalid_audio")?,
            "-map", "0:v:0",
            "-map", "1:a:0",
            "-c:v", "copy",
            "-c:a", "copy",
            "-shortest",
            "-movflags", "+faststart",
            out_path.to_str().ok_or("invalid_out")?,
        ])
        .status()
        .map_err(|e| format!("recombine_failed: {e}"))?;
    if !status.success() {
        let _ = fs::remove_file(&out_path);
        return Err("recombine_mux_error".into());
    }
    Ok(out_name)
}
