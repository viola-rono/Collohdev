#pragma once

#include <array>
#include <cstddef>
#include <cstdint>
#include <string>
#include <vector>

namespace devhub::crypto {

constexpr size_t kSha256DigestBytes = 32;

/// Securely zeros memory using a volatile pointer to resist dead-store elimination.
void secure_zero(void* ptr, size_t len) noexcept;

/// Constant-time comparison to prevent timing side-channel leaks on HMACs/OTPs/tokens.
bool constant_time_equals(const std::string& a, const std::string& b) noexcept;

/// Computes SHA-256 digest of input bytes.
std::array<uint8_t, kSha256DigestBytes> sha256(const uint8_t* data, size_t len);
std::array<uint8_t, kSha256DigestBytes> sha256(const std::string& input);

/// Lowercase hex encoding.
std::string to_hex(const uint8_t* data, size_t len);
std::string sha256_hex(const std::string& input);

/// Computes HMAC-SHA256(key, message) -> 32-byte digest / hex string.
std::array<uint8_t, kSha256DigestBytes> hmac_sha256(
    const std::string& key,
    const std::string& message
);
std::string hmac_sha256_hex(const std::string& key, const std::string& message);

/// Computes a stable device-binding hash from platform signals without retaining raw hardware IDs.
std::string compute_device_binding_digest(
    const std::string& stable_device_id,
    const std::string& app_package,
    const std::string& key_attestation_id
);

/// Computes canonical request signature payload for sensitive auth endpoints.
std::string compute_request_proof(
    const std::string& device_id,
    const std::string& nonce,
    int64_t timestamp_sec,
    const std::string& body_sha256_hex,
    const std::string& session_binding_secret
);

} // namespace devhub::crypto
