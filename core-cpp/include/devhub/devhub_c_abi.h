#ifndef DEVHUB_C_ABI_H
#define DEVHUB_C_ABI_H

#include <stdint.h>
#include <stddef.h>

#ifdef __cplusplus
extern "C" {
#endif

/// Validates a national phone number against ISO code and writes normalized E.164 into out_e164.
/// Returns 1 if valid, 0 if invalid.
int devhub_validate_phone(
    const char* country_iso,
    const char* raw_national,
    char* out_e164,
    size_t out_e164_cap
);

/// Validates 6-digit OTP format. Returns 1 if valid, 0 otherwise.
int devhub_validate_otp(const char* otp_code);

/// Infers 2-letter ISO country code silently from platform signals (SIM/network/MCC/TZ/locale).
int devhub_infer_country_iso(
    const char* network_iso,
    const char* sim_iso,
    const char* locale_iso,
    const char* timezone_id,
    const char* mcc,
    char* out_iso,
    size_t out_iso_cap
);

/// Computes SHA-256 hex digest of device-binding fields into out_hex (needs >= 65 bytes).
int devhub_device_binding_digest(
    const char* stable_device_id,
    const char* app_package,
    const char* key_attestation_id,
    char* out_hex,
    size_t out_hex_cap
);

/// Computes HMAC-SHA256 request proof into out_hex (needs >= 65 bytes).
int devhub_compute_request_proof(
    const char* device_id,
    const char* nonce,
    int64_t timestamp_sec,
    const char* body_sha256_hex,
    const char* secret,
    char* out_hex,
    size_t out_hex_cap
);

#ifdef __cplusplus
}
#endif

#endif // DEVHUB_C_ABI_H
