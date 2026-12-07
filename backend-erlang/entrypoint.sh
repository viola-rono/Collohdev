#!/usr/bin/env bash
set -Eeuo pipefail

: "${DEVHUB_ADMIN_PG_HOST:?Missing DEVHUB_ADMIN_PG_HOST}"
: "${DEVHUB_ADMIN_PG_PORT:?Missing DEVHUB_ADMIN_PG_PORT}"
: "${DEVHUB_ADMIN_PG_USER:?Missing DEVHUB_ADMIN_PG_USER}"
: "${DEVHUB_ADMIN_PG_PASSWORD:?Missing DEVHUB_ADMIN_PG_PASSWORD}"
: "${DEVHUB_PG_PASSWORD:?Missing DEVHUB_PG_PASSWORD}"

ADMIN_DB="${DEVHUB_ADMIN_PG_DB:-postgres}"
APP_DB="${DEVHUB_PG_DB:-collohdev_backend}"
APP_USER="${DEVHUB_PG_USER:-devhub_app}"

if [[ ! "$ADMIN_DB" =~ ^[A-Za-z_][A-Za-z0-9_]{0,62}$ || ! "$APP_DB" =~ ^[A-Za-z_][A-Za-z0-9_]{0,62}$ ]]; then
    echo "Database names must use simple PostgreSQL identifiers." >&2
    exit 1
fi
if [[ ! "$DEVHUB_ADMIN_PG_USER" =~ ^[A-Za-z_][A-Za-z0-9_]{0,62}$ || ! "$APP_USER" =~ ^[A-Za-z_][A-Za-z0-9_]{0,62}$ ]]; then
    echo "Database usernames must use simple PostgreSQL identifiers." >&2
    exit 1
fi
if [[ ! "$DEVHUB_PG_PASSWORD" =~ ^[0-9a-f]{64}$ ]]; then
    echo "DEVHUB_PG_PASSWORD must be a 64-character lowercase hexadecimal secret." >&2
    exit 1
fi

export PGHOST="$DEVHUB_ADMIN_PG_HOST"
export PGPORT="$DEVHUB_ADMIN_PG_PORT"
export PGUSER="$DEVHUB_ADMIN_PG_USER"
export PGPASSWORD="$DEVHUB_ADMIN_PG_PASSWORD"
export PGSSLMODE=require

admin_psql() {
    psql -X -v ON_ERROR_STOP=1 --dbname="$ADMIN_DB" "$@"
}

ready=0
for _ in $(seq 1 30); do
    if admin_psql -Atqc 'SELECT 1' >/dev/null 2>&1; then
        ready=1
        break
    fi
    sleep 2
done
if [[ "$ready" != 1 ]]; then
    echo "PostgreSQL did not become reachable." >&2
    exit 1
fi

# A marker in the maintenance database ensures the destructive reset is performed only once.
admin_psql -qc 'CREATE TABLE IF NOT EXISTS public.collohdev_provisioning_state (state_key text PRIMARY KEY, created_at timestamptz NOT NULL DEFAULT now())'
reset_done="$(admin_psql -Atqc "SELECT 1 FROM public.collohdev_provisioning_state WHERE state_key = 'initial_database_reset_v1'" || true)"
if [[ "$reset_done" != 1 ]]; then
    echo "Performing the approved one-time PostgreSQL database replacement."
    admin_psql -qc "DO \$body\$ BEGIN IF EXISTS (SELECT 1 FROM pg_roles WHERE rolname = '$APP_USER') THEN ALTER ROLE $APP_USER WITH LOGIN PASSWORD '$DEVHUB_PG_PASSWORD' NOSUPERUSER NOCREATEDB NOCREATEROLE NOINHERIT NOBYPASSRLS; ELSE CREATE ROLE $APP_USER LOGIN PASSWORD '$DEVHUB_PG_PASSWORD' NOSUPERUSER NOCREATEDB NOCREATEROLE NOINHERIT NOBYPASSRLS; END IF; END \$body\$"
    admin_psql -Atqc "SELECT format('DROP DATABASE %I WITH (FORCE)', datname) FROM pg_database WHERE NOT datistemplate AND datname <> current_database()" | admin_psql -q
    admin_psql -qc "CREATE DATABASE $APP_DB OWNER $APP_USER"
