#!/usr/bin/env bash
# Starts a separate, empty stack on other ports, runs the load test for about a minute, and removes that stack and
# its data. Tune with CONCURRENCY=10,50,100 SECONDS_PER_LEVEL=8 WARMUP_SECONDS=10 LISTINGS=3000 USERS=60.
# Run nothing else heavy at the same time. The load average before and after is saved with the results.
set -euo pipefail
cd "$(dirname "$0")/.."
. scripts/docker-env.sh
[ -e .env ] || ./scripts/setup.sh
export COMPOSE_PROJECT_NAME=campusmarket-load SPRING_PROFILES_ACTIVE='' API_PORT=18080 POSTGRES_PORT=15434 REDIS_PORT=16380
trap 'docker compose down --volumes --remove-orphans >/dev/null 2>&1' EXIT
LOAD_BEFORE_STACK=$(uptime | sed 's/.*load average[s]*: //')
docker compose build api
docker compose up --detach --wait api
DOCKER_INFO=$(docker info --format 'Docker {{.ServerVersion}} with {{.NCPU}} CPUs and {{.MemTotal}} bytes; API container limited to 768 MB')
export LOAD_BEFORE_STACK DOCKER_INFO API_URL=http://localhost:18080
node loadtest/load.mjs
