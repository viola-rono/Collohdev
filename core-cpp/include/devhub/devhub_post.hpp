#pragma once

#include <cstddef>
#include <cstdint>
#include <string>

namespace devhub {

inline constexpr std::size_t MAX_BG_POST_CHARS = 130;
inline constexpr std::size_t MAX_POST_CHARS = 2000;
inline constexpr std::size_t MAX_POST_PHOTOS = 20;
inline constexpr std::size_t MAX_PHOTO_CAPTION_CHARS = 240;
inline constexpr std::uint64_t MAX_POST_VIDEO_BYTES = 200ULL * 1024ULL * 1024ULL;

std::string sanitize_post_text(const std::string& raw, std::size_t max_chars = MAX_POST_CHARS);
std::string sanitize_photo_caption(const std::string& raw);
std::string sanitize_post_audience(const std::string& raw);
std::string sanitize_background_id(const std::string& raw);
std::string sanitize_font_id(const std::string& raw);
int sanitize_font_size_sp(int raw_sp);
bool should_auto_remove_background(std::size_t text_length, const std::string& active_background_id);
bool validate_video_magic(const std::uint8_t* header, std::size_t len, std::uint64_t byte_size);
std::uint64_t compute_dhash64_luma(const std::uint8_t* luma_9x8);
std::uint32_t hamming_distance64(std::uint64_t a, std::uint64_t b);

}  // namespace devhub
