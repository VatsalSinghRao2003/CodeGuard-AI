#!/usr/bin/env bash
set -euo pipefail

SCRIPT_DIR="$(cd "$(dirname "${BASH_SOURCE[0]}")" && pwd)"
ROOT_DIR="$(cd "$SCRIPT_DIR/.." && pwd)"

echo "============================================================"
echo "CodeGuard AI — Full Verification Suite"
echo "============================================================"

# 1. Validate JSON configuration files
echo ""
echo "[1/3] Validating JSON configuration files..."
JSON_FILES=(
  ".vscode/settings.json"
  "benchmark/expected-findings/benchmark-manifest.json"
  "frontend/package.json"
  "frontend/tsconfig.json"
  "infrastructure/grafana/dashboards/codeguard-overview.json"
)

validate_json() {
  local file="$1"
  if command -v python3 >/dev/null 2>&1; then
    python3 -m json.tool "$file" >/dev/null
  elif command -v node >/dev/null 2>&1; then
    node -e "JSON.parse(require('fs').readFileSync(process.argv[1], 'utf8'))" "$file"
  else
    echo "ERROR: Neither python3 nor node is available to validate JSON files." >&2
    exit 1
  fi
}

for rel_path in "${JSON_FILES[@]}"; do
  full_path="$ROOT_DIR/$rel_path"
  if [[ -f "$full_path" ]]; then
    validate_json "$full_path"
    echo "  OK  $rel_path"
  else
    echo "  SKIP (not found) $rel_path"
  fi
done

# 2. Backend tests
echo ""
echo "[2/3] Running backend tests (mvn -B test)..."
(cd "$ROOT_DIR/backend" && mvn -B test)

# 3. Frontend typecheck, tests, and production build
echo ""
echo "[3/3] Running frontend typecheck, tests, and build..."
(cd "$ROOT_DIR/frontend" && npm run typecheck && npm test && npm run build)

echo ""
echo "============================================================"
echo "All verification checks passed."
echo "============================================================"
