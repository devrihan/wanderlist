-- AI-generated details for a spot (dishes, tickets, tips, booking links).
-- Cached on the item so buddies share it and it's only generated once.
alter table public.items add column if not exists info jsonb;
