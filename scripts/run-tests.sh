#!/usr/bin/env sh
# Cross-platform native test runner for macOS / Linux
set -eu

REPO_ROOT="$(CDPATH= cd -- "$(dirname -- "$0")/.." && pwd)"
echo "==> Running Backend Tests via Maven Wrapper..."
(cd "${REPO_ROOT}/backend" && ./mvnw -B test)

echo "==> Running Frontend Typecheck & Production Build via npm..."
(cd "${REPO_ROOT}/frontend" && npm run typecheck && npm run build)
echo "==> All native checks passed."
