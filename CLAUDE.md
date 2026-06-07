# CLAUDE.md

This file provides guidance to Claude Code (claude.ai/code) when working with code in this repository.

## Commands

```bash
# Start environment
make up

# Install dependencies (after first clone)
make install

# Run migrations
make migrate

# Generate migration from entity changes
make migration

# Create admin user
make create-user EMAIL=admin@example.com NAME="Admin" PASS=secret ADMIN=1

# Tailwind (watch during dev)
make tailwind

# Clear cache
make cache-clear

# Shell into container
make shell
```

Direct Symfony commands (inside container):
```bash
docker compose exec app php bin/console <command>
docker compose exec app composer <command>
```

## Architecture

**Stack:** Symfony 7.4 · FrankenPHP · PostgreSQL 16 · Docker · Tailwind CSS · Stimulus · Turbo · Chart.js

### Bundle: `tdmsistemasweb/core-bundle`

Provides the entire auth layer via `prependExtension` — no manual security/doctrine config needed in this app:
- Login, register, email verification, password reset, profile editing
- EasyAdmin 5 panel at `/admin` (ROLE_ADMIN only)
- `TdmSistemasWeb\CoreBundle\Entity\User` — the User entity; reference it via this namespace in relations
- CLI: `php bin/console app:create-user --email --name --password [--admin]`
- All routes loaded from `@TdmSistemasWebCoreBundle/config/bundle_routes.yaml`

### Domain

**TrainingType** (`src/Entity/TrainingType.php`) — user-owned training categories.  
Key field: `intensityFactor` (decimal 0.50–1.50) — the IF used in TSS calculation.

**Training** (`src/Entity/Training.php`) — individual workout sessions.  
TSS is auto-calculated via `#[ORM\PrePersist]` / `#[ORM\PreUpdate]` lifecycle hooks.  
Formula: `TSS = (durationMinutes × IF²) / 60 × 100`

**PMCService** (`src/Service/PMCService.php`) — Performance Management Chart engine.  
- Implements the fitness-fatigue (supercompensation) model
- CTL (Fitness, 42-day EWA): `CTL = CTL_prev × e^(−1/42) + TSS × (1 − e^(−1/42))`
- ATL (Fatigue, 7-day EWA): same formula with constant 7
- TSB (Form) = `CTL_prev − ATL_prev` (yesterday's values)
- Pass **full training history** to `calculate()` so CTL/ATL converge correctly before the display window; the method iterates from the earliest training date internally

### Data ownership

Every `Training` and `TrainingType` belongs to a `User`. Repositories expose `findByUser()` / `findOneByUserAndId()` — always pass `$this->getUser()` in controllers. Never query without the user filter.

### Assets

- Tailwind CSS compiled by `symfonycasts/tailwind-bundle` (`make tailwind` in dev)
- JS managed via Symfony AssetMapper + `importmap.php`
- Charts via `symfony/ux-chartjs` (Chart.js 4.x)

### Key env vars

| Var | Purpose |
|-----|---------|
| `DATABASE_URL` | PostgreSQL DSN |
| `MAILER_DSN` | Email transport |
| `REGISTRATION_ENABLED` | Toggle public registration |
| `RECAPTCHA_SITE_KEY` / `RECAPTCHA_SECRET_KEY` | reCAPTCHA v3 (leave blank to disable) |
