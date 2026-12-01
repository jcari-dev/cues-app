-- Finds the accounts a rep opened lately without scanning every step.
create index steps_access_by_rep on steps (name, received_at) where kind = 'access';
