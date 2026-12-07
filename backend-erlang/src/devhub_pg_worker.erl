-module(devhub_pg_worker).
-export([start_link/1]).

start_link(ConnectionOptions) when is_map(ConnectionOptions) ->
    epgsql:connect(ConnectionOptions).
