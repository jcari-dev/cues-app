-- Tagged form fields the customer changed. Only that a field changed is stored, never its value.
alter table steps drop constraint steps_kind_check;
alter table steps add constraint steps_kind_check check (kind in ('view', 'click', 'change', 'response', 'event', 'access'));
