#!/usr/bin/env bash
HERE="$(cd "$(dirname "$0")/.." && pwd)"
for f in backend.pid frontend.pid; do
  if [ -f "$HERE/$f" ]; then
    pid=$(cat "$HERE/$f")
    echo "stopping pid $pid ($f)"
    kill "$pid" 2>/dev/null || true
    rm -f "$HERE/$f"
  fi
done
echo "✅ stopped"
