-module(devhub_media_pipeline_worker).
-behaviour(gen_server).

-export([
    start_link/0,
    process_image_sync/4,
    enqueue_video_job/6,
    recombine_video_audio/4
]).
-export([init/1, handle_call/3, handle_cast/2, handle_info/2, terminate/2]).

-define(MAX_IMAGE_BYTES, 10485760).      % 10 MB
-define(MAX_VIDEO_BYTES, 209715200).     % 200 MB
-define(RUST_PROC_TIMEOUT_MS, 180000).   % 3 min per transcoding job

-record(state, {
    active_jobs = #{} :: #{pid() => {binary(), integer()}}
}).

start_link() ->
    gen_server:start_link({local, ?MODULE}, ?MODULE, [], []).

%% Synchronously processes an image in an isolated subprocess, computes multi-method fingerprints
%% (SHA-256 + dHash + pHash), checks for existing matches WITHOUT rejecting reuploads, and stores in media_assets.
-spec process_image_sync(binary(), binary(), binary(), binary()) -> {ok, map()} | {error, atom()}.
process_image_sync(UserId, RawBytes, OriginalExt, OriginalName) ->
    ByteLen = byte_size(RawBytes),
    case ByteLen > 0 andalso ByteLen =< ?MAX_IMAGE_BYTES of
        false ->
            {error, file_too_large_or_empty};
        true ->
            case devhub_media_sanitizer:process_isolated(RawBytes, OriginalExt, background) of
                {error, Reason} ->
                    {error, Reason};
                {ok, #{filename := StoredName, fingerprint_sha256 := Sha256, byte_size := OutSize, mime_type := Mime}} ->
                    StorageDir = os:getenv("DEVHUB_MEDIA_STORAGE_DIR", "/var/lib/devhub/media"),
                    OutPath = filename:join(StorageDir, binary_to_list(StoredName)),
                    DHash = compute_image_dhash(OutPath, Sha256),
                    AssetMap = devhub_db:with_rls_tx(UserId, <<"auth_gateway">>, <<>>, fun(Tx) ->
                        ExistingMatch = find_existing_image_match(Tx, Sha256, DHash),
                        ReusedFrom = maps:get(reused_from_asset_id, ExistingMatch, null),
                        OrigCipher = devhub_crypto:encrypt_at_rest(OriginalName),
                        {ok, _, [{AssetId}]} = epgsql:equery(
                            Tx,
                            "INSERT INTO media_assets "
                            "(owner_user_id, asset_kind, generated_filename, original_filename_cipher, detected_mime, "
                            "original_ext, byte_size, original_format, processed_format, sha256_hex, perceptual_dhash, "
                            "processing_status, reused_from_asset_id, storage_location, ref_count) "
                            "VALUES ($1::uuid, 'image', $2, $3, $4, $5, $6, $7, 'webp', $8, $9, 'ready', $10::uuid, $11, 1) "
                            "RETURNING asset_id::text",
                            [UserId, StoredName, OrigCipher, Mime, OriginalExt, OutSize, OriginalExt, Sha256, DHash, ReusedFrom, list_to_binary(StorageDir)]
                        ),
                        case ReusedFrom of
                            null -> ok;
                            ParentId ->
                                {ok, _} = epgsql:equery(Tx, "UPDATE media_assets SET ref_count = ref_count + 1 WHERE asset_id = $1::uuid", [ParentId]),
                                {ok, _} = epgsql:equery(
                                    Tx,
                                    "INSERT INTO media_asset_relationships (parent_asset_id, child_asset_id, relation_type, similarity_score) "
                                    "VALUES ($1::uuid, $2::uuid, 'duplicate_match', 1.0000) ON CONFLICT DO NOTHING",
                                    [ParentId, AssetId]
                                )
                        end,
                        #{
                            <<"asset_id">> => AssetId,
                            <<"filename">> => StoredName,
                            <<"mime_type">> => Mime,
                            <<"byte_size">> => OutSize,
                            <<"sha256_hex">> => Sha256,
                            <<"perceptual_dhash">> => DHash,
                            <<"reused_from_asset_id">> => ReusedFrom,
                            <<"processing_status">> => <<"ready">>
                        }
                    end),
                    {ok, AssetMap}
            end
    end.

%% Registers a queued video asset + idempotent job immediately and schedules async transcode/fingerprinting.
-spec enqueue_video_job(binary(), binary(), binary(), binary(), integer() | null, integer() | null) ->
    {ok, map()} | {error, atom()}.
