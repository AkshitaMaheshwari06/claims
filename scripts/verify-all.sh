#!/usr/bin/env bash
# Runs everything CI would run. Use this before every push.
set -euo pipefail

ROOT="$(cd "$(dirname "${BASH_SOURCE[0]}")/.." && pwd)"

echo "==> Backend: tests + coverage gate (90% line / 80% branch)"
( cd "$ROOT/backend" && mvn verify )

echo "==> Frontend: install"
( cd "$ROOT/frontend" && npm ci 2>/dev/null || npm install )

echo "==> Frontend: tests"
( cd "$ROOT/frontend" && npm test )

echo
echo "All green."
echo "  Backend coverage:  backend/target/site/jacoco/index.html"
echo "  Frontend coverage: frontend/coverage/index.html  (npm run test:coverage)"
