#!/bin/sh
# Prepares Vault for the services, as the root token. Idempotent, so it is safe to run on every
# `docker compose up`; after a restart of a dev-mode Vault it must run again (it recreates everything).
#
# - Transit engine at transit/.
# - Policy "sieve-api" (sieve-api-policy.hcl) and a token with the fixed id $SIEVE_API_VAULT_TOKEN bound
#   to it only, so api never uses the root token. Nothing renews that token, hence the long TTL.
set -eu

if ! vault secrets list | grep -q '^transit/'; then
    vault secrets enable transit
fi

vault policy write sieve-api /init/sieve-api-policy.hcl

vault auth tune -max-lease-ttl=87600h token/
if ! vault token lookup "$SIEVE_API_VAULT_TOKEN" >/dev/null 2>&1; then
    vault token create -id="$SIEVE_API_VAULT_TOKEN" -policy=sieve-api -no-default-policy -orphan \
        -ttl=87600h -display-name=sieve-api >/dev/null
fi

echo "vault-init: transit engine, policy and api token ready"
