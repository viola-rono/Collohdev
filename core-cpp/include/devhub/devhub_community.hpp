#pragma once

#include <cstdint>
#include <string>
#include <vector>

namespace devhub::community {

enum class RelationshipState {
    None = 0,
    FollowBack = 1,
    Following = 2,
    Friends = 3
};

enum class CommunityFilter {
    All = 0,
    Followers = 1,
    Following = 2,
    Friends = 3
};

enum class CommunitySort {
    Default = 0,
    NameAsc = 1,
    MutualFirst = 2,
    Newest = 3
};

struct FollowActionEvent {
    int64_t timestamp_ms{0};
    std::string target_user_id;
    bool is_follow{true};
};

struct RiskEvaluation {
    bool allowed{true};
    int32_t risk_score{0};
    int32_t actions_in_last_minute{0};
    int64_t retry_after_sec{0};
};

RelationshipState resolve_relationship(bool i_follow_them, bool they_follow_me);
std::string relationship_to_string(RelationshipState state);

RiskEvaluation evaluate_follow_risk(
    const std::vector<FollowActionEvent>& recent_events,
    int64_t now_ms,
    const std::string& target_user_id,
    bool is_follow
);

struct ReportValidation {
    bool valid{false};
    std::string reason;
    std::string details;
};

std::string sanitize_search_query(const std::string& raw);
CommunitySort sanitize_sort_mode(const std::string& raw);
std::string sanitize_nickname(const std::string& raw);
ReportValidation validate_user_report(const std::string& reason, const std::string& details);
std::string format_compact_count(int64_t count);
std::string build_profile_deep_link(const std::string& base_url, const std::string& username);

} // namespace devhub::community
