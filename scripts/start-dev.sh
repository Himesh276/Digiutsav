#!/usr/bin/env sh
# Cross-platform native launcher for macOS / Linux (no Docker required)
set -eu

REPO_ROOT="$(CDPATH= cd -- "$(dirname -- "$0")/.." && pwd)"
if [ -f "${REPO_ROOT}/.env" ]; then
  set -a
  # shellcheck disable=SC1091
  . "${REPO_ROOT}/.env"
  set +a
fi

echo "Starting DIGIUTSAV Backend (:8080) and Frontend (:3000)..."
(cd "${REPO_ROOT}/backend" && ./mvnw spring-boot:run) &
BE_PID=$!
(cd "${REPO_ROOT}/frontend" && npm run dev) &
FE_PID=$!

trap 'kill "$BE_PID" "$FE_PID" 2>/dev/null || true' INT TERM EXIT
wait
