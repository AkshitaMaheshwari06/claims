#!/usr/bin/env bash
# Starts the backend and frontend together for a demo. Ctrl-C stops both.
#
# Requires: JDK 21, Maven 3.9+, Node 20+. No Docker, no database, no Kafka broker -
# the default profile runs H2 in memory with the Kafka relay disabled.
set -euo pipefail

ROOT="$(cd "$(dirname "${BASH_SOURCE[0]}")/.." && pwd)"

cleanup() { echo; echo "Stopping..."; kill 0; }
trap cleanup EXIT INT TERM

echo "Starting backend on http://localhost:8080 ..."
( cd "$ROOT/backend" && mvn -q spring-boot:run ) &

echo "Waiting for the API to come up..."
for _ in $(seq 1 60); do
  if curl -fsS http://localhost:8080/actuator/health >/dev/null 2>&1; then
    echo "Backend is up."
    break
  fi
  sleep 2
done

echo "Starting frontend on http://localhost:4200 ..."
( cd "$ROOT/frontend" && [ -d node_modules ] || npm install; cd "$ROOT/frontend" && npm start ) &

wait
