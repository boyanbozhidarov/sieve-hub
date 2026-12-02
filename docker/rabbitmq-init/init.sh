#!/bin/sh
# Provisions one RabbitMQ user per service through the management HTTP API, as the admin user.
# Idempotent (PUT), so it is safe to run on every `docker compose up`.
#
# sieve-api  configure + write on its own exchange "sieve.api" only, no read (PROJECT_PLAN.md 1.10).
#            No tags, so it cannot use the management API.
set -eu

api() {
    curl --silent --show-error --fail --user "$RABBITMQ_ADMIN_USER:$RABBITMQ_ADMIN_PASSWORD" \
        --header 'content-type: application/json' --request PUT --data "$2" "$RABBITMQ_URL/api/$1"
}

api users/sieve-api "{\"password\":\"$SIEVE_API_RABBITMQ_PASSWORD\",\"tags\":\"\"}"
api permissions/%2F/sieve-api '{"configure":"^sieve\\.api$","write":"^sieve\\.api$","read":"^$"}'

echo "rabbitmq-init: user sieve-api provisioned"
