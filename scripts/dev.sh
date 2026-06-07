#!/usr/bin/env bash
# =============================================================
# dev.sh — One-command local dev environment startup
# =============================================================
# Usage:
#   ./scripts/dev.sh          start everything
#   ./scripts/dev.sh stop     stop everything
#   ./scripts/dev.sh status   show status
# =============================================================

set -euo pipefail

SCRIPT_DIR="$(cd "$(dirname "${BASH_SOURCE[0]}")" && pwd)"
ROOT_DIR="$(cd "$SCRIPT_DIR/.." && pwd)"

case "${1:-start}" in

  start)
    echo "==> Starting PostgreSQL..."
    docker compose -f "$ROOT_DIR/docker-compose.yml" up -d

    echo "==> Waiting for PostgreSQL to be healthy..."
    until docker compose -f "$ROOT_DIR/docker-compose.yml" exec -T postgres \
      pg_isready -U trading_user -d trading_db &>/dev/null; do
      sleep 1
      printf "."
    done
    echo " ready."

    echo ""
    echo "✓ PostgreSQL running at localhost:5432"
    echo ""
    echo "Next steps:"
    echo "  Backend:  cd backend && ./mvnw spring-boot:run"
    echo "  Frontend: cd frontend && npm run dev"
    echo ""
    echo "Swagger UI:  http://localhost:8080/api/swagger-ui.html"
    echo "Frontend:    http://localhost:5173"
    ;;

  stop)
    echo "==> Stopping all services..."
    docker compose -f "$ROOT_DIR/docker-compose.yml" down
    echo "✓ Stopped."
    ;;

  status)
    docker compose -f "$ROOT_DIR/docker-compose.yml" ps
    ;;

  *)
    echo "Usage: $0 {start|stop|status}"
    exit 1
    ;;

esac