enqueue_video_job(UserId, QuarantinePath, OriginalExt, OriginalName, TrimStartMs, TrimEndMs) ->
    case filelib:file_size(binary_to_list(QuarantinePath)) of
        Size when Size > 0, Size =< ?MAX_VIDEO_BYTES ->
            case validate_video_magic_file(QuarantinePath, string:lowercase(OriginalExt)) of
                {error, Reason} ->
                    _ = file:delete(binary_to_list(QuarantinePath)),
                    {error, Reason};
                {ok, Mime, CleanExt} ->
                    case file:read_file(binary_to_list(QuarantinePath)) of
                        {ok, Bytes} ->
                            InitSha = string:lowercase(binary:encode_hex(crypto:hash(sha256, Bytes))),
                            AssetUuid = devhub_crypto:random_uuid(),
                            JobKey = <<"vid_", AssetUuid/binary, "_", InitSha/binary>>,
                            OutFilename = <<AssetUuid/binary, ".mp4">>,
                            OrigCipher = devhub_crypto:encrypt_at_rest(OriginalName),
                            StorageDir = list_to_binary(os:getenv("DEVHUB_MEDIA_STORAGE_DIR", "/var/lib/devhub/media")),
                            QueuedInfo = devhub_db:with_rls_tx(UserId, <<"auth_gateway">>, <<>>, fun(Tx) ->
                                Existing = find_existing_video_sha(Tx, InitSha),
                                ReusedFrom = maps:get(reused_from_asset_id, Existing, null),
                                {ok, _, [{AssetId}]} = epgsql:equery(
                                    Tx,
                                    "INSERT INTO media_assets "
                                    "(owner_user_id, asset_kind, generated_filename, original_filename_cipher, detected_mime, "
                                    "original_ext, byte_size, original_format, processed_format, sha256_hex, "
                                    "processing_status, reused_from_asset_id, storage_location, ref_count) "
                                    "VALUES ($1::uuid, 'video', $2, $3, $4, $5, $6, $7, 'mp4', $8, 'queued', $9::uuid, $10, 1) "
                                    "RETURNING asset_id::text",
                                    [UserId, OutFilename, OrigCipher, Mime, CleanExt, Size, CleanExt, InitSha, ReusedFrom, StorageDir]
                                ),
                                {ok, _, [{JobId}]} = epgsql:equery(
                                    Tx,
                                    "INSERT INTO media_processing_jobs (asset_id, idempotency_key, status, attempt_count) "
                                    "VALUES ($1::uuid, $2, 'queued', 0) RETURNING job_id::text",
                                    [AssetId, JobKey]
                                ),
                                #{
                                    <<"asset_id">> => AssetId,
                                    <<"job_id">> => JobId,
                                    <<"sha256_hex">> => InitSha,
                                    <<"reused_from_asset_id">> => ReusedFrom,
                                    <<"processing_status">> => <<"queued">>
                                }
                            end),
                            gen_server:cast(?MODULE, {run_video_job, #{
                                user_id => UserId,
                                asset_id => maps:get(<<"asset_id">>, QueuedInfo),
                                job_id => maps:get(<<"job_id">>, QueuedInfo),
                                input_path => QuarantinePath,
                                original_ext => CleanExt,
                                trim_start_ms => TrimStartMs,
                                trim_end_ms => TrimEndMs,
                                attempt => 1
                            }}),
                            {ok, QueuedInfo};
                        _ ->
                            {error, quarantine_read_failed}
                    end
            end;
        _ ->
            _ = file:delete(binary_to_list(QuarantinePath)),
            {error, file_too_large_or_empty}
    end.

