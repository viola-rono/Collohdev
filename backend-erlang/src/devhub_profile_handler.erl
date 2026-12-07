-module(devhub_profile_handler).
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

handle_authenticated(<<"GET">>, <<"/v1/profile/me">>, _Body, UserId, Role, DeviceIdHash, IpHmac, Req, State) ->
    Profile = devhub_db:with_rls_tx(UserId, Role, DeviceIdHash, fun(Tx) ->
        ensure_and_load_profile(Tx, UserId)
    end),
    log_profile_event(UserId, DeviceIdHash, IpHmac, <<"profile_fetch">>, <<"ok">>, null),
    reply_json(Req, 200, Profile, State);

handle_authenticated(<<"PUT">>, <<"/v1/profile/me">>, BodyBin, UserId, _Role, DeviceIdHash, IpHmac, Req, State) ->
    case decode_json(BodyBin) of
        {ok, Payload} ->
            case sanitize_profile_payload(Payload) of
                {error, Reason} ->
                    log_profile_event(UserId, DeviceIdHash, IpHmac, <<"profile_update">>, <<"validation_rejected">>, null),
                    reply_json(Req, 400, #{<<"error">> => Reason}, State);
                {ok, Clean} ->
                    Result = devhub_db:with_rls_tx(UserId, <<"auth_gateway">>, DeviceIdHash, fun(Tx) ->
                        _ = ensure_and_load_profile(Tx, UserId),
                        update_profile_tx(Tx, UserId, Clean)
                    end),
                    case Result of
                        {ok, Updated} ->
                            log_profile_event(UserId, DeviceIdHash, IpHmac, <<"profile_update">>, <<"updated">>, null),
                            reply_json(Req, 200, Updated, State);
                        {error, username_taken} ->
                            log_profile_event(UserId, DeviceIdHash, IpHmac, <<"profile_update">>, <<"username_conflict">>, null),
                            reply_json(Req, 409, #{<<"error">> => <<"username_taken">>}, State)
                    end
            end;
        error ->
            reply_json(Req, 400, #{<<"error">> => <<"bad_request">>}, State)
    end;

handle_authenticated(<<"POST">>, <<"/v1/profile/media/avatar">>, BodyBin, UserId, _Role, DeviceIdHash, IpHmac, Req, State) ->
    case decode_json(BodyBin) of
        {ok, #{<<"ext">> := Ext, <<"data_b64">> := B64}} ->
            case safe_b64_decode(B64) of
                {ok, RawBytes} ->
                    case devhub_media_sanitizer:process_isolated(RawBytes, Ext, avatar) of
                        {ok, MediaMeta} ->
                            save_media_slot(UserId, DeviceIdHash, IpHmac, <<"avatar">>, 0, MediaMeta, Req, State);
                        {error, Reason} ->
                            log_profile_event(UserId, DeviceIdHash, IpHmac, <<"avatar_upload">>, atom_to_binary(Reason), null),
                            reply_json(Req, 400, #{<<"error">> => atom_to_binary(Reason)}, State)
                    end;
                error ->
                    reply_json(Req, 400, #{<<"error">> => <<"invalid_media_encoding">>}, State)
            end;
        _ ->
            reply_json(Req, 400, #{<<"error">> => <<"bad_request">>}, State)
    end;

handle_authenticated(<<"POST">>, <<"/v1/profile/media/backgrounds">>, BodyBin, UserId, _Role, DeviceIdHash, IpHmac, Req, State) ->
    case decode_json(BodyBin) of
        {ok, #{<<"items">> := Items}} when is_list(Items), length(Items) >= 1, length(Items) =< 5 ->
            Processed = process_background_batch(Items, 0, []),
            case Processed of
                {error, Reason} ->
                    log_profile_event(UserId, DeviceIdHash, IpHmac, <<"backgrounds_upload">>, atom_to_binary(Reason), null),
                    reply_json(Req, 400, #{<<"error">> => atom_to_binary(Reason)}, State);
                {ok, CleanList} ->
                    SavedMeta = devhub_db:with_rls_tx(UserId, <<"auth_gateway">>, DeviceIdHash, fun(Tx) ->
                        {ok, _} = epgsql:equery(
                            Tx,
                            "DELETE FROM profile_media WHERE user_id = $1::uuid AND media_kind = 'background'",
                            [UserId]
                        ),
                        [insert_media_row(Tx, UserId, <<"background">>, Slot, Meta) || {Slot, Meta} <- CleanList]
                    end),
                    lists:foreach(fun({_, #{fingerprint_sha256 := Fp}}) ->
                        log_profile_event(UserId, DeviceIdHash, IpHmac, <<"background_upload">>, <<"stored">>, Fp)
                    end, CleanList),
                    reply_json(Req, 200, #{<<"backgrounds">> => SavedMeta}, State)
            end;
        _ ->
            reply_json(Req, 400, #{<<"error">> => <<"invalid_background_batch">>}, State)
    end;

handle_authenticated(_Method, _Path, _Body, _UserId, _Role, _Dev, _Ip, Req, State) ->
    reply_json(Req, 404, #{<<"error">> => <<"not_found">>}, State).

process_background_batch([], _Idx, Acc) ->
    {ok, lists:reverse(Acc)};
process_background_batch([#{<<"ext">> := Ext, <<"data_b64">> := B64} | Rest], Idx, Acc) ->
    case safe_b64_decode(B64) of
        {ok, RawBytes} ->
            case devhub_media_sanitizer:process_isolated(RawBytes, Ext, background) of
                {ok, Meta} -> process_background_batch(Rest, Idx + 1, [{Idx, Meta} | Acc]);
                {error, Reason} -> {error, Reason}
            end;
        error ->
            {error, invalid_media_encoding}
    end;
process_background_batch(_, _, _) ->
    {error, bad_request}.

save_media_slot(UserId, DeviceIdHash, IpHmac, Kind, Slot, MediaMeta, Req, State) ->
    Saved = devhub_db:with_rls_tx(UserId, <<"auth_gateway">>, DeviceIdHash, fun(Tx) ->
        insert_media_row(Tx, UserId, Kind, Slot, MediaMeta)
    end),
    Fp = maps:get(fingerprint_sha256, MediaMeta),
    log_profile_event(UserId, DeviceIdHash, IpHmac, <<"avatar_upload">>, <<"stored">>, Fp),
    reply_json(Req, 200, Saved, State).

insert_media_row(Tx, UserId, Kind, Slot, #{filename := F, fingerprint_sha256 := Fp, byte_size := Size, mime_type := Mime}) ->
    {ok, _, [{MediaId}]} = epgsql:equery(
        Tx,
        "INSERT INTO profile_media (user_id, media_kind, slot_index, storage_filename, mime_type, byte_size, fingerprint_sha256) "
        "VALUES ($1::uuid, $2, $3, $4, $5, $6, $7) "
        "ON CONFLICT (user_id, media_kind, slot_index) DO UPDATE SET "
        "storage_filename = EXCLUDED.storage_filename, mime_type = EXCLUDED.mime_type, "
        "byte_size = EXCLUDED.byte_size, fingerprint_sha256 = EXCLUDED.fingerprint_sha256, created_at = NOW() "
        "RETURNING media_id::text",
        [UserId, Kind, Slot, F, Mime, Size, Fp]
    ),
    #{
        <<"media_id">> => MediaId,
        <<"filename">> => F,
        <<"fingerprint_sha256">> => Fp,
        <<"byte_size">> => Size
    }.

ensure_and_load_profile(Tx, UserId) ->
    {ok, _, Existing} = epgsql:equery(
        Tx,
        "SELECT display_name_cipher, username, country_iso, gender, dob_cipher, phone_cipher, phone_verified, bio_cipher, followers_count, following_count "
        "FROM user_profiles WHERE user_id = $1::uuid",
        [UserId]
    ),
    case Existing of
        [{NameC, Username, Country, Gender, DobC, PhoneC, Verified, BioC, Followers, Following}] ->
            build_profile_json(Tx, UserId, NameC, Username, Country, Gender, DobC, PhoneC, Verified, BioC, Followers, Following);
        [] ->
            {ok, _, UserRows} = epgsql:equery(
                Tx,
                "SELECT phone_hmac, phone_ciphertext, email_ciphertext FROM users WHERE user_id = $1::uuid",
                [UserId]
            ),
            {PhoneHmac, PhoneCipher, EmailCipher} = hd(UserRows),
            DefaultName = derive_default_name(EmailCipher),
            PhoneVerified = PhoneHmac =/= null,
            RandomHandle = allocate_unique_username(Tx),
            NameCipher = devhub_crypto:encrypt_at_rest(DefaultName),
            {ok, 1} = epgsql:equery(
                Tx,
                "INSERT INTO user_profiles (user_id, display_name_cipher, username, phone_hmac, phone_cipher, phone_verified) "
                "VALUES ($1::uuid, $2, $3, $4, $5, $6)",
                [UserId, NameCipher, RandomHandle, PhoneHmac, PhoneCipher, PhoneVerified]
            ),
            build_profile_json(Tx, UserId, NameCipher, RandomHandle, <<"NG">>, <<"prefer_not_to_say">>, null, PhoneCipher, PhoneVerified, null, 0, 0)
    end.

allocate_unique_username(Tx) ->
    <<N:32>> = crypto:strong_rand_bytes(4),
    Num = 10000000 + (N rem 90000000),
    Candidate = list_to_binary(io_lib:format("dev~B", [Num])),
    {ok, _, Rows} = epgsql:equery(Tx, "SELECT 1 FROM user_profiles WHERE username = $1", [Candidate]),
    case Rows of
        [] -> Candidate;
        _ -> allocate_unique_username(Tx)
    end.

derive_default_name(null) -> <<"devuser">>;
derive_default_name(EmailCipher) ->
    Email = devhub_crypto:decrypt_at_rest(EmailCipher),
    case binary:split(Email, <<"@">>) of
        [Prefix, _] when byte_size(Prefix) > 0 -> sanitize_text(Prefix, 32);
        _ -> <<"devuser">>
    end.

update_profile_tx(Tx, UserId, Clean) ->
    #{
        display_name := Name,
        username := Username,
        country_iso := Country,
        gender := Gender,
        date_of_birth := Dob,
        bio := Bio
    } = Clean,
    {ok, _, ConflictRows} = epgsql:equery(
        Tx,
        "SELECT 1 FROM user_profiles WHERE username = $1 AND user_id <> $2::uuid",
        [Username, UserId]
    ),
    case ConflictRows of
        [_ | _] ->
            {error, username_taken};
        [] ->
            NameC = devhub_crypto:encrypt_at_rest(Name),
            DobC = case Dob of <<>> -> null; _ -> devhub_crypto:encrypt_at_rest(Dob) end,
            BioC = case Bio of <<>> -> null; _ -> devhub_crypto:encrypt_at_rest(Bio) end,
            {ok, 1} = epgsql:equery(
                Tx,
                "UPDATE user_profiles SET display_name_cipher = $2, username = $3, country_iso = $4, "
                "gender = $5, dob_cipher = $6, bio_cipher = $7, updated_at = NOW() WHERE user_id = $1::uuid",
                [UserId, NameC, Username, Country, Gender, DobC, BioC]
            ),
            {ok, ensure_and_load_profile(Tx, UserId)}
    end.

build_profile_json(Tx, UserId, NameC, Username, Country, Gender, DobC, PhoneC, Verified, BioC, Followers, Following) ->
    {ok, _, MediaRows} = epgsql:equery(
        Tx,
        "SELECT media_kind, slot_index, storage_filename, fingerprint_sha256 FROM profile_media "
        "WHERE user_id = $1::uuid ORDER BY media_kind, slot_index ASC",
        [UserId]
    ),
    Avatar = [#{<<"filename">> => F, <<"fingerprint">> => Fp} || {<<"avatar">>, _, F, Fp} <- MediaRows],
    Bgs = [#{<<"slot">> => S, <<"filename">> => F, <<"fingerprint">> => Fp} || {<<"background">>, S, F, Fp} <- MediaRows],
    #{
        <<"display_name">> => devhub_crypto:decrypt_at_rest(NameC),
        <<"username">> => Username,
        <<"country_iso">> => Country,
        <<"gender">> => Gender,
        <<"date_of_birth">> => decrypt_opt(DobC),
        <<"phone_e164">> => decrypt_opt(PhoneC),
        <<"phone_verified">> => Verified,
        <<"bio">> => decrypt_opt(BioC),
        <<"followers_count">> => Followers,
        <<"following_count">> => Following,
        <<"avatar">> => case Avatar of [A | _] -> A; [] -> null end,
        <<"backgrounds">> => Bgs
    }.

decrypt_opt(null) -> <<>>;
decrypt_opt(Cipher) -> devhub_crypto:decrypt_at_rest(Cipher).

sanitize_profile_payload(Map) ->
    Name = sanitize_text(maps:get(<<"display_name">>, Map, <<"devuser">>), 50),
    Username = string:lowercase(maps:get(<<"username">>, Map, <<>>)),
    Country = string:uppercase(maps:get(<<"country_iso">>, Map, <<"NG">>)),
    Gender = string:lowercase(maps:get(<<"gender">>, Map, <<"prefer_not_to_say">>)),
    Dob = maps:get(<<"date_of_birth">>, Map, <<>>),
    Bio = sanitize_text(maps:get(<<"bio">>, Map, <<>>), 160),
    ValidUser = re:run(Username, "^[a-z0-9_]{4,24}$", [{capture, none}]) =:= match,
    ValidCountry = re:run(Country, "^[A-Z]{2}$", [{capture, none}]) =:= match,
    ValidGender = lists:member(Gender, [<<"prefer_not_to_say">>, <<"male">>, <<"female">>, <<"non_binary">>, <<"other">>]),
    ValidDob = Dob =:= <<>> orelse re:run(Dob, "^(19|20)[0-9]{2}-(0[1-9]|1[0-2])-(0[1-9]|[12][0-9]|3[01])$", [{capture, none}]) =:= match,
    case {byte_size(Name) > 0, ValidUser, ValidCountry, ValidGender, ValidDob} of
        {true, true, true, true, true} ->
            {ok, #{
                display_name => Name,
                username => Username,
                country_iso => Country,
                gender => Gender,
                date_of_birth => Dob,
                bio => Bio
            }};
        _ ->
            {error, <<"validation_failed">>}
    end.

sanitize_text(Bin, MaxLen) ->
    NoTags = re:replace(Bin, "<[^>]*>", "", [global, {return, binary}]),
    CleanCtrl = re:replace(NoTags, "[\\x00-\\x08\\x0B\\x0C\\x0E-\\x1F\\x7F]", "", [global, {return, binary}]),
    Trimmed = string:trim(CleanCtrl),
    case byte_size(Trimmed) > MaxLen of
        true -> binary:part(Trimmed, 0, MaxLen);
        false -> Trimmed
    end.

safe_b64_decode(B64) ->
    try
        {ok, base64:decode(B64)}
    catch _:_ ->
        error
    end.

read_full_body(Req0, Acc) ->
    case cowboy_req:read_body(Req0, #{length => 16777216, period => 15000}) of
        {ok, Data, Req1} -> {ok, <<Acc/binary, Data/binary>>, Req1};
        {more, Data, Req1} -> read_full_body(Req1, <<Acc/binary, Data/binary>>)
    end.

log_profile_event(UserId, DeviceIdHash, IpHmac, Action, Outcome, Fingerprint) ->
    devhub_db:with_rls_tx(UserId, <<"auth_gateway">>, DeviceIdHash, fun(Tx) ->
        {ok, 1} = epgsql:equery(
            Tx,
            "INSERT INTO profile_audit_logs (user_id, device_id_hash, ip_hmac, action, outcome, media_fingerprint) "
            "VALUES ($1::uuid, $2, $3, $4, $5, $6)",
            [UserId, DeviceIdHash, IpHmac, Action, Outcome, Fingerprint]
        ),
        ok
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
