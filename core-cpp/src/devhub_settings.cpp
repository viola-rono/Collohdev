#include "devhub/devhub_settings.hpp"
#include "devhub/devhub_profile.hpp"

#include <cctype>

namespace devhub::settings {

namespace {

std::string to_lower(std::string s) {
    for (char& c : s) c = static_cast<char>(std::tolower(static_cast<unsigned char>(c)));
    return s;
}

} // namespace

PrivacyAudience sanitize_audience(const std::string& raw, bool allow_friends) {
    std::string v = to_lower(devhub::profile::sanitize_text_field(raw, 16, false));
    if (v == "nobody") return PrivacyAudience::Nobody;
    if (v == "friends" && allow_friends) return PrivacyAudience::Friends;
    if (v == "anyone") return PrivacyAudience::Anyone;
    return allow_friends ? PrivacyAudience::Anyone : PrivacyAudience::Nobody;
}

ThemePreference sanitize_theme_mode(const std::string& raw) {
    std::string v = to_lower(devhub::profile::sanitize_text_field(raw, 12, false));
    if (v == "light") return ThemePreference::Light;
    if (v == "dark") return ThemePreference::Dark;
    return ThemePreference::Auto;
}

std::string sanitize_qr_color_hex(const std::string& raw) {
    std::string s = devhub::profile::sanitize_text_field(raw, 9, false);
    if (s.size() == 7 && s[0] == '#') {
        for (size_t i = 1; i < 7; ++i) {
            if (!std::isxdigit(static_cast<unsigned char>(s[i]))) {
                return "#D11922";
            }
        }
        return s;
    }
    return "#D11922";
}

int32_t sanitize_download_max_mb(int32_t mb) {
    if (mb < 5) return 5;
    if (mb > 250) return 250;
    return mb;
}

SanitizedTicket validate_and_sanitize_ticket(
    const std::string& category,
    const std::string& subject,
    const std::string& description
) {
    SanitizedTicket out{};
    std::string cat = to_lower(devhub::profile::sanitize_text_field(category, 32, false));
    if (cat != "account_security" && cat != "harassment" && cat != "privacy" &&
        cat != "technical" && cat != "other") {
        cat = "other";
    }
    out.category = cat;
    out.subject = devhub::profile::sanitize_text_field(subject, 100, false);
    out.description = devhub::profile::sanitize_text_field(description, 1500, true);

    if (out.subject.size() < 3) {
        out.valid = false;
        out.rejection_reason = "Subject must be at least 3 characters";
        return out;
    }
    if (out.description.size() < 10) {
        out.valid = false;
        out.rejection_reason = "Description must be at least 10 characters";
        return out;
    }
    out.valid = true;
    return out;
}

} // namespace devhub::settings
