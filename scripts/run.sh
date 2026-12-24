#!/usr/bin/env bash
# Builds and starts everything, and waits until it is healthy. Extra arguments go to "docker compose up".
set -euo pipefail
cd "$(dirname "$0")/.."
. scripts/docker-env.sh
[ -e .env ] || ./scripts/setup.sh
# Docker has to be running. On a Mac, open Docker Desktop if it is not, and wait up to two minutes.
if ! docker info >/dev/null 2>&1; then
  if [ "$(uname)" = Darwin ] && open -a Docker 2>/dev/null; then
    echo "Docker is not running. Opening Docker Desktop..."
    for _ in $(seq 60); do docker info >/dev/null 2>&1 && break; sleep 2; done
  fi
  docker info >/dev/null 2>&1 || { echo "Docker is not running. Start it, then run this again." >&2; exit 1; }
fi
# Two steps on purpose: with Compose 2.38.1, "up --build" kept running the old containers after a code change.
docker compose build
docker compose up --detach --wait "$@"
port() { sed -n "s/^$1=//p" .env; }
cat <<TEXT

Site       http://localhost:$(port WEB_PORT)
API docs   http://localhost:$(port API_PORT)/docs
Log in as  ava.demo@campus.example, ben.demo@..., chloe.demo@..., dev.demo@..., elena.demo@...
Password   the DEMO_USER_PASSWORD line in .env
Stop       docker compose down        (add --volumes to erase the data too)
TEXT
