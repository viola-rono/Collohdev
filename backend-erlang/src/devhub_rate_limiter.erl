-module(devhub_rate_limiter).
-export([check_and_consume_otp_quota/4]).

-define(RESEND_WINDOW_SEC, 60).
-define(HOUR_COOLDOWN_SEC, 3600).
-define(MAX_SENDS_BEFORE_HOUR_COOLDOWN, 3).

%% Enforces 60-second resend window followed by 1-hour cooldown across ALL THREE keys:
%% device_id_hash, ip_hmac, and phone_hmac inside an atomic PostgreSQL transaction.
-spec check_and_consume_otp_quota(pid(), binary(), binary(), binary()) ->
    {ok, #{resend_in := integer()}} |
    {error, rate_limited, #{wait_seconds := integer(), cooldown_type := binary()}}.
check_and_consume_otp_quota(TxConn, DeviceIdHash, IpHmac, PhoneHmac) ->
    Scopes = [
        {<<"device">>, DeviceIdHash},
        {<<"ip">>, IpHmac},
        {<<"phone">>, PhoneHmac}
    ],
    case find_active_block(TxConn, Scopes) of
        {blocked, WaitSec, CooldownType} ->
            {error, rate_limited, #{wait_seconds => WaitSec, cooldown_type => CooldownType}};
        ok ->
            lists:foreach(fun({ScopeType, ScopeKey}) ->
                increment_scope(TxConn, ScopeType, ScopeKey)
            end, Scopes),
            {ok, #{resend_in => ?RESEND_WINDOW_SEC}}
    end.

find_active_block(_TxConn, []) ->
    ok;
find_active_block(TxConn, [{ScopeType, ScopeKey} | Rest]) ->
    {ok, _, Rows} = epgsql:equery(
        TxConn,
        "SELECT GREATEST(0, FLOOR(EXTRACT(EPOCH FROM (resend_unlock_at - NOW()))))::INT AS resend_wait, "
        "GREATEST(0, FLOOR(EXTRACT(EPOCH FROM (COALESCE(hour_cooldown_until, NOW()) - NOW()))))::INT AS hour_wait "
        "FROM rate_limit_buckets "
        "WHERE scope_type = $1 AND scope_key_hmac = $2 "
        "FOR UPDATE",
        [ScopeType, ScopeKey]
    ),
    case Rows of
        [{_ResendWait, HourWait}] when HourWait > 0 ->
            {blocked, HourWait, <<"cooldown_1h">>};
        [{ResendWait, _HourWait}] when ResendWait > 0 ->
            {blocked, ResendWait, <<"resend_60s">>};
        _ ->
            find_active_block(TxConn, Rest)
    end.

increment_scope(TxConn, ScopeType, ScopeKey) ->
    {ok, 1} = epgsql:equery(
        TxConn,
        "INSERT INTO rate_limit_buckets (scope_type, scope_key_hmac, send_count, resend_unlock_at, hour_cooldown_until, updated_at) "
        "VALUES ($1, $2, 1, NOW() + INTERVAL '60 seconds', NULL, NOW()) "
        "ON CONFLICT (scope_type, scope_key_hmac) DO UPDATE SET "
        "send_count = CASE "
        "  WHEN rate_limit_buckets.hour_cooldown_until IS NOT NULL AND rate_limit_buckets.hour_cooldown_until <= NOW() THEN 1 "
        "  ELSE rate_limit_buckets.send_count + 1 END, "
        "resend_unlock_at = NOW() + INTERVAL '60 seconds', "
        "hour_cooldown_until = CASE "
        "  WHEN (CASE WHEN rate_limit_buckets.hour_cooldown_until IS NOT NULL AND rate_limit_buckets.hour_cooldown_until <= NOW() THEN 1 ELSE rate_limit_buckets.send_count + 1 END) >= $3 "
        "  THEN NOW() + INTERVAL '1 hour' ELSE NULL END, "
        "updated_at = NOW()",
        [ScopeType, ScopeKey, ?MAX_SENDS_BEFORE_HOUR_COOLDOWN]
    ),
    ok.
