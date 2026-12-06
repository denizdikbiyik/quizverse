#!/usr/bin/env bash
# Waits until every application service of the compose stack reports "healthy" (max ~15 min).
set -euo pipefail
SERVICES="api-gateway user-service quiz-catalog-service discovery-service attempt-service wallet-service payment-service leaderboard-service engagement-service audit-service keycloak"
for i in $(seq 1 90); do
  pending=""
  for s in $SERVICES; do
    id=$(docker compose ps -q "$s" 2>/dev/null || true)
    st=$([ -n "$id" ] && docker inspect -f '{{if .State.Health}}{{.State.Health.Status}}{{else}}{{.State.Status}}{{end}}' "$id" || echo missing)
    [ "$st" = "healthy" ] || pending="$pending $s($st)"
  done
  if [ -z "$pending" ]; then echo "all services healthy"; sleep 10; exit 0; fi
  echo "[$i] waiting:$pending"; sleep 10
done
docker compose ps; exit 1
