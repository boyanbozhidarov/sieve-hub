#!/bin/sh
# Creates the database roles of the api service. Runs once, as the PostgreSQL superuser, from
# /docker-entrypoint-initdb.d. Flyway (as sieve_api_migrator) creates the tables and views afterwards.
#
# sieve_api_migrator        owns schemas "api" and "api_read" and runs the migrations. BYPASSRLS is needed
#                           only by the SECURITY DEFINER functions (login lookup, outbox relay, foreign-mailbox
#                           check for the audit log), which must read across clients.
# sieve_api_app             used by the application: owns nothing, no BYPASSRLS, so row-level security applies.
# sieve_api_read_owner      owns the read-only views in "api_read" (no login, no BYPASSRLS), so row-level
#                           security filters the views by the reader's app.client_id.
# sieve_mailbox_reader_app  the mailbox-reader service: SELECT on its api_read views only. Lives here until
#                           sieve-hub-mailbox-reader-java has its own init script.
set -eu

psql -v ON_ERROR_STOP=1 --username "$POSTGRES_USER" --dbname "$POSTGRES_DB" \
    -v migrator_password="$SIEVE_API_MIGRATOR_PASSWORD" \
    -v app_password="$SIEVE_API_APP_PASSWORD" \
    -v mailbox_reader_password="$SIEVE_MAILBOX_READER_APP_PASSWORD" <<'SQL'
create role sieve_api_migrator login nosuperuser nocreatedb nocreaterole bypassrls password :'migrator_password';
create role sieve_api_app login nosuperuser nocreatedb nocreaterole nobypassrls password :'app_password';
create role sieve_api_read_owner nologin nosuperuser nocreatedb nocreaterole nobypassrls;
create role sieve_mailbox_reader_app login nosuperuser nocreatedb nocreaterole nobypassrls password :'mailbox_reader_password';

create schema api authorization sieve_api_migrator;
grant usage on schema api to sieve_api_app;

create schema api_read authorization sieve_api_migrator;
-- Membership lets the migrator hand the views over to their owner (alter view ... owner to).
grant sieve_api_read_owner to sieve_api_migrator;
grant usage on schema api to sieve_api_read_owner;
grant usage, create on schema api_read to sieve_api_read_owner;
grant usage on schema api_read to sieve_mailbox_reader_app;
SQL
