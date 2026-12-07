#include <jni.h>

#include "devhub/devhub_auth_engine.hpp"
#include "devhub/devhub_countries.hpp"
#include "devhub/devhub_crypto.hpp"

#include <string>

namespace {

std::string jstring_to_std(JNIEnv* env, jstring s) {
    if (!s) return "";
    const char* utf = env->GetStringUTFChars(s, nullptr);
    if (!utf) return "";
    std::string out(utf);
    env->ReleaseStringUTFChars(s, utf);
    return out;
}

} // namespace

extern "C" {

JNIEXPORT jstring JNICALL
Java_com_developersforrum_company_app_core_NativeCoreBridge_nativeNormalizePhone(
    JNIEnv* env,
    jobject /* thiz */,
    jstring country_iso,
    jstring national_number
) {
    auto res = devhub::auth::validate_and_normalize_phone(
        jstring_to_std(env, country_iso),
        jstring_to_std(env, national_number)
    );
    return env->NewStringUTF(res.valid ? res.normalized_e164.c_str() : "");
}

JNIEXPORT jboolean JNICALL
Java_com_developersforrum_company_app_core_NativeCoreBridge_nativeValidateOtp(
    JNIEnv* env,
    jobject /* thiz */,
    jstring otp_code
) {
    return devhub::auth::validate_otp_format(jstring_to_std(env, otp_code)) ? JNI_TRUE : JNI_FALSE;
}

JNIEXPORT jstring JNICALL
Java_com_developersforrum_company_app_core_NativeCoreBridge_nativeInferCountryIso(
    JNIEnv* env,
    jobject /* thiz */,
    jstring network_iso,
    jstring sim_iso,
    jstring locale_iso,
    jstring timezone_id,
    jstring mcc
) {
    devhub::DeviceSignalInput signals{
        jstring_to_std(env, network_iso),
        jstring_to_std(env, sim_iso),
        jstring_to_std(env, locale_iso),
        jstring_to_std(env, timezone_id),
        jstring_to_std(env, mcc)
    };
    auto country = devhub::countries::infer_country_from_signals(signals);
    return env->NewStringUTF(country.iso_code.c_str());
}

JNIEXPORT jstring JNICALL
Java_com_developersforrum_company_app_core_NativeCoreBridge_nativeDeviceBindingDigest(
    JNIEnv* env,
    jobject /* thiz */,
    jstring stable_id,
    jstring package_name,
    jstring attestation_id
) {
    std::string digest = devhub::crypto::compute_device_binding_digest(
        jstring_to_std(env, stable_id),
        jstring_to_std(env, package_name),
        jstring_to_std(env, attestation_id)
    );
    return env->NewStringUTF(digest.c_str());
}

JNIEXPORT jstring JNICALL
Java_com_developersforrum_company_app_core_NativeCoreBridge_nativeComputeRequestProof(
    JNIEnv* env,
    jobject /* thiz */,
    jstring device_id,
    jstring nonce,
    jlong timestamp_sec,
    jstring body_sha256,
    jstring secret
) {
    std::string proof = devhub::crypto::compute_request_proof(
        jstring_to_std(env, device_id),
        jstring_to_std(env, nonce),
        static_cast<int64_t>(timestamp_sec),
        jstring_to_std(env, body_sha256),
        jstring_to_std(env, secret)
    );
    return env->NewStringUTF(proof.c_str());
}

} // extern "C"
