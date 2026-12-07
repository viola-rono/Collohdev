-module(devhub_share_handler).
-export([init/2]).

%% Public browser profile link preview (/u/:username) that redirects seamlessly to DevHub app deep link
init(Req0, State) ->
    RawHandle = cowboy_req:binding(username, Req0, <<>>),
    Handle = string:lowercase(re:replace(RawHandle, "[^a-z0-9_]", "", [global, {return, binary}])),
    case byte_size(Handle) >= 4 andalso byte_size(Handle) =< 24 of
        false ->
            reply_html(Req0, 404, render_not_found_html(), State);
        true ->
            Lookup = devhub_db:with_rls_tx(<<>>, <<"auth_gateway">>, <<>>, fun(Tx) ->
                {ok, _, Rows} = epgsql:equery(
                    Tx,
                    "SELECT p.display_name_cipher, p.bio_cipher, p.country_iso, "
                    "COALESCE(s.who_view_profile, 'anyone') "
                    "FROM user_profiles p "
                    "LEFT JOIN user_settings s ON s.user_id = p.user_id "
                    "WHERE p.username = $1 LIMIT 1",
                    [Handle]
                ),
                Rows
            end),
            case Lookup of
                [{NameC, BioC, Country, <<"anyone">>}] ->
                    Name = devhub_crypto:decrypt_at_rest(NameC),
                    Bio = case BioC of null -> <<>>; _ -> devhub_crypto:decrypt_at_rest(BioC) end,
                    Html = render_preview_html(Handle, Name, Bio, Country),
                    reply_html(Req0, 200, Html, State);
                [{_NameC, _BioC, _Country, _Restricted}] ->
                    Html = render_preview_html(Handle, Handle, <<"Private DevHub Profile">>, <<"">>),
                    reply_html(Req0, 200, Html, State);
                [] ->
                    reply_html(Req0, 404, render_not_found_html(), State)
            end
    end.

render_preview_html(Username, DisplayName, Bio, _Country) ->
    EscUser = escape_html(Username),
    EscName = escape_html(DisplayName),
    EscBio = escape_html(Bio),
    Initial = case EscName of
        <<C:8, _/binary>> -> <<C>>;
        _ -> <<"D">>
    end,
    AppDeepLink = <<"devhub://profile/", EscUser/binary>>,
    AndroidIntentLink = <<"intent://profile/", EscUser/binary,
        "#Intent;scheme=devhub;package=com.developersforrum.company.app;end">>,
    <<
        "<!doctype html><html lang=\"en\"><head><meta charset=\"utf-8\">",
        "<meta name=\"viewport\" content=\"width=device-width,initial-scale=1\">",
        "<title>", EscName/binary, " (@", EscUser/binary, ") - DevHub</title>",
        "<style>",
        "body{margin:0;min-height:100vh;display:flex;align-items:center;justify-content:center;"
        "background:radial-gradient(circle at top,#3f060a,#09090b 65%);font-family:system-ui,-apple-system,sans-serif;color:#f4f4f5;padding:20px;}",
        ".card{max-width:420px;width:100%;background:#141416;border:1px solid #27272d;border-radius:24px;overflow:hidden;"
        "box-shadow:0 24px 64px rgba(0,0,0,.6);}",
        ".banner{height:120px;background:linear-gradient(135deg,#c80c15,#e51a24 45%,#210609);}",
        ".body{padding:0 24px 28px;text-align:center;}",
        ".avatar{width:84px;height:84px;margin:-42px auto 12px;border-radius:50%;background:#c81018;border:4px solid #141416;"
        "display:flex;align-items:center;justify-content:center;font-size:32px;font-weight:800;color:#fff;}",
        "h1{margin:0;font-size:22px;font-weight:700;}",
        ".handle{margin:4px 0 12px;color:#a1a1aa;font-size:15px;}",
        ".bio{margin:0 0 22px;color:#d4d4d8;font-size:14px;line-height:1.5;}",
        ".btn{display:block;padding:14px 20px;border-radius:999px;background:#e51a24;color:#fff;"
        "text-decoration:none;font-weight:700;font-size:15px;}",
        ".sub{display:block;margin-top:10px;padding:11px 18px;border-radius:999px;border:1px solid #2e2e36;color:#e4e4e7;"
        "text-decoration:none;font-weight:600;font-size:13.5px;}",
        "</style></head><body><div class=\"card\"><div class=\"banner\"></div><div class=\"body\">",
        "<div class=\"avatar\">", Initial/binary, "</div>",
        "<h1>", EscName/binary, "</h1>",
        "<div class=\"handle\">@", EscUser/binary, "</div>",
        "<p class=\"bio\">", EscBio/binary, "</p>",
        "<a class=\"btn\" href=\"", AndroidIntentLink/binary, "\">Open in DevHub App</a>",
        "<a class=\"sub\" href=\"", AppDeepLink/binary, "\">Launch DevHub</a>",
        "</div></div></body></html>"
    >>.

render_not_found_html() ->
    <<"<!doctype html><html><body style=\"background:#09090b;color:#f4f4f5;font-family:system-ui;text-align:center;padding:60px\">"
      "<h2>Profile unavailable</h2></body></html>">>.

escape_html(Bin) ->
    B1 = binary:replace(Bin, <<"&">>, <<"&amp;">>, [global]),
    B2 = binary:replace(B1, <<"<">>, <<"&lt;">>, [global]),
    B3 = binary:replace(B2, <<">">>, <<"&gt;">>, [global]),
    B4 = binary:replace(B3, <<"\"">>, <<"&quot;">>, [global]),
    binary:replace(B4, <<"'">>, <<"&#39;">>, [global]).

reply_html(Req0, Status, HtmlBin, State) ->
    Req = cowboy_req:reply(Status, #{
        <<"content-type">> => <<"text/html; charset=utf-8">>,
        <<"content-security-policy">> => <<"default-src 'none'; style-src 'unsafe-inline';">>,
        <<"x-content-type-options">> => <<"nosniff">>,
        <<"x-frame-options">> => <<"DENY">>
    }, HtmlBin, Req0),
    {ok, Req, State}.
