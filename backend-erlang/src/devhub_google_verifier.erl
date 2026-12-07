-module(devhub_google_verifier).
-export([verify_id_token/1]).

%% Verifies Google OIDC ID token against Google's tokeninfo/JWKS & configured audience.
verify_id_token(IdToken) when is_binary(IdToken) ->
    ExpectedAud = list_to_binary(os:getenv("GOOGLE_WEB_CLIENT_ID", "")),
    case ExpectedAud of
        <<>> ->
            {error, missing_google_client_id};
        _ ->
            Url = "https://oauth2.googleapis.com/tokeninfo?id_token=" ++ uri_string:quote(binary_to_list(IdToken)),
            case httpc:request(get, {Url, []}, [{timeout, 5000}], [{body_format, binary}]) of
                {ok, {{_, 200, _}, _Headers, Body}} ->
                    Claims = jsx:decode(Body, [return_maps]),
                    Aud = maps:get(<<"aud">>, Claims, <<>>),
                    Sub = maps:get(<<"sub">>, Claims, <<>>),
                    Email = maps:get(<<"email">>, Claims, <<>>),
                    Verified = maps:get(<<"email_verified">>, Claims, <<"false">>),
                    case {Aud =:= ExpectedAud, Sub =/= <<>>, Verified =:= <<"true">>} of
                        {true, true, true} -> {ok, #{sub => Sub, email => Email}};
                        _ -> {error, invalid_google_claims}
                    end;
                _ ->
                    {error, google_token_rejected}
            end
    end.
