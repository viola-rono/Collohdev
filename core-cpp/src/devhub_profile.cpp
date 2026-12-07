#include "devhub/devhub_profile.hpp"
#include "devhub/devhub_countries.hpp"

#include <algorithm>
#include <cctype>
#include <cstdio>

namespace devhub::profile {

namespace {

std::string to_lower(std::string s);

std::string strip_block(const std::string& input, const std::string& tag) {
    std::string lower = to_lower(input);
    std::string open_prefix = "<" + tag;
    std::string close_tag = "</" + tag + ">";
    std::string out;
    out.reserve(input.size());
    size_t pos = 0;
    while (pos < input.size()) {
        size_t start = lower.find(open_prefix, pos);
        if (start == std::string::npos) {
            out.append(input, pos, input.size() - pos);
            break;
        }
        out.append(input, pos, start - pos);
        size_t end = lower.find(close_tag, start);
        if (end == std::string::npos) {
            break;
        }
        pos = end + close_tag.size();
    }
    return out;
}

std::string strip_html_tags(const std::string& input) {
    std::string scrubbed = strip_block(strip_block(input, "script"), "style");
    std::string out;
    out.reserve(scrubbed.size());
    bool in_tag = false;
    for (char c : scrubbed) {
        if (c == '<') {
            in_tag = true;
            continue;
        }
        if (c == '>' && in_tag) {
            in_tag = false;
            continue;
        }
        if (!in_tag) {
            out.push_back(c);
        }
    }
    return out;
}

std::string trim(const std::string& s) {
    size_t start = 0;
    while (start < s.size() && std::isspace(static_cast<unsigned char>(s[start]))) ++start;
    size_t end = s.size();
    while (end > start && std::isspace(static_cast<unsigned char>(s[end - 1]))) --end;
    return s.substr(start, end - start);
}

std::string to_lower(std::string s) {
    for (char& c : s) c = static_cast<char>(std::tolower(static_cast<unsigned char>(c)));
    return s;
}

} // namespace

std::string sanitize_text_field(const std::string& raw, size_t max_chars, bool allow_newlines) {
    std::string no_tags = strip_html_tags(raw);
    std::string cleaned;
    cleaned.reserve(no_tags.size());
    bool prev_space = false;

    for (unsigned char uc : no_tags) {
        if (uc == 0 || (uc < 0x20 && uc != '\n' && uc != '\t') || uc == 0x7F) {
            continue;
        }
        if (uc == '\n') {
            if (allow_newlines && !cleaned.empty()) {
                cleaned.push_back('\n');
                prev_space = false;
            }
            continue;
        }
        if (uc == '\t' || uc == ' ') {
            if (!prev_space && !cleaned.empty()) {
                cleaned.push_back(' ');
                prev_space = true;
            }
            continue;
        }
        cleaned.push_back(static_cast<char>(uc));
        prev_space = false;
    }

    cleaned = trim(cleaned);
    if (cleaned.size() > max_chars) {
        cleaned.resize(max_chars);
        cleaned = trim(cleaned);
    }
    return cleaned;
}

std::string sanitize_username(const std::string& raw) {
    std::string s = trim(raw);
    if (!s.empty() && s.front() == '@') {
        s.erase(s.begin());
    }
    std::string out;
    out.reserve(24);
    for (unsigned char uc : s) {
        char c = static_cast<char>(std::tolower(uc));
        if ((c >= 'a' && c <= 'z') || (c >= '0' && c <= '9') || c == '_') {
            out.push_back(c);
            if (out.size() == 24) break;
        }
    }
    return out;
}

std::string default_display_name(const std::string& auth_provider, const std::string& google_email) {
    if (auth_provider == "google") {
        auto at = google_email.find('@');
        std::string prefix = (at != std::string::npos) ? google_email.substr(0, at) : google_email;
        std::string sanitized = sanitize_text_field(prefix, 32, false);
        if (!sanitized.empty()) return sanitized;
    }
    return "devuser";
}

std::string generate_random_username(uint32_t random_seed) {
    uint32_t eight_digits = 10000000u + (random_seed % 90000000u);
    char buf[24];
    std::snprintf(buf, sizeof(buf), "dev%u", eight_digits);
    return std::string(buf);
}

bool validate_date_of_birth(const std::string& dob, int current_year) {
    if (dob.empty()) return true; // optional until user sets it
    if (dob.size() != 10 || dob[4] != '-' || dob[7] != '-') return false;
    for (size_t i = 0; i < dob.size(); ++i) {
        if (i == 4 || i == 7) continue;
        if (!std::isdigit(static_cast<unsigned char>(dob[i]))) return false;
    }
    int year = std::stoi(dob.substr(0, 4));
    int month = std::stoi(dob.substr(5, 2));
    int day = std::stoi(dob.substr(8, 2));
    if (month < 1 || month > 12 || day < 1 || day > 31) return false;
    if (year < 1900 || year > current_year - 13) return false;
    return true;
}

SanitizedProfileInput validate_and_sanitize_profile(
    const std::string& display_name,
    const std::string& username,
    const std::string& country_iso,
    const std::string& gender,
    const std::string& date_of_birth,
    const std::string& bio,
    int current_year
) {
    SanitizedProfileInput out{};
    out.display_name = sanitize_text_field(display_name, 50, false);
    if (out.display_name.empty()) {
        out.display_name = "devuser";
    }

    out.username = sanitize_username(username);
    if (out.username.size() < 4) {
        out.valid = false;
        out.rejection_reason = "Username must be at least 4 characters";
        return out;
    }

    auto country_opt = countries::find_by_iso(country_iso);
    if (!country_opt.has_value()) {
        out.valid = false;
        out.rejection_reason = "Invalid country";
        return out;
    }
    out.country_iso = country_opt->iso_code;

    std::string g = to_lower(sanitize_text_field(gender, 24, false));
    if (g != "male" && g != "female" && g != "non_binary" && g != "other" && g != "prefer_not_to_say") {
        g = "prefer_not_to_say";
    }
    out.gender = g;

    if (!validate_date_of_birth(date_of_birth, current_year)) {
        out.valid = false;
        out.rejection_reason = "Invalid date of birth";
        return out;
    }
    out.date_of_birth = date_of_birth;
    out.bio = sanitize_text_field(bio, 160, true);
    out.valid = true;
    return out;
}

ImageContainerFormat inspect_image_header(
    const std::string& filename_ext,
    const std::vector<uint8_t>& header_bytes,
    uint64_t total_byte_size
) {
    if (total_byte_size == 0 || total_byte_size > kMaxPhotoBytes) {
        return ImageContainerFormat::Unknown;
    }
    std::string ext = to_lower(filename_ext);
    if (!ext.empty() && ext.front() == '.') ext.erase(ext.begin());

    if ((ext == "jpg" || ext == "jpeg") && header_bytes.size() >= 3 &&
        header_bytes[0] == 0xFF && header_bytes[1] == 0xD8 && header_bytes[2] == 0xFF) {
        return ImageContainerFormat::Jpeg;
    }
    if (ext == "png" && header_bytes.size() >= 8 &&
        header_bytes[0] == 0x89 && header_bytes[1] == 0x50 && header_bytes[2] == 0x4E &&
        header_bytes[3] == 0x47 && header_bytes[4] == 0x0D && header_bytes[5] == 0x0A &&
        header_bytes[6] == 0x1A && header_bytes[7] == 0x0A) {
        return ImageContainerFormat::Png;
    }
    if (ext == "webp" && header_bytes.size() >= 12 &&
        header_bytes[0] == 'R' && header_bytes[1] == 'I' && header_bytes[2] == 'F' && header_bytes[3] == 'F' &&
        header_bytes[8] == 'W' && header_bytes[9] == 'E' && header_bytes[10] == 'B' && header_bytes[11] == 'P') {
        return ImageContainerFormat::Webp;
    }
    return ImageContainerFormat::Unknown;
}

} // namespace devhub::profile
