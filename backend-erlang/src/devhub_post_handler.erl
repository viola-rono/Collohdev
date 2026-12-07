-module(devhub_post_handler).
-export([init/2]).

-define(MAX_BG_POST_CHARS, 130).
-define(MAX_POST_CHARS, 2000).
-define(MAX_POST_PHOTOS, 20).
-define(MAX_VIDEO_BYTES, 209715200). % 200 MB

init(Req0, State) ->
    Path = cowboy_req:path(Req0),
    Method = cowboy_req:method(Req0),
    DeviceIdHash = cowboy_req:header(<<"x-device-id">>, Req0, <<>>),
    {PeerIp, _Port} = cowboy_req:peer(Req0),
    IpHmac = devhub_crypto:hmac_hex(list_to_binary(inet:ntoa(PeerIp))),

    case cowboy_req:header(<<"authorization">>, Req0, <<>>) of
        <<"Bearer ", AccessToken/binary>> ->
            AuthCheck = devhub_db:with_rls_tx(<<>>, <<"auth_gateway">>, DeviceIdHash, fun(Tx) ->
                devhub_token_service:verify_request_token(Tx, AccessToken, DeviceIdHash)
            end),
            case AuthCheck of
                {ok, #{user_id := UserId, role := Role}} ->
                    ok = devhub_token_service:require_role(Role, [<<"member">>, <<"moderator">>, <<"admin">>]),
                    route_request(Method, Path, UserId, Role, DeviceIdHash, IpHmac, Req0, State);
                {error, _} ->
                    reply_json(Req0, 401, #{<<"error">> => <<"unauthorized">>}, State)
            end;
        _ ->
            reply_json(Req0, 401, #{<<"error">> => <<"missing_bearer_token">>}, State)
    end.

route_request(<<"POST">>, <<"/v1/posts/media/image">>, UserId, _Role, DeviceIdHash, IpHmac, Req0, State) ->
    handle_image_upload(UserId, DeviceIdHash, IpHmac, Req0, State);

route_request(<<"POST">>, <<"/v1/posts/media/video">>, UserId, _Role, DeviceIdHash, IpHmac, Req0, State) ->
    handle_video_upload(UserId, DeviceIdHash, IpHmac, Req0, State);

route_request(<<"POST">>, <<"/v1/posts/media/recombine">>, UserId, _Role, _DeviceIdHash, IpHmac, Req0, State) ->
    {ok, BodyBin, Req1} = read_json_body(Req0, <<>>),
    case decode_json(BodyBin) of
        {ok, #{<<"video_asset_id">> := VidId, <<"audio_id">> := AudId}} ->
            case devhub_media_pipeline_worker:recombine_video_audio(UserId, VidId, AudId, IpHmac) of
                {ok, Res} -> reply_json(Req1, 200, Res, State);
                {error, Reason} -> reply_json(Req1, 400, #{<<"error">> => atom_to_binary(Reason)}, State)
            end;
        _ ->
            reply_json(Req1, 400, #{<<"error">> => <<"bad_request">>}, State)
    end;

route_request(<<"GET">>, <<"/v1/posts/media/", Rest/binary>>, UserId, Role, DeviceIdHash, _IpHmac, Req0, State) ->
    case binary:split(Rest, <<"/status">>) of
        [AssetId, <<>>] ->
            handle_media_status(UserId, Role, DeviceIdHash, AssetId, Req0, State);
        _ ->
            reply_json(Req0, 404, #{<<"error">> => <<"not_found">>}, State)
    end;

route_request(<<"POST">>, <<"/v1/posts">>, UserId, Role, DeviceIdHash, IpHmac, Req0, State) ->
    {ok, BodyBin, Req1} = read_json_body(Req0, <<>>),
    handle_create_post(UserId, Role, DeviceIdHash, IpHmac, BodyBin, Req1, State);

route_request(<<"GET">>, <<"/v1/posts">>, UserId, Role, DeviceIdHash, _IpHmac, Req0, State) ->
    handle_list_posts(UserId, Role, DeviceIdHash, Req0, State);

route_request(_Method, _Path, _UserId, _Role, _Dev, _Ip, Req0, State) ->
    reply_json(Req0, 404, #{<<"error">> => <<"not_found">>}, State).

handle_image_upload(UserId, DeviceIdHash, IpHmac, Req0, State) ->
    ContentType = cowboy_req:header(<<"content-type">>, Req0, <<>>),
    case binary:match(ContentType, <<"multipart/form-data">>) of
        {_, _} ->
            {Parts, Req1} = read_multipart_fields(Req0, #{}),
            Ext = maps:get(<<"ext">>, Parts, <<".jpg">>),
            Name = maps:get(<<"filename">>, Parts, <<"upload.jpg">>),
            Bytes = maps:get(<<"file">>, Parts, <<>>),
            finalize_image_upload(UserId, DeviceIdHash, IpHmac, Bytes, Ext, Name, Req1, State);
        nomatch ->
            {ok, BodyBin, Req1} = read_json_body(Req0, <<>>),
            case decode_json(BodyBin) of
                {ok, Map = #{<<"data_b64">> := B64}} ->
                    Ext = maps:get(<<"ext">>, Map, <<".jpg">>),
                    Name = maps:get(<<"filename">>, Map, <<"upload.jpg">>),
                    case safe_b64_decode(B64) of
                        {ok, Bytes} -> finalize_image_upload(UserId, DeviceIdHash, IpHmac, Bytes, Ext, Name, Req1, State);
                        error -> reply_json(Req1, 400, #{<<"error">> => <<"invalid_media_encoding">>}, State)
                    end;
                _ ->
                    reply_json(Req1, 400, #{<<"error">> => <<"bad_request">>}, State)
            end
    end.

finalize_image_upload(UserId, DeviceIdHash, IpHmac, Bytes, Ext, OrigName, Req, State) ->
    case devhub_media_pipeline_worker:process_image_sync(UserId, Bytes, Ext, OrigName) of
        {ok, Res} ->
            audit_post_event(UserId, DeviceIdHash, IpHmac, <<"/v1/posts/media/image">>, <<"image_uploaded">>, <<"ok">>),
            reply_json(Req, 200, Res, State);
        {error, Reason} ->
            audit_post_event(UserId, DeviceIdHash, IpHmac, <<"/v1/posts/media/image">>, <<"image_rejected">>, atom_to_binary(Reason)),
            reply_json(Req, 400, #{<<"error">> => atom_to_binary(Reason)}, State)
    end.

handle_video_upload(UserId, DeviceIdHash, IpHmac, Req0, State) ->
    QuarantineDir = os:getenv("DEVHUB_MEDIA_QUARANTINE_DIR", "/tmp/devhub_quarantine"),
    ok = filelib:ensure_dir(filename:join(QuarantineDir, "x")),
    TempPath = list_to_binary(filename:join(QuarantineDir, binary_to_list(devhub_crypto:random_uuid()) ++ ".upload")),
    case stream_multipart_video(Req0, TempPath, #{}) of
        {ok, Meta, Req1} ->
            Ext = maps:get(<<"ext">>, Meta, <<".mp4">>),
            OrigName = maps:get(<<"filename">>, Meta, <<"video.mp4">>),
            TrimStart = parse_opt_int(maps:get(<<"trim_start_ms">>, Meta, null)),
            TrimEnd = parse_opt_int(maps:get(<<"trim_end_ms">>, Meta, null)),
            case devhub_media_pipeline_worker:enqueue_video_job(UserId, TempPath, Ext, OrigName, TrimStart, TrimEnd) of
                {ok, Queued} ->
                    audit_post_event(UserId, DeviceIdHash, IpHmac, <<"/v1/posts/media/video">>, <<"video_queued">>, <<"ok">>),
                    reply_json(Req1, 202, Queued, State);
                {error, Reason} ->
                    audit_post_event(UserId, DeviceIdHash, IpHmac, <<"/v1/posts/media/video">>, <<"video_rejected">>, atom_to_binary(Reason)),
                    reply_json(Req1, 400, #{<<"error">> => atom_to_binary(Reason)}, State)
            end;
        {error, Reason, Req1} ->
            _ = file:delete(binary_to_list(TempPath)),
            reply_json(Req1, 400, #{<<"error">> => atom_to_binary(Reason)}, State)
    end.

handle_media_status(UserId, Role, DeviceIdHash, AssetId, Req0, State) ->
    StatusRes = devhub_db:with_rls_tx(UserId, Role, DeviceIdHash, fun(Tx) ->
        {ok, _, Rows} = epgsql:equery(
            Tx,
            "SELECT asset_id::text, asset_kind, generated_filename, sha256_hex, perceptual_dhash, "
            "audio_fingerprint, video_sequence_sha256, processing_status, reused_from_asset_id::text, width, height, duration_ms "
            "FROM media_assets WHERE asset_id = $1::uuid",
            [AssetId]
        ),
        case Rows of
            [] -> not_found;
            [{Id, Kind, File, Sha, DHash, AudFp, SeqSha, ProcStat, ReusedId, W, H, Dur}] ->
                {ok, _, Variants} = epgsql:equery(
                    Tx,
                    "SELECT quality_label, width, height, storage_filename, hls_playlist_filename, dash_mpd_filename "
                    "FROM media_video_variants WHERE asset_id = $1::uuid ORDER BY height ASC",
                    [AssetId]
                ),
                {ok, _, Captions} = epgsql:equery(
                    Tx,
                    "SELECT caption_id::text, language_code, source_type, format, storage_filename, reused_from_caption_id::text "
                    "FROM media_captions WHERE video_asset_id = $1::uuid",
                    [AssetId]
                ),
                #{
                    <<"asset_id">> => Id,
                    <<"asset_kind">> => Kind,
                    <<"filename">> => File,
                    <<"sha256_hex">> => Sha,
                    <<"perceptual_dhash">> => DHash,
                    <<"audio_fingerprint">> => AudFp,
                    <<"video_sequence_sha256">> => SeqSha,
                    <<"processing_status">> => ProcStat,
                    <<"reused_from_asset_id">> => ReusedId,
                    <<"width">> => W,
                    <<"height">> => H,
                    <<"duration_ms">> => Dur,
                    <<"variants">> => [#{
                        <<"quality">> => Q, <<"width">> => VW, <<"height">> => VH,
                        <<"filename">> => VF, <<"hls">> => Hls, <<"dash">> => Dash
                    } || {Q, VW, VH, VF, Hls, Dash} <- Variants],
                    <<"captions">> => [#{
                        <<"caption_id">> => CId, <<"language">> => Lang, <<"source_type">> => Src,
                        <<"format">> => Fmt, <<"filename">> => CFile, <<"reused_from_caption_id">> => RCap
                    } || {CId, Lang, Src, Fmt, CFile, RCap} <- Captions]
                }
        end
    end),
    case StatusRes of
        not_found -> reply_json(Req0, 404, #{<<"error">> => <<"not_found">>}, State);
        Map -> reply_json(Req0, 200, Map, State)
    end.

handle_create_post(UserId, _Role, DeviceIdHash, IpHmac, BodyBin, Req, State) ->
    case decode_json(BodyBin) of
        {ok, Payload} ->
            RawText = maps:get(<<"text">>, Payload, <<>>),
            CleanText = sanitize_text(RawText, ?MAX_POST_CHARS),
            BgIn = maps:get(<<"background_id">>, Payload, <<>>),
            EffectiveBg = case string:length(CleanText) > ?MAX_BG_POST_CHARS of
                true -> <<>>;
                false -> sanitize_bg_id(BgIn)
            end,
            FontId = sanitize_font_id(maps:get(<<"font_id">>, Payload, <<"jakarta">>)),
            FontSize = clamp_int(maps:get(<<"font_size_sp">>, Payload, 18), 14, 28),
            Audience = sanitize_audience(maps:get(<<"audience">>, Payload, <<"public">>)),
            Formatting = maps:get(<<"formatting_runs">>, Payload, []),
            Attachments = maps:get(<<"attachments">>, Payload, []),
            case validate_attachments(Attachments, CleanText) of
                {error, Reason} ->
                    reply_json(Req, 400, #{<<"error">> => Reason}, State);
                {ok, CleanAttachments} ->
                    BodyCipher = devhub_crypto:encrypt_at_rest(CleanText),
                    FmtJson = jsx:encode(Formatting),
                    MediaCount = length(CleanAttachments),
                    PostRes = devhub_db:with_rls_tx(UserId, <<"auth_gateway">>, DeviceIdHash, fun(Tx) ->
                        {ok, _, [{PostId, CreatedAt}]} = epgsql:equery(
                            Tx,
                            "INSERT INTO posts (author_user_id, body_cipher, formatting_json, background_id, font_id, font_size_sp, audience, media_count) "
                            "VALUES ($1::uuid, $2, $3::jsonb, $4, $5, $6, $7, $8) RETURNING post_id::text, created_at::text",
                            [UserId, BodyCipher, FmtJson, EffectiveBg, FontId, FontSize, Audience, MediaCount]
                        ),
                        lists:foreach(fun({Slot, Att}) ->
                            AssetId = maps:get(<<"asset_id">>, Att),
                            Cap = sanitize_text(maps:get(<<"caption">>, Att, <<>>), 240),
                            CapCipher = case Cap of <<>> -> null; _ -> devhub_crypto:encrypt_at_rest(Cap) end,
                            TrimStart = parse_opt_int(maps:get(<<"trim_start_ms">>, Att, null)),
                            TrimEnd = parse_opt_int(maps:get(<<"trim_end_ms">>, Att, null)),
                            CustomThumb = maps:get(<<"custom_thumbnail_asset_id">>, Att, null),
                            {ok, _} = epgsql:equery(
                                Tx,
                                "INSERT INTO post_attachments (post_id, slot_index, asset_id, caption_cipher, trim_start_ms, trim_end_ms, custom_thumbnail_asset_id) "
                                "VALUES ($1::uuid, $2, $3::uuid, $4, $5, $6, $7::uuid)",
                                [PostId, Slot, AssetId, CapCipher, TrimStart, TrimEnd, CustomThumb]
                            ),
                            {ok, _} = epgsql:equery(Tx, "UPDATE media_assets SET ref_count = ref_count + 1 WHERE asset_id = $1::uuid", [AssetId])
                        end, lists:zip(lists:seq(0, MediaCount - 1), CleanAttachments)),
                        #{
                            <<"post_id">> => PostId,
                            <<"text">> => CleanText,
                            <<"background_id">> => EffectiveBg,
                            <<"background_auto_removed">> => (BgIn =/= <<>> andalso EffectiveBg =:= <<>>),
                            <<"font_id">> => FontId,
                            <<"font_size_sp">> => FontSize,
                            <<"audience">> => Audience,
                            <<"media_count">> => MediaCount,
                            <<"created_at">> => CreatedAt
                        }
                    end),
                    audit_post_event(UserId, DeviceIdHash, IpHmac, <<"/v1/posts">>, <<"post_created">>, <<"ok">>),
                    reply_json(Req, 201, PostRes, State)
            end;
        error ->
            reply_json(Req, 400, #{<<"error">> => <<"bad_request">>}, State)
    end.

handle_list_posts(UserId, Role, DeviceIdHash, Req, State) ->
    Posts = devhub_db:with_rls_tx(UserId, Role, DeviceIdHash, fun(Tx) ->
        {ok, _, Rows} = epgsql:equery(
            Tx,
            "SELECT post_id::text, author_user_id::text, body_cipher, background_id, font_id, font_size_sp, audience, media_count, created_at::text "
            "FROM posts WHERE author_user_id = $1::uuid ORDER BY created_at DESC LIMIT 50",
            [UserId]
        ),
        [#{
            <<"post_id">> => PId,
            <<"author_user_id">> => Author,
            <<"text">> => devhub_crypto:decrypt_at_rest(BodyC),
            <<"background_id">> => Bg,
            <<"font_id">> => FId,
            <<"font_size_sp">> => FSize,
            <<"audience">> => Aud,
            <<"media_count">> => MCount,
            <<"created_at">> => Created
        } || {PId, Author, BodyC, Bg, FId, FSize, Aud, MCount, Created} <- Rows]
    end),
    reply_json(Req, 200, #{<<"posts">> => Posts}, State).

validate_attachments(Atts, Text) when is_list(Atts) ->
    case {length(Atts) =< ?MAX_POST_PHOTOS, length(Atts) > 0 orelse byte_size(Text) > 0} of
        {false, _} -> {error, <<"too_many_attachments">>};
        {_, false} -> {error, <<"empty_post">>};
        {true, true} -> {ok, Atts}
    end;
validate_attachments(_, _) ->
    {error, <<"invalid_attachments">>}.

sanitize_audience(Aud) ->
    Low = string:lowercase(Aud),
    case lists:member(Low, [<<"public">>, <<"friends">>, <<"subscribers">>, <<"nobody">>]) of
        true -> Low;
        false -> <<"public">>
    end.

sanitize_font_id(F) ->
    Low = string:lowercase(F),
    case lists:member(Low, [<<"jakarta">>, <<"inter">>, <<"serif">>, <<"mono">>, <<"cursive">>, <<"display">>]) of
        true -> Low;
        false -> <<"jakarta">>
    end.

sanitize_bg_id(<<>>) -> <<>>;
sanitize_bg_id(Bg) ->
    Allowed = [
        <<"bg_sunset">>, <<"bg_aurora">>, <<"bg_ocean">>, <<"bg_circuit">>, <<"bg_forest">>,
        <<"grad_crimson">>, <<"grad_violet">>, <<"grad_cobalt">>, <<"grad_ember">>, <<"grad_slate">>,
        <<"solid_crimson">>, <<"solid_obsidian">>, <<"solid_royal">>, <<"solid_teal">>, <<"solid_charcoal">>
    ],
    case lists:member(Bg, Allowed) of
        true -> Bg;
        false -> <<>>
    end.

sanitize_text(Bin, MaxLen) when is_binary(Bin) ->
    NoTags = re:replace(Bin, "<[^>]*>", "", [global, {return, binary}]),
    CleanCtrl = re:replace(NoTags, "[\\x00-\\x08\\x0B\\x0C\\x0E-\\x1F\\x7F]", "", [global, {return, binary}]),
    Trimmed = string:trim(CleanCtrl),
    case byte_size(Trimmed) > MaxLen of
        true -> binary:part(Trimmed, 0, MaxLen);
        false -> Trimmed
    end;
sanitize_text(_, _) -> <<>>.

clamp_int(V, Min, Max) when is_integer(V) -> max(Min, min(Max, V));
clamp_int(_, Min, _) -> Min.

parse_opt_int(null) -> null;
parse_opt_int(V) when is_integer(V) -> V;
parse_opt_int(B) when is_binary(B) ->
    try binary_to_integer(B) catch _:_ -> null end;
parse_opt_int(_) -> null.

read_multipart_fields(Req0, Acc) ->
    case cowboy_req:read_part(Req0) of
        {ok, Headers, Req1} ->
            Name = part_field_name(Headers),
            {ok, Data, Req2} = read_part_bytes(Req1, <<>>),
            read_multipart_fields(Req2, maps:put(Name, Data, Acc));
        {done, Req1} ->
            {Acc, Req1}
    end.

read_part_bytes(Req0, Acc) ->
    case cowboy_req:read_part_body(Req0, #{length => 12582912, period => 15000}) of
        {ok, Data, Req1} -> {ok, <<Acc/binary, Data/binary>>, Req1};
        {more, Data, Req1} -> read_part_bytes(Req1, <<Acc/binary, Data/binary>>)
    end.

stream_multipart_video(Req0, TempPath, MetaAcc) ->
    case cowboy_req:read_part(Req0) of
        {ok, Headers, Req1} ->
            case part_field_name(Headers) of
                <<"file">> ->
                    case file:open(binary_to_list(TempPath), [write, binary]) of
                        {ok, Fd} ->
                            Res = stream_part_to_fd(Req1, Fd, 0),
                            _ = file:close(Fd),
                            case Res of
                                {ok, Req2} -> stream_multipart_video(Req2, TempPath, MetaAcc);
                                {error, Reason, Req2} -> {error, Reason, Req2}
                            end;
                        _ ->
                            {error, quarantine_open_failed, Req1}
                    end;
                Field ->
                    {ok, Val, Req2} = read_part_bytes(Req1, <<>>),
                    stream_multipart_video(Req2, TempPath, maps:put(Field, Val, MetaAcc))
            end;
        {done, Req1} ->
            {ok, MetaAcc, Req1}
    end.

stream_part_to_fd(Req0, Fd, TotalBytes) ->
    case cowboy_req:read_part_body(Req0, #{length => 2097152, period => 20000}) of
        {ok, Chunk, Req1} ->
            NewTotal = TotalBytes + byte_size(Chunk),
            case NewTotal =< ?MAX_VIDEO_BYTES of
                true ->
                    ok = file:write(Fd, Chunk),
                    {ok, Req1};
                false ->
                    {error, file_too_large, Req1}
            end;
        {more, Chunk, Req1} ->
            NewTotal = TotalBytes + byte_size(Chunk),
            case NewTotal =< ?MAX_VIDEO_BYTES of
                true ->
                    ok = file:write(Fd, Chunk),
                    stream_part_to_fd(Req1, Fd, NewTotal);
                false ->
                    {error, file_too_large, Req1}
            end
    end.

part_field_name(Headers) ->
    case cow_multipart:form_data(Headers) of
        {data, Name} -> Name;
        {file, Name, _Filename, _CT} -> Name
    end.

read_json_body(Req0, Acc) ->
    case cowboy_req:read_body(Req0, #{length => 16777216, period => 15000}) of
        {ok, Data, Req1} -> {ok, <<Acc/binary, Data/binary>>, Req1};
        {more, Data, Req1} -> read_json_body(Req1, <<Acc/binary, Data/binary>>)
    end.

safe_b64_decode(B64) ->
    try {ok, base64:decode(B64)} catch _:_ -> error end.

audit_post_event(UserId, DeviceIdHash, IpHmac, Endpoint, Action, Outcome) ->
    devhub_db:with_rls_tx(UserId, <<"auth_gateway">>, DeviceIdHash, fun(Tx) ->
        devhub_db:log_audit(Tx, UserId, DeviceIdHash, IpHmac, Endpoint, Action, Outcome)
    end).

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
