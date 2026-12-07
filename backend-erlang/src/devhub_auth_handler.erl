-module(devhub_auth_handler).
-export([init/2]).

init(Req0, State) ->
    case {cowboy_req:method(Req0), cowboy_req:path(Req0)} of
        {<<"GET">>, <<"/v1/health">>} ->
            reply_json(Req0, 200, #{<<"status">> => <<"ok">>}, State);
        _ ->
            init_authenticated_request(Req0, State)
    end.

init_authenticated_request(Req0, State) ->
    Path = cowboy_req:path(Req0),
    Method = cowboy_req:method(Req0),
    DeviceIdHash = cowboy_req:header(<<"x-device-id">>, Req0, <<>>),
    {PeerIp, _Port} = cowboy_req:peer(Req0),
    IpBin = list_to_binary(inet:ntoa(PeerIp)),
    IpHmac = devhub_crypto:hmac_hex(IpBin),

    {ok, BodyBin, Req1} = cowboy_req:read_body(Req0),
    case validate_device_header(DeviceIdHash) of
        false ->
            reply_json(Req1, 400, #{<<"error">> => <<"invalid_device_context">>}, State);
        true ->
            route_request(Method, Path, BodyBin, DeviceIdHash, IpHmac, Req1, State)
    end.

route_request(<<"GET">>, <<"/v1/health">>, _Body, _Dev, _Ip, Req, State) ->
    reply_json(Req, 200, #{<<"status">> => <<"ok">>}, State);

route_request(<<"POST">>, <<"/v1/auth/otp/request">>, BodyBin, DeviceIdHash, IpHmac, Req, State) ->
    case decode_json(BodyBin) of
        {ok, #{<<"phone_e164">> := Phone, <<"platform">> := Platform}} ->
            case is_valid_e164(Phone) andalso is_valid_platform(Platform) of
                false ->
                    reply_json(Req, 400, #{<<"error">> => <<"validation_failed">>}, State);
                true ->
                    PhoneHmac = devhub_crypto:hmac_hex(Phone),
                    PhoneCipher = devhub_crypto:encrypt_at_rest(Phone),
                    Result = devhub_db:with_rls_tx(<<>>, <<"auth_gateway">>, DeviceIdHash, fun(Tx) ->
                        upsert_device(Tx, DeviceIdHash, Platform),
                        case devhub_rate_limiter:check_and_consume_otp_quota(Tx, DeviceIdHash, IpHmac, PhoneHmac) of
                            {error, rate_limited, LimitMeta} ->
                                devhub_db:log_audit(Tx, null, DeviceIdHash, IpHmac, <<"/v1/auth/otp/request">>, <<"otp_request">>, <<"rate_limited">>),
                                {rate_limited, LimitMeta};
                            {ok, #{resend_in := ResendIn}} ->
                                ChallengeId = devhub_crypto:random_uuid(),
                                OtpCode = devhub_crypto:random_otp_6(),
                                OtpHash = devhub_crypto:hash_otp(OtpCode, ChallengeId),
                                {ok, 1} = epgsql:equery(
                                    Tx,
                                    "INSERT INTO otp_challenges (challenge_id, phone_hmac, device_id_hash, ip_hmac, otp_hash, expires_at) "
                                    "VALUES ($1::uuid, $2, $3, $4, $5, NOW() + INTERVAL '5 minutes')",
                                    [ChallengeId, PhoneHmac, DeviceIdHash, IpHmac, OtpHash]
                                ),
                                %% Dispatch OTP via configured SMS gateway using PhoneCipher decrypted in-memory only at dispatch boundary
                                _ = devhub_sms_gateway:dispatch(PhoneCipher, OtpCode),
                                devhub_db:log_audit(Tx, null, DeviceIdHash, IpHmac, <<"/v1/auth/otp/request">>, <<"otp_request">>, <<"dispatched">>),
                                {ok, ChallengeId, ResendIn}
                        end
                    end),
                    case Result of
                        {rate_limited, #{wait_seconds := Wait, cooldown_type := Type}} ->
                            reply_json(Req, 429, #{
                                <<"error">> => <<"rate_limited">>,
                                <<"wait_seconds">> => Wait,
                                <<"cooldown_type">> => Type
                            }, State);
                        {ok, ChallengeId, ResendIn} ->
                            reply_json(Req, 200, #{
                                <<"challenge_id">> => ChallengeId,
                                <<"resend_in_seconds">> => ResendIn
                            }, State)
                    end
            end;
        _ ->
            reply_json(Req, 400, #{<<"error">> => <<"bad_request">>}, State)
    end;

route_request(<<"POST">>, <<"/v1/auth/otp/verify">>, BodyBin, DeviceIdHash, IpHmac, Req, State) ->
    case decode_json(BodyBin) of
        {ok, #{<<"challenge_id">> := ChallengeId, <<"phone_e164">> := Phone, <<"otp_code">> := OtpCode}} ->
            case is_valid_e164(Phone) andalso is_valid_otp(OtpCode) of
                false ->
                    reply_json(Req, 400, #{<<"error">> => <<"validation_failed">>}, State);
                true ->
                    PhoneHmac = devhub_crypto:hmac_hex(Phone),
                    PhoneCipher = devhub_crypto:encrypt_at_rest(Phone),
                    Result = devhub_db:with_rls_tx(<<>>, <<"auth_gateway">>, DeviceIdHash, fun(Tx) ->
                        {ok, _, Rows} = epgsql:equery(
                            Tx,
                            "SELECT otp_hash, attempts_remaining FROM otp_challenges "
                            "WHERE challenge_id = $1::uuid AND phone_hmac = $2 AND device_id_hash = $3 "
                            "AND consumed_at IS NULL AND expires_at > NOW() FOR UPDATE",
                            [ChallengeId, PhoneHmac, DeviceIdHash]
                        ),
                        case Rows of
                            [{StoredHash, AttemptsLeft}] when AttemptsLeft > 0 ->
                                case devhub_crypto:verify_otp_hash(OtpCode, ChallengeId, StoredHash) of
                                    true ->
                                        {ok, 1} = epgsql:equery(Tx, "UPDATE otp_challenges SET consumed_at = NOW() WHERE challenge_id = $1::uuid", [ChallengeId]),
                                        {UserId, Role} = upsert_phone_user(Tx, PhoneHmac, PhoneCipher),
                                        {ok, 1} = epgsql:equery(Tx, "UPDATE user_devices SET user_id = $1::uuid, last_seen_at = NOW() WHERE device_id_hash = $2", [UserId, DeviceIdHash]),
                                        {ok, Session} = devhub_token_service:issue_device_bound_session(Tx, UserId, Role, DeviceIdHash),
                                        devhub_db:log_audit(Tx, UserId, DeviceIdHash, IpHmac, <<"/v1/auth/otp/verify">>, <<"otp_verify">>, <<"success">>),
                                        {ok, Session};
                                    false ->
                                        {ok, 1} = epgsql:equery(Tx, "UPDATE otp_challenges SET attempts_remaining = attempts_remaining - 1 WHERE challenge_id = $1::uuid", [ChallengeId]),
                                        devhub_db:log_audit(Tx, null, DeviceIdHash, IpHmac, <<"/v1/auth/otp/verify">>, <<"otp_verify">>, <<"invalid_code">>),
                                        {error, invalid_code}
                                end;
                            _ ->
                                devhub_db:log_audit(Tx, null, DeviceIdHash, IpHmac, <<"/v1/auth/otp/verify">>, <<"otp_verify">>, <<"expired_or_exhausted">>),
                                {error, challenge_expired}
                        end
                    end),
                    case Result of
                        {ok, Session} -> reply_json(Req, 200, Session, State);
                        {error, Reason} -> reply_json(Req, 401, #{<<"error">> => atom_to_binary(Reason)}, State)
                    end
            end;
        _ ->
            reply_json(Req, 400, #{<<"error">> => <<"bad_request">>}, State)
    end;

route_request(<<"POST">>, <<"/v1/auth/google/verify">>, BodyBin, DeviceIdHash, IpHmac, Req, State) ->
    case decode_json(BodyBin) of
        {ok, #{<<"id_token">> := IdToken, <<"platform">> := Platform}} ->
            case is_valid_platform(Platform) andalso byte_size(IdToken) > 32 of
                false ->
                    reply_json(Req, 400, #{<<"error">> => <<"validation_failed">>}, State);
                true ->
                    case devhub_google_verifier:verify_id_token(IdToken) of
                        {ok, #{sub := GoogleSub, email := Email}} ->
                            SubHmac = devhub_crypto:hmac_hex(GoogleSub),
                            EmailCipher = devhub_crypto:encrypt_at_rest(Email),
                            {ok, Session} = devhub_db:with_rls_tx(<<>>, <<"auth_gateway">>, DeviceIdHash, fun(Tx) ->
                                upsert_device(Tx, DeviceIdHash, Platform),
                                {UserId, Role} = upsert_google_user(Tx, SubHmac, EmailCipher),
                                {ok, 1} = epgsql:equery(Tx, "UPDATE user_devices SET user_id = $1::uuid, last_seen_at = NOW() WHERE device_id_hash = $2", [UserId, DeviceIdHash]),
                                {ok, S} = devhub_token_service:issue_device_bound_session(Tx, UserId, Role, DeviceIdHash),
                                devhub_db:log_audit(Tx, UserId, DeviceIdHash, IpHmac, <<"/v1/auth/google/verify">>, <<"google_verify">>, <<"success">>),
                                {ok, S}
                            end),
                            reply_json(Req, 200, Session, State);
                        {error, _} ->
                            reply_json(Req, 401, #{<<"error">> => <<"google_verification_failed">>}, State)
                    end
            end;
        _ ->
            reply_json(Req, 400, #{<<"error">> => <<"bad_request">>}, State)
    end;

route_request(<<"POST">>, <<"/v1/auth/token/refresh">>, BodyBin, DeviceIdHash, IpHmac, Req, State) ->
    case decode_json(BodyBin) of
        {ok, #{<<"refresh_token">> := RefreshToken}} ->
            Res = devhub_db:with_rls_tx(<<>>, <<"auth_gateway">>, DeviceIdHash, fun(Tx) ->
                case devhub_token_service:rotate_session(Tx, RefreshToken, DeviceIdHash) of
                    {ok, S} ->
                        devhub_db:log_audit(Tx, null, DeviceIdHash, IpHmac, <<"/v1/auth/token/refresh">>, <<"token_refresh">>, <<"success">>),
                        {ok, S};
                    {error, Reason} ->
                        devhub_db:log_audit(Tx, null, DeviceIdHash, IpHmac, <<"/v1/auth/token/refresh">>, <<"token_refresh">>, atom_to_binary(Reason)),
                        {error, Reason}
                end
            end),
            case Res of
                {ok, S} -> reply_json(Req, 200, S, State);
                {error, _} -> reply_json(Req, 401, #{<<"error">> => <<"unauthorized">>}, State)
            end;
        _ ->
            reply_json(Req, 400, #{<<"error">> => <<"bad_request">>}, State)
    end;

route_request(<<"POST">>, <<"/v1/auth/logout">>, _BodyBin, DeviceIdHash, IpHmac, Req, State) ->
    case cowboy_req:header(<<"authorization">>, Req, <<>>) of
        <<"Bearer ", AccessToken/binary>> ->
            Res = devhub_db:with_rls_tx(<<>>, <<"auth_gateway">>, DeviceIdHash, fun(Tx) ->
                case devhub_token_service:verify_request_token(Tx, AccessToken, DeviceIdHash) of
                    {ok, #{user_id := UserId, role := Role}} ->
                        ok = devhub_token_service:require_role(Role, [<<"member">>, <<"moderator">>, <<"admin">>]),
                        ok = devhub_token_service:revoke_all_user_device_sessions(Tx, UserId, DeviceIdHash, <<"user_logout">>),
                        devhub_db:log_audit(Tx, UserId, DeviceIdHash, IpHmac, <<"/v1/auth/logout">>, <<"logout">>, <<"revoked">>),
                        ok;
                    {error, Reason} ->
                        {error, Reason}
                end
            end),
            case Res of
                ok -> reply_json(Req, 200, #{<<"revoked">> => true}, State);
                {error, _} -> reply_json(Req, 401, #{<<"error">> => <<"unauthorized">>}, State)
            end;
        _ ->
            reply_json(Req, 401, #{<<"error">> => <<"missing_bearer_token">>}, State)
    end;

route_request(_Method, _Path, _Body, _Dev, _Ip, Req, State) ->
    reply_json(Req, 404, #{<<"error">> => <<"not_found">>}, State).

upsert_device(Tx, DeviceIdHash, Platform) ->
    {ok, 1} = epgsql:equery(
        Tx,
        "INSERT INTO user_devices (device_id_hash, platform) VALUES ($1, $2) "
        "ON CONFLICT (device_id_hash) DO UPDATE SET last_seen_at = NOW()",
        [DeviceIdHash, Platform]
    ).

upsert_phone_user(Tx, PhoneHmac, PhoneCipher) ->
    {ok, _, _Columns, Rows} = epgsql:equery(
        Tx,
        "INSERT INTO users (phone_hmac, phone_ciphertext, role) VALUES ($1, $2, 'member') "
        "ON CONFLICT (phone_hmac) DO UPDATE SET updated_at = NOW() "
        "RETURNING user_id::text, role",
        [PhoneHmac, PhoneCipher]
    ),
    hd(Rows).

upsert_google_user(Tx, SubHmac, EmailCipher) ->
    {ok, _, _Columns, Rows} = epgsql:equery(
        Tx,
        "INSERT INTO users (google_sub_hmac, email_ciphertext, role) VALUES ($1, $2, 'member') "
        "ON CONFLICT (google_sub_hmac) DO UPDATE SET email_ciphertext = EXCLUDED.email_ciphertext, updated_at = NOW() "
        "RETURNING user_id::text, role",
        [SubHmac, EmailCipher]
    ),
    hd(Rows).

validate_device_header(H) ->
    byte_size(H) =:= 64 andalso re:run(H, "^[a-f0-9]{64}$", [{capture, none}]) =:= match.

is_valid_e164(P) ->
    re:run(P, "^\\+[1-9][0-9]{5,14}$", [{capture, none}]) =:= match.

is_valid_otp(Code) ->
    re:run(Code, "^[0-9]{6}$", [{capture, none}]) =:= match.

is_valid_platform(P) ->
    lists:member(P, [<<"android">>, <<"ios">>, <<"ipados">>, <<"watchos">>]).

decode_json(Bin) ->
    try {ok, jsx:decode(Bin, [return_maps])} catch _:_ -> error end.

reply_json(Req0, Status, Map, State) ->
    Body = jsx:encode(Map),
    Req = cowboy_req:reply(Status, #{
        <<"content-type">> => <<"application/json; charset=utf-8">>,
        <<"cache-control">> => <<"no-store">>,
        <<"x-content-type-options">> => <<"nosniff">>
    }, Body, Req0),
    {ok, Req, State}.
