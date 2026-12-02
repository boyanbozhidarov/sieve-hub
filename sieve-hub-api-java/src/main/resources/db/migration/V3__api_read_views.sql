-- Versioned read-only views for other services (PROJECT_PLAN.md 1.10). Only these views are a
-- contract; the tables stay private. A breaking change creates v2_..., v1 stays until no reader uses it.
--
-- The views are not security_invoker: that would require SELECT on the tables for every reader.
-- Instead they are owned by sieve_api_read_owner, which has no BYPASSRLS, so the tables' row-level
-- security still filters by the app.client_id that the reader sets for its transaction. Readers get
-- SELECT on the views only.

grant select on mailbox, mailbox_credential to ${read_owner_role};

-- For mailbox-reader: mailbox settings and the secret, still encrypted with the client's Vault key.
create view api_read.v1_mailbox as
select m.id,
       m.client_id,
       m.provider,
       m.host,
       m.port,
       m.username,
       c.secret_ciphertext
from api.mailbox m
join api.mailbox_credential c on c.mailbox_id = m.id and c.client_id = m.client_id;

alter view api_read.v1_mailbox owner to ${read_owner_role};
grant select on api_read.v1_mailbox to ${mailbox_reader_role};
