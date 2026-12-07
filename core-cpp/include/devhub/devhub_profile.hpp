#pragma once

#include <cstdint>
#include <string>
#include <vector>

namespace devhub::profile {

constexpr size_t kMaxPhotoBytes = 10ULL * 1024ULL * 1024ULL; // 10 MB per photo
constexpr size_t kMaxBackgroundPhotos = 5;

enum class ImageContainerFormat {
    Unknown = 0,
    Jpeg,
    Png,
    Webp
};

struct SanitizedProfileInput {
    std::string display_name;
    std::string username;
    std::string country_iso;
    std::string gender;
    std::string date_of_birth;
    std::string bio;
    bool valid = false;
    std::string rejection_reason;
};

/// Generates default display name: prefix before '@' from Google email, or "devuser" for phone login.
std::string default_display_name(const std::string& auth_provider, const std::string& google_email);

/// Generates a unique-style random handle such as "dev13939313" from a cryptographically random 32-bit integer.
std::string generate_random_username(uint32_t random_seed);

/// Strips control chars, HTML/script tags, collapses unsafe whitespace, and enforces max length.
std::string sanitize_text_field(const std::string& raw, size_t max_chars, bool allow_newlines);

/// Validates and normalizes username (lowercase a-z, 0-9, '_', 4..24 chars).
std::string sanitize_username(const std::string& raw);

/// Validates YYYY-MM-DD date of birth and ensures age >= 13 and reasonable year bounds.
bool validate_date_of_birth(const std::string& dob, int current_year);

/// Validates full profile fields together and returns sanitized output.
SanitizedProfileInput validate_and_sanitize_profile(
    const std::string& display_name,
    const std::string& username,
    const std::string& country_iso,
    const std::string& gender,
    const std::string& date_of_birth,
    const std::string& bio,
    int current_year
);

/// Inspects raw image header magic bytes + file extension + <= 10MB cap to reject malicious uploads.
ImageContainerFormat inspect_image_header(
    const std::string& filename_ext,
    const std::vector<uint8_t>& header_bytes,
    uint64_t total_byte_size
);

} // namespace devhub::profile
