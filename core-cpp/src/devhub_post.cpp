#include "devhub/devhub_post.hpp"
#include "devhub/devhub_profile.hpp"

#include <algorithm>
#include <array>
#include <cctype>
#include <iomanip>
#include <sstream>

namespace devhub {

namespace {
std::string to_lower_trim(const std::string& s) {
    std::string out;
    for (unsigned char ch : s) {
        if (!std::isspace(ch)) {
            out.push_back(static_cast<char>(std::tolower(ch)));
        }
    }
    return out;
}
}  // namespace

std::string sanitize_post_text(const std::string& raw, std::size_t max_chars) {
    return sanitize_text_field(raw, max_chars, true);
}

std::string sanitize_photo_caption(const std::string& raw) {
    return sanitize_text_field(raw, MAX_PHOTO_CAPTION_CHARS, false);
}

std::string sanitize_post_audience(const std::string& raw) {
    const std::string clean = to_lower_trim(raw);
    if (clean == "public" || clean == "friends" || clean == "subscribers" || clean == "nobody") {
        return clean;
    }
    return "public";
}

std::string sanitize_background_id(const std::string& raw) {
    const std::string clean = to_lower_trim(raw);
    if (clean.empty()) return "";
    static const std::array<const char*, 15> allowed = {
        "bg_sunset", "bg_aurora", "bg_ocean", "bg_circuit", "bg_forest",
        "grad_crimson", "grad_violet", "grad_cobalt", "grad_ember", "grad_slate",
        "solid_crimson", "solid_obsidian", "solid_royal", "solid_teal", "solid_charcoal"
    };
    for (const char* id : allowed) {
        if (clean == id) return clean;
    }
    return "";
}

std::string sanitize_font_id(const std::string& raw) {
    const std::string clean = to_lower_trim(raw);
    static const std::array<const char*, 6> allowed = {
        "jakarta", "inter", "serif", "mono", "cursive", "display"
    };
    for (const char* id : allowed) {
        if (clean == id) return clean;
    }
    return "jakarta";
}

int sanitize_font_size_sp(int raw_sp) {
    return std::clamp(raw_sp, 14, 28);
}

bool should_auto_remove_background(std::size_t text_length, const std::string& active_background_id) {
    return !active_background_id.empty() && text_length > MAX_BG_POST_CHARS;
}

bool validate_video_magic(const std::uint8_t* header, std::size_t len, std::uint64_t byte_size) {
    if (!header || byte_size == 0 || byte_size > MAX_POST_VIDEO_BYTES) {
        return false;
    }
    // ISO Base Media File Format (MP4, MOV, M4V, 3GP): "ftyp" at byte offset 4
    const bool is_iso_bmff = len >= 12 &&
        header[4] == 'f' && header[5] == 't' && header[6] == 'y' && header[7] == 'p';
    // WebM / Matroska EBML header: 1A 45 DF A3
    const bool is_ebml = len >= 4 &&
        header[0] == 0x1A && header[1] == 0x45 && header[2] == 0xDF && header[3] == 0xA3;
    // AVI: RIFF .... AVI
    const bool is_avi = len >= 12 &&
        header[0] == 'R' && header[1] == 'I' && header[2] == 'F' && header[3] == 'F' &&
        header[8] == 'A' && header[9] == 'V' && header[10] == 'I' && header[11] == ' ';
    return is_iso_bmff || is_ebml || is_avi;
}

std::uint64_t compute_dhash64_luma(const std::uint8_t* luma_9x8) {
    if (!luma_9x8) return 0ULL;
    std::uint64_t hash = 0ULL;
    std::size_t bit = 0;
    for (std::size_t row = 0; row < 8; ++row) {
        for (std::size_t col = 0; col < 8; ++col) {
            const std::uint8_t left = luma_9x8[row * 9 + col];
            const std::uint8_t right = luma_9x8[row * 9 + col + 1];
            if (left > right) {
                hash |= (1ULL << bit);
            }
            ++bit;
        }
    }
    return hash;
}

std::uint32_t hamming_distance64(std::uint64_t a, std::uint64_t b) {
    std::uint64_t x = a ^ b;
    std::uint32_t count = 0;
    while (x != 0ULL) {
        x &= (x - 1ULL);
        ++count;
    }
    return count;
}

}  // namespace devhub
