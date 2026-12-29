#!/usr/bin/env bash
set -euo pipefail

PORTS=(8080 5173)

stop_port() {
  local port="$1"
  local pids

  if ! command -v lsof >/dev/null 2>&1; then
    echo "ERROR: lsof is required to inspect ports." >&2
    exit 1
  fi

  pids="$(lsof -tiTCP:"$port" -sTCP:LISTEN 2>/dev/null || true)"
  if [[ -z "$pids" ]]; then
    echo "Port $port: nothing listening."
    return 0
  fi

  echo "Port $port: stopping PID(s) $(echo "$pids" | tr '\n' ' ')..."
  echo "$pids" | xargs kill -TERM 2>/dev/null || true

  for _ in 1 2 3 4 5; do
    sleep 1
    pids="$(lsof -tiTCP:"$port" -sTCP:LISTEN 2>/dev/null || true)"
    if [[ -z "$pids" ]]; then
      echo "Port $port: stopped cleanly."
      return 0
    fi
  done

  echo "Port $port: forcing stop for remaining PID(s) $(echo "$pids" | tr '\n' ' ')..."
  echo "$pids" | xargs kill -KILL 2>/dev/null || true
  echo "Port $port: stopped."
}

echo "Stopping CodeGuard AI local services..."
for port in "${PORTS[@]}"; do
  stop_port "$port"
done
