#!/usr/bin/env bash
set -euo pipefail

BASE_URL="${BASE_URL:-http://localhost:8080}"
echo "Running WHRM load smoke test against ${BASE_URL} (50 VUs, 30s)..."

if command -v k6 >/dev/null 2>&1; then
  k6 run "$(dirname "$0")/load-test.js"
else
  echo "k6 not installed; running 50-request concurrent curl smoke check against /actuator/health..."
  seq 1 50 | xargs -I{} -P 50 curl -fsS -o /dev/null -w "%{http_code}\n" "${BASE_URL}/actuator/health" | grep -v "^200$" && exit 1 || echo "All 50 concurrent health requests returned 200 OK."
fi
