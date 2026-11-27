-- Every table with client data has row-level security on its client column. The application
-- sets app.client_id for every transaction (sieve-hub-client-isolation); without it nothing is visible.

create table client (
    id            uuid primary key,
    username      varchar(50)  not null unique,
    password_hash varchar(255) not null,
    created_at    timestamptz  not null default now()
);

create table mailbox (
    id           uuid primary key,
    client_id    uuid         not null references client (id) on delete cascade,
    display_name varchar(100) not null,
    provider     varchar(20)  not null,
    host         varchar(255) not null,
    port         integer      not null check (port between 1 and 65535),
    username     varchar(255) not null,
    created_at   timestamptz  not null default now(),
    unique (id, client_id)
);
create index mailbox_client_id_idx on mailbox (client_id);

-- The composite foreign key guarantees a credential always belongs to the client of its mailbox.
create table mailbox_credential (
    mailbox_id        uuid primary key,
    client_id         uuid not null,
    secret_ciphertext text not null,
    foreign key (mailbox_id, client_id) references mailbox (id, client_id) on delete cascade
);

alter table client enable row level security;
alter table client force row level security;
create policy client_isolation on client
    using (id = nullif(current_setting('app.client_id', true), '')::uuid)
    with check (id = nullif(current_setting('app.client_id', true), '')::uuid);

alter table mailbox enable row level security;
alter table mailbox force row level security;
create policy client_isolation on mailbox
    using (client_id = nullif(current_setting('app.client_id', true), '')::uuid)
    with check (client_id = nullif(current_setting('app.client_id', true), '')::uuid);

alter table mailbox_credential enable row level security;
alter table mailbox_credential force row level security;
create policy client_isolation on mailbox_credential
    using (client_id = nullif(current_setting('app.client_id', true), '')::uuid)
    with check (client_id = nullif(current_setting('app.client_id', true), '')::uuid);

-- Login has to find a client before a client context exists. This is the only path that reads
-- across clients, and it returns just the id and password hash of one exact username.
create function find_login(p_username text)
    returns table (id uuid, password_hash text)
    language sql
    stable
    security definer
    set search_path = api, pg_temp
as $$
    select c.id, c.password_hash from api.client c where c.username = p_username
$$;

revoke all on function find_login(text) from public;
grant execute on function find_login(text) to ${app_role};

grant select, insert, update, delete on client, mailbox, mailbox_credential to ${app_role};
