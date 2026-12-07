-module(devhub_user_profile_handler).
-export([init/2]).

init(Req0, State) ->
    Path = cowboy_req:path(Req0),
    Method = cowboy_req:method(Req0),
    DeviceIdHash = cowboy_req:header(<<"x-device-id">>, Req0, <<>>),
    {PeerIp, _Port} = cowboy_req:peer(Req0),
    IpHmac = devhub_crypto:hmac_hex(list_to_binary(inet:ntoa(PeerIp))),

    case cowboy_req:header(<<"authorization">>, Req0, <<>>) of
        <<"Bearer ", AccessToken/binary>> ->
            {ok, BodyBin, Req1} = read_full_body(Req0, <<>>),
            AuthCheck = devhub_db:with_rls_tx(<<>>, <<"auth_gateway">>, DeviceIdHash, fun(Tx) ->
                devhub_token_service:verify_request_token(Tx, AccessToken, DeviceIdHash)
            end),
            case AuthCheck of
                {ok, #{user_id := UserId, role := Role}} ->
                    ok = devhub_token_service:require_role(Role, [<<"member">>, <<"moderator">>, <<"admin">>]),
                    handle_authenticated(Method, Path, BodyBin, UserId, Role, DeviceIdHash, IpHmac, Req1, State);
                {error, _} ->
                    reply_json(Req1, 401, #{<<"error">> => <<"unauthorized">>}, State)
            end;
        _ ->
            reply_json(Req0, 401, #{<<"error">> => <<"missing_bearer_token">>}, State)
    end.

handle_authenticated(<<"GET">>, <<"/v1/users/by-username/", Rest/binary>>, _Body, ViewerId, _Role, DeviceIdHash, _Ip, Req, State) ->
    case binary:split(Rest, <<"/">>) of
        [RawUsername, <<"profile">>] ->
            CleanUsername = sanitize_username(RawUsername),
            case byte_size(CleanUsername) >= 4 of
                false ->
                    reply_json(Req, 404, #{<<"error">> => <<"not_found">>}, State);
                true ->
                    Outcome = devhub_db:with_rls_tx(ViewerId, <<"auth_gateway">>, DeviceIdHash, fun(Tx) ->
                        case epgsql:equery(Tx, "SELECT user_id::text FROM user_profiles WHERE username = $1 LIMIT 1", [CleanUsername]) of
                            {ok, _, [{TargetId}]} -> load_public_profile_tx(Tx, ViewerId, TargetId);
                            _ -> {error, not_found}
                        end
                    end),
                    reply_profile_outcome(Outcome, Req, State)
            end;
        _ ->
            reply_json(Req, 404, #{<<"error">> => <<"not_found">>}, State)
    end;

handle_authenticated(<<"GET">>, <<"/v1/profile/background/", Rest/binary>>, _Body, ViewerId, _Role, DeviceIdHash, _Ip, Req, State) ->
    case binary:split(Rest, <<"/">>) of
        [TargetId, SlotBin] ->
            case {is_valid_uuid(TargetId), parse_slot(SlotBin)} of
                {true, {ok, Slot}} ->
                    MediaRes = devhub_db:with_rls_tx(ViewerId, <<"auth_gateway">>, DeviceIdHash, fun(Tx) ->
                        load_authorized_background(Tx, ViewerId, TargetId, Slot)
                    end),
                    case MediaRes of
                        {ok, Mime, Bytes} ->
                            Req2 = cowboy_req:reply(200, #{
                                <<"content-type">> => Mime,
                                <<"cache-control">> => <<"private, max-age=300">>,
                                <<"x-content-type-options">> => <<"nosniff">>
                            }, Bytes, Req),
                            {ok, Req2, State};
                        {error, _} ->
                            reply_json(Req, 404, #{<<"error">> => <<"not_found">>}, State)
                    end;
                _ ->
                    reply_json(Req, 400, #{<<"error">> => <<"bad_request">>}, State)
            end;
        _ ->
            reply_json(Req, 404, #{<<"error">> => <<"not_found">>}, State)
    end;

handle_authenticated(<<"GET">>, <<"/v1/users/", Rest/binary>>, _Body, ViewerId, _Role, DeviceIdHash, _Ip, Req, State) ->
    case binary:split(Rest, <<"/">>) of
        [TargetId, <<"profile">>] ->
            case is_valid_uuid(TargetId) of
                false -> reply_json(Req, 400, #{<<"error">> => <<"invalid_user_id">>}, State);
                true ->
                    Outcome = devhub_db:with_rls_tx(ViewerId, <<"auth_gateway">>, DeviceIdHash, fun(Tx) ->
                        load_public_profile_tx(Tx, ViewerId, TargetId)
                    end),
                    reply_profile_outcome(Outcome, Req, State)
            end;
        [TargetId, <<"connections">>] ->
            case is_valid_uuid(TargetId) of
                false -> reply_json(Req, 400, #{<<"error">> => <<"invalid_user_id">>}, State);
                true ->
                    Qs = cowboy_req:parse_qs(Req),
                    Type = enum_val(proplists:get_value(<<"type">>, Qs, <<"followers">>),
                        [<<"followers">>, <<"following">>, <<"subscribers">>], <<"followers">>),
                    Outcome = devhub_db:with_rls_tx(ViewerId, <<"auth_gateway">>, DeviceIdHash, fun(Tx) ->
                        load_connections_tx(Tx, ViewerId, TargetId, Type)
                    end),
                    case Outcome of
                        {ok, Allowed, List} ->
                            reply_json(Req, 200, #{<<"allowed">> => Allowed, <<"users">> => List}, State);
                        {error, blocked} ->
                            reply_json(Req, 403, #{<<"error">> => <<"forbidden">>}, State);
                        {error, not_found} ->
                            reply_json(Req, 404, #{<<"error">> => <<"not_found">>}, State)
                    end
            end;
        _ ->
            reply_json(Req, 404, #{<<"error">> => <<"not_found">>}, State)
    end;

handle_authenticated(<<"PUT">>, <<"/v1/users/", Rest/binary>>, BodyBin, ViewerId, _Role, DeviceIdHash, IpHmac, Req, State) ->
    case binary:split(Rest, <<"/">>) of
        [TargetId, <<"nickname">>] ->
            case {is_valid_uuid(TargetId), TargetId =/= ViewerId, decode_json(BodyBin)} of
                {true, true, {ok, #{<<"nickname">> := RawNick}}} when is_binary(RawNick) ->
                    CleanNick = sanitize_text(RawNick, 40),
                    Res = devhub_db:with_rls_tx(ViewerId, <<"auth_gateway">>, DeviceIdHash, fun(Tx) ->
                        update_nickname_tx(Tx, ViewerId, TargetId, CleanNick)
                    end),
                    case Res of
                        {ok, SavedNick} ->
                            log_audit(ViewerId, DeviceIdHash, IpHmac, <<"nickname_update">>, <<"ok">>),
                            reply_json(Req, 200, #{<<"target_user_id">> => TargetId, <<"nickname">> => SavedNick}, State);
                        {error, blocked} ->
                            reply_json(Req, 403, #{<<"error">> => <<"forbidden">>}, State);
                        {error, not_found} ->
                            reply_json(Req, 404, #{<<"error">> => <<"not_found">>}, State)
                    end;
                _ ->
                    reply_json(Req, 400, #{<<"error">> => <<"bad_request">>}, State)
            end;
        _ ->
            reply_json(Req, 404, #{<<"error">> => <<"not_found">>}, State)
    end;

handle_authenticated(<<"POST">>, <<"/v1/users/", Rest/binary>>, BodyBin, ViewerId, _Role, DeviceIdHash, IpHmac, Req, State) ->
    case binary:split(Rest, <<"/">>) of
        [TargetId, <<"block">>] ->
            case {is_valid_uuid(TargetId), TargetId =/= ViewerId} of
                {true, true} ->
                    Res = devhub_db:with_rls_tx(ViewerId, <<"auth_gateway">>, DeviceIdHash, fun(Tx) ->
                        block_user_tx(Tx, ViewerId, TargetId)
                    end),
                    case Res of
                        {ok, BlockedRow} ->
                            log_audit(ViewerId, DeviceIdHash, IpHmac, <<"block_user">>, <<"ok">>),
                            reply_json(Req, 200, BlockedRow, State);
                        {error, not_found} ->
                            reply_json(Req, 404, #{<<"error">> => <<"not_found">>}, State)
                    end;
                _ ->
                    reply_json(Req, 400, #{<<"error">> => <<"bad_request">>}, State)
            end;
        [TargetId, <<"report">>] ->
            case {is_valid_uuid(TargetId), TargetId =/= ViewerId, decode_json(BodyBin)} of
                {true, true, {ok, Payload}} ->
                    Reason = enum_val(maps:get(<<"reason">>, Payload, <<"">>),
                        [<<"spam">>, <<"harassment">>, <<"impersonation">>, <<"inappropriate">>, <<"scam">>, <<"other">>],
                        <<"invalid">>),
                    Details = sanitize_text(maps:get(<<"details">>, Payload, <<>>), 1000),
                    case {Reason =/= <<"invalid">>, (Reason =/= <<"other">>) orelse (byte_size(Details) >= 5)} of
                        {true, true} ->
                            Res = devhub_db:with_rls_tx(ViewerId, <<"auth_gateway">>, DeviceIdHash, fun(Tx) ->
                                report_user_tx(Tx, ViewerId, TargetId, Reason, Details, DeviceIdHash, IpHmac)
                            end),
                            case Res of
                                {ok, ReportMap} ->
                                    log_audit(ViewerId, DeviceIdHash, IpHmac, <<"report_user">>, <<"submitted">>),
                                    reply_json(Req, 201, ReportMap, State);
                                {error, rate_limited} ->
                                    reply_json(Req, 429, #{<<"error">> => <<"rate_limited">>}, State);
                                {error, not_found} ->
                                    reply_json(Req, 404, #{<<"error">> => <<"not_found">>}, State)
                            end;
                        _ ->
                            reply_json(Req, 400, #{<<"error">> => <<"invalid_report">>}, State)
                    end;
                _ ->
                    reply_json(Req, 400, #{<<"error">> => <<"bad_request">>}, State)
            end;
        _ ->
            reply_json(Req, 404, #{<<"error">> => <<"not_found">>}, State)
    end;

handle_authenticated(_Method, _Path, _Body, _ViewerId, _Role, _Dev, _Ip, Req, State) ->
    reply_json(Req, 404, #{<<"error">> => <<"not_found">>}, State).

reply_profile_outcome({ok, Map}, Req, State) ->
    reply_json(Req, 200, Map, State);
reply_profile_outcome({error, blocked}, Req, State) ->
    reply_json(Req, 403, #{<<"error">> => <<"forbidden">>}, State);
reply_profile_outcome({error, restricted}, Req, State) ->
    reply_json(Req, 403, #{<<"error">> => <<"profile_private">>}, State);
reply_profile_outcome({error, not_found}, Req, State) ->
    reply_json(Req, 404, #{<<"error">> => <<"not_found">>}, State).

load_public_profile_tx(Tx, ViewerId, TargetId) ->
    case is_blocked_pair(Tx, ViewerId, TargetId) of
        true ->
            {error, blocked};
        false ->
            {ok, _, Rows} = epgsql:equery(
                Tx,
                "SELECT "
                "  u.user_id::text, "
                "  p.display_name_cipher, "
                "  p.username, "
                "  u.email_ciphertext, "
                "  p.country_iso, "
                "  p.bio_cipher, "
                "  COALESCE(p.followers_count, 0)::int, "
                "  COALESCE(p.following_count, 0)::int, "
                "  COALESCE(p.subscribers_count, 0)::int, "
                "  EXISTS(SELECT 1 FROM user_follows WHERE follower_id = $1::uuid AND followee_id = u.user_id) AS i_follow, "
                "  EXISTS(SELECT 1 FROM user_follows WHERE follower_id = u.user_id AND followee_id = $1::uuid) AS they_follow, "
                "  EXISTS(SELECT 1 FROM profile_media pm WHERE pm.user_id = u.user_id AND pm.media_kind = 'avatar' AND pm.slot_index = 0) AS has_avatar, "
                "  COALESCE(us.who_view_profile, 'anyone'), "
                "  COALESCE(us.who_see_followers, 'anyone'), "
                "  COALESCE(us.who_see_subscribers, 'anyone'), "
                "  un.nickname_cipher "
                "FROM users u "
                "LEFT JOIN user_profiles p ON p.user_id = u.user_id "
                "LEFT JOIN user_settings us ON us.user_id = u.user_id "
                "LEFT JOIN user_nicknames un ON un.viewer_user_id = $1::uuid AND un.target_user_id = u.user_id "
                "WHERE u.user_id = $2::uuid LIMIT 1",
                [ViewerId, TargetId]
            ),
            case Rows of
                [] ->
                    {error, not_found};
                [{Uid, NameC, Username, EmailC, CountryIso, BioC, FollowersCnt, FollowingCnt, SubscribersCnt,
                  IFollow, TheyFollow, HasAvatar, WhoView, WhoFol, WhoSub, NickC}] ->
                    IsSelf = (ViewerId =:= Uid),
                    IsFriends = IFollow andalso TheyFollow,
                    CanViewProfile = IsSelf orelse check_audience(WhoView, IsFriends),
                    case CanViewProfile of
                        false ->
                            {error, restricted};
                        true ->
                            {ok, _, BgRows} = epgsql:equery(
                                Tx,
                                "SELECT slot_index FROM profile_media "
                                "WHERE user_id = $1::uuid AND media_kind = 'background' "
                                "ORDER BY slot_index ASC LIMIT 5",
                                [Uid]
                            ),
                            BgUrls = [begin
                                SlotBin = integer_to_binary(S),
                                <<"/v1/profile/background/", Uid/binary, "/", SlotBin/binary>>
                            end || {S} <- BgRows],
                            RealName = resolve_display_name(NameC, EmailC),
                            SafeUsername = case Username of null -> fallback_username(Uid); U -> U end,
                            Bio = case BioC of null -> <<>>; _ -> devhub_crypto:decrypt_at_rest(BioC) end,
                            Nickname = case NickC of null -> null; _ -> devhub_crypto:decrypt_at_rest(NickC) end,
                            AvatarUrl = case HasAvatar of
                                true -> <<"/v1/profile/avatar/", Uid/binary>>;
                                false -> null
                            end,
                            {ok, #{
                                <<"user_id">> => Uid,
                                <<"display_name">> => RealName,
                                <<"nickname">> => Nickname,
                                <<"username">> => SafeUsername,
                                <<"country_iso">> => case CountryIso of null -> <<"US">>; C -> C end,
                                <<"bio">> => Bio,
                                <<"followers_count">> => FollowersCnt,
                                <<"following_count">> => FollowingCnt,
                                <<"subscribers_count">> => SubscribersCnt,
                                <<"avatar_url">> => AvatarUrl,
                                <<"background_urls">> => BgUrls,
                                <<"i_follow_them">> => IFollow,
                                <<"they_follow_me">> => TheyFollow,
                                <<"relationship_state">> => resolve_relationship(IFollow, TheyFollow),
                                <<"can_see_followers">> => IsSelf orelse check_audience(WhoFol, IsFriends),
                                <<"can_see_following">> => IsSelf orelse check_audience(WhoFol, IsFriends),
                                <<"can_see_subscribers">> => IsSelf orelse check_audience(WhoSub, IsFriends),
                                <<"is_self">> => IsSelf
                            }}
                    end
            end
    end.

load_connections_tx(Tx, ViewerId, TargetId, Type) ->
    case is_blocked_pair(Tx, ViewerId, TargetId) of
        true ->
            {error, blocked};
        false ->
            {ok, _, TargetRows} = epgsql:equery(
                Tx,
                "SELECT "
                "  COALESCE(us.who_see_followers, 'anyone'), "
                "  COALESCE(us.who_see_subscribers, 'anyone'), "
                "  EXISTS(SELECT 1 FROM user_follows WHERE follower_id = $1::uuid AND followee_id = u.user_id), "
                "  EXISTS(SELECT 1 FROM user_follows WHERE follower_id = u.user_id AND followee_id = $1::uuid) "
                "FROM users u "
                "LEFT JOIN user_settings us ON us.user_id = u.user_id "
                "WHERE u.user_id = $2::uuid LIMIT 1",
                [ViewerId, TargetId]
            ),
            case TargetRows of
                [] ->
                    {error, not_found};
                [{WhoFol, WhoSub, IFollowTarget, TheyFollowViewer}] ->
                    IsSelf = (ViewerId =:= TargetId),
                    IsFriends = IFollowTarget andalso TheyFollowViewer,
                    Allowed = IsSelf orelse case Type of
                        <<"subscribers">> -> check_audience(WhoSub, IsFriends);
                        _ -> check_audience(WhoFol, IsFriends)
                    end,
                    case Allowed of
                        false ->
                            {ok, false, []};
                        true ->
                            Sql = case Type of
                                <<"followers">> ->
                                    "SELECT u.user_id::text, p.display_name_cipher, p.username, u.email_ciphertext, "
                                    "  EXISTS(SELECT 1 FROM user_follows uf1 WHERE uf1.follower_id = $1::uuid AND uf1.followee_id = u.user_id), "
                                    "  EXISTS(SELECT 1 FROM user_follows uf2 WHERE uf2.follower_id = u.user_id AND uf2.followee_id = $1::uuid), "
                                    "  EXISTS(SELECT 1 FROM profile_media pm WHERE pm.user_id = u.user_id AND pm.media_kind = 'avatar' AND pm.slot_index = 0), "
                                    "  extract(epoch from u.created_at)::bigint "
                                    "FROM user_follows f "
                                    "JOIN users u ON u.user_id = f.follower_id "
                                    "LEFT JOIN user_profiles p ON p.user_id = u.user_id "
                                    "WHERE f.followee_id = $2::uuid "
                                    "  AND NOT EXISTS (SELECT 1 FROM blocked_accounts b WHERE (b.blocker_user_id = $1::uuid AND b.blocked_user_id = u.user_id) OR (b.blocker_user_id = u.user_id AND b.blocked_user_id = $1::uuid)) "
                                    "ORDER BY f.created_at DESC LIMIT 200";
                                <<"following">> ->
                                    "SELECT u.user_id::text, p.display_name_cipher, p.username, u.email_ciphertext, "
                                    "  EXISTS(SELECT 1 FROM user_follows uf1 WHERE uf1.follower_id = $1::uuid AND uf1.followee_id = u.user_id), "
                                    "  EXISTS(SELECT 1 FROM user_follows uf2 WHERE uf2.follower_id = u.user_id AND uf2.followee_id = $1::uuid), "
                                    "  EXISTS(SELECT 1 FROM profile_media pm WHERE pm.user_id = u.user_id AND pm.media_kind = 'avatar' AND pm.slot_index = 0), "
                                    "  extract(epoch from u.created_at)::bigint "
                                    "FROM user_follows f "
                                    "JOIN users u ON u.user_id = f.followee_id "
                                    "LEFT JOIN user_profiles p ON p.user_id = u.user_id "
                                    "WHERE f.follower_id = $2::uuid "
                                    "  AND NOT EXISTS (SELECT 1 FROM blocked_accounts b WHERE (b.blocker_user_id = $1::uuid AND b.blocked_user_id = u.user_id) OR (b.blocker_user_id = u.user_id AND b.blocked_user_id = $1::uuid)) "
                                    "ORDER BY f.created_at DESC LIMIT 200";
                                <<"subscribers">> ->
                                    "SELECT u.user_id::text, p.display_name_cipher, p.username, u.email_ciphertext, "
                                    "  EXISTS(SELECT 1 FROM user_follows uf1 WHERE uf1.follower_id = $1::uuid AND uf1.followee_id = u.user_id), "
                                    "  EXISTS(SELECT 1 FROM user_follows uf2 WHERE uf2.follower_id = u.user_id AND uf2.followee_id = $1::uuid), "
                                    "  EXISTS(SELECT 1 FROM profile_media pm WHERE pm.user_id = u.user_id AND pm.media_kind = 'avatar' AND pm.slot_index = 0), "
                                    "  extract(epoch from u.created_at)::bigint "
                                    "FROM user_subscriptions s "
                                    "JOIN users u ON u.user_id = s.subscriber_id "
                                    "LEFT JOIN user_profiles p ON p.user_id = u.user_id "
                                    "WHERE s.creator_id = $2::uuid "
                                    "  AND NOT EXISTS (SELECT 1 FROM blocked_accounts b WHERE (b.blocker_user_id = $1::uuid AND b.blocked_user_id = u.user_id) OR (b.blocker_user_id = u.user_id AND b.blocked_user_id = $1::uuid)) "
                                    "ORDER BY s.created_at DESC LIMIT 200"
                            end,
                            {ok, _, Rows} = epgsql:equery(Tx, Sql, [ViewerId, TargetId]),
                            Users = [begin
                                Name = resolve_display_name(NameC, EmailC),
                                Handle = case Un of null -> fallback_username(Uid); U -> U end,
                                AvatarUrl = case HasAvatar of
                                    true -> <<"/v1/profile/avatar/", Uid/binary>>;
                                    false -> null
                                end,
                                #{
                                    <<"user_id">> => Uid,
                                    <<"display_name">> => Name,
                                    <<"username">> => Handle,
                                    <<"avatar_url">> => AvatarUrl,
                                    <<"i_follow_them">> => IFol,
                                    <<"they_follow_me">> => TFol,
                                    <<"relationship_state">> => resolve_relationship(IFol, TFol),
                                    <<"joined_at">> => JoinedAt
                                }
                            end || {Uid, NameC, Un, EmailC, IFol, TFol, HasAvatar, JoinedAt} <- Rows],
                            {ok, true, Users}
                    end
            end
    end.

update_nickname_tx(Tx, ViewerId, TargetId, CleanNick) ->
    case is_blocked_pair(Tx, ViewerId, TargetId) of
        true -> {error, blocked};
        false ->
            {ok, _, Exists} = epgsql:equery(Tx, "SELECT 1 FROM users WHERE user_id = $1::uuid", [TargetId]),
            case Exists of
                [] -> {error, not_found};
                [_] ->
                    case CleanNick of
                        <<>> ->
                            {ok, _} = epgsql:equery(
                                Tx,
                                "DELETE FROM user_nicknames WHERE viewer_user_id = $1::uuid AND target_user_id = $2::uuid",
                                [ViewerId, TargetId]
                            ),
                            {ok, null};
                        _ ->
                            Cipher = devhub_crypto:encrypt_at_rest(CleanNick),
                            {ok, _} = epgsql:equery(
                                Tx,
                                "INSERT INTO user_nicknames (viewer_user_id, target_user_id, nickname_cipher) "
                                "VALUES ($1::uuid, $2::uuid, $3) "
                                "ON CONFLICT (viewer_user_id, target_user_id) DO UPDATE "
                                "SET nickname_cipher = EXCLUDED.nickname_cipher, updated_at = NOW()",
                                [ViewerId, TargetId, Cipher]
                            ),
                            {ok, CleanNick}
                    end
            end
    end.

block_user_tx(Tx, ViewerId, TargetId) ->
    {ok, _, TargetRows} = epgsql:equery(
        Tx,
        "SELECT p.display_name_cipher, p.username, u.email_ciphertext "
        "FROM users u LEFT JOIN user_profiles p ON p.user_id = u.user_id WHERE u.user_id = $1::uuid LIMIT 1",
        [TargetId]
    ),
    case TargetRows of
        [] ->
            {error, not_found};
        [{NameC, Un, EmailC}] ->
            DisplayName = resolve_display_name(NameC, EmailC),
            Username = case Un of null -> fallback_username(TargetId); U -> U end,
            {ok, _} = epgsql:equery(
                Tx,
                "INSERT INTO blocked_accounts (blocker_user_id, blocked_user_id, blocked_username, blocked_display_name) "
                "VALUES ($1::uuid, $2::uuid, $3, $4) "
                "ON CONFLICT (blocker_user_id, blocked_user_id) DO NOTHING",
                [ViewerId, TargetId, Username, DisplayName]
            ),
            %% Remove all follows & subscriptions between the pair immediately
            {ok, _} = epgsql:equery(
                Tx,
                "DELETE FROM user_follows WHERE (follower_id = $1::uuid AND followee_id = $2::uuid) "
                "OR (follower_id = $2::uuid AND followee_id = $1::uuid)",
                [ViewerId, TargetId]
            ),
            {ok, _} = epgsql:equery(
                Tx,
                "DELETE FROM user_subscriptions WHERE (subscriber_id = $1::uuid AND creator_id = $2::uuid) "
                "OR (subscriber_id = $2::uuid AND creator_id = $1::uuid)",
                [ViewerId, TargetId]
            ),
            _ = recompute_counts(Tx, ViewerId),
            _ = recompute_counts(Tx, TargetId),
            NowSec = erlang:system_time(second),
            {ok, #{
                <<"blocked_user_id">> => TargetId,
                <<"username">> => Username,
                <<"display_name">> => DisplayName,
                <<"blocked_at">> => NowSec
            }}
    end.

report_user_tx(Tx, ViewerId, TargetId, Reason, Details, DeviceIdHash, IpHmac) ->
    {ok, _, Exists} = epgsql:equery(Tx, "SELECT 1 FROM users WHERE user_id = $1::uuid", [TargetId]),
    case Exists of
        [] -> {error, not_found};
        [_] ->
            {ok, _, [{RecentCnt}]} = epgsql:equery(
                Tx,
                "SELECT COUNT(*)::int FROM user_reports "
                "WHERE reporter_user_id = $1::uuid AND created_at > NOW() - INTERVAL '10 minutes'",
                [ViewerId]
            ),
            case RecentCnt >= 5 of
                true -> {error, rate_limited};
                false ->
                    DetailsC = devhub_crypto:encrypt_at_rest(Details),
                    {ok, _, [{ReportId, Status, Ts}]} = epgsql:equery(
                        Tx,
                        "INSERT INTO user_reports (reporter_user_id, target_user_id, reason_category, details_cipher, device_id_hash, ip_hmac) "
                        "VALUES ($1::uuid, $2::uuid, $3, $4, $5, $6) "
                        "RETURNING report_id::text, status, extract(epoch from created_at)::bigint",
                        [ViewerId, TargetId, Reason, DetailsC, DeviceIdHash, IpHmac]
                    ),
                    {ok, #{
                        <<"report_id">> => ReportId,
                        <<"target_user_id">> => TargetId,
                        <<"reason">> => Reason,
                        <<"status">> => Status,
                        <<"created_at">> => Ts
                    }}
            end
    end.

load_authorized_background(Tx, ViewerId, TargetId, Slot) ->
    case is_blocked_pair(Tx, ViewerId, TargetId) of
        true -> {error, forbidden};
        false ->
            {ok, _, Rows} = epgsql:equery(
                Tx,
                "SELECT pm.storage_filename, pm.mime_type "
                "FROM profile_media pm WHERE pm.user_id = $1::uuid AND pm.media_kind = 'background' AND pm.slot_index = $2",
                [TargetId, Slot]
            ),
            case Rows of
                [{Filename, Mime}] ->
                    StorageDir = filename:absname(os:getenv("DEVHUB_MEDIA_STORAGE_DIR", "/var/lib/devhub/media")),
                    SafeName = filename:basename(binary_to_list(Filename)),
                    FullPath = filename:absname(filename:join(StorageDir, SafeName)),
                    Prefix = StorageDir ++ "/",
                    case lists:prefix(Prefix, FullPath) of
                        true ->
                            case file:read_file(FullPath) of
                                {ok, Bytes} -> {ok, Mime, Bytes};
                                _ -> {error, missing_file}
                            end;
                        false ->
                            {error, invalid_path}
                    end;
                [] ->
                    {error, not_found}
            end
    end.

is_blocked_pair(Tx, A, B) ->
    {ok, _, Rows} = epgsql:equery(
        Tx,
        "SELECT 1 FROM blocked_accounts "
        "WHERE (blocker_user_id = $1::uuid AND blocked_user_id = $2::uuid) "
        "   OR (blocker_user_id = $2::uuid AND blocked_user_id = $1::uuid)",
        [A, B]
    ),
    Rows =/= [].

check_audience(<<"nobody">>, _IsFriends) -> false;
check_audience(<<"friends">>, IsFriends) -> IsFriends;
check_audience(_, _) -> true.

recompute_counts(Tx, UserId) ->
    {ok, _} = epgsql:equery(
        Tx,
        "UPDATE user_profiles SET "
        "  followers_count = (SELECT COUNT(*)::int FROM user_follows WHERE followee_id = $1::uuid), "
        "  following_count = (SELECT COUNT(*)::int FROM user_follows WHERE follower_id = $1::uuid), "
        "  subscribers_count = (SELECT COUNT(*)::int FROM user_subscriptions WHERE creator_id = $1::uuid) "
        "WHERE user_id = $1::uuid",
        [UserId]
    ),
    ok.

resolve_relationship(true, true) -> <<"friends">>;
resolve_relationship(true, false) -> <<"following">>;
resolve_relationship(false, true) -> <<"follow_back">>;
resolve_relationship(false, false) -> <<"none">>.

resolve_display_name(null, null) -> <<"devuser">>;
resolve_display_name(null, EmailCipher) ->
    Email = devhub_crypto:decrypt_at_rest(EmailCipher),
    case binary:split(Email, <<"@">>) of
        [Prefix, _] when byte_size(Prefix) > 0 -> Prefix;
        _ -> <<"devuser">>
    end;
resolve_display_name(NameCipher, _EmailCipher) ->
    devhub_crypto:decrypt_at_rest(NameCipher).

fallback_username(Uuid) ->
    Clean = binary:replace(Uuid, <<"-">>, <<>>, [global]),
    Short = binary:part(Clean, 0, min(8, byte_size(Clean))),
    <<"dev", Short/binary>>.

sanitize_username(Raw) when is_binary(Raw) ->
    string:lowercase(re:replace(Raw, "[^a-zA-Z0-9_]", "", [global, {return, binary}]));
sanitize_username(_) -> <<>>.

parse_slot(Bin) ->
    try
        N = binary_to_integer(Bin),
        case N >= 0 andalso N =< 4 of
            true -> {ok, N};
            false -> error
        end
    catch _:_ -> error
    end.

sanitize_text(Bin, MaxLen) when is_binary(Bin) ->
    NoScript = re:replace(Bin, "<script[^>]*>.*?</script>", "", [global, caseless, dotall, {return, binary}]),
    NoTags = re:replace(NoScript, "<[^>]*>", "", [global, {return, binary}]),
    CleanCtrl = re:replace(NoTags, "[\\x00-\\x08\\x0B\\x0C\\x0E-\\x1F\\x7F]", "", [global, {return, binary}]),
    Trimmed = string:trim(CleanCtrl),
    case byte_size(Trimmed) > MaxLen of
        true -> binary:part(Trimmed, 0, MaxLen);
        false -> Trimmed
    end;
sanitize_text(_, _) -> <<>>.

enum_val(Val, Allowed, Default) when is_binary(Val) ->
    Low = string:lowercase(Val),
    case lists:member(Low, Allowed) of
        true -> Low;
        false -> Default
    end;
enum_val(_, _, Default) -> Default.

is_valid_uuid(Bin) when is_binary(Bin) ->
    re:run(Bin, "^[0-9a-fA-F]{8}-[0-9a-fA-F]{4}-[0-9a-fA-F]{4}-[0-9a-fA-F]{4}-[0-9a-fA-F]{12}$", [{capture, none}]) =:= match;
is_valid_uuid(_) -> false.

log_audit(UserId, DeviceIdHash, IpHmac, Action, Outcome) ->
    devhub_db:with_rls_tx(UserId, <<"auth_gateway">>, DeviceIdHash, fun(Tx) ->
        {ok, 1} = epgsql:equery(
            Tx,
            "INSERT INTO settings_audit_logs (user_id, device_id_hash, ip_hmac, action, outcome) "
            "VALUES ($1::uuid, $2, $3, $4, $5)",
            [UserId, DeviceIdHash, IpHmac, Action, Outcome]
        ),
        ok
    end).

read_full_body(Req0, Acc) ->
    case cowboy_req:read_body(Req0, #{length => 65536, period => 10000}) of
        {ok, Data, Req1} -> {ok, <<Acc/binary, Data/binary>>, Req1};
        {more, Data, Req1} -> read_full_body(Req1, <<Acc/binary, Data/binary>>)
    end.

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
