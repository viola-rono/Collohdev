-module(devhub_community_handler).
-export([init/2]).

-define(MAX_ACTIONS_PER_MINUTE, 12).
-define(RISK_BLOCK_THRESHOLD, 70).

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

handle_authenticated(<<"GET">>, <<"/v1/community/users">>, _Body, UserId, _Role, DeviceIdHash, _IpHmac, Req, State) ->
    Qs = cowboy_req:parse_qs(Req),
    Tab = enum_val(proplists:get_value(<<"tab">>, Qs, <<"all">>), [<<"all">>, <<"followers">>, <<"following">>], <<"all">>),
    Sort = enum_val(proplists:get_value(<<"sort">>, Qs, <<"default">>), [<<"default">>, <<"name_asc">>, <<"mutual_first">>, <<"newest">>], <<"default">>),
    Query = sanitize_query(proplists:get_value(<<"q">>, Qs, <<>>)),

    Users = devhub_db:with_rls_tx(UserId, <<"auth_gateway">>, DeviceIdHash, fun(Tx) ->
        load_registered_users(Tx, UserId, Tab, Query, Sort)
    end),
    reply_json(Req, 200, #{<<"users">> => Users}, State);

handle_authenticated(<<"POST">>, <<"/v1/community/follow">>, BodyBin, UserId, _Role, DeviceIdHash, IpHmac, Req, State) ->
    handle_follow_mutation(true, BodyBin, UserId, DeviceIdHash, IpHmac, Req, State);

handle_authenticated(<<"POST">>, <<"/v1/community/unfollow">>, BodyBin, UserId, _Role, DeviceIdHash, IpHmac, Req, State) ->
    handle_follow_mutation(false, BodyBin, UserId, DeviceIdHash, IpHmac, Req, State);

handle_authenticated(<<"GET">>, <<"/v1/profile/avatar/", TargetUserId/binary>>, _Body, UserId, _Role, DeviceIdHash, _IpHmac, Req, State) ->
    case is_valid_uuid(TargetUserId) of
        false ->
            reply_json(Req, 400, #{<<"error">> => <<"invalid_user_id">>}, State);
        true ->
            MediaResult = devhub_db:with_rls_tx(UserId, <<"auth_gateway">>, DeviceIdHash, fun(Tx) ->
                load_authorized_avatar(Tx, UserId, TargetUserId)
            end),
            case MediaResult of
                {ok, Mime, FileBytes} ->
                    Req2 = cowboy_req:reply(200, #{
                        <<"content-type">> => Mime,
                        <<"cache-control">> => <<"private, max-age=300">>,
                        <<"x-content-type-options">> => <<"nosniff">>
                    }, FileBytes, Req),
                    {ok, Req2, State};
                {error, _} ->
                    reply_json(Req, 404, #{<<"error">> => <<"not_found">>}, State)
            end
    end;

handle_authenticated(_Method, _Path, _Body, _UserId, _Role, _Dev, _Ip, Req, State) ->
    reply_json(Req, 404, #{<<"error">> => <<"not_found">>}, State).

handle_follow_mutation(IsFollow, BodyBin, UserId, DeviceIdHash, IpHmac, Req, State) ->
    case decode_json(BodyBin) of
        {ok, #{<<"target_user_id">> := TargetId}} when is_binary(TargetId) ->
            case {is_valid_uuid(TargetId), TargetId =/= UserId} of
                {true, true} ->
                    ActionBin = case IsFollow of true -> <<"follow">>; false -> <<"unfollow">> end,
                    Outcome = devhub_db:with_rls_tx(UserId, <<"auth_gateway">>, DeviceIdHash, fun(Tx) ->
                        execute_follow_tx(Tx, UserId, TargetId, DeviceIdHash, IpHmac, ActionBin, IsFollow)
                    end),
                    case Outcome of
                        {ok, ResultMap} ->
                            reply_json(Req, 200, ResultMap, State);
                        {error, rate_limit_or_risk_blocked, RetrySec} ->
                            reply_json(Req, 429, #{
                                <<"error">> => <<"rate_limit_or_risk_blocked">>,
                                <<"wait_seconds">> => RetrySec
                            }, State);
                        {error, target_not_found} ->
                            reply_json(Req, 404, #{<<"error">> => <<"target_not_found">>}, State);
                        {error, blocked} ->
                            reply_json(Req, 403, #{<<"error">> => <<"forbidden">>}, State)
                    end;
                _ ->
                    reply_json(Req, 400, #{<<"error">> => <<"invalid_target_user">>}, State)
            end;
        _ ->
            reply_json(Req, 400, #{<<"error">> => <<"bad_request">>}, State)
    end.

load_registered_users(Tx, ViewerId, Tab, Query, Sort) ->
    %% Fetch all registered users with their profile & relationship status, excluding self & blocked pairs
    {ok, _, Rows} = epgsql:equery(
        Tx,
        "SELECT "
        "  u.user_id::text, "
        "  p.display_name_cipher, "
        "  p.username, "
        "  u.email_ciphertext, "
        "  EXISTS(SELECT 1 FROM user_follows uf1 WHERE uf1.follower_id = $1::uuid AND uf1.followee_id = u.user_id) AS i_follow_them, "
        "  EXISTS(SELECT 1 FROM user_follows uf2 WHERE uf2.follower_id = u.user_id AND uf2.followee_id = $1::uuid) AS they_follow_me, "
        "  EXISTS(SELECT 1 FROM profile_media pm WHERE pm.user_id = u.user_id AND pm.media_kind = 'avatar' AND pm.slot_index = 0) AS has_avatar, "
        "  extract(epoch from u.created_at)::bigint AS joined_at, "
        "  COALESCE(us.who_view_profile, 'anyone') AS who_view "
        "FROM users u "
        "LEFT JOIN user_profiles p ON p.user_id = u.user_id "
        "LEFT JOIN user_settings us ON us.user_id = u.user_id "
        "WHERE u.user_id <> $1::uuid "
        "  AND NOT EXISTS ("
        "    SELECT 1 FROM blocked_accounts b "
        "    WHERE (b.blocker_user_id = $1::uuid AND b.blocked_user_id = u.user_id) "
        "       OR (b.blocker_user_id = u.user_id AND b.blocked_user_id = $1::uuid)"
        "  ) "
        "ORDER BY u.created_at DESC "
        "LIMIT 200",
        [ViewerId]
    ),
    RawUsers = lists:filtermap(fun({TargetId, NameCipher, Username, EmailCipher, IFollow, TheyFollow, HasAvatar, JoinedAt, WhoView}) ->
        AllowedByPrivacy = case WhoView of
            <<"nobody">> -> false;
            <<"friends">> -> IFollow andalso TheyFollow;
            _ -> true
        end,
        MatchesTab = case Tab of
            <<"followers">> -> TheyFollow;
            <<"following">> -> IFollow;
            _ -> true
        end,
        case AllowedByPrivacy andalso MatchesTab of
            false -> false;
            true ->
                DisplayName = resolve_display_name(NameCipher, EmailCipher),
                SafeUsername = case Username of
                    null -> fallback_username(TargetId);
                    U -> U
                end,
                MatchesQuery = matches_search(Query, DisplayName, SafeUsername),
                case MatchesQuery of
                    false -> false;
                    true ->
                        Rel = resolve_relationship(IFollow, TheyFollow),
                        AvatarUrl = case HasAvatar of
                            true -> <<"/v1/profile/avatar/", TargetId/binary>>;
                            false -> null
                        end,
                        {true, #{
                            <<"user_id">> => TargetId,
                            <<"display_name">> => DisplayName,
                            <<"username">> => SafeUsername,
                            <<"avatar_url">> => AvatarUrl,
                            <<"i_follow_them">> => IFollow,
                            <<"they_follow_me">> => TheyFollow,
                            <<"relationship_state">> => Rel,
                            <<"joined_at">> => JoinedAt
                        }}
                end
        end
    end, Rows),
    sort_users(Sort, RawUsers).

execute_follow_tx(Tx, ViewerId, TargetId, DeviceIdHash, IpHmac, ActionBin, IsFollow) ->
    %% 1. Ensure target exists and isn't blocked
    {ok, _, TargetRows} = epgsql:equery(Tx, "SELECT 1 FROM users WHERE user_id = $1::uuid", [TargetId]),
    case TargetRows of
        [] ->
            {error, target_not_found};
        _ ->
            {ok, _, BlockedRows} = epgsql:equery(
                Tx,
                "SELECT 1 FROM blocked_accounts "
                "WHERE (blocker_user_id = $1::uuid AND blocked_user_id = $2::uuid) "
                "   OR (blocker_user_id = $2::uuid AND blocked_user_id = $1::uuid)",
                [ViewerId, TargetId]
            ),
            case BlockedRows of
                [_ | _] ->
                    {error, blocked};
                [] ->
                    %% 2. Evaluate per-minute rate limit and bot-behavior risk score
                    case check_and_record_risk(Tx, ViewerId, TargetId, DeviceIdHash, IpHmac, ActionBin) of
                        {blocked, RetrySec} ->
                            {error, rate_limit_or_risk_blocked, RetrySec};
                        ok ->
                            %% 3. Apply follow/unfollow mutation
                            case IsFollow of
                                true ->
                                    {ok, _} = epgsql:equery(
                                        Tx,
                                        "INSERT INTO user_follows (follower_id, followee_id) VALUES ($1::uuid, $2::uuid) "
                                        "ON CONFLICT (follower_id, followee_id) DO NOTHING",
                                        [ViewerId, TargetId]
                                    );
                                false ->
                                    {ok, _} = epgsql:equery(
                                        Tx,
                                        "DELETE FROM user_follows WHERE follower_id = $1::uuid AND followee_id = $2::uuid",
                                        [ViewerId, TargetId]
                                    )
                            end,
                            %% Recompute follower/following counters safely
                            _ = recompute_counts(Tx, ViewerId),
                            _ = recompute_counts(Tx, TargetId),

                            {ok, _, [{IFollow, TheyFollow}]} = epgsql:equery(
                                Tx,
                                "SELECT "
                                "  EXISTS(SELECT 1 FROM user_follows WHERE follower_id = $1::uuid AND followee_id = $2::uuid), "
                                "  EXISTS(SELECT 1 FROM user_follows WHERE follower_id = $2::uuid AND followee_id = $1::uuid)",
                                [ViewerId, TargetId]
                            ),
                            Rel = resolve_relationship(IFollow, TheyFollow),
                            {ok, #{
                                <<"target_user_id">> => TargetId,
                                <<"i_follow_them">> => IFollow,
                                <<"they_follow_me">> => TheyFollow,
                                <<"relationship_state">> => Rel
                            }}
                    end
            end
    end.

check_and_record_risk(Tx, ViewerId, TargetId, DeviceIdHash, IpHmac, ActionBin) ->
    ActorKey = <<"user:", ViewerId/binary>>,
    %% Check active cooldown lock
    {ok, _, LockRows} = epgsql:equery(
        Tx,
        "SELECT GREATEST(0, extract(epoch from (blocked_until - NOW()))::bigint) "
        "FROM community_rate_limits "
        "WHERE actor_key IN ($1, $2, $3) AND blocked_until > NOW() "
        "ORDER BY blocked_until DESC LIMIT 1",
        [ActorKey, <<"dev:", DeviceIdHash/binary>>, <<"ip:", IpHmac/binary>>]
    ),
    case LockRows of
        [{WaitSec}] when WaitSec > 0 ->
            _ = insert_risk_event(Tx, ViewerId, TargetId, DeviceIdHash, IpHmac, ActionBin, 95, true),
            {blocked, WaitSec};
        _ ->
            %% Gather 1-minute velocity across user, device, and IP + 5-minute behavioral signals
            {ok, _, [{UserMin, DevMin, IpMin, FlipFlop2m, RapidBursts, Distinct5m, LastGapMs}]} = epgsql:equery(
                Tx,
                "SELECT "
                "  COUNT(*) FILTER (WHERE actor_user_id = $1::uuid AND created_at > NOW() - INTERVAL '60 seconds')::int, "
                "  COUNT(*) FILTER (WHERE device_id_hash = $3 AND created_at > NOW() - INTERVAL '60 seconds')::int, "
                "  COUNT(*) FILTER (WHERE ip_hmac = $4 AND created_at > NOW() - INTERVAL '60 seconds')::int, "
                "  COUNT(*) FILTER (WHERE actor_user_id = $1::uuid AND target_user_id = $2::uuid AND created_at > NOW() - INTERVAL '120 seconds')::int, "
                "  COUNT(*) FILTER (WHERE actor_user_id = $1::uuid AND created_at > NOW() - INTERVAL '1500 milliseconds')::int, "
                "  COUNT(DISTINCT target_user_id) FILTER (WHERE actor_user_id = $1::uuid AND created_at > NOW() - INTERVAL '5 minutes')::int, "
                "  COALESCE(extract(epoch from (NOW() - MAX(created_at))) * 1000, 999999)::bigint "
                "FROM community_follow_events "
                "WHERE created_at > NOW() - INTERVAL '5 minutes'",
                [ViewerId, TargetId, DeviceIdHash, IpHmac]
            ),
            MaxPerMin = lists:max([UserMin, DevMin, IpMin]),
            Score0 = 0,
            Score1 = case LastGapMs < 900 of true -> Score0 + 30; false -> case LastGapMs < 1800 of true -> Score0 + 15; false -> Score0 end end,
            Score2 = Score1 + min(36, RapidBursts * 12),
            Score3 = case MaxPerMin >= ?MAX_ACTIONS_PER_MINUTE of true -> Score2 + 50; false -> case MaxPerMin >= 8 of true -> Score2 + 25; false -> Score2 end end,
            Score4 = case FlipFlop2m >= 2 of true -> Score3 + 35; false -> Score3 end,
            Score5 = case Distinct5m >= 10 of true -> Score4 + 25; false -> Score4 end,
            FinalScore = min(100, Score5),

            IsBlocked = (MaxPerMin >= ?MAX_ACTIONS_PER_MINUTE) orelse (FinalScore >= ?RISK_BLOCK_THRESHOLD),
            _ = insert_risk_event(Tx, ViewerId, TargetId, DeviceIdHash, IpHmac, ActionBin, FinalScore, IsBlocked),
            case IsBlocked of
                true ->
                    CooldownSec = case FinalScore >= 85 of true -> 300; false -> 60 end,
                    {ok, _} = epgsql:equery(
                        Tx,
                        "INSERT INTO community_rate_limits (actor_key, risk_score, blocked_until, updated_at) "
                        "VALUES ($1, $2, NOW() + ($3 || ' seconds')::interval, NOW()) "
                        "ON CONFLICT (actor_key) DO UPDATE SET risk_score = EXCLUDED.risk_score, blocked_until = EXCLUDED.blocked_until, updated_at = NOW()",
                        [ActorKey, FinalScore, integer_to_binary(CooldownSec)]
                    ),
                    {blocked, CooldownSec};
                false ->
                    ok
            end
    end.

insert_risk_event(Tx, ViewerId, TargetId, DeviceIdHash, IpHmac, ActionBin, Score, Blocked) ->
    {ok, 1} = epgsql:equery(
        Tx,
        "INSERT INTO community_follow_events (actor_user_id, target_user_id, device_id_hash, ip_hmac, action, risk_score, blocked) "
        "VALUES ($1::uuid, $2::uuid, $3, $4, $5, $6, $7)",
        [ViewerId, TargetId, DeviceIdHash, IpHmac, ActionBin, Score, Blocked]
    ),
    ok.

recompute_counts(Tx, UserId) ->
    {ok, _} = epgsql:equery(
        Tx,
        "UPDATE user_profiles SET "
        "  followers_count = (SELECT COUNT(*)::int FROM user_follows WHERE followee_id = $1::uuid), "
        "  following_count = (SELECT COUNT(*)::int FROM user_follows WHERE follower_id = $1::uuid) "
        "WHERE user_id = $1::uuid",
        [UserId]
    ),
    ok.

load_authorized_avatar(Tx, ViewerId, TargetUserId) ->
    {ok, _, Rows} = epgsql:equery(
        Tx,
        "SELECT pm.storage_filename, pm.mime_type "
        "FROM profile_media pm "
        "WHERE pm.user_id = $1::uuid AND pm.media_kind = 'avatar' AND pm.slot_index = 0 "
        "  AND NOT EXISTS ("
        "    SELECT 1 FROM blocked_accounts b "
        "    WHERE (b.blocker_user_id = $2::uuid AND b.blocked_user_id = $1::uuid) "
        "       OR (b.blocker_user_id = $1::uuid AND b.blocked_user_id = $2::uuid)"
        "  )",
        [TargetUserId, ViewerId]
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
    end.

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

sanitize_query(Bin) when is_binary(Bin) ->
    NoTags = re:replace(Bin, "<[^>]*>", "", [global, {return, binary}]),
    CleanCtrl = re:replace(NoTags, "[\\x00-\\x1F\\x7F]", "", [global, {return, binary}]),
    Low = string:lowercase(string:trim(CleanCtrl)),
    case byte_size(Low) > 64 of
        true -> binary:part(Low, 0, 64);
        false -> Low
    end;
sanitize_query(_) -> <<>>.

matches_search(<<>>, _Name, _Username) -> true;
matches_search(Q, Name, Username) ->
    LowName = string:lowercase(Name),
    LowUser = string:lowercase(Username),
    (binary:match(LowName, Q) =/= nomatch) orelse (binary:match(LowUser, Q) =/= nomatch).

sort_users(<<"name_asc">>, List) ->
    lists:sort(fun(A, B) ->
        string:lowercase(maps:get(<<"display_name">>, A)) =< string:lowercase(maps:get(<<"display_name">>, B))
    end, List);
sort_users(<<"mutual_first">>, List) ->
    Rank = fun(Rel) ->
        case Rel of
            <<"friends">> -> 0;
            <<"follow_back">> -> 1;
            <<"following">> -> 2;
            _ -> 3
        end
    end,
    lists:sort(fun(A, B) ->
        Rank(maps:get(<<"relationship_state">>, A)) =< Rank(maps:get(<<"relationship_state">>, B))
    end, List);
sort_users(<<"newest">>, List) ->
    lists:sort(fun(A, B) ->
        maps:get(<<"joined_at">>, A) >= maps:get(<<"joined_at">>, B)
    end, List);
sort_users(_, List) ->
    List.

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
