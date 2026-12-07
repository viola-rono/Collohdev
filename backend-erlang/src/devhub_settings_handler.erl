-module(devhub_settings_handler).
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

handle_authenticated(<<"GET">>, <<"/v1/settings/me">>, _Body, UserId, Role, DeviceIdHash, IpHmac, Req, State) ->
    Settings = devhub_db:with_rls_tx(UserId, Role, DeviceIdHash, fun(Tx) ->
        ensure_and_load_settings(Tx, UserId)
    end),
    log_settings_event(UserId, DeviceIdHash, IpHmac, <<"settings_fetch">>, <<"ok">>),
    reply_json(Req, 200, Settings, State);

handle_authenticated(<<"PUT">>, <<"/v1/settings/me">>, BodyBin, UserId, _Role, DeviceIdHash, IpHmac, Req, State) ->
    case decode_json(BodyBin) of
        {ok, Payload} ->
            Clean = sanitize_settings_payload(Payload),
            Updated = devhub_db:with_rls_tx(UserId, <<"auth_gateway">>, DeviceIdHash, fun(Tx) ->
                upsert_settings_tx(Tx, UserId, Clean)
            end),
            log_settings_event(UserId, DeviceIdHash, IpHmac, <<"settings_update">>, <<"updated">>),
            reply_json(Req, 200, Updated, State);
        error ->
            reply_json(Req, 400, #{<<"error">> => <<"bad_request">>}, State)
    end;

handle_authenticated(<<"GET">>, <<"/v1/settings/blocked">>, _Body, UserId, Role, DeviceIdHash, _IpHmac, Req, State) ->
    Blocked = devhub_db:with_rls_tx(UserId, Role, DeviceIdHash, fun(Tx) ->
        {ok, _, Rows} = epgsql:equery(
            Tx,
            "SELECT blocked_user_id::text, blocked_username, blocked_display_name, extract(epoch from created_at)::bigint "
            "FROM blocked_accounts WHERE blocker_user_id = $1::uuid ORDER BY created_at DESC",
            [UserId]
        ),
        [#{
            <<"blocked_user_id">> => BId,
            <<"username">> => U,
            <<"display_name">> => D,
            <<"blocked_at">> => Ts
        } || {BId, U, D, Ts} <- Rows]
    end),
    reply_json(Req, 200, #{<<"blocked">> => Blocked}, State);

handle_authenticated(<<"DELETE">>, <<"/v1/settings/blocked/", BlockedId/binary>>, _Body, UserId, _Role, DeviceIdHash, IpHmac, Req, State) ->
    case re:run(BlockedId, "^[0-9a-fA-F-]{36}$", [{capture, none}]) of
        match ->
            devhub_db:with_rls_tx(UserId, <<"auth_gateway">>, DeviceIdHash, fun(Tx) ->
                {ok, _} = epgsql:equery(
                    Tx,
                    "DELETE FROM blocked_accounts WHERE blocker_user_id = $1::uuid AND blocked_user_id = $2::uuid",
                    [UserId, BlockedId]
                ),
                ok
            end),
            log_settings_event(UserId, DeviceIdHash, IpHmac, <<"unblock_user">>, <<"ok">>),
            reply_json(Req, 200, #{<<"unblocked">> => true}, State);
        nomatch ->
            reply_json(Req, 400, #{<<"error">> => <<"invalid_user_id">>}, State)
    end;

handle_authenticated(<<"GET">>, <<"/v1/safety/tickets">>, _Body, UserId, Role, DeviceIdHash, _IpHmac, Req, State) ->
    Tickets = devhub_db:with_rls_tx(UserId, Role, DeviceIdHash, fun(Tx) ->
        {ok, _, Rows} = epgsql:equery(
            Tx,
            "SELECT ticket_id::text, category, subject_cipher, description_cipher, status, extract(epoch from created_at)::bigint "
            "FROM safety_tickets WHERE user_id = $1::uuid ORDER BY created_at DESC LIMIT 50",
            [UserId]
        ),
        [#{
            <<"ticket_id">> => Id,
            <<"category">> => Cat,
            <<"subject">> => devhub_crypto:decrypt_at_rest(SubC),
            <<"description">> => devhub_crypto:decrypt_at_rest(DescC),
            <<"status">> => Status,
            <<"created_at">> => Ts
        } || {Id, Cat, SubC, DescC, Status, Ts} <- Rows]
    end),
    reply_json(Req, 200, #{<<"tickets">> => Tickets}, State);

handle_authenticated(<<"POST">>, <<"/v1/safety/tickets">>, BodyBin, UserId, _Role, DeviceIdHash, IpHmac, Req, State) ->
    case decode_json(BodyBin) of
        {ok, Payload} ->
            case sanitize_ticket_payload(Payload) of
                {error, Reason} ->
                    log_settings_event(UserId, DeviceIdHash, IpHmac, <<"ticket_submit">>, <<"rejected">>),
                    reply_json(Req, 400, #{<<"error">> => Reason}, State);
                {ok, #{category := Cat, subject := Sub, description := Desc}} ->
                    Ticket = devhub_db:with_rls_tx(UserId, <<"auth_gateway">>, DeviceIdHash, fun(Tx) ->
                        SubC = devhub_crypto:encrypt_at_rest(Sub),
                        DescC = devhub_crypto:encrypt_at_rest(Desc),
                        {ok, _, [{Id, Status, Ts}]} = epgsql:equery(
                            Tx,
                            "INSERT INTO safety_tickets (user_id, category, subject_cipher, description_cipher) "
                            "VALUES ($1::uuid, $2, $3, $4) "
                            "RETURNING ticket_id::text, status, extract(epoch from created_at)::bigint",
                            [UserId, Cat, SubC, DescC]
                        ),
                        #{
                            <<"ticket_id">> => Id,
                            <<"category">> => Cat,
                            <<"subject">> => Sub,
                            <<"description">> => Desc,
                            <<"status">> => Status,
                            <<"created_at">> => Ts
                        }
                    end),
                    log_settings_event(UserId, DeviceIdHash, IpHmac, <<"ticket_submit">>, <<"created">>),
                    reply_json(Req, 201, Ticket, State)
            end;
        error ->
            reply_json(Req, 400, #{<<"error">> => <<"bad_request">>}, State)
    end;

handle_authenticated(_Method, _Path, _Body, _UserId, _Role, _Dev, _Ip, Req, State) ->
    reply_json(Req, 404, #{<<"error">> => <<"not_found">>}, State).

ensure_and_load_settings(Tx, UserId) ->
    {ok, _, Rows} = epgsql:equery(
        Tx,
        "INSERT INTO user_settings (user_id) VALUES ($1::uuid) "
        "ON CONFLICT (user_id) DO NOTHING",
        [UserId]
    ),
    _ = Rows,
    load_settings_row(Tx, UserId).

load_settings_row(Tx, UserId) ->
    {ok, _, [Row]} = epgsql:equery(
        Tx,
        "SELECT push_notifications, email_notifications, sms_notifications, "
        "who_view_profile, who_message_request, who_copy_messages, who_download_media, "
        "who_forward_messages, who_screenshot_chats, who_see_followers, who_see_subscribers, "
        "who_last_seen, online_indicators, typing_indicators, read_receipts, delivery_status, "
        "appearance_mode, auto_play_media, download_network, download_quality, download_max_mb, "
        "auto_download_photos, auto_download_videos, qr_color_hex "
        "FROM user_settings WHERE user_id = $1::uuid",
        [UserId]
    ),
    {Push, Email, Sms, ViewP, MsgReq, CopyMsg, DlMedia, FwdMsg, SsChats, SeeFol, SeeSub, LastSeen,
     OnlineInd, TypingInd, ReadRec, DelivStat, AppMode, AutoPlay, DlNet, DlQual, DlMax,
     AutoPhotos, AutoVideos, QrHex} = Row,
    #{
        <<"push_notifications">> => Push,
        <<"email_notifications">> => Email,
        <<"sms_notifications">> => Sms,
        <<"who_view_profile">> => ViewP,
        <<"who_message_request">> => MsgReq,
        <<"who_copy_messages">> => CopyMsg,
        <<"who_download_media">> => DlMedia,
        <<"who_forward_messages">> => FwdMsg,
        <<"who_screenshot_chats">> => SsChats,
        <<"who_see_followers">> => SeeFol,
        <<"who_see_subscribers">> => SeeSub,
        <<"who_last_seen">> => LastSeen,
        <<"online_indicators">> => OnlineInd,
        <<"typing_indicators">> => TypingInd,
        <<"read_receipts">> => ReadRec,
        <<"delivery_status">> => DelivStat,
        <<"appearance_mode">> => AppMode,
        <<"auto_play_media">> => AutoPlay,
        <<"download_network">> => DlNet,
        <<"download_quality">> => DlQual,
        <<"download_max_mb">> => DlMax,
        <<"auto_download_photos">> => AutoPhotos,
        <<"auto_download_videos">> => AutoVideos,
        <<"qr_color_hex">> => QrHex
    }.

upsert_settings_tx(Tx, UserId, Clean) ->
    {ok, _} = epgsql:equery(
        Tx,
        "INSERT INTO user_settings (user_id, push_notifications, email_notifications, sms_notifications, "
        "who_view_profile, who_message_request, who_copy_messages, who_download_media, who_forward_messages, "
        "who_screenshot_chats, who_see_followers, who_see_subscribers, who_last_seen, "
        "online_indicators, typing_indicators, read_receipts, delivery_status, "
        "appearance_mode, auto_play_media, download_network, download_quality, download_max_mb, "
        "auto_download_photos, auto_download_videos, qr_color_hex) "
        "VALUES ($1::uuid, $2, $3, $4, $5, $6, $7, $8, $9, $10, $11, $12, $13, $14, $15, $16, $17, $18, $19, $20, $21, $22, $23, $24, $25) "
        "ON CONFLICT (user_id) DO UPDATE SET "
        "push_notifications = EXCLUDED.push_notifications, "
        "email_notifications = EXCLUDED.email_notifications, "
        "sms_notifications = EXCLUDED.sms_notifications, "
        "who_view_profile = EXCLUDED.who_view_profile, "
        "who_message_request = EXCLUDED.who_message_request, "
        "who_copy_messages = EXCLUDED.who_copy_messages, "
        "who_download_media = EXCLUDED.who_download_media, "
        "who_forward_messages = EXCLUDED.who_forward_messages, "
        "who_screenshot_chats = EXCLUDED.who_screenshot_chats, "
        "who_see_followers = EXCLUDED.who_see_followers, "
        "who_see_subscribers = EXCLUDED.who_see_subscribers, "
        "who_last_seen = EXCLUDED.who_last_seen, "
        "online_indicators = EXCLUDED.online_indicators, "
        "typing_indicators = EXCLUDED.typing_indicators, "
        "read_receipts = EXCLUDED.read_receipts, "
        "delivery_status = EXCLUDED.delivery_status, "
        "appearance_mode = EXCLUDED.appearance_mode, "
        "auto_play_media = EXCLUDED.auto_play_media, "
        "download_network = EXCLUDED.download_network, "
        "download_quality = EXCLUDED.download_quality, "
        "download_max_mb = EXCLUDED.download_max_mb, "
        "auto_download_photos = EXCLUDED.auto_download_photos, "
        "auto_download_videos = EXCLUDED.auto_download_videos, "
        "qr_color_hex = EXCLUDED.qr_color_hex, updated_at = NOW()",
        [
            UserId,
            maps:get(push_notifications, Clean),
            maps:get(email_notifications, Clean),
            maps:get(sms_notifications, Clean),
            maps:get(who_view_profile, Clean),
            maps:get(who_message_request, Clean),
            maps:get(who_copy_messages, Clean),
            maps:get(who_download_media, Clean),
            maps:get(who_forward_messages, Clean),
            maps:get(who_screenshot_chats, Clean),
            maps:get(who_see_followers, Clean),
            maps:get(who_see_subscribers, Clean),
            maps:get(who_last_seen, Clean),
            maps:get(online_indicators, Clean),
            maps:get(typing_indicators, Clean),
            maps:get(read_receipts, Clean),
            maps:get(delivery_status, Clean),
            maps:get(appearance_mode, Clean),
            maps:get(auto_play_media, Clean),
            maps:get(download_network, Clean),
            maps:get(download_quality, Clean),
            maps:get(download_max_mb, Clean),
            maps:get(auto_download_photos, Clean),
            maps:get(auto_download_videos, Clean),
            maps:get(qr_color_hex, Clean)
        ]
    ),
    load_settings_row(Tx, UserId).

sanitize_settings_payload(Map) ->
    #{
        push_notifications => bool_val(maps:get(<<"push_notifications">>, Map, true)),
        email_notifications => bool_val(maps:get(<<"email_notifications">>, Map, true)),
        sms_notifications => bool_val(maps:get(<<"sms_notifications">>, Map, false)),
        who_view_profile => audience_3(maps:get(<<"who_view_profile">>, Map, <<"anyone">>)),
        who_message_request => audience_3(maps:get(<<"who_message_request">>, Map, <<"anyone">>)),
        who_copy_messages => audience_3(maps:get(<<"who_copy_messages">>, Map, <<"friends">>)),
        who_download_media => audience_3(maps:get(<<"who_download_media">>, Map, <<"friends">>)),
        who_forward_messages => audience_3(maps:get(<<"who_forward_messages">>, Map, <<"friends">>)),
        who_screenshot_chats => audience_2(maps:get(<<"who_screenshot_chats">>, Map, <<"anyone">>)),
        who_see_followers => audience_3(maps:get(<<"who_see_followers">>, Map, <<"anyone">>)),
        who_see_subscribers => audience_3(maps:get(<<"who_see_subscribers">>, Map, <<"anyone">>)),
        who_last_seen => audience_3(maps:get(<<"who_last_seen">>, Map, <<"friends">>)),
        online_indicators => bool_val(maps:get(<<"online_indicators">>, Map, true)),
        typing_indicators => bool_val(maps:get(<<"typing_indicators">>, Map, true)),
        read_receipts => bool_val(maps:get(<<"read_receipts">>, Map, true)),
        delivery_status => bool_val(maps:get(<<"delivery_status">>, Map, true)),
        appearance_mode => enum_val(maps:get(<<"appearance_mode">>, Map, <<"auto">>), [<<"auto">>, <<"light">>, <<"dark">>], <<"auto">>),
        auto_play_media => bool_val(maps:get(<<"auto_play_media">>, Map, true)),
        download_network => enum_val(maps:get(<<"download_network">>, Map, <<"wifi_only">>), [<<"wifi_only">>, <<"wifi_and_cellular">>, <<"ask">>], <<"wifi_only">>),
        download_quality => enum_val(maps:get(<<"download_quality">>, Map, <<"high">>), [<<"original">>, <<"high">>, <<"standard">>, <<"data_saver">>], <<"high">>),
        download_max_mb => clamp_int(maps:get(<<"download_max_mb">>, Map, 25), 5, 250),
        auto_download_photos => bool_val(maps:get(<<"auto_download_photos">>, Map, true)),
        auto_download_videos => bool_val(maps:get(<<"auto_download_videos">>, Map, false)),
        qr_color_hex => sanitize_hex(maps:get(<<"qr_color_hex">>, Map, <<"#D11922">>))
    }.

sanitize_ticket_payload(Map) ->
    Cat = enum_val(maps:get(<<"category">>, Map, <<"other">>),
        [<<"account_security">>, <<"harassment">>, <<"privacy">>, <<"technical">>, <<"other">>],
        <<"other">>),
    Sub = sanitize_text(maps:get(<<"subject">>, Map, <<>>), 100),
    Desc = sanitize_text(maps:get(<<"description">>, Map, <<>>), 1500),
    case {byte_size(Sub) >= 3, byte_size(Desc) >= 10} of
        {true, true} -> {ok, #{category => Cat, subject => Sub, description => Desc}};
        _ -> {error, <<"invalid_ticket">>}
    end.

bool_val(true) -> true;
bool_val(_) -> false.

audience_3(V) -> enum_val(V, [<<"anyone">>, <<"friends">>, <<"nobody">>], <<"anyone">>).
audience_2(V) -> enum_val(V, [<<"anyone">>, <<"nobody">>], <<"anyone">>).

enum_val(Val, Allowed, Default) when is_binary(Val) ->
    Low = string:lowercase(Val),
    case lists:member(Low, Allowed) of
        true -> Low;
        false -> Default
    end;
enum_val(_, _, Default) -> Default.

clamp_int(N, Min, Max) when is_integer(N), N >= Min, N =< Max -> N;
clamp_int(N, Min, _Max) when is_integer(N), N < Min -> Min;
clamp_int(N, _Min, Max) when is_integer(N), N > Max -> Max;
clamp_int(_, _, _) -> 25.

sanitize_hex(Bin) when is_binary(Bin) ->
    case re:run(Bin, "^#[0-9A-Fa-f]{6}$", [{capture, none}]) of
        match -> string:uppercase(Bin);
        nomatch -> <<"#D11922">>
    end;
sanitize_hex(_) -> <<"#D11922">>.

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

log_settings_event(UserId, DeviceIdHash, IpHmac, Action, Outcome) ->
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
    case cowboy_req:read_body(Req0, #{length => 262144, period => 10000}) of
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
