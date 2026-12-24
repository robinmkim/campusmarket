#!/usr/bin/env bash
# Checks for tools and writes .env with fresh random secrets. Never overwrites an existing .env.
set -euo pipefail
cd "$(dirname "$0")/.."

missing=0
need() { command -v "$1" >/dev/null || { echo "Missing: $1 ($2)"; missing=1; }; }
need docker "Docker Desktop, or Docker Engine with the compose plugin"
need openssl "comes with macOS and most Linux distributions"
need node "Node 22 or newer, for the smoke and load tests"
[ "$missing" = 0 ] || exit 1
docker info >/dev/null 2>&1 || { echo "Docker is installed but not running. Start it, then run this again."; exit 1; }

if [ -e .env ]; then
  echo ".env already exists, leaving it alone."
else
  umask 077
  tmp=$(mktemp ./.env.XXXXXX)
  trap 'rm -f "$tmp"' EXIT
  while IFS= read -r line; do
    case "$line" in
      JWT_SECRET=) echo "JWT_SECRET=$(openssl rand -hex 48)" ;;
      DB_PASSWORD=|REDIS_PASSWORD=) echo "$line$(openssl rand -hex 24)" ;;
      DEMO_USER_PASSWORD=) echo "DEMO_USER_PASSWORD=demo-$(openssl rand -hex 6)" ;;
      *) printf '%s\n' "$line" ;;
    esac
  done < .env.example > "$tmp"
  mv "$tmp" .env
  echo "Wrote .env with random secrets, readable only by you."
fi
echo "Next: scripts/run.sh"
