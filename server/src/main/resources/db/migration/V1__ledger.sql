create extension if not exists pg_trgm;

-- The newest hash of each account's chain, plus the hash of the last step removed by retention,
-- so the remaining steps still verify after old ones are deleted.
create table chain_heads (
    account     text   primary key,
    seq         bigint not null,
    hash        bytea  not null,
    pruned_seq  bigint not null,
    pruned_hash bytea  not null
);

create table steps (
    account     text        not null,
    seq         bigint      not null,
    uid         text        not null,
    source      text        not null,
    kind        text        not null,
    name        text        not null,
    label       text,
    visit       text,
    visit_n     integer,
    status      integer,
    request_id  text,
    detail      text,
    client_time timestamptz,
    received_at timestamptz not null,
    prev_hash   bytea       not null,
    hash        bytea       not null,
    primary key (account, seq),
    constraint steps_uid_unique unique (account, uid),
    constraint steps_source_check check (source in ('browser', 'server', 'system')),
    constraint steps_kind_check check (kind in ('view', 'click', 'response', 'event', 'access'))
);

create index steps_account_received on steps (account, received_at);
create index steps_received on steps (received_at);
create index steps_search on steps using gin ((name || ' ' || coalesce(label, '')) gin_trgm_ops);
