-module(devhub_backend_app).
-behaviour(application).
-export([start/2, stop/1]).

start(_StartType, _StartArgs) ->
    Dispatch = cowboy_router:compile([
        {'_', [
            {"/v1/health", devhub_auth_handler, []},
            {"/v1/auth/otp/request", devhub_auth_handler, []},
            {"/v1/auth/otp/verify", devhub_auth_handler, []},
            {"/v1/auth/google/verify", devhub_auth_handler, []},
            {"/v1/auth/token/refresh", devhub_auth_handler, []},
            {"/v1/auth/logout", devhub_auth_handler, []},
            {"/v1/profile/me", devhub_profile_handler, []},
            {"/v1/profile/media/avatar", devhub_profile_handler, []},
            {"/v1/profile/media/backgrounds", devhub_profile_handler, []},
            {"/v1/settings/me", devhub_settings_handler, []},
            {"/v1/settings/blocked", devhub_settings_handler, []},
            {"/v1/settings/blocked/:blocked_id", devhub_settings_handler, []},
            {"/v1/safety/tickets", devhub_settings_handler, []},
            {"/v1/community/users", devhub_community_handler, []},
            {"/v1/community/follow", devhub_community_handler, []},
            {"/v1/community/unfollow", devhub_community_handler, []},
            {"/v1/profile/avatar/:user_id", devhub_community_handler, []},
            {"/v1/profile/background/:user_id/:slot", devhub_user_profile_handler, []},
            {"/v1/users/by-username/:username/profile", devhub_user_profile_handler, []},
            {"/v1/users/:user_id/profile", devhub_user_profile_handler, []},
            {"/v1/users/:user_id/connections", devhub_user_profile_handler, []},
            {"/v1/users/:user_id/nickname", devhub_user_profile_handler, []},
            {"/v1/users/:user_id/block", devhub_user_profile_handler, []},
            {"/v1/users/:user_id/report", devhub_user_profile_handler, []},
            {"/v1/posts/media/image", devhub_post_handler, []},
            {"/v1/posts/media/video", devhub_post_handler, []},
            {"/v1/posts/media/recombine", devhub_post_handler, []},
            {"/v1/posts/media/:asset_id/status", devhub_post_handler, []},
            {"/v1/posts", devhub_post_handler, []},
            {"/u/:username", devhub_share_handler, []}
        ]}
    ]),
    Port = list_to_integer(os:getenv("PORT", os:getenv("DEVHUB_PORT", "8443"))),
    {ok, _} = cowboy:start_clear(devhub_http_listener, [
        {port, Port},
        {num_acceptors, 100},
        {max_connections, 100000}
    ], #{env => #{dispatch => Dispatch}}),
    devhub_backend_sup:start_link().

stop(_State) ->
    ok = cowboy:stop_listener(devhub_http_listener).
