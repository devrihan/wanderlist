-- Wanderlist: profiles, buddy invites and shared items.
-- Access model: you can read/write your own items and the items of anyone
-- you are an *accepted* buddy with (direct buddies only).

create extension if not exists citext;

-- ── profiles ────────────────────────────────────────────────────────────────
create table public.profiles (
  id uuid primary key references auth.users (id) on delete cascade,
  email citext not null unique,
  username citext unique check (username ~ '^[a-z0-9_.]{3,20}$'),
  display_name text,
  avatar_style text not null default 'notionists',
  avatar_seed text not null default substr(md5(random()::text), 1, 10),
  created_at timestamptz not null default now()
);

-- Create a profile row for every new auth user.
create function public.handle_new_user() returns trigger
language plpgsql security definer set search_path = public as $$
begin
  insert into public.profiles (id, email, display_name)
  values (new.id, lower(new.email), coalesce(new.raw_user_meta_data ->> 'full_name', new.raw_user_meta_data ->> 'name'))
  on conflict (id) do nothing;
  -- Link any invites that were sent to this email before they signed up.
  update public.buddies set invitee = new.id where invitee_email = lower(new.email) and invitee is null;
  return new;
end $$;

-- ── buddies (invites + connections) ─────────────────────────────────────────
create table public.buddies (
  id uuid primary key default gen_random_uuid(),
  inviter uuid not null references public.profiles (id) on delete cascade,
  invitee_email citext not null,
  invitee uuid references public.profiles (id) on delete cascade,
  status text not null default 'pending' check (status in ('pending', 'accepted', 'declined')),
  created_at timestamptz not null default now(),
  responded_at timestamptz,
  unique (inviter, invitee_email)
);
create index buddies_invitee_email_idx on public.buddies (invitee_email);
create index buddies_invitee_idx on public.buddies (invitee);

create trigger on_auth_user_created after insert on auth.users
  for each row execute function public.handle_new_user();

create function public.my_email() returns citext
language sql stable as $$ select lower(auth.jwt() ->> 'email')::citext $$;

-- true when a and b are accepted buddies
create function public.are_buddies(a uuid, b uuid) returns boolean
language sql stable security definer set search_path = public as $$
  select exists (
    select 1 from public.buddies
    where status = 'accepted'
      and ((inviter = a and invitee = b) or (inviter = b and invitee = a))
  )
$$;

-- can the current user see this profile? (self, buddies, and either side of an invite)
create function public.can_see_profile(pid uuid) returns boolean
language sql stable security definer set search_path = public as $$
  select pid = auth.uid() or exists (
    select 1 from public.buddies b
    where (b.inviter = pid and (b.invitee = auth.uid() or b.invitee_email = public.my_email()))
       or (b.inviter = auth.uid() and b.invitee = pid)
  )
$$;

-- ── items ───────────────────────────────────────────────────────────────────
create table public.items (
  id text primary key,
  owner uuid not null default auth.uid() references public.profiles (id) on delete cascade,
  title text not null check (length(title) between 1 and 80),
  category text not null,
  note text,
  location text,
  done boolean not null default false,
  done_by uuid references public.profiles (id) on delete set null,
  done_at timestamptz,
  created_at timestamptz not null default now(),
  updated_at timestamptz not null default now()
);
create index items_owner_idx on public.items (owner);

create function public.touch_updated_at() returns trigger language plpgsql as $$
begin new.updated_at = now(); return new; end $$;
create trigger items_touch before update on public.items
  for each row execute function public.touch_updated_at();

-- ── row level security ─────────────────────────────────────────────────────
alter table public.profiles enable row level security;
alter table public.buddies enable row level security;
alter table public.items enable row level security;

create policy "profiles: visible to self, buddies and invite parties" on public.profiles
  for select to authenticated using (public.can_see_profile(id));
create policy "profiles: update self" on public.profiles
  for update to authenticated using (id = auth.uid()) with check (id = auth.uid());

create policy "buddies: parties can see" on public.buddies
  for select to authenticated
  using (inviter = auth.uid() or invitee = auth.uid() or invitee_email = public.my_email());
create policy "buddies: either party can remove" on public.buddies
  for delete to authenticated
  using (inviter = auth.uid() or invitee = auth.uid() or invitee_email = public.my_email());
-- inserts/updates go through the functions below

-- Users may only change their own presentation fields, never email/id.
revoke update on public.profiles from authenticated;
grant update (username, display_name, avatar_style, avatar_seed) on public.profiles to authenticated;
revoke insert, update on public.buddies from authenticated;

create policy "items: read own + buddies" on public.items
  for select to authenticated using (owner = auth.uid() or public.are_buddies(owner, auth.uid()));
create policy "items: insert own + buddies" on public.items
  for insert to authenticated with check (owner = auth.uid() or public.are_buddies(owner, auth.uid()));
create policy "items: update own + buddies" on public.items
  for update to authenticated
  using (owner = auth.uid() or public.are_buddies(owner, auth.uid()))
  with check (owner = auth.uid() or public.are_buddies(owner, auth.uid()));
create policy "items: delete own + buddies" on public.items
  for delete to authenticated using (owner = auth.uid() or public.are_buddies(owner, auth.uid()));

-- ── invite functions ───────────────────────────────────────────────────────
create function public.send_invite(p_email text) returns text
language plpgsql security definer set search_path = public as $$
declare
  v_email citext := lower(trim(p_email));
  v_target uuid;
  v_reverse uuid;
begin
  if auth.uid() is null then raise exception 'not signed in'; end if;
  if v_email !~ '^[^@\s]+@[^@\s]+\.[^@\s]+$' then raise exception 'That email doesn''t look right'; end if;
  if v_email = public.my_email() then raise exception 'You can''t invite yourself'; end if;

  select id into v_target from public.profiles where email = v_email;

  -- They already invited me → just accept theirs.
  select id into v_reverse from public.buddies
    where inviter = v_target and (invitee = auth.uid() or invitee_email = public.my_email());
  if v_reverse is not null then
    update public.buddies set status = 'accepted', invitee = auth.uid(), responded_at = now() where id = v_reverse;
    return 'accepted';
  end if;

  insert into public.buddies (inviter, invitee_email, invitee)
  values (auth.uid(), v_email, v_target)
  on conflict (inviter, invitee_email) do update
    set status = case when buddies.status = 'accepted' then 'accepted' else 'pending' end,
        created_at = case when buddies.status = 'accepted' then buddies.created_at else now() end;
  return 'invited';
end $$;

create function public.respond_invite(p_id uuid, p_accept boolean) returns void
language plpgsql security definer set search_path = public as $$
begin
  update public.buddies
    set status = case when p_accept then 'accepted' else 'declined' end,
        invitee = auth.uid(),
        responded_at = now()
  where id = p_id
    and status = 'pending'
    and (invitee = auth.uid() or invitee_email = public.my_email());
  if not found then raise exception 'Invite not found'; end if;
end $$;

create function public.username_available(p_name text) returns boolean
language sql stable security definer set search_path = public as $$
  select not exists (select 1 from public.profiles where username = lower(p_name) and id <> auth.uid())
$$;

revoke all on function public.username_available(text) from public, anon;
grant execute on function public.username_available(text) to authenticated;
revoke all on function public.send_invite(text) from public, anon;
revoke all on function public.respond_invite(uuid, boolean) from public, anon;
grant execute on function public.send_invite(text) to authenticated;
grant execute on function public.respond_invite(uuid, boolean) to authenticated;

-- ── realtime ───────────────────────────────────────────────────────────────
alter publication supabase_realtime add table public.items, public.buddies, public.profiles;
