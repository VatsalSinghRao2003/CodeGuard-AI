#!/usr/bin/env bash
set -euo pipefail

SCRIPT_DIR="$(cd "$(dirname "${BASH_SOURCE[0]}")" && pwd)"
ROOT_DIR="$(cd "$SCRIPT_DIR/.." && pwd)"

if ! command -v mvn >/dev/null 2>&1; then
  echo "ERROR: Maven (mvn) is not installed or not on PATH." >&2
  exit 1
fi

if ! command -v npm >/dev/null 2>&1; then
  echo "ERROR: npm is not installed or not on PATH." >&2
  exit 1
fi

BACKEND_PID=""
FRONTEND_PID=""
CLEANED_UP=0

stop_tree() {
  local pid="$1"
  if [[ -z "$pid" ]] || ! kill -0 "$pid" 2>/dev/null; then
    return 0
  fi
  if command -v pkill >/dev/null 2>&1; then
    pkill -TERM -P "$pid" 2>/dev/null || true
  fi
  kill -TERM "$pid" 2>/dev/null || true
}

cleanup() {
  if [[ "$CLEANED_UP" -eq 1 ]]; then
    return
  fi
  CLEANED_UP=1
  echo ""
  echo "Shutting down CodeGuard AI services..."
  stop_tree "$FRONTEND_PID"
  stop_tree "$BACKEND_PID"
  wait "$BACKEND_PID" "$FRONTEND_PID" 2>/dev/null || true
  echo "Both services stopped."
}

trap cleanup EXIT INT TERM

OLLAMA_MODEL="${OLLAMA_MODEL:-qwen2.5-coder:7b}"
AI_PROVIDER="${AI_PROVIDER:-none}"

if command -v ollama >/dev/null 2>&1; then
  # Ensure Ollama daemon is reachable
  if ! curl -fsS "http://localhost:11434/api/tags" >/dev/null 2>&1; then
    echo "Starting Ollama daemon..."
    ollama serve >/tmp/codeguard-ollama.log 2>&1 &
    for _ in $(seq 1 15); do
      if curl -fsS "http://localhost:11434/api/tags" >/dev/null 2>&1; then
        break
      fi
      sleep 1
    done
  fi

  if curl -fsS "http://localhost:11434/api/tags" >/dev/null 2>&1; then
    if ! ollama list 2>/dev/null | grep -q "${OLLAMA_MODEL}"; then
      echo "Ollama model '${OLLAMA_MODEL}' not found. Pulling automatically (first run only)..."
      ollama pull "${OLLAMA_MODEL}" || echo "WARNING: Could not pull ${OLLAMA_MODEL}; continuing without AI."
    else
      echo "Ollama model '${OLLAMA_MODEL}' is ready."
    fi
    if ollama list 2>/dev/null | grep -q "${OLLAMA_MODEL}"; then
      export AI_PROVIDER="ollama"
      export OLLAMA_MODEL="${OLLAMA_MODEL}"
      echo "Local AI enabled: provider=ollama, model=${OLLAMA_MODEL}"
    fi
  else
    echo "WARNING: Ollama is installed but did not start on localhost:11434. Running with AI_PROVIDER=${AI_PROVIDER}."
  fi
else
  echo "INFO: Ollama is not installed on this machine."
  echo "      Install it from https://ollama.com/download and re-run ./scripts/dev.sh"
  echo "      (It will automatically run: ollama pull ${OLLAMA_MODEL})"
  echo "      Continuing in deterministic static-analysis mode (AI_PROVIDER=${AI_PROVIDER})."
fi

echo "============================================================"
echo "Starting CodeGuard AI Local Development Environment"
echo "============================================================"
echo "  Backend API : http://localhost:8080/api/v1"
echo "  Swagger UI  : http://localhost:8080/swagger-ui.html"
echo "  Health Check: http://localhost:8080/actuator/health"
echo "  Frontend UI : http://localhost:5173"
echo "  AI Provider : ${AI_PROVIDER} (model: ${OLLAMA_MODEL})"
echo "------------------------------------------------------------"
echo "  Press Ctrl+C to stop both services cleanly."
echo "  (Or run ./scripts/stop.sh from another terminal.)"
echo "============================================================"
echo ""

(cd "$ROOT_DIR/backend" && exec mvn spring-boot:run) &
BACKEND_PID=$!

(cd "$ROOT_DIR/frontend" && exec npm run dev) &
FRONTEND_PID=$!

wait "$BACKEND_PID" "$FRONTEND_PID"
