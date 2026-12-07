FROM debian:bookworm-slim AS erlang-build

ENV DEBIAN_FRONTEND=noninteractive
RUN apt-get update \
    && apt-get install -y --no-install-recommends ca-certificates erlang-nox rebar3 \
    && rm -rf /var/lib/apt/lists/*

WORKDIR /src/backend-erlang
COPY backend-erlang/rebar.config backend-erlang/rebar.lock ./
COPY backend-erlang/src ./src
COPY backend-erlang/priv ./priv
RUN rebar3 release

FROM rust:1-bookworm AS media-build
WORKDIR /src/media-processor-rust
COPY media-processor-rust/Cargo.toml media-processor-rust/Cargo.lock ./
COPY media-processor-rust/src ./src
RUN cargo build --release --locked

FROM debian:bookworm-slim AS runtime
ENV DEBIAN_FRONTEND=noninteractive
RUN apt-get update \
    && apt-get install -y --no-install-recommends \
        ca-certificates \
        ffmpeg \
        gosu \
        imagemagick \
        libgcc-s1 \
        libncurses6 \
        libssl3 \
        libstdc++6 \
        libtinfo6 \
        postgresql-client \
        passwd \
        zlib1g \
    && rm -rf /var/lib/apt/lists/* \
    && useradd --system --uid 10001 --home-dir /app --shell /usr/sbin/nologin devhub \
    && install -d -o devhub -g devhub /app /var/lib/devhub/media /tmp/devhub_quarantine

COPY --from=erlang-build /src/backend-erlang/_build/default/rel/devhub_backend /app
COPY backend-erlang/priv/migrations /app/priv/migrations
COPY --from=media-build /src/media-processor-rust/target/release/devhub-media-processor /usr/local/bin/devhub-media-processor
COPY backend-erlang/entrypoint.sh /usr/local/bin/devhub-entrypoint
RUN chmod 0755 /usr/local/bin/devhub-entrypoint /usr/local/bin/devhub-media-processor \
    && chown -R devhub:devhub /app

ENV DEVHUB_PORT=8080 \
    DEVHUB_MEDIA_STORAGE_DIR=/var/lib/devhub/media \
    DEVHUB_MEDIA_QUARANTINE_DIR=/tmp/devhub_quarantine \
    DEVHUB_RUST_PROCESSOR_BIN=/usr/local/bin/devhub-media-processor \
    DEVHUB_PG_DB=collohdev_backend \
    DEVHUB_PG_USER=devhub_app
WORKDIR /app
EXPOSE 8080
ENTRYPOINT ["/usr/local/bin/devhub-entrypoint"]
CMD ["/app/bin/devhub_backend", "foreground"]
