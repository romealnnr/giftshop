#!/usr/bin/env bash
# Writes the Docker secret files from .env, the single source of truth for the
# local passwords (./mvnw reads .env, the containers read /run/secrets).
#
# Files are readable by their owner and by gid 10001, the group of the backend
# container user, and by nobody else (mode 640).
set -euo pipefail
cd "$(dirname "$0")/.."

read_env() {
  grep -E "^$1=" .env | head -n 1 | cut -d= -f2-
}

umask 077
for pair in "POSTGRES_PASSWORD:postgres-password" "REDIS_PASSWORD:redis-password" \
            "STRIPE_SECRET_KEY:stripe-secret-key" "STRIPE_WEBHOOK_SECRET:stripe-webhook-secret"; do
  variable="${pair%%:*}"
  file="secrets/${pair#*:}"

  value="$(read_env "$variable")"
  if [ -z "$value" ]; then
    echo "error: $variable is empty or missing in .env" >&2
    exit 1
  fi

  # No trailing newline: it would become part of the password
  printf '%s' "$value" > "$file"
  sudo chgrp 10001 "$file"
  chmod 640 "$file"
  echo "wrote $file"
done
