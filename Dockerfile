# The web test version of VoxLy, for Railway (or `docker build . && docker run -p 8080:8080`).
FROM rust:1-slim AS engine
RUN rustup target add wasm32-unknown-unknown
WORKDIR /src
COPY native/tinyasr native/tinyasr
COPY web/engine web/engine
RUN RUSTFLAGS="-C target-feature=+simd128" cargo build --release --target wasm32-unknown-unknown --manifest-path web/engine/Cargo.toml

FROM caddy:2-alpine
COPY web/Caddyfile /etc/caddy/Caddyfile
COPY web/public /srv
COPY --from=engine /src/web/engine/target/wasm32-unknown-unknown/release/voxly_web.wasm /srv/engine.wasm
COPY docs/logo.svg /srv/logo.svg
# Shared with the Android app, so both always show the same models and font.
COPY app/src/main/java/ir/voxly/app/models/Catalog.kt /srv/Catalog.kt
COPY app/src/main/res/font/vazirmatn.ttf /srv/vazirmatn.ttf
