-- Saved trip plans. Same sharing as spots: you and your accepted buddies can
-- see, re-plan, rename and delete each other's plans.

create table public.trips (
  id text primary key,
  owner uuid not null default auth.uid() references public.profiles (id) on delete cascade,
  name text not null check (length(name) between 1 and 60),
  -- first day of the trip, epoch ms at local midnight on the planner's phone
  start_ms bigint not null,
  -- what it was planned from (TripRequest) and the plan itself (TripPlan)
  request jsonb not null,
  plan jsonb not null,
  updated_by uuid references public.profiles (id) on delete set null default auth.uid(),
  created_at timestamptz not null default now(),
  updated_at timestamptz not null default now(),
  check (octet_length(request::text) < 8000 and octet_length(plan::text) < 200000)
);
create index trips_owner_idx on public.trips (owner);

create trigger trips_touch before update on public.trips
  for each row execute function public.touch_updated_at();

alter table public.trips enable row level security;

create policy "trips: read own + buddies" on public.trips
  for select to authenticated using (owner = auth.uid() or public.are_buddies(owner, auth.uid()));
-- (buddies too, so undoing the delete of a buddy's plan can put it back)
create policy "trips: insert own + buddies" on public.trips
  for insert to authenticated with check (owner = auth.uid() or public.are_buddies(owner, auth.uid()));
create policy "trips: update own + buddies" on public.trips
  for update to authenticated
  using (owner = auth.uid() or public.are_buddies(owner, auth.uid()))
  with check (owner = auth.uid() or public.are_buddies(owner, auth.uid()));
create policy "trips: delete own + buddies" on public.trips
  for delete to authenticated using (owner = auth.uid() or public.are_buddies(owner, auth.uid()));

-- The owner never changes once set.
revoke update on public.trips from authenticated;
grant update (name, start_ms, request, plan, updated_by) on public.trips to authenticated;

alter publication supabase_realtime add table public.trips;
