#!/bin/sh
# Creates the database roles of the api service. Runs once, as the PostgreSQL superuser, from
# /docker-entrypoint-initdb.d. Flyway (as sieve_api_migrator) creates the tables afterwards.
#
# sieve_api_migrator  owns schema "api" and runs the migrations. BYPASSRLS is needed only by the
#                     SECURITY DEFINER login lookup, which must find a client before a client context exists.
# sieve_api_app       used by the application: owns nothing, no BYPASSRLS, so row-level security applies.
set -eu

psql -v ON_ERROR_STOP=1 --username "$POSTGRES_USER" --dbname "$POSTGRES_DB" \
    -v migrator_password="$SIEVE_API_MIGRATOR_PASSWORD" \
    -v app_password="$SIEVE_API_APP_PASSWORD" <<'SQL'
create role sieve_api_migrator login nosuperuser nocreatedb nocreaterole bypassrls password :'migrator_password';
create role sieve_api_app login nosuperuser nocreatedb nocreaterole nobypassrls password :'app_password';
create schema api authorization sieve_api_migrator;
grant usage on schema api to sieve_api_app;
SQL
