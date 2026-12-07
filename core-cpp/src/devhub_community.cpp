#include "devhub/devhub_community.hpp"
#include "devhub/devhub_profile.hpp"

#include <algorithm>
#include <cctype>
#include <unordered_set>

namespace devhub::community {

namespace {
constexpr int32_t kMaxFollowsPerMinute = 12;
constexpr int32_t kBotRiskBlockThreshold = 70;
constexpr int64_t kOneMinuteMs = 60'000;
constexpr int64_t kTwoMinutesMs = 120'000;
constexpr int64_t kFiveMinutesMs = 300'000;
} // namespace

RelationshipState resolve_relationship(bool i_follow_them, bool they_follow_me) {
    if (i_follow_them && they_follow_me) return RelationshipState::Friends;
    if (i_follow_them) return RelationshipState::Following;
    if (they_follow_me) return RelationshipState::FollowBack;
    return RelationshipState::None;
}

std::string relationship_to_string(RelationshipState state) {
    switch (state) {
        case RelationshipState::Friends: return "friends";
        case RelationshipState::Following: return "following";
        case RelationshipState::FollowBack: return "follow_back";
        case RelationshipState::None:
        default: return "none";
    }
}

RiskEvaluation evaluate_follow_risk(
    const std::vector<FollowActionEvent>& recent_events,
    int64_t now_ms,
    const std::string& target_user_id,
    bool is_follow
) {
    (void)is_follow;
    RiskEvaluation out;
    int32_t in_minute = 0;
    int32_t same_target_two_min = 0;
    int32_t rapid_sub_1500_ms = 0;
    int64_t prev_ts = -1;
    int64_t last_event_ts = -1;
    std::unordered_set<std::string> distinct_targets_5m;

    for (const auto& ev : recent_events) {
        if (ev.timestamp_ms <= now_ms && (now_ms - ev.timestamp_ms) <= kFiveMinutesMs) {
            distinct_targets_5m.insert(ev.target_user_id);
            if ((now_ms - ev.timestamp_ms) <= kOneMinuteMs) {
                ++in_minute;
            }
            if ((now_ms - ev.timestamp_ms) <= kTwoMinutesMs && ev.target_user_id == target_user_id) {
                ++same_target_two_min;
            }
            if (prev_ts > 0 && (ev.timestamp_ms - prev_ts) >= 0 && (ev.timestamp_ms - prev_ts) < 1500) {
                ++rapid_sub_1500_ms;
            }
            prev_ts = ev.timestamp_ms;
            if (ev.timestamp_ms > last_event_ts) {
                last_event_ts = ev.timestamp_ms;
            }
        }
    }

    int32_t score = 0;
    if (last_event_ts > 0) {
        const int64_t delta = now_ms - last_event_ts;
        if (delta < 900) {
            score += 30;
        } else if (delta < 1800) {
            score += 15;
        }
    }
    score += std::min<int32_t>(36, rapid_sub_1500_ms * 12);

    if (in_minute >= kMaxFollowsPerMinute) {
        score += 50;
    } else if (in_minute >= 8) {
        score += 25;
    }

    if (same_target_two_min >= 2) {
        score += 35;
    }

    if (distinct_targets_5m.size() >= 10) {
        score += 25;
    }

    score = std::clamp(score, 0, 100);
    out.actions_in_last_minute = in_minute;
    out.risk_score = score;

    if (in_minute >= kMaxFollowsPerMinute || score >= kBotRiskBlockThreshold) {
        out.allowed = false;
        out.retry_after_sec = (score >= 85) ? 300 : 60;
    } else {
        out.allowed = true;
        out.retry_after_sec = 0;
    }
    return out;
}

std::string sanitize_search_query(const std::string& raw) {
    auto cleaned = devhub::profile::sanitize_text_field(raw, 64, false);
    std::string lower;
    lower.reserve(cleaned.size());
    for (unsigned char ch : cleaned) {
        lower.push_back(static_cast<char>(std::tolower(ch)));
    }
    return lower;
}

CommunitySort sanitize_sort_mode(const std::string& raw) {
    std::string lower;
    lower.reserve(raw.size());
    for (unsigned char ch : raw) {
        lower.push_back(static_cast<char>(std::tolower(ch)));
    }
    if (lower == "name_asc") return CommunitySort::NameAsc;
    if (lower == "mutual_first") return CommunitySort::MutualFirst;
    if (lower == "newest") return CommunitySort::Newest;
    return CommunitySort::Default;
}

std::string sanitize_nickname(const std::string& raw) {
    return devhub::profile::sanitize_text_field(raw, 40, false);
}

ReportValidation validate_user_report(const std::string& reason, const std::string& details) {
    std::string low;
    low.reserve(reason.size());
    for (unsigned char ch : reason) {
        if (!std::isspace(ch)) {
            low.push_back(static_cast<char>(std::tolower(ch)));
        }
    }
    ReportValidation out;
    if (low == "spam" || low == "harassment" || low == "impersonation" ||
        low == "inappropriate" || low == "scam" || low == "other") {
        out.reason = low;
        out.details = devhub::profile::sanitize_text_field(details, 1000, true);
        out.valid = (low != "other") || (out.details.size() >= 5);
    } else {
        out.valid = false;
        out.reason = "other";
    }
    return out;
}

std::string format_compact_count(int64_t count) {
    if (count < 0) count = 0;
    if (count < 1000) return std::to_string(count);

    auto format_unit = [](int64_t value, int64_t divisor, const char* suffix) -> std::string {
        const int64_t tenths = (value * 10) / divisor;
        const int64_t whole = tenths / 10;
        const int64_t rem = tenths % 10;
        if (rem == 0 || whole >= 100) {
            return std::to_string(whole) + suffix;
        }
        return std::to_string(whole) + "." + std::to_string(rem) + suffix;
    };

    if (count < 1'000'000) {
        return format_unit(count, 1000, "K");
    }
    if (count < 1'000'000'000) {
        return format_unit(count, 1'000'000, "M");
    }
    return format_unit(count, 1'000'000'000, "B");
}

std::string build_profile_deep_link(const std::string& base_url, const std::string& username) {
    std::string handle = devhub::profile::sanitize_username(username);
    if (handle.empty()) handle = "devuser";
    std::string trimmed = base_url;
    while (!trimmed.empty() && trimmed.back() == '/') {
        trimmed.pop_back();
    }
    if (trimmed.rfind("https://", 0) == 0) {
        return trimmed + "/u/" + handle;
    }
    return "https://devhub.developersforrum.com/u/" + handle;
}

} // namespace devhub::community
