#!/usr/bin/env bash
# Runs every automated test, then the production build. Independent suites run at the same time; each writes a log
# that is shown if it fails. Backend tests start their own PostgreSQL and Redis containers.
# Do not run this during scripts/loadtest.sh: they would compete for the CPU and spoil the numbers.
set -uo pipefail
cd "$(dirname "$0")/.."
. scripts/docker-env.sh
if [ -x /usr/libexec/java_home ] && java21=$(/usr/libexec/java_home -v 21 2>/dev/null); then export JAVA_HOME=$java21; fi
[ -d frontend/node_modules ] || (cd frontend && npm ci --no-audit --no-fund) || exit 1

logs=$(mktemp -d)
trap 'rm -rf "$logs"' EXIT
names=() pids=()
start() { # name, folder, command...
  local name=$1 folder=$2; shift 2
  (cd "$folder" && "$@") >"$logs/$name" 2>&1 &
  names+=("$name"); pids+=($!)
}
start backend   backend  ./mvnw -B -ntp verify
start jest      frontend npm run test:coverage
start lint      frontend npm run lint
start typecheck frontend npm run typecheck

failed=0
for i in "${!pids[@]}"; do
  if wait "${pids[$i]}"; then echo "ok    ${names[$i]}"; else echo "FAIL  ${names[$i]}"; tail -60 "$logs/${names[$i]}"; failed=1; fi
done
grep -E '^\[INFO\] Tests run:.*[0-9]$' "$logs/backend" | tail -1 | sed 's/^\[INFO\]/backend:/'
grep -E '^(Tests:|All files)' "$logs/jest" | sed 's/^/jest: /'
[ "$failed" = 0 ] || exit 1
# After typecheck, because both write to frontend/.next.
(cd frontend && npm run build) >"$logs/build" 2>&1 && echo "ok    build" || { echo "FAIL  build"; tail -60 "$logs/build"; exit 1; }
