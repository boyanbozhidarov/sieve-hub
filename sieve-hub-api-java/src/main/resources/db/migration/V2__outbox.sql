-- Transactional outbox (PROJECT_PLAN.md 1.10): a message is inserted in the same transaction as the
-- data change; the relay publishes it to RabbitMQ with publisher confirms and marks it as published.
-- id is the message id (idempotency key of the consumers). No foreign key to client: a message about
-- a deleted client must survive the deletion.
create table outbox (
    id             uuid primary key,
    client_id      uuid         not null,
    message_type   varchar(100) not null,
    schema_version integer      not null,
    payload        jsonb        not null,
    occurred_at    timestamptz  not null,
    published_at   timestamptz
);
create index outbox_unpublished_idx on outbox (occurred_at) where published_at is null;

alter table outbox enable row level security;
alter table outbox force row level security;
create policy client_isolation on outbox
    using (client_id = nullif(current_setting('app.client_id', true), '')::uuid)
    with check (client_id = nullif(current_setting('app.client_id', true), '')::uuid);

-- The application only appends its own client's messages.
grant insert on outbox to ${app_role};

-- The relay works across clients, so it goes through these two functions instead of reading the table.
-- Rows stay locked until the relay's transaction ends; concurrent relays skip them.
create function outbox_claim(p_limit integer)
    returns table (id uuid, message_type text, schema_version integer, payload text, occurred_at timestamptz)
    language sql
    volatile
    security definer
    set search_path = api, pg_temp
as $$
    select o.id, o.message_type, o.schema_version, o.payload::text, o.occurred_at
    from api.outbox o
    where o.published_at is null
    order by o.occurred_at
    limit p_limit
    for update skip locked
$$;

create function outbox_mark_published(p_ids uuid[], p_published_at timestamptz)
    returns void
    language sql
    volatile
    security definer
    set search_path = api, pg_temp
as $$
    update api.outbox set published_at = p_published_at where id = any(p_ids) and published_at is null
$$;

revoke all on function outbox_claim(integer) from public;
revoke all on function outbox_mark_published(uuid[], timestamptz) from public;
grant execute on function outbox_claim(integer) to ${app_role};
grant execute on function outbox_mark_published(uuid[], timestamptz) to ${app_role};
