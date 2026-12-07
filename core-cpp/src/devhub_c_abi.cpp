#include "devhub/devhub_c_abi.h"
#include "devhub/devhub_auth_engine.hpp"
#include "devhub/devhub_countries.hpp"
#include "devhub/devhub_crypto.hpp"

#include <algorithm>
#include <cstring>

namespace {

int copy_cstr(const std::string& src, char* dst, size_t cap) {
    if (!dst || cap == 0) return 0;
    size_t n = std::min(src.size(), cap - 1);
    std::memcpy(dst, src.data(), n);
    dst[n] = '\0';
    return 1;
}

} // namespace

extern "C" {

int devhub_validate_phone(
    const char* country_iso,
    const char* raw_national,
    char* out_e164,
    size_t out_e164_cap
) {
    if (!country_iso || !raw_national) return 0;
    auto res = devhub::auth::validate_and_normalize_phone(country_iso, raw_national);
    if (!res.valid) return 0;
    copy_cstr(res.normalized_e164, out_e164, out_e164_cap);
    return 1;
}

int devhub_validate_otp(const char* otp_code) {
    if (!otp_code) return 0;
    return devhub::auth::validate_otp_format(otp_code) ? 1 : 0;
}

int devhub_infer_country_iso(
    const char* network_iso,
    const char* sim_iso,
    const char* locale_iso,
    const char* timezone_id,
    const char* mcc,
    char* out_iso,
    size_t out_iso_cap
) {
    devhub::DeviceSignalInput signals{
        network_iso ? network_iso : "",
        sim_iso ? sim_iso : "",
        locale_iso ? locale_iso : "",
        timezone_id ? timezone_id : "",
        mcc ? mcc : ""
    };
    auto country = devhub::countries::infer_country_from_signals(signals);
    return copy_cstr(country.iso_code, out_iso, out_iso_cap);
}

int devhub_device_binding_digest(
    const char* stable_device_id,
    const char* app_package,
    const char* key_attestation_id,
    char* out_hex,
    size_t out_hex_cap
) {
    std::string digest = devhub::crypto::compute_device_binding_digest(
        stable_device_id ? stable_device_id : "",
        app_package ? app_package : "",
        key_attestation_id ? key_attestation_id : ""
    );
    return copy_cstr(digest, out_hex, out_hex_cap);
}

int devhub_compute_request_proof(
    const char* device_id,
    const char* nonce,
    int64_t timestamp_sec,
    const char* body_sha256_hex,
    const char* secret,
    char* out_hex,
    size_t out_hex_cap
) {
    std::string proof = devhub::crypto::compute_request_proof(
        device_id ? device_id : "",
        nonce ? nonce : "",
        timestamp_sec,
        body_sha256_hex ? body_sha256_hex : "",
        secret ? secret : ""
    );
    return copy_cstr(proof, out_hex, out_hex_cap);
}

} // extern "C"
