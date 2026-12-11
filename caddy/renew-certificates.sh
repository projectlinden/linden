#!/usr/bin/env bash
# Gets or renews the local HTTPS certificates (A2, docs/local-setup.md) – both names, from Actalis.
# The names come from .env (APP_HOST, LOGIN_HOST); the secrets from ~/.config/linden-dev/acme.env (never in the repo).
set -euo pipefail

# Actalis (Italy) – never lego's default, which is Let's Encrypt (US): the Nordic rule
readonly ACME_SERVER='https://acme-api.actalis.com/acme/directory'
readonly SECRETS="$HOME/.config/linden-dev/acme.env"
readonly LEGO_PATH="$HOME/.config/linden-dev/lego"
REPO_ROOT="$(cd "$(dirname "${BASH_SOURCE[0]}")/.." && pwd)"
readonly REPO_ROOT

fail() {
  echo "::error::$1" >&2
  exit 1
}

[[ -r "$SECRETS" ]] || fail "$SECRETS is missing – see docs/local-setup.md"
[[ -r "$REPO_ROOT/.env" ]] || fail "$REPO_ROOT/.env is missing"

# Only these two lines from .env – the file also holds passwords that lego has no business seeing
setting() { grep -E "^$1=" "$REPO_ROOT/.env" | tail -1 | cut -d= -f2- || true; }
APP_HOST="$(setting APP_HOST)"
LOGIN_HOST="$(setting LOGIN_HOST)"
[[ -n "$APP_HOST" && -n "$LOGIN_HOST" ]] || fail "APP_HOST and LOGIN_HOST must be set in .env"

set -a
# shellcheck source=/dev/null
source "$SECRETS"
set +a

for name in "$APP_HOST" "$LOGIN_HOST"; do
  echo "== $name"
  lego run \
    --server "$ACME_SERVER" \
    --eab \
    --accept-tos \
    --path "$LEGO_PATH" \
    --dns simply \
    --dns.propagation.disable-rns \
    -d "$name"
done

# Caddy reads certificates only when it starts (its admin API is off) – restart it if it is running
if docker ps --format '{{.Names}}' | grep -qx linden-caddy; then
  docker restart linden-caddy >/dev/null
  echo "OK – Caddy restarted with the current certificates"
else
  echo "OK – Caddy is not running; it uses the current certificates on its next start"
fi