else
    admin_psql -qc "DO \$body\$ BEGIN IF EXISTS (SELECT 1 FROM pg_roles WHERE rolname = '$APP_USER') THEN ALTER ROLE $APP_USER WITH LOGIN PASSWORD '$DEVHUB_PG_PASSWORD' NOSUPERUSER NOCREATEDB NOCREATEROLE NOINHERIT NOBYPASSRLS; ELSE CREATE ROLE $APP_USER LOGIN PASSWORD '$DEVHUB_PG_PASSWORD' NOSUPERUSER NOCREATEDB NOCREATEROLE NOINHERIT NOBYPASSRLS; END IF; END \$body\$"
    exists="$(admin_psql -Atqc "SELECT 1 FROM pg_database WHERE datname = '$APP_DB'")"
    if [[ "$exists" != 1 ]]; then
        admin_psql -qc "CREATE DATABASE $APP_DB OWNER $APP_USER"
    fi
fi

if [[ "$reset_done" != 1 ]]; then
    admin_psql -qc "INSERT INTO public.collohdev_provisioning_state (state_key) VALUES ('initial_database_reset_v1') ON CONFLICT (state_key) DO NOTHING"
fi

psql -X -v ON_ERROR_STOP=1 --dbname="$APP_DB" -qc \
    'CREATE TABLE IF NOT EXISTS public.devhub_schema_migrations (version text PRIMARY KEY, applied_at timestamptz NOT NULL DEFAULT now())'

migration_dir="/app/priv/migrations"
shopt -s nullglob
for migration in "$migration_dir"/*.sql; do
    version="$(basename "$migration")"
    applied="$(psql -X -v ON_ERROR_STOP=1 --dbname="$APP_DB" -Atqc "SELECT 1 FROM public.devhub_schema_migrations WHERE version = '$version'")"
    if [[ "$applied" == 1 ]]; then
        continue
    fi
    echo "Applying database migration: $version"
    {
        printf 'BEGIN;\n'
        cat "$migration"
        printf "\nINSERT INTO public.devhub_schema_migrations (version) VALUES ('%s');\nCOMMIT;\n" "$version"
    } | psql -X -v ON_ERROR_STOP=1 --dbname="$APP_DB" -q
 done

psql -X -v ON_ERROR_STOP=1 --dbname="$APP_DB" -qc \
    "GRANT CONNECT, TEMP ON DATABASE $APP_DB TO $APP_USER; GRANT USAGE ON SCHEMA public TO $APP_USER; GRANT SELECT, INSERT, UPDATE, DELETE ON ALL TABLES IN SCHEMA public TO $APP_USER; GRANT USAGE, SELECT, UPDATE ON ALL SEQUENCES IN SCHEMA public TO $APP_USER; ALTER DEFAULT PRIVILEGES FOR ROLE $DEVHUB_ADMIN_PG_USER IN SCHEMA public GRANT SELECT, INSERT, UPDATE, DELETE ON TABLES TO $APP_USER; ALTER DEFAULT PRIVILEGES FOR ROLE $DEVHUB_ADMIN_PG_USER IN SCHEMA public GRANT USAGE, SELECT, UPDATE ON SEQUENCES TO $APP_USER"

unset PGPASSWORD DEVHUB_ADMIN_PG_HOST DEVHUB_ADMIN_PG_PORT DEVHUB_ADMIN_PG_USER DEVHUB_ADMIN_PG_PASSWORD DEVHUB_ADMIN_PG_DB
mkdir -p "${DEVHUB_MEDIA_STORAGE_DIR:-/var/lib/devhub/media}" "${DEVHUB_MEDIA_QUARANTINE_DIR:-/tmp/devhub_quarantine}"
chown -R devhub:devhub "${DEVHUB_MEDIA_STORAGE_DIR:-/var/lib/devhub/media}" "${DEVHUB_MEDIA_QUARANTINE_DIR:-/tmp/devhub_quarantine}"

exec gosu devhub "$@"
