#pragma once

#include "devhub/devhub_types.hpp"

#include <cstdint>
#include <string>

namespace devhub::auth {

constexpr int64_t kOtpResendWindowSec = 60;
constexpr int64_t kHourCooldownSec = 3600;
constexpr uint32_t kMaxOtpSendsBeforeHourCooldown = 3;

/// Validates and normalizes a national phone number with selected country ISO into strict E.164.
PhoneValidationResult validate_and_normalize_phone(
    const std::string& country_iso,
    const std::string& raw_national_number
);

/// Validates a 6-digit OTP code strictly (ASCII digits only, length == 6).
bool validate_otp_format(const std::string& otp_code) noexcept;

/// Evaluates OTP request rate limit state: 60-second resend countdown followed by 1-hour cooldown
/// after threshold sends per (device, IP, phone).
CooldownDecision evaluate_otp_send_policy(
    const CooldownBucketState& state,
    int64_t now_epoch_sec
) noexcept;

/// Computes next CooldownBucketState after a successful OTP dispatch.
CooldownBucketState record_otp_dispatch(
    const CooldownBucketState& prev,
    int64_t now_epoch_sec
) noexcept;

/// Verifies that a session token belongs to the current device and has not expired.
TokenBindingCheck verify_device_bound_token(
    const std::string& token_device_digest,
    const std::string& current_device_digest,
    int64_t token_expires_at_sec,
    int64_t now_epoch_sec
) noexcept;

/// Evaluates whether a device-bound session remains valid offline and whether background token
/// rotation should run once internet connectivity returns.
OfflineSessionDecision evaluate_offline_session_continuity(
    const std::string& token_device_digest,
    const std::string& current_device_digest,
    int64_t access_expires_at_sec,
    int64_t refresh_expires_at_sec,
    int64_t now_epoch_sec,
    bool is_online
) noexcept;

/// Computes exponential backoff delay (ms) for low-connectivity / high-latency retries.
int64_t compute_retry_backoff_ms(uint32_t attempt_index) noexcept;

/// Sanitizes internal errors for release mode so no internal diagnostics leak to users.
std::string sanitize_client_error(
    ErrorCategory category,
    bool is_release_build,
    const std::string& internal_detail
);

} // namespace devhub::auth
