#!/usr/bin/env bash
# Loads PulsePort demo data into a local database for frontend development and demos (M4.4):
# 2 gyms, 3 branches, plans, 30 members and 30 days of activity. All demo accounts use the password
# Demo@Pulse2026. Running it again changes nothing.
#
# Runs the backend once with the dev profile and stops. Never point it at production: the backend
# refuses to load demo data when the prod profile is active.
#
# Usage (from the repository root, with the database running, e.g. "docker compose up -d db"):
#   scripts/seed-demo.sh
# Uses DATABASE_URL, DATABASE_USERNAME and DATABASE_PASSWORD when set; otherwise the dev defaults
# (jdbc:postgresql://localhost:5432/pulseport, postgres/postgres).

set -euo pipefail

if [ "${SPRING_PROFILES_ACTIVE:-dev}" = "prod" ]; then
  echo "Refusing to load demo data with SPRING_PROFILES_ACTIVE=prod" >&2
  exit 1
fi

cd "$(dirname "$0")/../backend"
./mvnw -q spring-boot:run \
  -Dspring-boot.run.profiles=dev \
  -Dspring-boot.run.arguments="--pulseport.seed-demo=true --pulseport.seed-demo-exit=true --server.port=0"
