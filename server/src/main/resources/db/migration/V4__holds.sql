-- An account with an open dispute. Retention skips it until the hold is released.
alter table chain_heads add column held_by text;
alter table chain_heads add column held_at timestamptz;
