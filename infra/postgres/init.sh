#!/bin/bash
# Database-per-service: every service gets its OWN database and its OWN credentials, so no service can read
# another service's tables, even though they share one PostgreSQL server.
# Idempotent: runs on every `docker compose up` (postgres-init service) and also as a Postgres init script,
# so an interrupted first start can never leave the users missing.
set -euo pipefail
export PGUSER="${POSTGRES_USER:-postgres}"

create() {
  local db=$1 user=$2 pass=$3
  psql -v ON_ERROR_STOP=1 -q --dbname postgres <<SQL
DO \$\$ BEGIN
  IF NOT EXISTS (SELECT FROM pg_roles WHERE rolname = '${user}') THEN
    CREATE ROLE ${user} LOGIN PASSWORD '${pass}';
  ELSE
    ALTER ROLE ${user} WITH LOGIN PASSWORD '${pass}';
  END IF;
END \$\$;
SQL
  if ! psql -tAq --dbname postgres -c "SELECT 1 FROM pg_database WHERE datname = '${db}'" | grep -q 1; then
    psql -v ON_ERROR_STOP=1 -q --dbname postgres -c "CREATE DATABASE ${db} OWNER ${user}"
    psql -v ON_ERROR_STOP=1 -q --dbname postgres -c "REVOKE ALL ON DATABASE ${db} FROM PUBLIC"
  fi
  echo "ok: ${db} / ${user}"
}

create user_db        user_svc        "${USER_DB_PASSWORD:-user_svc_pw}"
create attempt_db     attempt_svc     "${ATTEMPT_DB_PASSWORD:-attempt_svc_pw}"
create wallet_db      wallet_svc      "${WALLET_DB_PASSWORD:-wallet_svc_pw}"
create payment_db     payment_svc     "${PAYMENT_DB_PASSWORD:-payment_svc_pw}"
create leaderboard_db leaderboard_svc "${LEADERBOARD_DB_PASSWORD:-leaderboard_svc_pw}"
create engagement_db  engagement_svc  "${ENGAGEMENT_DB_PASSWORD:-engagement_svc_pw}"
create keycloak_db    keycloak        "${KEYCLOAK_DB_PASSWORD:-keycloak_pw}"
