-module(devhub_sms_gateway).
-export([dispatch/2]).

%% Dispatches OTP via configured HTTPS SMS provider (decrypts phone in-memory only at gateway call).
dispatch(PhoneCiphertext, OtpCode) ->
    ProviderUrl = os:getenv("DEVHUB_SMS_PROVIDER_URL", ""),
    ProviderToken = os:getenv("DEVHUB_SMS_PROVIDER_TOKEN", ""),
    case {ProviderUrl, ProviderToken} of
        {"", _} ->
            {error, sms_provider_not_configured};
        {_, ""} ->
            {error, sms_provider_not_configured};
        {Url, Token} ->
            PhonePlain = devhub_crypto:decrypt_at_rest(PhoneCiphertext),
            Payload = jsx:encode(#{<<"to">> => PhonePlain, <<"otp">> => OtpCode}),
            Headers = [{"authorization", "Bearer " ++ Token}],
            httpc:request(post, {Url, Headers, "application/json", Payload}, [{timeout, 5000}], [])
    end.
