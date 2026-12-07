#include "devhub/devhub_auth_engine.hpp"
#include "devhub/devhub_countries.hpp"
#include "devhub/devhub_crypto.hpp"

#include <algorithm>
#include <cctype>

namespace devhub::auth {

PhoneValidationResult validate_and_normalize_phone(
    const std::string& country_iso,
    const std::string& raw_national_number
) {
    auto country_opt = countries::find_by_iso(country_iso);
    if (!country_opt.has_value()) {
        return PhoneValidationResult{false, "", "", "Invalid country code"};
    }
    const auto& country = *country_opt;

    std::string digits;
    digits.reserve(raw_national_number.size());
    for (unsigned char c : raw_national_number) {
        if (std::isdigit(c)) {
            digits.push_back(static_cast<char>(c));
        } else if (c != ' ' && c != '-' && c != '(' && c != ')') {
            return PhoneValidationResult{false, "", country.iso_code, "Enter a valid phone number"};
        }
    }

    // Strip a single leading national trunk zero if user typed e.g. 0712...
    if (digits.size() > country.min_national_len && digits.front() == '0') {
        digits.erase(digits.begin());
    }

    if (digits.size() < country.min_national_len || digits.size() > country.max_national_len) {
        return PhoneValidationResult{false, "", country.iso_code, "Enter a valid phone number"};
    }

    return PhoneValidationResult{
        true,
        "+" + country.dial_code + digits,
        country.iso_code,
        ""
    };
}

bool validate_otp_format(const std::string& otp_code) noexcept {
    if (otp_code.size() != 6) return false;
    for (unsigned char c : otp_code) {
        if (!std::isdigit(c)) return false;
    }
    return true;
}

CooldownDecision evaluate_otp_send_policy(
    const CooldownBucketState& state,
    int64_t now_epoch_sec
) noexcept {
    if (state.hour_cooldown_until_sec > now_epoch_sec) {
        return CooldownDecision{
            false,
            state.hour_cooldown_until_sec - now_epoch_sec,
            true,
            state.requests_in_window
        };
    }

    if (state.resend_unlock_epoch_sec > now_epoch_sec) {
        return CooldownDecision{
            false,
            state.resend_unlock_epoch_sec - now_epoch_sec,
            false,
            state.requests_in_window
        };
    }

    uint32_t active_count = state.requests_in_window;
    if (state.hour_cooldown_until_sec != 0 && state.hour_cooldown_until_sec <= now_epoch_sec) {
        active_count = 0;
    }

    return CooldownDecision{true, 0, false, active_count + 1};
}

CooldownBucketState record_otp_dispatch(
    const CooldownBucketState& prev,
    int64_t now_epoch_sec
) noexcept {
    CooldownBucketState next = prev;
    if (prev.hour_cooldown_until_sec != 0 && prev.hour_cooldown_until_sec <= now_epoch_sec) {
        next.requests_in_window = 0;
        next.hour_cooldown_until_sec = 0;
    }

    next.requests_in_window += 1;
    next.resend_unlock_epoch_sec = now_epoch_sec + kOtpResendWindowSec;
    if (next.requests_in_window >= kMaxOtpSendsBeforeHourCooldown) {
        next.hour_cooldown_until_sec = now_epoch_sec + kHourCooldownSec;
    }
    return next;
}

TokenBindingCheck verify_device_bound_token(
    const std::string& token_device_digest,
    const std::string& current_device_digest,
    int64_t token_expires_at_sec,
    int64_t now_epoch_sec
) noexcept {
    if (token_device_digest.empty() || current_device_digest.empty()) {
        return TokenBindingCheck{false, false, true, 0};
    }
    if (!crypto::constant_time_equals(token_device_digest, current_device_digest)) {
        return TokenBindingCheck{false, false, true, 0};
    }
    if (token_expires_at_sec <= now_epoch_sec) {
        return TokenBindingCheck{false, true, false, 0};
    }
    return TokenBindingCheck{true, false, false, token_expires_at_sec - now_epoch_sec};
}

OfflineSessionDecision evaluate_offline_session_continuity(
    const std::string& token_device_digest,
    const std::string& current_device_digest,
    int64_t access_expires_at_sec,
    int64_t refresh_expires_at_sec,
    int64_t now_epoch_sec,
    bool is_online
) noexcept {
    if (token_device_digest.empty() || current_device_digest.empty() ||
        !crypto::constant_time_equals(token_device_digest, current_device_digest)) {
        return OfflineSessionDecision{false, false, true};
    }
    if (refresh_expires_at_sec <= now_epoch_sec) {
        return OfflineSessionDecision{false, false, true};
    }
    bool access_near_or_past_expiry = (access_expires_at_sec <= now_epoch_sec + 60);
    return OfflineSessionDecision{
        true,
        is_online && access_near_or_past_expiry,
        false
    };
}

int64_t compute_retry_backoff_ms(uint32_t attempt_index) noexcept {
    constexpr int64_t kBaseMs = 600;
    constexpr int64_t kMaxMs = 12000;
    uint32_t shift = std::min<uint32_t>(attempt_index, 5u);
    int64_t delay = kBaseMs * (1LL << shift);
    return std::min(delay, kMaxMs);
}

std::string sanitize_client_error(
    ErrorCategory category,
    bool is_release_build,
    const std::string& internal_detail
) {
    if (category == ErrorCategory::NoInternet) {
        return "No internet";
    }
    if (is_release_build) {
        return "An error has occurred. Try again.";
    }
    if (!internal_detail.empty()) {
        return internal_detail;
    }
    return "An error has occurred. Try again.";
}

} // namespace devhub::auth
