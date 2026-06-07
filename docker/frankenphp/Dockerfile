FROM dunglas/frankenphp:1-php8.4-alpine AS base

WORKDIR /app

RUN install-php-extensions \
    pdo_pgsql \
    intl \
    opcache \
    zip \
    gd \
    apcu

COPY --from=composer:2 /usr/bin/composer /usr/bin/composer

# ── dev ──────────────────────────────────────────────────────────────────────
# Code is mounted via docker-compose.override.yml volume; composer install
# runs via `make install` after the container starts.
FROM base AS dev

RUN install-php-extensions xdebug

CMD ["frankenphp", "run", "--config", "/etc/caddy/Caddyfile", "--watch"]

# ── prod ─────────────────────────────────────────────────────────────────────
# Requires composer.lock committed in the repo.
FROM base AS prod

COPY composer.json composer.lock ./

RUN composer install \
    --no-dev \
    --no-scripts \
    --no-autoloader \
    --prefer-dist \
    --no-interaction

COPY . .

RUN composer dump-autoload --optimize --no-dev \
    && php bin/console asset-map:compile \
    && php bin/console tailwind:build --minify \
    && php bin/console cache:warmup
