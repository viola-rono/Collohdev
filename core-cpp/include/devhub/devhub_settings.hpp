#pragma once

#include <cstdint>
#include <string>

namespace devhub::settings {

enum class PrivacyAudience {
    Anyone = 0,
    Friends = 1,
    Nobody = 2
};

enum class ThemePreference {
    Auto = 0,
    Light = 1,
    Dark = 2
};

struct SanitizedTicket {
    bool valid{false};
    std::string category;
    std::string subject;
    std::string description;
    std::string rejection_reason;
};

PrivacyAudience sanitize_audience(const std::string& raw, bool allow_friends);
ThemePreference sanitize_theme_mode(const std::string& raw);
std::string sanitize_qr_color_hex(const std::string& raw);
int32_t sanitize_download_max_mb(int32_t mb);
SanitizedTicket validate_and_sanitize_ticket(
    const std::string& category,
    const std::string& subject,
    const std::string& description
);

} // namespace devhub::settings
