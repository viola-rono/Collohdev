#include "devhub/devhub_crypto.hpp"

#include <algorithm>
#include <cstring>

namespace devhub::crypto {

namespace {

constexpr uint32_t kSha256K[64] = {
    0x428a2f98u, 0x71374491u, 0xb5c0fbcfu, 0xe9b5dba5u, 0x3956c25bu, 0x59f111f1u, 0x923f82a4u, 0xab1c5ed5u,
    0xd807aa98u, 0x12835b01u, 0x243185beu, 0x550c7dc3u, 0x72be5d74u, 0x80deb1feu, 0x9bdc06a7u, 0xc19bf174u,
    0xe49b69c1u, 0xefbe4786u, 0x0fc19dc6u, 0x240ca1ccu, 0x2de92c6fu, 0x4a7484aau, 0x5cb0a9dcu, 0x76f988dau,
    0x983e5152u, 0xa831c66du, 0xb00327c8u, 0xbf597fc7u, 0xc6e00bf3u, 0xd5a79147u, 0x06ca6351u, 0x14292967u,
    0x27b70a85u, 0x2e1b2138u, 0x4d2c6dfcu, 0x53380d13u, 0x650a7354u, 0x766a0abbu, 0x81c2c92eu, 0x92722c85u,
    0xa2bfe8a1u, 0xa81a664bu, 0xc24b8b70u, 0xc76c51a3u, 0xd192e819u, 0xd6990624u, 0xf40e3585u, 0x106aa070u,
    0x19a4c116u, 0x1e376c08u, 0x2748774cu, 0x34b0bcb5u, 0x391c0cb3u, 0x4ed8aa4au, 0x5b9cca4fu, 0x682e6ff3u,
    0x748f82eeu, 0x78a5636fu, 0x84c87814u, 0x8cc70208u, 0x90befffau, 0xa4506cebu, 0xbef9a3f7u, 0xc67178f2u
};

inline uint32_t rotr(uint32_t x, uint32_t n) noexcept {
    return (x >> n) | (x << (32u - n));
}

struct Sha256State {
    uint32_t state[8];
    uint64_t bitlen;
    uint8_t buffer[64];
    size_t buflen;

    void init() noexcept {
        state[0] = 0x6a09e667u;
        state[1] = 0xbb67ae85u;
        state[2] = 0x3c6ef372u;
        state[3] = 0xa54ff53au;
        state[4] = 0x510e527fu;
        state[5] = 0x9b05688cu;
        state[6] = 0x1f83d9abu;
        state[7] = 0x5be0cd19u;
        bitlen = 0;
        buflen = 0;
    }

    void transform(const uint8_t block[64]) noexcept {
        uint32_t w[64];
        for (int i = 0; i < 16; ++i) {
            w[i] = (static_cast<uint32_t>(block[i * 4]) << 24) |
                   (static_cast<uint32_t>(block[i * 4 + 1]) << 16) |
                   (static_cast<uint32_t>(block[i * 4 + 2]) << 8) |
                   (static_cast<uint32_t>(block[i * 4 + 3]));
        }
        for (int i = 16; i < 64; ++i) {
            uint32_t s0 = rotr(w[i - 15], 7) ^ rotr(w[i - 15], 18) ^ (w[i - 15] >> 3);
            uint32_t s1 = rotr(w[i - 2], 17) ^ rotr(w[i - 2], 19) ^ (w[i - 2] >> 10);
            w[i] = w[i - 16] + s0 + w[i - 7] + s1;
        }

        uint32_t a = state[0], b = state[1], c = state[2], d = state[3];
        uint32_t e = state[4], f = state[5], g = state[6], h = state[7];

        for (int i = 0; i < 64; ++i) {
            uint32_t S1 = rotr(e, 6) ^ rotr(e, 11) ^ rotr(e, 25);
            uint32_t ch = (e & f) ^ ((~e) & g);
            uint32_t temp1 = h + S1 + ch + kSha256K[i] + w[i];
            uint32_t S0 = rotr(a, 2) ^ rotr(a, 13) ^ rotr(a, 22);
            uint32_t maj = (a & b) ^ (a & c) ^ (b & c);
            uint32_t temp2 = S0 + maj;

            h = g;
            g = f;
            f = e;
            e = d + temp1;
            d = c;
            c = b;
            b = a;
            a = temp1 + temp2;
        }

        state[0] += a; state[1] += b; state[2] += c; state[3] += d;
        state[4] += e; state[5] += f; state[6] += g; state[7] += h;
        secure_zero(w, sizeof(w));
    }

    void update(const uint8_t* data, size_t len) noexcept {
        for (size_t i = 0; i < len; ++i) {
            buffer[buflen++] = data[i];
            if (buflen == 64) {
                transform(buffer);
                bitlen += 512;
                buflen = 0;
            }
        }
    }

