-- Map position (looked up from the spot's name + location) and collections.
alter table public.items add column if not exists geo jsonb;
alter table public.items add column if not exists lists text[] not null default '{}';
alter table public.items drop constraint if exists items_lists_check;
alter table public.items add constraint items_lists_check check (cardinality(lists) <= 20);
