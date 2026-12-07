-module(devhub_token_service).
-export([
    issue_device_bound_session/4,
    verify_request_token/3,
    rotate_session/3,
    revoke_all_user_device_sessions/4,
    require_role/2
]).

-define(ACCESS_TTL_SEC, 900).
-define(REFRESH_TTL_SEC, 2592000).

%% Atomically revokes old tokens for (UserId, DeviceIdHash), records JTIs in revoked_tokens,
%% and issues a fresh device-bound access JWT + rotating refresh token.
issue_device_bound_session(TxConn, UserId, Role, DeviceIdHash) ->
    ok = revoke_all_user_device_sessions(TxConn, UserId, DeviceIdHash, <<"superseded_by_new_login">>),
    {ok, AccessToken, AccessJti} = devhub_crypto:sign_jwt(UserId, Role, DeviceIdHash, ?ACCESS_TTL_SEC),
    RefreshToken = base64:encode(crypto:strong_rand_bytes(48)),
    RefreshHash = devhub_crypto:hash_token(RefreshToken),
    {ok, 1} = epgsql:equery(
        TxConn,
        "INSERT INTO sessions (user_id, device_id_hash, access_jti, refresh_token_hash, role_snapshot, expires_at) "
        "VALUES ($1::uuid, $2, $3::uuid, $4, $5, NOW() + INTERVAL '30 days')",
        [UserId, DeviceIdHash, AccessJti, RefreshHash, Role]
    ),
    {ok, #{
        access_token => AccessToken,
        refresh_token => RefreshToken,
        expires_in => ?ACCESS_TTL_SEC,
        role => Role,
        device_bound => true
    }}.

%% Verifies JWT signature, expiry, device binding, non-revocation, and active session row.
verify_request_token(TxConn, AccessToken, RequestDeviceIdHash) ->
    case devhub_crypto:verify_jwt(AccessToken) of
        {ok, Claims} ->
            TokenDevice = maps:get(<<"device_id">>, Claims, <<>>),
            UserId = maps:get(<<"sub">>, Claims, <<>>),
            Jti = maps:get(<<"jti">>, Claims, <<>>),
            Role = maps:get(<<"role">>, Claims, <<"member">>),
            case devhub_crypto:constant_time_eq(TokenDevice, RequestDeviceIdHash) of
                false ->
                    {error, device_mismatch};
                true ->
                    {ok, _, RevRows} = epgsql:equery(
                        TxConn,
                        "SELECT 1 FROM revoked_tokens WHERE jti = $1::uuid",
                        [Jti]
                    ),
                    case RevRows of
                        [_ | _] ->
                            {error, token_revoked};
                        [] ->
                            {ok, _, SessRows} = epgsql:equery(
                                TxConn,
                                "SELECT role_snapshot FROM sessions "
                                "WHERE access_jti = $1::uuid AND user_id = $2::uuid "
                                "AND device_id_hash = $3 AND revoked_at IS NULL AND expires_at > NOW()",
                                [Jti, UserId, RequestDeviceIdHash]
                            ),
                            case SessRows of
                                [{DbRole}] -> {ok, #{user_id => UserId, role => DbRole, jti => Jti}};
                                [] -> {error, session_not_active}
                            end
                    end
            end;
        {error, Reason} ->
            {error, Reason}
    end.

rotate_session(TxConn, RefreshToken, RequestDeviceIdHash) ->
    RefreshHash = devhub_crypto:hash_token(RefreshToken),
    {ok, _, Rows} = epgsql:equery(
        TxConn,
        "SELECT session_id::text, user_id::text, device_id_hash, role_snapshot "
        "FROM sessions "
        "WHERE refresh_token_hash = $1 AND revoked_at IS NULL AND expires_at > NOW() "
        "FOR UPDATE",
        [RefreshHash]
    ),
    case Rows of
        [{_SessId, UserId, StoredDevice, Role}] ->
            case devhub_crypto:constant_time_eq(StoredDevice, RequestDeviceIdHash) of
                false ->
                    %% Potential stolen refresh token used on another device: revoke all!
                    ok = revoke_all_user_device_sessions(TxConn, UserId, StoredDevice, <<"device_mismatch_reuse_detected">>),
                    {error, device_mismatch};
                true ->
                    issue_device_bound_session(TxConn, UserId, Role, RequestDeviceIdHash)
            end;
        [] ->
            {error, invalid_refresh_token}
    end.

revoke_all_user_device_sessions(TxConn, UserId, DeviceIdHash, Reason) ->
    {ok, _, OldRows} = epgsql:equery(
        TxConn,
        "UPDATE sessions SET revoked_at = NOW() "
        "WHERE user_id = $1::uuid AND device_id_hash = $2 AND revoked_at IS NULL "
        "RETURNING access_jti::text",
        [UserId, DeviceIdHash]
    ),
    lists:foreach(fun({Jti}) ->
        {ok, 1} = epgsql:equery(
            TxConn,
            "INSERT INTO revoked_tokens (jti, user_id, device_id_hash, reason) "
            "VALUES ($1::uuid, $2::uuid, $3, $4) ON CONFLICT (jti) DO NOTHING",
            [Jti, UserId, DeviceIdHash, Reason]
        )
    end, OldRows),
    ok.

require_role(ActualRole, AllowedRoles) ->
    case lists:member(ActualRole, AllowedRoles) of
        true -> ok;
        false -> {error, forbidden_role}
    end.