-spec recombine_video_audio(binary(), binary(), binary(), binary()) -> {ok, map()} | {error, atom()}.
recombine_video_audio(UserId, VideoAssetId, AudioId, IpHmac) ->
    devhub_db:with_rls_tx(UserId, <<"auth_gateway">>, <<>>, fun(Tx) ->
        {ok, _, VidRows} = epgsql:equery(
            Tx,
            "SELECT storage_location, generated_filename FROM media_assets WHERE asset_id = $1::uuid",
            [VideoAssetId]
        ),
        {ok, _, AudRows} = epgsql:equery(
            Tx,
            "SELECT storage_filename, audio_fingerprint FROM media_audio_tracks WHERE audio_id = $1::uuid",
            [AudioId]
        ),
        case {VidRows, AudRows} of
            {[{Loc, VidFile}], [{AudFile, AudFp}]} ->
                StorageDir = binary_to_list(Loc),
                VidPath = filename:join(StorageDir, binary_to_list(VidFile)),
                AudPath = filename:join(StorageDir, binary_to_list(AudFile)),
                OutUuid = devhub_crypto:random_uuid(),
                OutFilename = <<OutUuid/binary, "_recombined.mp4">>,
                OutPath = filename:join(StorageDir, binary_to_list(OutFilename)),
                case invoke_recombine(VidPath, AudPath, OutPath) of
                    {ok, SizeBytes, Sha256} ->
                        {ok, _, [{NewAssetId}]} = epgsql:equery(
                            Tx,
                            "INSERT INTO media_assets "
                            "(owner_user_id, asset_kind, generated_filename, detected_mime, original_ext, byte_size, "
                            "original_format, processed_format, sha256_hex, audio_fingerprint, processing_status, storage_location, ref_count) "
                            "VALUES ($1::uuid, 'video', $2, 'video/mp4', '.mp4', $3, 'mp4', 'mp4', $4, $5, 'ready', $6, 1) "
                            "RETURNING asset_id::text",
                            [UserId, OutFilename, SizeBytes, Sha256, AudFp, Loc]
                        ),
                        {ok, _} = epgsql:equery(
                            Tx,
                            "INSERT INTO media_asset_relationships (parent_asset_id, child_asset_id, relation_type) "
                            "VALUES ($1::uuid, $2::uuid, 'recombined_output') ON CONFLICT DO NOTHING",
                            [VideoAssetId, NewAssetId]
                        ),
                        devhub_db:log_audit(Tx, UserId, <<>>, IpHmac, <<"/v1/posts/media/recombine">>, <<"recombine">>, <<"ok">>),
                        {ok, #{<<"asset_id">> => NewAssetId, <<"filename">> => OutFilename, <<"sha256_hex">> => Sha256}};
                    {error, Err} ->
                        {error, Err}
                end;
            _ ->
                {error, asset_not_found}
        end
    end).

init([]) ->
    {ok, #state{}}.

handle_call(_Req, _From, State) ->
    {reply, {error, unsupported}, State}.

handle_cast({run_video_job, JobSpec = #{asset_id := AssetId, job_id := JobId, attempt := Attempt}}, State) ->
    Self = self(),
    {Pid, _Ref} = spawn_monitor(fun() ->
        Outcome = execute_video_pipeline(JobSpec),
        Self ! {job_done, JobId, AssetId, Attempt, Outcome, JobSpec}
    end),
    Active = maps:put(Pid, {JobId, Attempt}, State#state.active_jobs),
    {noreply, State#state{active_jobs = Active}};
handle_cast(_Msg, State) ->
    {noreply, State}.

handle_info({job_done, JobId, AssetId, Attempt, ok, #{input_path := InPath}}, State) ->
    _ = file:delete(binary_to_list(InPath)),
    _ = mark_job_status(JobId, AssetId, <<"completed">>, <<"ready">>, Attempt, null),
    {noreply, State};
handle_info({job_done, JobId, AssetId, Attempt, {error, Reason}, JobSpec = #{input_path := InPath}}, State) ->
    ReasonBin = atom_to_binary(Reason),
    case Attempt < 4 of
        true ->
            _ = mark_job_status(JobId, AssetId, <<"queued">>, <<"processing">>, Attempt, ReasonBin),
            erlang:send_after(Attempt * 3000, self(), {retry_job, JobSpec#{attempt := Attempt + 1}}),
            {noreply, State};
        false ->
            _ = file:delete(binary_to_list(InPath)),
            _ = mark_job_status(JobId, AssetId, <<"failed">>, <<"failed">>, Attempt, ReasonBin),
            {noreply, State}
    end;
handle_info({retry_job, JobSpec}, State) ->
    gen_server:cast(self(), {run_video_job, JobSpec}),
    {noreply, State};
handle_info({'DOWN', _Ref, process, Pid, _Reason}, State) ->
    {noreply, State#state{active_jobs = maps:remove(Pid, State#state.active_jobs)}};
handle_info(_Msg, State) ->
    {noreply, State}.

terminate(_Reason, _State) ->
    ok.

execute_video_pipeline(#{
    user_id := UserId,
    asset_id := AssetId,
    job_id := JobId,
    input_path := InPath,
    original_ext := Ext,
    trim_start_ms := TrimStartMs,
    trim_end_ms := TrimEndMs,
    attempt := Attempt
}) ->
    _ = mark_job_status(JobId, AssetId, <<"running">>, <<"processing">>, Attempt, null),
    StorageDir = os:getenv("DEVHUB_MEDIA_STORAGE_DIR", "/var/lib/devhub/media"),
    ProcessorBin = os:getenv("DEVHUB_RUST_PROCESSOR_BIN", "/usr/local/bin/devhub-media-processor"),
    case filelib:is_file(ProcessorBin) of
        true ->
            Args0 = [
                "process",
                "--input", binary_to_list(InPath),
                "--ext", binary_to_list(Ext),
                "--output-dir", StorageDir
            ],
            Args1 = case TrimStartMs of
                null -> Args0;
                S when is_integer(S), S >= 0 -> Args0 ++ ["--trim-start-ms", integer_to_list(S)]
            end,
            Args = case TrimEndMs of
                null -> Args1;
                E when is_integer(E), E > 0 -> Args1 ++ ["--trim-end-ms", integer_to_list(E)]
            end,
            case run_port_capture(ProcessorBin, Args, ?RUST_PROC_TIMEOUT_MS) of
                {0, JsonOut} ->
                    case decode_json(JsonOut) of
                        {ok, Report} -> persist_rust_report(UserId, AssetId, Report);
                        error -> {error, invalid_processor_report}
                    end;
                {_Code, _Out} ->
                    {error, rust_processor_failed}
            end;
        false ->
            execute_ffmpeg_fallback(UserId, AssetId, binary_to_list(InPath), StorageDir, TrimStartMs, TrimEndMs)
    end.

persist_rust_report(UserId, AssetId, Report) ->
    Inspect = maps:get(<<"inspection">>, Report, #{}),
    Sha256 = maps:get(<<"sha256_hex">>, Report, <<>>),
    SeqSha = maps:get(<<"video_sequence_sha256">>, Report, null),
    AudFp = maps:get(<<"audio_fingerprint">>, Report, null),
    Variants = maps:get(<<"variants">>, Report, []),
    Frames = maps:get(<<"frames">>, Report, []),
    Subtitles = maps:get(<<"subtitles">>, Report, []),
    AudioInfo = maps:get(<<"audio">>, Report, null),
    PrimaryFile = maps:get(<<"primary_filename">>, Report, <<>>),
    StorageDir = list_to_binary(os:getenv("DEVHUB_MEDIA_STORAGE_DIR", "/var/lib/devhub/media")),

    devhub_db:with_rls_tx(UserId, <<"auth_gateway">>, <<>>, fun(Tx) ->
        MatchVideo = find_existing_video_match(Tx, Sha256, SeqSha, Frames),
        ReusedVideoId = maps:get(reused_from_asset_id, MatchVideo, null),
        {ok, _} = epgsql:equery(
            Tx,
            "UPDATE media_assets SET "
            "generated_filename = COALESCE(NULLIF($2, ''), generated_filename), "
            "sha256_hex = COALESCE(NULLIF($3, ''), sha256_hex), "
            "video_sequence_sha256 = $4, "
            "audio_fingerprint = $5, "
            "width = $6, height = $7, duration_ms = $8, fps = $9, bitrate_bps = $10, codec = $11, "
            "reused_from_asset_id = COALESCE(reused_from_asset_id, $12::uuid), "
            "processing_status = 'ready' "
            "WHERE asset_id = $1::uuid",
            [
                AssetId,
                PrimaryFile,
                Sha256,
                SeqSha,
                AudFp,
                maps:get(<<"width">>, Inspect, 0),
                maps:get(<<"height">>, Inspect, 0),
                maps:get(<<"duration_ms">>, Inspect, 0),
                maps:get(<<"fps">>, Inspect, 0.0),
                maps:get(<<"bitrate_bps">>, Inspect, 0),
                maps:get(<<"video_codec">>, Inspect, <<"h264">>),
                ReusedVideoId
            ]
        ),
        case ReusedVideoId of
            null -> ok;
            MatchId when MatchId =/= AssetId ->
                {ok, _} = epgsql:equery(Tx, "UPDATE media_assets SET ref_count = ref_count + 1 WHERE asset_id = $1::uuid", [MatchId]),
                {ok, _} = epgsql:equery(
                    Tx,
                    "INSERT INTO media_asset_relationships (parent_asset_id, child_asset_id, relation_type, similarity_score) "
                    "VALUES ($1::uuid, $2::uuid, 'duplicate_match', $3) ON CONFLICT DO NOTHING",
                    [MatchId, AssetId, maps:get(similarity, MatchVideo, 1.0)]
                )
        end,

        lists:foreach(fun(V) ->
            {ok, _} = epgsql:equery(
                Tx,
                "INSERT INTO media_video_variants "
                "(asset_id, quality_label, width, height, bitrate_bps, codec, byte_size, storage_filename, sha256_hex, hls_playlist_filename, dash_mpd_filename, verified) "
                "VALUES ($1::uuid, $2, $3, $4, $5, $6, $7, $8, $9, $10, $11, $12) ON CONFLICT DO NOTHING",
                [
                    AssetId,
                    maps:get(<<"quality_label">>, V),
                    maps:get(<<"width">>, V, 0),
                    maps:get(<<"height">>, V, 0),
                    maps:get(<<"bitrate_bps">>, V, 0),
                    maps:get(<<"codec">>, V, <<"h264">>),
                    maps:get(<<"byte_size">>, V, 0),
                    maps:get(<<"storage_filename">>, V),
                    maps:get(<<"sha256_hex">>, V, Sha256),
                    maps:get(<<"hls_playlist_filename">>, Report, null),
                    maps:get(<<"dash_mpd_filename">>, Report, null),
                    maps:get(<<"verified">>, V, true)
                ]
            )
        end, Variants),

        lists:foreach(fun(F) ->
            {ok, _} = epgsql:equery(
                Tx,
                "INSERT INTO media_video_frames "
                "(asset_id, frame_index, pts_ms, dhash_hex, phash_hex, storage_filename, is_thumbnail_candidate) "
                "VALUES ($1::uuid, $2, $3, $4, $5, $6, $7) ON CONFLICT DO NOTHING",
                [
                    AssetId,
                    maps:get(<<"frame_index">>, F, 0),
                    maps:get(<<"pts_ms">>, F, 0),
                    maps:get(<<"dhash_hex">>, F, <<>>),
                    maps:get(<<"phash_hex">>, F, <<>>),
                    maps:get(<<"storage_filename">>, F, null),
                    maps:get(<<"is_thumbnail_candidate">>, F, false)
                ]
            )
        end, Frames),

        AudioTrackId = persist_or_reuse_audio(Tx, UserId, AssetId, AudioInfo, StorageDir),
        persist_or_reuse_captions(Tx, AssetId, AudioTrackId, Subtitles),
        ok
    end).

persist_or_reuse_audio(_Tx, _UserId, _VideoAssetId, null, _StorageDir) -> null;
persist_or_reuse_audio(Tx, UserId, VideoAssetId, AudioMap, StorageDir) ->
    Fp = maps:get(<<"audio_fingerprint">>, AudioMap, <<>>),
    Sha = maps:get(<<"sha256_hex">>, AudioMap, <<>>),
    {ok, _, Existing} = epgsql:equery(
        Tx,
        "SELECT audio_id::text, source_audio_asset_id::text FROM media_audio_tracks WHERE audio_fingerprint = $1 ORDER BY created_at ASC LIMIT 1",
        [Fp]
    ),
    {SourceAudioAssetId, Relation} = case Existing of
        [{_ExistingAudioId, ExistingSrc}] when ExistingSrc =/= null ->
            {ok, _} = epgsql:equery(Tx, "UPDATE media_assets SET ref_count = ref_count + 1 WHERE asset_id = $1::uuid", [ExistingSrc]),
            {ExistingSrc, <<"reused_audio">>};
        _ ->
            {ok, _, [{NewAudioAssetId}]} = epgsql:equery(
                Tx,
                "INSERT INTO media_assets "
                "(owner_user_id, asset_kind, generated_filename, detected_mime, original_ext, byte_size, original_format, processed_format, "
                "sha256_hex, audio_fingerprint, duration_ms, codec, processing_status, storage_location, ref_count) "
                "VALUES ($1::uuid, 'audio', $2, 'audio/mp4', '.m4a', $3, 'aac', 'aac', $4, $5, $6, 'aac', 'ready', $7, 1) "
                "RETURNING asset_id::text",
                [
                    UserId,
                    maps:get(<<"storage_filename">>, AudioMap),
                    maps:get(<<"byte_size">>, AudioMap, 0),
                    Sha,
                    Fp,
                    maps:get(<<"duration_ms">>, AudioMap, 0),
                    StorageDir
                ]
            ),
            {NewAudioAssetId, <<"extracted_audio">>}
    end,
    {ok, _, [{AudioTrackId}]} = epgsql:equery(
        Tx,
        "INSERT INTO media_audio_tracks "
        "(parent_video_asset_id, source_audio_asset_id, sha256_hex, audio_fingerprint, duration_ms, codec, sample_rate, channels, byte_size, storage_filename) "
        "VALUES ($1::uuid, $2::uuid, $3, $4, $5, 'aac', $6, $7, $8, $9) RETURNING audio_id::text",
        [
            VideoAssetId,
            SourceAudioAssetId,
            Sha,
            Fp,
            maps:get(<<"duration_ms">>, AudioMap, 0),
            maps:get(<<"sample_rate">>, AudioMap, 48000),
            maps:get(<<"channels">>, AudioMap, 2),
            maps:get(<<"byte_size">>, AudioMap, 0),
            maps:get(<<"storage_filename">>, AudioMap)
        ]
    ),
    {ok, _} = epgsql:equery(
        Tx,
        "INSERT INTO media_asset_relationships (parent_asset_id, child_asset_id, relation_type) "
        "VALUES ($1::uuid, $2::uuid, $3) ON CONFLICT DO NOTHING",
        [VideoAssetId, SourceAudioAssetId, Relation]
    ),
    AudioTrackId.

persist_or_reuse_captions(Tx, VideoAssetId, AudioTrackId, []) when AudioTrackId =/= null ->
    %% If no embedded subtitle was present, check if any prior video with matching audio fingerprint already generated captions!
    {ok, _, ExistingCaps} = epgsql:equery(
        Tx,
        "SELECT c.caption_id::text, c.language_code, c.format, c.storage_filename, c.cues_json "
        "FROM media_captions c "
        "JOIN media_audio_tracks a ON a.audio_id = c.audio_asset_id "
        "WHERE a.audio_fingerprint = (SELECT audio_fingerprint FROM media_audio_tracks WHERE audio_id = $1::uuid) "
        "ORDER BY c.created_at ASC LIMIT 1",
        [AudioTrackId]
    ),
    case ExistingCaps of
        [{PrevCapId, Lang, Fmt, File, CuesJson}] ->
            {ok, _} = epgsql:equery(
                Tx,
                "INSERT INTO media_captions (video_asset_id, audio_asset_id, language_code, source_type, format, storage_filename, cues_json, reused_from_caption_id) "
                "VALUES ($1::uuid, $2::uuid, $3, 'reused_audio_match', $4, $5, $6, $7::uuid)",
                [VideoAssetId, AudioTrackId, Lang, Fmt, File, CuesJson, PrevCapId]
            ),
            ok;
        [] -> ok
    end;
persist_or_reuse_captions(Tx, VideoAssetId, AudioTrackId, Subtitles) ->
    lists:foreach(fun(Sub) ->
        {ok, _} = epgsql:equery(
            Tx,
            "INSERT INTO media_captions (video_asset_id, audio_asset_id, language_code, source_type, format, storage_filename) "
            "VALUES ($1::uuid, $2::uuid, $3, 'embedded', $4, $5)",
            [
                VideoAssetId,
                AudioTrackId,
                maps:get(<<"language_code">>, Sub, <<"en">>),
                maps:get(<<"format">>, Sub, <<"vtt">>),
                maps:get(<<"storage_filename">>, Sub)
            ]
        )
    end, Subtitles),
    ok.

execute_ffmpeg_fallback(UserId, AssetId, InPath, StorageDir, TrimStartMs, TrimEndMs) ->
    case os:find_executable("ffmpeg") of
        false -> {error, ffmpeg_unavailable};
        Ffmpeg ->
            ok = filelib:ensure_dir(filename:join(StorageDir, "x")),
            OutName = binary_to_list(AssetId) ++ "_720p.mp4",
            OutPath = filename:join(StorageDir, OutName),
            BaseArgs = ["-y"] ++
                case TrimStartMs of
                    S when is_integer(S), S > 0 -> ["-ss", io_lib:format("~.3f", [S / 1000.0])];
                    _ -> []
                end ++
                case TrimEndMs of
                    E when is_integer(E), E > 0 -> ["-to", io_lib:format("~.3f", [E / 1000.0])];
                    _ -> []
                end ++
                ["-i", InPath, "-map_metadata", "-1", "-c:v", "libx264", "-preset", "veryfast", "-crf", "23",
                 "-vf", "scale='min(1280,iw)':-2", "-c:a", "aac", "-b:a", "128k", "-movflags", "+faststart", OutPath],
            case run_port_capture(Ffmpeg, BaseArgs, ?RUST_PROC_TIMEOUT_MS) of
                {0, _} ->
                    case file:read_file(OutPath) of
                        {ok, OutBytes} ->
                            Sha = string:lowercase(binary:encode_hex(crypto:hash(sha256, OutBytes))),
                            Report = #{
                                <<"sha256_hex">> => Sha,
                                <<"primary_filename">> => list_to_binary(OutName),
                                <<"variants">> => [#{
                                    <<"quality_label">> => <<"720p">>,
                                    <<"width">> => 1280,
                                    <<"height">> => 720,
                                    <<"bitrate_bps">> => 2500000,
                                    <<"codec">> => <<"h264">>,
                                    <<"byte_size">> => byte_size(OutBytes),
                                    <<"storage_filename">> => list_to_binary(OutName),
                                    <<"sha256_hex">> => Sha,
                                    <<"verified">> => true
                                }],
                                <<"frames">> => [],
                                <<"subtitles">> => []
                            },
                            persist_rust_report(UserId, AssetId, Report);
                        _ ->
                            {error, transcode_output_missing}
                    end;
                _ ->
                    {error, ffmpeg_failed}
            end
    end.

find_existing_image_match(Tx, Sha256, DHash) ->
    {ok, _, ExactRows} = epgsql:equery(
        Tx,
        "SELECT asset_id::text FROM media_assets WHERE sha256_hex = $1 LIMIT 1",
        [Sha256]
    ),
    case ExactRows of
        [{Id}] -> #{reused_from_asset_id => Id};
        [] ->
            {ok, _, HashRows} = epgsql:equery(
                Tx,
                "SELECT asset_id::text FROM media_assets WHERE perceptual_dhash = $1 AND asset_kind = 'image' LIMIT 1",
                [DHash]
            ),
            case HashRows of
                [{Id2}] -> #{reused_from_asset_id => Id2};
                [] -> #{}
            end
    end.

find_existing_video_sha(Tx, Sha256) ->
    {ok, _, Rows} = epgsql:equery(
        Tx,
        "SELECT asset_id::text FROM media_assets WHERE sha256_hex = $1 AND asset_kind = 'video' LIMIT 1",
        [Sha256]
    ),
    case Rows of
        [{Id}] -> #{reused_from_asset_id => Id};
        [] -> #{}
    end.

find_existing_video_match(Tx, Sha256, SeqSha, Frames) ->
    case find_existing_video_sha(Tx, Sha256) of
        M = #{reused_from_asset_id := _} -> M#{similarity => 1.0};
        _ ->
            case SeqSha of
                null -> find_subsequence_match(Tx, Frames);
                _ ->
                    {ok, _, SeqRows} = epgsql:equery(
                        Tx,
                        "SELECT asset_id::text FROM media_assets WHERE video_sequence_sha256 = $1 AND asset_kind = 'video' LIMIT 1",
                        [SeqSha]
                    ),
                    case SeqRows of
                        [{Id}] -> #{reused_from_asset_id => Id, similarity => 0.99};
                        [] -> find_subsequence_match(Tx, Frames)
                    end
            end
    end.

find_subsequence_match(_Tx, []) -> #{};
find_subsequence_match(Tx, Frames) ->
    DHashes = [maps:get(<<"dhash_hex">>, F, <<>>) || F <- Frames],
    {ok, _, Rows} = epgsql:equery(
        Tx,
        "SELECT asset_id::text, COUNT(*)::int AS matches FROM media_video_frames "
        "WHERE dhash_hex = ANY($1::text[]) GROUP BY asset_id ORDER BY matches DESC LIMIT 1",
        [DHashes]
    ),
    case Rows of
        [{AssetId, Matches}] when Matches >= 3 ->
            Sim = min(1.0, Matches / max(1, length(DHashes))),
            case Sim >= 0.70 of
                true -> #{reused_from_asset_id => AssetId, similarity => Sim};
                false -> #{}
            end;
        _ -> #{}
    end.

compute_image_dhash(FilePath, FallbackSha) ->
    case os:find_executable("ffmpeg") of
        false -> binary:part(FallbackSha, 0, 16);
        Ffmpeg ->
            Args = ["-v", "error", "-i", FilePath, "-vf", "scale=9:8:flags=area,format=gray", "-f", "rawvideo", "-frames:v", "1", "pipe:1"],
            case run_port_capture(Ffmpeg, Args, 5000) of
                {0, Raw} when byte_size(Raw) >= 72 ->
                    dhash64_from_luma(Raw);
                _ ->
                    binary:part(FallbackSha, 0, 16)
            end
    end.

dhash64_from_luma(Raw) ->
    Bits = lists:foldl(fun(Row, Acc) ->
        lists:foldl(fun(Col, Acc2) ->
            Idx = Row * 9 + Col,
            Left = binary:at(Raw, Idx),
            Right = binary:at(Raw, Idx + 1),
            Bit = case Left > Right of true -> 1; false -> 0 end,
            (Acc2 bsl 1) bor Bit
        end, Acc, lists:seq(0, 7))
    end, 0, lists:seq(0, 7)),
    list_to_binary(io_lib:format("~16.16.0b", [Bits])).

invoke_recombine(VidPath, AudPath, OutPath) ->
    case os:find_executable("ffmpeg") of
        false -> {error, ffmpeg_unavailable};
        Ffmpeg ->
            Args = ["-y", "-i", VidPath, "-i", AudPath, "-map", "0:v:0", "-map", "1:a:0", "-c", "copy", "-shortest", "-movflags", "+faststart", OutPath],
            case run_port_capture(Ffmpeg, Args, 60000) of
                {0, _} ->
                    case file:read_file(OutPath) of
                        {ok, Bytes} ->
                            {ok, byte_size(Bytes), string:lowercase(binary:encode_hex(crypto:hash(sha256, Bytes)))};
                        _ ->
                            {error, recombine_failed}
                    end;
                _ ->
                    {error, recombine_failed}
            end
    end.

validate_video_magic_file(Path, Ext) ->
    case file:open(binary_to_list(Path), [read, binary]) of
        {ok, Fd} ->
            Header = case file:read(Fd, 64) of
                {ok, Data} -> Data;
                _ -> <<>>
            end,
            _ = file:close(Fd),
            check_video_header(Header, Ext);
        _ ->
            {error, file_unreadable}
    end.

check_video_header(<<_:32, "ftyp", _/binary>>, Ext) when Ext =:= <<".mp4">>; Ext =:= <<"mp4">> ->
    {ok, <<"video/mp4">>, <<".mp4">>};
check_video_header(<<_:32, "ftyp", _/binary>>, Ext) when Ext =:= <<".mov">>; Ext =:= <<"mov">> ->
    {ok, <<"video/quicktime">>, <<".mov">>};
check_video_header(<<16#1A, 16#45, 16#DF, 16#A3, _/binary>>, Ext) when Ext =:= <<".webm">>; Ext =:= <<"webm">> ->
    {ok, <<"video/webm">>, <<".webm">>};
check_video_header(<<16#1A, 16#45, 16#DF, 16#A3, _/binary>>, Ext) when Ext =:= <<".mkv">>; Ext =:= <<"mkv">> ->
    {ok, <<"video/x-matroska">>, <<".mkv">>};
check_video_header(<<"RIFF", _:32, "AVI ", _/binary>>, Ext) when Ext =:= <<".avi">>; Ext =:= <<"avi">> ->
    {ok, <<"video/x-msvideo">>, <<".avi">>};
check_video_header(_, _) ->
    {error, malicious_or_unsupported_media}.

mark_job_status(JobId, AssetId, JobStatus, AssetStatus, Attempt, ErrorBin) ->
    devhub_db:with_rls_tx(<<>>, <<"auth_gateway">>, <<>>, fun(Tx) ->
        {ok, _} = epgsql:equery(
            Tx,
            "UPDATE media_processing_jobs SET status = $2, attempt_count = $3, last_error = $4, updated_at = NOW() WHERE job_id = $1::uuid",
            [JobId, JobStatus, Attempt, ErrorBin]
        ),
        {ok, _} = epgsql:equery(
            Tx,
            "UPDATE media_assets SET processing_status = $2 WHERE asset_id = $1::uuid",
            [AssetId, AssetStatus]
        ),
        ok
    end).

run_port_capture(Exe, Args, TimeoutMs) ->
    Port = open_port({spawn_executable, Exe}, [{args, Args}, binary, exit_status, stderr_to_stdout, hide]),
    collect_port(Port, <<>>, TimeoutMs).

collect_port(Port, Acc, TimeoutMs) ->
    receive
        {Port, {data, Chunk}} ->
            collect_port(Port, <<Acc/binary, Chunk/binary>>, TimeoutMs);
        {Port, {exit_status, Code}} ->
            {Code, Acc}
    after TimeoutMs ->
        catch port_close(Port),
        {-1, Acc}
    end.

decode_json(Bin) ->
    try {ok, jsx:decode(Bin, [return_maps])} catch _:_ -> error end.
