#!/usr/bin/env bash
# Runs the smoke test against the running stack. "scripts/smoke.sh multi" also starts a second API instance and
# checks that chat crosses between the two.
set -euo pipefail
cd "$(dirname "$0")/.."
. scripts/docker-env.sh
port() { sed -n "s/^$1=//p" .env; }
export WEB_URL="http://localhost:$(port WEB_PORT)" API_URL="http://localhost:$(port API_PORT)"
if [ "${1:-}" = multi ]; then
  trap 'docker compose --profile multi rm --stop --force api2 >/dev/null 2>&1' EXIT
  docker compose --profile multi up --detach --wait api2
  export API2_URL="http://localhost:$(port API2_PORT)"
fi
node scripts/smoke.mjs