    std::array<uint8_t, kSha256DigestBytes> finalize() noexcept {
        size_t i = buflen;
        if (buflen < 56) {
            buffer[i++] = 0x80;
            while (i < 56) buffer[i++] = 0x00;
        } else {
            buffer[i++] = 0x80;
            while (i < 64) buffer[i++] = 0x00;
            transform(buffer);
            std::memset(buffer, 0, 56);
        }

        bitlen += static_cast<uint64_t>(buflen) * 8ULL;
        for (int b = 0; b < 8; ++b) {
            buffer[63 - b] = static_cast<uint8_t>((bitlen >> (b * 8)) & 0xffU);
        }
        transform(buffer);

        std::array<uint8_t, kSha256DigestBytes> out{};
        for (int j = 0; j < 8; ++j) {
            out[j * 4] = static_cast<uint8_t>((state[j] >> 24) & 0xffU);
            out[j * 4 + 1] = static_cast<uint8_t>((state[j] >> 16) & 0xffU);
            out[j * 4 + 2] = static_cast<uint8_t>((state[j] >> 8) & 0xffU);
            out[j * 4 + 3] = static_cast<uint8_t>(state[j] & 0xffU);
        }
        secure_zero(buffer, sizeof(buffer));
        secure_zero(state, sizeof(state));
        return out;
    }
};

} // namespace

void secure_zero(void* ptr, size_t len) noexcept {
    if (!ptr || len == 0) return;
    volatile uint8_t* p = static_cast<volatile uint8_t*>(ptr);
    while (len--) {
        *p++ = 0;
    }
}

bool constant_time_equals(const std::string& a, const std::string& b) noexcept {
    const size_t max_len = std::max(a.size(), b.size());
    volatile uint8_t diff = static_cast<uint8_t>(a.size() ^ b.size());
    for (size_t i = 0; i < max_len; ++i) {
        uint8_t ca = i < a.size() ? static_cast<uint8_t>(a[i]) : 0;
        uint8_t cb = i < b.size() ? static_cast<uint8_t>(b[i]) : 0;
        diff |= (ca ^ cb);
    }
    return diff == 0;
}

std::array<uint8_t, kSha256DigestBytes> sha256(const uint8_t* data, size_t len) {
    Sha256State ctx{};
    ctx.init();
    if (data && len > 0) {
        ctx.update(data, len);
    }
    return ctx.finalize();
}

std::array<uint8_t, kSha256DigestBytes> sha256(const std::string& input) {
    return sha256(reinterpret_cast<const uint8_t*>(input.data()), input.size());
}

std::string to_hex(const uint8_t* data, size_t len) {
    static constexpr char kHex[] = "0123456789abcdef";
    std::string out;
    out.resize(len * 2);
    for (size_t i = 0; i < len; ++i) {
        out[i * 2] = kHex[(data[i] >> 4) & 0x0f];
        out[i * 2 + 1] = kHex[data[i] & 0x0f];
    }
    return out;
}

std::string sha256_hex(const std::string& input) {
    auto d = sha256(input);
    return to_hex(d.data(), d.size());
}

std::array<uint8_t, kSha256DigestBytes> hmac_sha256(
    const std::string& key,
    const std::string& message
) {
    constexpr size_t kBlockSize = 64;
    std::array<uint8_t, kBlockSize> key_block{};
    if (key.size() > kBlockSize) {
        auto hashed_key = sha256(key);
        std::copy(hashed_key.begin(), hashed_key.end(), key_block.begin());
    } else {
        std::copy(key.begin(), key.end(), key_block.begin());
    }

    std::array<uint8_t, kBlockSize> o_pad{};
    std::array<uint8_t, kBlockSize> i_pad{};
    for (size_t i = 0; i < kBlockSize; ++i) {
        o_pad[i] = static_cast<uint8_t>(key_block[i] ^ 0x5c);
        i_pad[i] = static_cast<uint8_t>(key_block[i] ^ 0x36);
    }

    Sha256State inner{};
    inner.init();
    inner.update(i_pad.data(), i_pad.size());
    inner.update(reinterpret_cast<const uint8_t*>(message.data()), message.size());
    auto inner_digest = inner.finalize();

    Sha256State outer{};
    outer.init();
    outer.update(o_pad.data(), o_pad.size());
    outer.update(inner_digest.data(), inner_digest.size());
    auto result = outer.finalize();

    secure_zero(key_block.data(), key_block.size());
    secure_zero(o_pad.data(), o_pad.size());
    secure_zero(i_pad.data(), i_pad.size());
    secure_zero(inner_digest.data(), inner_digest.size());
    return result;
}

std::string hmac_sha256_hex(const std::string& key, const std::string& message) {
    auto d = hmac_sha256(key, message);
    return to_hex(d.data(), d.size());
}

std::string compute_device_binding_digest(
    const std::string& stable_device_id,
    const std::string& app_package,
    const std::string& key_attestation_id
) {
    std::string canonical = "devhub:v1|" + app_package + "|" + stable_device_id + "|" + key_attestation_id;
    std::string digest = sha256_hex(canonical);
    secure_zero(canonical.data(), canonical.size());
    return digest;
}

std::string compute_request_proof(
    const std::string& device_id,
    const std::string& nonce,
    int64_t timestamp_sec,
    const std::string& body_sha256_hex,
    const std::string& session_binding_secret
) {
    std::string msg = device_id + "\n" + nonce + "\n" + std::to_string(timestamp_sec) + "\n" + body_sha256_hex;
    std::string proof = hmac_sha256_hex(session_binding_secret, msg);
    secure_zero(msg.data(), msg.size());
    return proof;
}

} // namespace devhub::crypto
