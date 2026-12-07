-module(devhub_db).
-export([
    pool_spec/0,
    with_rls_tx/4,
    query/2,
    log_audit/7
]).

pool_spec() ->
    PoolArgs = [
        {name, {local, devhub_pg_pool}},
        {worker_module, devhub_pg_worker},
        {size, 32},
        {max_overflow, 64}
    ],
    DbArgs = #{
        host => os:getenv("DEVHUB_PG_HOST", "127.0.0.1"),
        port => list_to_integer(os:getenv("DEVHUB_PG_PORT", "5432")),
        username => os:getenv("DEVHUB_PG_USER", "devhub_app"),
        password => os:getenv("DEVHUB_PG_PASSWORD"),
        database => os:getenv("DEVHUB_PG_DB", "devhub"),
        ssl => required
    },
    poolboy:child_spec(devhub_pg_pool, PoolArgs, DbArgs).

%% Executes a parameterized transaction after pinning RLS session variables locally.
-spec with_rls_tx(binary(), binary(), binary(), fun((pid()) -> term())) -> term().
with_rls_tx(UserId, Role, DeviceIdHash, Fun) ->
    poolboy:transaction(devhub_pg_pool, fun(Conn) ->
        epgsql:with_transaction(Conn, fun(TxConn) ->
            {ok, _, _} = epgsql:equery(
                TxConn,
                "SELECT set_config('app.current_user_id', $1, true), "
                "set_config('app.current_role', $2, true), "
                "set_config('app.current_device_id', $3, true)",
                [UserId, Role, DeviceIdHash]
            ),
            Fun(TxConn)
        end)
    end).

-spec query(string(), list()) -> term().
query(Sql, Params) ->
    poolboy:transaction(devhub_pg_pool, fun(Conn) ->
        epgsql:equery(Conn, Sql, Params)
    end).

-spec log_audit(pid(), binary() | null, binary(), binary(), binary(), binary(), binary()) -> ok.
log_audit(TxConn, UserId, DeviceIdHash, IpHmac, Endpoint, Action, Outcome) ->
    Role = case UserId of
        null -> <<"anonymous">>;
        _ -> <<"member">>
    end,
    {ok, 1} = epgsql:equery(
        TxConn,
        "INSERT INTO auth_audit_logs "
        "(user_id, device_id_hash, ip_hmac, endpoint, action, outcome, role) "
        "VALUES ($1, $2, $3, $4, $5, $6, $7)",
        [UserId, DeviceIdHash, IpHmac, Endpoint, Action, Outcome, Role]
    ),
    ok.
