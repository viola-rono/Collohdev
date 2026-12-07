-module(devhub_backend_sup).
-behaviour(supervisor).
-export([start_link/0, init/1]).

start_link() ->
    supervisor:start_link({local, ?MODULE}, ?MODULE, []).

init([]) ->
    SupFlags = #{strategy => one_for_one, intensity => 10, period => 60},
    PgPool = devhub_db:pool_spec(),
    MediaWorker = #{
        id => devhub_media_pipeline_worker,
        start => {devhub_media_pipeline_worker, start_link, []},
        restart => permanent,
        shutdown => 5000,
        type => worker,
        modules => [devhub_media_pipeline_worker]
    },
    {ok, {SupFlags, [PgPool, MediaWorker]}}.
