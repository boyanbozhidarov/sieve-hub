-- Access-denied audit log (PROJECT_PLAN.md 2.10): one row per denied attempt of a client to reach
-- another client's data, written by sieve-hub-client-isolation's AccessDeniedAudit in its own
-- transaction. Ids only, no content. The row belongs to the client who made the attempt.

create table audit_event (
    id            uuid primary key,
    client_id     uuid        not null,
    occurred_at   timestamptz not null,
    event_type    text        not null check (event_type in ('ACCESS_DENIED')),
    resource_type text        not null,
    resource_id   uuid        not null,
    request_id    text,
    message_id    uuid
);
create index audit_event_client_id_occurred_at_idx on audit_event (client_id, occurred_at);

alter table audit_event enable row level security;
alter table audit_event force row level security;
create policy client_isolation on audit_event
    using (client_id = nullif(current_setting('app.client_id', true), '')::uuid)
    with check (client_id = nullif(current_setting('app.client_id', true), '')::uuid);

-- Append-only for the application: no update, no delete.
grant select, insert on audit_event to ${app_role};

-- Row-level security makes another client's mailbox look missing, so a 404 alone cannot tell an
-- attempt on foreign data from a stale id. This returns only whether the mailbox exists for a client
-- other than the one of the current transaction; without a client context it is always false.
create function mailbox_owned_by_other_client(p_mailbox_id uuid)
    returns boolean
    language sql
    stable
    security definer
    set search_path = api, pg_temp
as $$
    select exists(
        select 1 from api.mailbox m
        where m.id = p_mailbox_id
          and m.client_id <> nullif(current_setting('app.client_id', true), '')::uuid)
$$;

revoke all on function mailbox_owned_by_other_client(uuid) from public;
grant execute on function mailbox_owned_by_other_client(uuid) to ${app_role};

-- The same check for consumers in other services (sieve-hub-client-isolation's
-- ApiReadViewMailboxOwnership), as part of the versioned read contract.
create function api_read.v1_mailbox_owned_by_other_client(p_mailbox_id uuid)
    returns boolean
    language sql
    stable
    security definer
    set search_path = api, pg_temp
as $$
    select api.mailbox_owned_by_other_client(p_mailbox_id)
$$;

revoke all on function api_read.v1_mailbox_owned_by_other_client(uuid) from public;
grant execute on function api_read.v1_mailbox_owned_by_other_client(uuid) to ${mailbox_reader_role};
