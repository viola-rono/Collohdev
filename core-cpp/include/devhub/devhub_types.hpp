#pragma once

#include <cstdint>
#include <string>
#include <vector>

namespace devhub {

enum class ErrorCategory {
    None = 0,
    NoInternet,
    Timeout,
    RateLimitedCooldown,
    ValidationFailed,
    UnauthorizedDevice,
    TokenRevoked,
    ServerError
};

struct CountryRecord {
    std::string iso_code;      // ISO 3166-1 alpha-2 uppercase (e.g., "NG", "US")
    std::string name;          // Display name
    std::string dial_code;     // Digits without '+' (e.g., "234")
    std::string flag_emoji;    // Unicode regional indicator flag
    uint8_t min_national_len;  // Minimum local digits
    uint8_t max_national_len;  // Maximum local digits
};

struct DeviceSignalInput {
    std::string network_country_iso;
    std::string sim_country_iso;
    std::string locale_country_iso;
    std::string timezone_id;
    std::string mcc; // 3-digit Mobile Country Code if available
};

struct CooldownBucketState {
    uint32_t requests_in_window = 0;
    int64_t resend_unlock_epoch_sec = 0;  // 60-second timer target
    int64_t hour_cooldown_until_sec = 0;  // 3600-second cooldown target
};

struct CooldownDecision {
    bool allowed = false;
    int64_t wait_seconds = 0;
    bool is_one_hour_cooldown = false;
    uint32_t next_window_count = 0;
};

struct PhoneValidationResult {
    bool valid = false;
    std::string normalized_e164; // e.g., "+234712345678"
    std::string country_iso;
    std::string sanitized_reason;
};

struct TokenBindingCheck {
    bool valid = false;
    bool expired = false;
    bool device_mismatch = false;
    int64_t remaining_seconds = 0;
};

struct OfflineSessionDecision {
    bool keep_logged_in = false;
    bool needs_background_refresh = false;
    bool must_reauthenticate = false;
};

} // namespace devhub
