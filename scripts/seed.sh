#!/usr/bin/env bash
set -euo pipefail

# Wait for Postgres and verify Flyway seed data is present; re-apply V2 if database was wiped.
CONTAINER_PG="${POSTGRES_CONTAINER:-gigstub-postgres}"
DB_USER="${POSTGRES_USER:-gigstub}"
DB_NAME="${POSTGRES_DB:-gigstub}"

echo "Checking PostgreSQL container ($CONTAINER_PG)..."
until docker exec "$CONTAINER_PG" pg_isready -U "$DB_USER" -d "$DB_NAME" >/dev/null 2>&1; do
  sleep 2
done

EVENT_COUNT=$(docker exec "$CONTAINER_PG" psql -U "$DB_USER" -d "$DB_NAME" -tAc "SELECT COUNT(*) FROM events;" || echo "0")
echo "Seeded events in database: $EVENT_COUNT"

if [ "${EVENT_COUNT:-0}" -lt 10 ]; then
  echo "Applying V2__seed_data.sql..."
  docker exec -i "$CONTAINER_PG" psql -U "$DB_USER" -d "$DB_NAME" < backend/src/main/resources/db/migration/V2__seed_data.sql
fi

echo "GigStub database ready."
