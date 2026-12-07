-module(devhub_crypto).
-export([
    hmac_hex/1,
    hash_otp/2,
    verify_otp_hash/3,
    encrypt_at_rest/1,
    decrypt_at_rest/1,
    hash_token/1,
    sign_jwt/4,
    verify_jwt/1,
    random_uuid/0,
    random_otp_6/0,
    constant_time_eq/2
]).

-spec get_env_bin(string()) -> binary().
get_env_bin(VarName) ->
    case os:getenv(VarName) of
        false -> erlang:error({missing_required_secret, VarName});
        "" -> erlang:error({empty_required_secret, VarName});
        Val -> list_to_binary(Val)
    end.

-spec hmac_hex(binary()) -> binary().
hmac_hex(Input) when is_binary(Input) ->
    Pepper = get_env_bin("DEVHUB_HMAC_PEPPER"),
    Mac = crypto:mac(hmac, sha256, Pepper, Input),
    string:lowercase(binary:encode_hex(Mac)).

-spec hash_otp(binary(), binary()) -> binary().
hash_otp(OtpCode, ChallengeId) ->
    Pepper = get_env_bin("DEVHUB_HMAC_PEPPER"),
    Mac = crypto:mac(hmac, sha256, Pepper, <<ChallengeId/binary, ":", OtpCode/binary>>),
    string:lowercase(binary:encode_hex(Mac)).

-spec verify_otp_hash(binary(), binary(), binary()) -> boolean().
verify_otp_hash(ProvidedOtp, ChallengeId, StoredHashHex) ->
    Candidate = hash_otp(ProvidedOtp, ChallengeId),
    constant_time_eq(Candidate, StoredHashHex).

-spec hash_token(binary()) -> binary().
hash_token(Token) ->
    Pepper = get_env_bin("DEVHUB_HMAC_PEPPER"),
    Mac = crypto:mac(hmac, sha256, Pepper, Token),
    string:lowercase(binary:encode_hex(Mac)).

-spec encrypt_at_rest(binary()) -> binary().
encrypt_at_rest(Plaintext) when is_binary(Plaintext) ->
    Key = base64:decode(get_env_bin("DEVHUB_DATA_KEY_B64")),
    32 = byte_size(Key),
    Iv = crypto:strong_rand_bytes(12),
    {Cipher, Tag} = crypto:crypto_one_time_aead(aes_256_gcm, Key, Iv, Plaintext, <<"devhub-v1">>, 16, true),
    <<Iv/binary, Tag/binary, Cipher/binary>>.

-spec decrypt_at_rest(binary()) -> binary().
decrypt_at_rest(<<Iv:12/binary, Tag:16/binary, Cipher/binary>>) ->
    Key = base64:decode(get_env_bin("DEVHUB_DATA_KEY_B64")),
    32 = byte_size(Key),
    crypto:crypto_one_time_aead(aes_256_gcm, Key, Iv, Cipher, <<"devhub-v1">>, Tag, false).

-spec sign_jwt(binary(), binary(), binary(), integer()) -> {ok, binary(), binary()} | {error, term()}.
sign_jwt(UserId, Role, DeviceIdHash, TtlSec) ->
    Secret = get_env_bin("DEVHUB_JWT_SECRET"),
    Now = erlang:system_time(second),
    Jti = random_uuid(),
    Jwk = jose_jwk:from_oct(Secret),
    Jws = #{<<"alg">> => <<"HS256">>},
    Claims = #{
        <<"iss">> => <<"devhub.auth">>,
        <<"sub">> => UserId,
        <<"role">> => Role,
        <<"device_id">> => DeviceIdHash,
        <<"jti">> => Jti,
        <<"iat">> => Now,
        <<"exp">> => Now + TtlSec
    },
    {_Modules, Compact} = jose_jwt:sign(Jwk, Jws, Claims),
    TokenBin = element(2, jose_jws:compact(Compact)),
    {ok, TokenBin, Jti}.

-spec verify_jwt(binary()) -> {ok, map()} | {error, atom()}.
verify_jwt(TokenBin) ->
    Secret = get_env_bin("DEVHUB_JWT_SECRET"),
    Jwk = jose_jwk:from_oct(Secret),
    case jose_jwt:verify_strict(Jwk, [<<"HS256">>], TokenBin) of
        {true, Jwt, _Jws} ->
            {_Modules, Claims} = jose_jwt:to_map(Jwt),
            Now = erlang:system_time(second),
            Exp = maps:get(<<"exp">>, Claims, 0),
            Iss = maps:get(<<"iss">>, Claims, <<>>),
            case {Iss =:= <<"devhub.auth">>, Exp > Now} of
                {true, true} -> {ok, Claims};
                {false, _} -> {error, invalid_issuer};
                {_, false} -> {error, token_expired}
            end;
        _ ->
            {error, invalid_signature}
    end.

-spec random_uuid() -> binary().
random_uuid() ->
    <<A:32, B:16, C0:16, D0:16, E:48>> = crypto:strong_rand_bytes(16),
    C = (C0 band 16#0fff) bor 16#4000,
    D = (D0 band 16#3fff) bor 16#8000,
    list_to_binary(io_lib:format(
        "~8.16.0b-~4.16.0b-~4.16.0b-~4.16.0b-~12.16.0b",
        [A, B, C, D, E]
    )).

-spec random_otp_6() -> binary().
random_otp_6() ->
    <<N:32>> = crypto:strong_rand_bytes(4),
    Code = N rem 1000000,
    list_to_binary(io_lib:format("~6..0B", [Code])).

-spec constant_time_eq(binary(), binary()) -> boolean().
constant_time_eq(A, B) when byte_size(A) =:= byte_size(B) ->
    crypto:hash_equals(A, B);
constant_time_eq(_, _) ->
    false.
