#!/usr/bin/env bash
# Quick dev bring-up — opens two terminals worth of work, sequentially.
set -e
HERE="$(cd "$(dirname "$0")/.." && pwd)"

echo "▶  Building backend..."
cd "$HERE/backend"
./mvnw -q -DskipTests package

echo "▶  Starting backend on :8080..."
nohup java -jar target/upi-mesh-pro-1.0.0.jar > "$HERE/backend.log" 2>&1 &
echo $! > "$HERE/backend.pid"
echo "    pid $(cat "$HERE/backend.pid"), logs → backend.log"

echo "▶  Installing frontend deps..."
cd "$HERE/frontend"
[ -d node_modules ] || npm install --silent

echo "▶  Starting frontend dev server on :5173..."
nohup npm run dev > "$HERE/frontend.log" 2>&1 &
echo $! > "$HERE/frontend.pid"
echo "    pid $(cat "$HERE/frontend.pid"), logs → frontend.log"

echo ""
echo "  ✅ All services up."
echo "     ┌── Dashboard: http://localhost:5173"
echo "     ├── Swagger:   http://localhost:8080/swagger-ui.html"
echo "     └── H2 Console: http://localhost:8080/h2-console"
echo ""
echo "  ⏹ To stop:  ./scripts/stop-dev.sh"
