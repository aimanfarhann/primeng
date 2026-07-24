#!/usr/bin/env bash
# One-command local dev: infra (PostgreSQL + MailHog) + backend + frontend.
set -euo pipefail
cd "$(dirname "$0")"

echo "==> Starting infrastructure (PostgreSQL + MailHog)..."
docker compose up -d

echo "==> Waiting for PostgreSQL to be healthy..."
until [ "$(docker inspect -f '{{.State.Health.Status}}' sakai-postgres 2>/dev/null)" = "healthy" ]; do
  sleep 2
done
echo "    PostgreSQL is ready."

pids=()
cleanup() {
  echo
  echo "==> Shutting down services..."
  for pid in "${pids[@]}"; do kill "$pid" 2>/dev/null || true; done
  exit 0
}
trap cleanup INT TERM

echo "==> Starting backend on http://localhost:8080 ..."
( cd backend && ./mvnw -q spring-boot:run ) &
pids+=($!)

echo "==> Starting frontend on http://localhost:4200 ..."
( cd sakai-ng && npm start ) &
pids+=($!)

echo
echo "==> Everything is starting up:"
echo "      Storefront/Admin : http://localhost:4200"
echo "      API              : http://localhost:8080"
echo "      Swagger UI       : http://localhost:8080/swagger-ui.html"
echo "      MailHog UI       : http://localhost:8025"
echo "    Press Ctrl+C to stop."
wait
