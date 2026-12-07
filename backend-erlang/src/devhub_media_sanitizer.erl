-module(devhub_media_sanitizer).
-export([process_isolated/3]).

-define(MAX_UPLOAD_BYTES, 10485760). % 10 MB hard cap
-define(ISOLATION_TIMEOUT_MS, 15000).

%% Isolates decoding, magic-byte inspection, EXIF/metadata stripping, re-encoding, compression,
%% UUID renaming, and SHA-256 fingerprinting inside a monitored worker with strict timeout.
-spec process_isolated(binary(), binary(), avatar | background) ->
    {ok, #{filename := binary(), fingerprint_sha256 := binary(), byte_size := integer(), mime_type := binary()}} |
    {error, atom()}.
process_isolated(RawBytes, OriginalExt, Kind) when is_binary(RawBytes), is_binary(OriginalExt) ->
    ByteLen = byte_size(RawBytes),
    case ByteLen > 0 andalso ByteLen =< ?MAX_UPLOAD_BYTES of
        false ->
            {error, file_too_large_or_empty};
        true ->
            case validate_ext_and_magic(string:lowercase(OriginalExt), RawBytes) of
                {error, Reason} ->
                    {error, Reason};
                {ok, InputExt} ->
                    Parent = self(),
                    Ref = make_ref(),
                    {Pid, MonRef} = spawn_monitor(fun() ->
                        Res = run_sandboxed_reencode(RawBytes, InputExt, Kind),
                        Parent ! {Ref, Res}
                    end),
                    receive
                        {Ref, Outcome} ->
                            erlang:demonitor(MonRef, [flush]),
                            Outcome;
                        {'DOWN', MonRef, process, Pid, _Reason} ->
                            {error, worker_crashed}
                    after ?ISOLATION_TIMEOUT_MS ->
                        exit(Pid, kill),
                        erlang:demonitor(MonRef, [flush]),
                        {error, processing_timeout}
                    end
            end
    end.

validate_ext_and_magic(Ext, <<16#FF, 16#D8, 16#FF, _/binary>>)
  when Ext =:= <<".jpg">>; Ext =:= <<".jpeg">>; Ext =:= <<"jpg">>; Ext =:= <<"jpeg">> ->
    {ok, ".jpg"};
validate_ext_and_magic(Ext, <<137, 80, 78, 71, 13, 10, 26, 10, _/binary>>)
  when Ext =:= <<".png">>; Ext =:= <<"png">> ->
    {ok, ".png"};
validate_ext_and_magic(Ext, <<"RIFF", _:32, "WEBP", _/binary>>)
  when Ext =:= <<".webp">>; Ext =:= <<"webp">> ->
    {ok, ".webp"};
validate_ext_and_magic(_, _) ->
    {error, malicious_or_unsupported_media}.

run_sandboxed_reencode(RawBytes, InputExt, Kind) ->
    QuarantineDir = os:getenv("DEVHUB_MEDIA_QUARANTINE_DIR", "/tmp/devhub_quarantine"),
    StorageDir = os:getenv("DEVHUB_MEDIA_STORAGE_DIR", "/var/lib/devhub/media"),
    ok = filelib:ensure_dir(filename:join(QuarantineDir, "x")),
    ok = filelib:ensure_dir(filename:join(StorageDir, "x")),

    WorkUuid = binary_to_list(devhub_crypto:random_uuid()),
    OutUuid = binary_to_list(devhub_crypto:random_uuid()),
    InPath = filename:join(QuarantineDir, WorkUuid ++ InputExt),
    OutFilename = OutUuid ++ ".webp",
    OutPath = filename:join(StorageDir, OutFilename),

    ResizeArg = case Kind of
        avatar -> "512x512>";
        background -> "1280x720>"
    end,

    try
        ok = file:write_file(InPath, RawBytes),
        ConvertBin = os:find_executable("convert"),
        case ConvertBin of
            false ->
                {error, encoder_unavailable};
            Exe ->
                Args = [
                    InPath ++ "[0]",
                    "-auto-orient",
                    "-strip",
                    "-resize", ResizeArg,
                    "-quality", "82",
                    "-define", "webp:method=6",
                    OutPath
                ],
                Port = open_port({spawn_executable, Exe}, [
                    {args, Args},
                    exit_status,
                    stderr_to_stdout,
                    hide
                ]),
                case await_port(Port, 12000) of
                    0 ->
                        case file:read_file(OutPath) of
                            {ok, CleanBytes} when byte_size(CleanBytes) > 0, byte_size(CleanBytes) =< ?MAX_UPLOAD_BYTES ->
                                Fingerprint = string:lowercase(binary:encode_hex(crypto:hash(sha256, CleanBytes))),
                                {ok, #{
                                    filename => list_to_binary(OutFilename),
                                    fingerprint_sha256 => Fingerprint,
                                    byte_size => byte_size(CleanBytes),
                                    mime_type => <<"image/webp">>
                                }};
                            _ ->
                                _ = file:delete(OutPath),
                                {error, reencode_failed}
                        end;
                    _ ->
                        _ = file:delete(OutPath),
                        {error, decode_rejected}
                end
        end
    after
        _ = file:delete(InPath)
    end.

await_port(Port, TimeoutMs) ->
    receive
        {Port, {exit_status, Code}} -> Code;
        {Port, {data, _}} -> await_port(Port, TimeoutMs)
    after TimeoutMs ->
        catch port_close(Port),
        -1
    end.
