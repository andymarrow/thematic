-- Floofs: accounts, boxes, collections, friends and trades.
--
-- Paste the whole file into Supabase > SQL Editor and press Run.
-- It is safe to run again after an update: nothing is deleted.
--
-- Layout:
--   private.*  tables and the functions that do the work (not reachable from the API)
--   public.*   thin functions the app calls through /rest/v1/rpc/<name>
-- Every rule (odds, limits, who owns what) is enforced here, never in the app.

create extension if not exists pgcrypto with schema extensions;

create schema if not exists private;
revoke all on schema private from public;
grant usage on schema private to anon, authenticated;

-- ───────────────────────────── tables ─────────────────────────────

-- Every creature that can come out of a box. tier: 0 common, 1 rare, 2 epic, 3 secret.
create table if not exists private.species (
  kind    text primary key,
  tier    smallint not null check (tier between 0 and 3),
  enabled boolean not null default true,
  found   integer not null default 0,         -- how many have ever been found (serial numbers)
  -- what it brings to a battle (battle.sql)
  element text not null default 'star',
  pep     smallint not null default 100,
  pow10   smallint not null default 250,
  pace    smallint not null default 50,
  move    text not null default 'pounce'
);
-- for a database made before battles
alter table private.species add column if not exists element text not null default 'star';
alter table private.species add column if not exists pep smallint not null default 100;
alter table private.species add column if not exists pow10 smallint not null default 250;
alter table private.species add column if not exists pace smallint not null default 50;
alter table private.species add column if not exists move text not null default 'pounce';

create table if not exists private.profiles (
  id           uuid primary key references auth.users (id) on delete cascade,
  handle       text unique check (handle ~ '^[a-z0-9_]{3,20}$'),
  handle_at    timestamptz,
  boxes        smallint not null default 3 check (boxes >= 0),   -- three to start
  box_clock    timestamptz not null default now(),
  since_epic   smallint not null default 0,                      -- boxes since the last epic or better
  since_secret smallint not null default 0,                      -- boxes since the last secret
  friend_boxes smallint not null default 0,                      -- boxes earned from new friends (max 5)
  is_public    boolean not null default true,
  created_at   timestamptz not null default now()
);

create table if not exists private.creatures (
  id       bigint generated always as identity primary key,
  owner    uuid not null references private.profiles (id) on delete cascade,
  kind     text not null references private.species (kind),
  gold     boolean not null default false,
  form     smallint not null default 0 check (form between 0 and 2),  -- little, grown, mighty
  serial   integer not null,
  finder   uuid references private.profiles (id) on delete set null,
  found_at timestamptz not null default now(),
  got_at   timestamptz not null default now(),                       -- when the current owner got it
  trades   smallint not null default 0
);
create index if not exists creatures_owner on private.creatures (owner);
create index if not exists creatures_finder on private.creatures (finder);

-- One row per pair, a < b. accepted_at is null while the ask is waiting.
create table if not exists private.friends (
  a           uuid not null references private.profiles (id) on delete cascade,
  b           uuid not null references private.profiles (id) on delete cascade,
  asked_by    uuid not null,
  created_at  timestamptz not null default now(),
  accepted_at timestamptz,
  primary key (a, b),
  check (a < b)
);
create index if not exists friends_b on private.friends (b);

create table if not exists private.blocks (
  who        uuid not null references private.profiles (id) on delete cascade,
  whom       uuid not null references private.profiles (id) on delete cascade,
  created_at timestamptz not null default now(),
  primary key (who, whom)
);

create table if not exists private.reports (
  id         bigint generated always as identity primary key,
  who        uuid references private.profiles (id) on delete set null,
  whom       uuid references private.profiles (id) on delete set null,
  handle     text not null,
  reason     text not null,
  created_at timestamptz not null default now()
);

create table if not exists private.trades (
  id         bigint generated always as identity primary key,
  from_user  uuid not null references private.profiles (id) on delete cascade,
  to_user    uuid not null references private.profiles (id) on delete cascade,
  give       bigint not null references private.creatures (id) on delete cascade,
  want       bigint not null references private.creatures (id) on delete cascade,
  status     text not null default 'open'
             check (status in ('open', 'done', 'declined', 'cancelled', 'expired', 'gone')),
  created_at timestamptz not null default now(),
  decided_at timestamptz
);
create unique index if not exists trades_one_offer on private.trades (give) where status = 'open';
create index if not exists trades_from on private.trades (from_user, status);
create index if not exists trades_to on private.trades (to_user, status);
create index if not exists trades_want on private.trades (want) where status = 'open';

alter table private.species   enable row level security;
alter table private.profiles  enable row level security;
alter table private.creatures enable row level security;
alter table private.friends   enable row level security;
alter table private.blocks    enable row level security;
alter table private.reports   enable row level security;
alter table private.trades    enable row level security;
revoke all on all tables in schema private from public, anon, authenticated;
revoke all on all sequences in schema private from public, anon, authenticated;

-- ───────────────────────────── creatures ─────────────────────────────
-- Made from Wilds.kt and Battle.kt: WildsSqlTest in the app checks it and writes the new list when it changes.

-- creatures:begin
insert into private.species (kind, tier, element, pep, pow10, pace, move) values
  ('wild.toffee', 0, 'ember', 96, 258, 52, 'pounce'),
  ('wild.smudge', 0, 'breeze', 96, 258, 53, 'pounce'),
  ('wild.pretzel', 0, 'zap', 104, 252, 52, 'romp'),
  ('wild.inky', 0, 'star', 104, 252, 53, 'romp'),
  ('wild.hazel', 0, 'bloom', 95, 252, 53, 'thump'),
  ('wild.domino', 0, 'zap', 95, 252, 54, 'thump'),
  ('wild.button', 0, 'frost', 92, 250, 56, 'puff'),
  ('wild.otis', 0, 'splash', 100, 252, 54, 'splash'),
  ('wild.acorn', 0, 'splash', 112, 236, 48, 'chill'),
  ('wild.clem', 0, 'breeze', 104, 252, 49, 'romp'),
  ('wild.kip', 0, 'ember', 104, 252, 49, 'romp'),
  ('wild.maple', 0, 'bloom', 98, 255, 51, 'stand'),
  ('wild.flurry', 0, 'frost', 95, 252, 55, 'thump'),
  ('wild.pebble', 0, 'star', 96, 258, 54, 'pounce'),
  ('wild.glimmer', 1, 'star', 92, 250, 55, 'glow'),
  ('wild.wisp', 1, 'star', 104, 252, 51, 'glow'),
  ('wild.splash', 1, 'splash', 100, 252, 54, 'bubbles'),
  ('wild.posy', 1, 'bloom', 95, 252, 57, 'bloom'),
  ('wild.icicle', 1, 'frost', 96, 258, 51, 'frost'),
  ('wild.cinder', 1, 'ember', 98, 255, 51, 'sparks'),
  ('wild.gale', 1, 'breeze', 104, 252, 51, 'breeze'),
  ('wild.drizzle', 1, 'splash', 112, 236, 47, 'rain'),
  ('wild.mochi', 1, 'ember', 112, 236, 48, 'heal'),
  ('wild.nutmeg', 1, 'breeze', 104, 252, 49, 'echo'),
  ('wild.waffle', 1, 'zap', 104, 252, 50, 'lift'),
  ('wild.clover', 1, 'bloom', 104, 252, 51, 'clover'),
  ('wild.flicker', 1, 'ember', 96, 258, 54, 'fireflies'),
  ('wild.moss', 1, 'bloom', 95, 252, 57, 'quake'),
  ('wild.parsnip', 1, 'frost', 96, 258, 51, 'charm'),
  ('wild.dumpling', 1, 'zap', 104, 252, 50, 'shield'),
  ('wild.skye', 2, 'breeze', 96, 258, 55, 'fly'),
  ('wild.halo', 2, 'ember', 104, 252, 49, 'fly'),
  ('wild.nyx', 2, 'star', 96, 258, 52, 'blink'),
  ('wild.squall', 2, 'zap', 104, 252, 51, 'thunder'),
  ('wild.velvet', 2, 'star', 96, 258, 53, 'vanish'),
  ('wild.wren', 2, 'bloom', 95, 252, 56, 'teleport'),
  ('wild.truffle', 2, 'ember', 104, 252, 53, 'giant'),
  ('wild.tumble', 2, 'bloom', 92, 250, 54, 'tiny'),
  ('wild.biscuit', 2, 'breeze', 104, 252, 50, 'zoom'),
  ('wild.marble', 2, 'splash', 96, 258, 53, 'copies'),
  ('wild.noodle', 2, 'zap', 104, 252, 52, 'stretch'),
  ('wild.hopscotch', 2, 'frost', 104, 252, 53, 'float'),
  ('wild.cobble', 2, 'bloom', 96, 258, 51, 'stone'),
  ('wild.nimbus', 3, 'zap', 104, 252, 52, 'thunder'),
  ('wild.marigold', 3, 'bloom', 96, 258, 55, 'fly'),
  ('wild.comet', 3, 'star', 104, 252, 50, 'starfall'),
  ('wild.whimsy', 3, 'star', 96, 258, 53, 'shapeshift'),
  ('wild.sorrel', 3, 'frost', 98, 255, 53, 'still')
on conflict (kind) do update set tier = excluded.tier, element = excluded.element, pep = excluded.pep,
  pow10 = excluded.pow10, pace = excluded.pace, move = excluded.move;
-- creatures:end

-- ───────────────────────────── helpers ─────────────────────────────

create or replace function private.uid() returns uuid
language plpgsql stable set search_path = '' as $$
declare u uuid := auth.uid();
begin
  if u is null then raise exception 'signed_out'; end if;
  return u;
end $$;

-- A fair whole number in [0, n) from the operating system's random source.
create or replace function private.dice(n integer) returns integer
language sql volatile set search_path = '' as $$
  select (('x' || lpad(encode(extensions.gen_random_bytes(6), 'hex'), 16, '0'))::bit(64)::bigint % n)::integer
$$;

create or replace function private.max_form(t smallint) returns smallint
language sql immutable set search_path = '' as $$ select (case when t = 0 then 1 else 2 end)::smallint $$;

-- How long the current owner must have a creature before it can grow into form f.
create or replace function private.grow_wait(f smallint) returns interval
language sql immutable set search_path = '' as $$
  select case when f >= 2 then interval '7 days' else interval '2 days' end
$$;

create or replace function private.handle_of(u uuid) returns text
language sql stable security definer set search_path = '' as $$
  select handle from private.profiles where id = u
$$;

create or replace function private.blocked(x uuid, y uuid) returns boolean
language sql stable security definer set search_path = '' as $$
  select exists (select 1 from private.blocks where (who = x and whom = y) or (who = y and whom = x))
$$;

create or replace function private.friend_since(x uuid, y uuid) returns timestamptz
language sql stable security definer set search_path = '' as $$
  select accepted_at from private.friends where a = least(x, y) and b = greatest(x, y)
$$;

create or replace function private.creature_json(c private.creatures, t smallint) returns jsonb
language sql stable security definer set search_path = '' as $$
  select jsonb_build_object(
    'id', c.id, 'kind', c.kind, 'tier', t, 'gold', c.gold, 'form', c.form, 'serial', c.serial,
    'found_by', private.handle_of(c.finder), 'found_at', c.found_at, 'got_at', c.got_at,
    'trades', c.trades,
    'offered', exists (select 1 from private.trades r where r.give = c.id and r.status = 'open'),
    'grow_at', case when c.form < private.max_form(t)
                    then c.got_at + private.grow_wait((c.form + 1)::smallint) end)
$$;

create or replace function private.expire() returns void
language sql security definer set search_path = '' as $$
  update private.trades set status = 'expired', decided_at = now()
  where status = 'open' and created_at < now() - interval '3 days'
$$;

-- The caller's profile, created on first use, with free boxes topped up:
-- one every 12 hours while fewer than three are waiting.
create or replace function private.me_row() returns private.profiles
language plpgsql security definer set search_path = '' as $$
declare
  u uuid := private.uid();
  p private.profiles;
  n integer;
begin
  insert into private.profiles (id) values (u) on conflict (id) do nothing;
  select * into p from private.profiles where id = u for update;
  if p.boxes < 3 then
    n := floor(extract(epoch from now() - p.box_clock) / 43200);
    if n > 0 then
      p.boxes := least(3, p.boxes + n);
      p.box_clock := case when p.boxes >= 3 then now() else p.box_clock + n * interval '12 hours' end;
      update private.profiles set boxes = p.boxes, box_clock = p.box_clock where id = u;
    end if;
  end if;
  return p;
end $$;

create or replace function private.need_handle(p private.profiles) returns void
language plpgsql stable set search_path = '' as $$
begin
  if p.handle is null then raise exception 'need_name'; end if;
end $$;

create or replace function private.profile_by_handle(h text) returns private.profiles
language plpgsql stable security definer set search_path = '' as $$
declare p private.profiles;
begin
  select * into p from private.profiles where handle = lower(trim(coalesce(h, '')));
  if not found then raise exception 'not_found'; end if;
  return p;
end $$;

-- ───────────────────────────── me ─────────────────────────────

create or replace function private.me() returns jsonb
language plpgsql security definer set search_path = '' as $$
declare p private.profiles := private.me_row();
begin
  perform private.expire();
  return jsonb_build_object(
    'handle', p.handle,
    'public', p.is_public,
    'boxes', p.boxes,
    'next_box', case when p.boxes >= 3 then null else p.box_clock + interval '12 hours' end,
    'epic_within', 12 - p.since_epic,
    'secret_within', 50 - p.since_secret,
    'owned', (select count(*) from private.creatures where owner = p.id),
    'asks', (select count(*) from private.friends f
              where (f.a = p.id or f.b = p.id) and f.accepted_at is null and f.asked_by <> p.id),
    'offers', (select count(*) from private.trades where to_user = p.id and status = 'open'),
    'now', now());
end $$;

create or replace function private.claim_handle(h text) returns jsonb
language plpgsql security definer set search_path = '' as $$
declare
  p private.profiles := private.me_row();
  nm text := lower(trim(coalesce(h, '')));
begin
  if nm !~ '^[a-z0-9_]{3,20}$' then raise exception 'bad_name'; end if;
  if nm in ('admin', 'administrator', 'floofs', 'floof', 'support', 'help', 'mod', 'moderator', 'staff',
              'official', 'team', 'root', 'system', 'null', 'anon', 'anonymous', 'everyone', 'me', 'you')
     or nm ~ '(fuck|shit|cunt|bitch|nigg|fag|rape|nazi|hitler|porn|sex|dick|cock|pussy|whore|slut|kys)'
  then raise exception 'bad_name'; end if;
  if p.handle = nm then return private.me(); end if;
  if p.handle is not null and p.handle_at > now() - interval '7 days' then raise exception 'wait'; end if;
  begin
    update private.profiles set handle = nm, handle_at = now() where id = p.id;
  exception when unique_violation then
    raise exception 'taken';
  end;
  return private.me();
end $$;

create or replace function private.set_public(share boolean) returns jsonb
language plpgsql security definer set search_path = '' as $$
declare p private.profiles := private.me_row();
begin
  update private.profiles set is_public = coalesce(share, true) where id = p.id;
  return private.me();
end $$;

-- ───────────────────────────── boxes ─────────────────────────────
-- Odds per box: common 60%, rare 28%, epic 10%, secret 2%.
-- Every 12th box without an epic or better gives at least an epic;
-- every 50th box without a secret gives a secret.
-- Rare and better prefer creatures the player does not have yet.
-- One in 40 comes with a golden coat.

create or replace function private.open_box() returns jsonb
language plpgsql security definer set search_path = '' as $$
declare
  p private.profiles := private.me_row();
  r integer;
  t smallint;
  k text;
  fresh boolean;
  serial_no integer;
  c private.creatures;
begin
  if p.boxes <= 0 then raise exception 'no_boxes'; end if;

  r := private.dice(10000);
  t := case when r < 200 then 3 when r < 1200 then 2 when r < 4000 then 1 else 0 end;
  if p.since_secret >= 49 then t := 3;
  elsif p.since_epic >= 11 and t < 2 then t := 2;
  end if;

  select s.kind into k
  from private.species s
  where s.enabled and s.tier = t
  order by case when t >= 1 and exists (select 1 from private.creatures x where x.owner = p.id and x.kind = s.kind)
                then 1 else 0 end,
           private.dice(1000000)
  limit 1;
  if k is null then
    -- No creature of that tier is switched on: fall back to any common.
    select s.kind, s.tier into k, t from private.species s where s.enabled and s.tier = 0
    order by private.dice(1000000) limit 1;
  end if;
  if k is null then raise exception 'no_creatures'; end if;

  fresh := not exists (select 1 from private.creatures x where x.owner = p.id and x.kind = k);
  update private.species sp set found = sp.found + 1 where sp.kind = k returning sp.found into serial_no;

  insert into private.creatures (owner, kind, gold, serial, finder)
  values (p.id, k, private.dice(40) = 0, serial_no, p.id)
  returning * into c;

  update private.profiles set
    boxes        = boxes - 1,
    box_clock    = case when p.boxes >= 3 then now() else box_clock end,
    since_epic   = case when t >= 2 then 0 else since_epic + 1 end,
    since_secret = case when t = 3 then 0 else since_secret + 1 end
  where id = p.id;

  return private.creature_json(c, t) || jsonb_build_object('new', fresh, 'me', private.me());
end $$;

-- ───────────────────────────── collection ─────────────────────────────

create or replace function private.my_creatures() returns jsonb
language plpgsql security definer set search_path = '' as $$
declare p private.profiles := private.me_row();
begin
  return coalesce((
    select jsonb_agg(private.creature_json(c, s.tier) order by s.tier desc, c.got_at desc)
    from private.creatures c join private.species s on s.kind = c.kind
    where c.owner = p.id), '[]'::jsonb);
end $$;

-- Little → Grown after two days with its owner; Grown → Mighty after seven (rare and up).
create or replace function private.grow(cid bigint) returns jsonb
language plpgsql security definer set search_path = '' as $$
declare
  p private.profiles := private.me_row();
  c private.creatures;
  t smallint;
begin
  select * into c from private.creatures where id = cid and owner = p.id for update;
  if not found then raise exception 'not_yours'; end if;
  select tier into t from private.species where kind = c.kind;
  if c.form >= private.max_form(t) then raise exception 'max'; end if;
  if c.got_at > now() - private.grow_wait((c.form + 1)::smallint) then raise exception 'too_soon'; end if;
  update private.creatures set form = form + 1 where id = c.id returning * into c;
  return private.creature_json(c, t);
end $$;

-- What anyone may see of a player: their name and creatures, if they share it.
-- Friends always see it. Nobody sees it across a block.
create or replace function private.collection_of(h text) returns jsonb
language plpgsql stable security definer set search_path = '' as $$
declare
  o private.profiles := private.profile_by_handle(h);
  viewer uuid := auth.uid();
begin
  if viewer is not null and private.blocked(viewer, o.id) then raise exception 'not_found'; end if;
  if not o.is_public and (viewer is null or (viewer <> o.id and private.friend_since(viewer, o.id) is null)) then
    raise exception 'private';
  end if;
  return jsonb_build_object(
    'handle', o.handle,
    'since', o.created_at,
    'creatures', coalesce((
      select jsonb_agg(jsonb_build_object('id', c.id, 'kind', c.kind, 'tier', s.tier, 'gold', c.gold,
                                          'form', c.form, 'serial', c.serial, 'got_at', c.got_at,
                                          'trades', c.trades)
                       order by s.tier desc, c.got_at desc)
      from private.creatures c join private.species s on s.kind = c.kind
      where c.owner = o.id), '[]'::jsonb));
end $$;

-- ───────────────────────────── friends ─────────────────────────────

create or replace function private.befriend(x uuid, y uuid) returns void
language plpgsql security definer set search_path = '' as $$
begin
  update private.friends set accepted_at = now()
  where a = least(x, y) and b = greatest(x, y) and accepted_at is null;
  -- A box for each of you, for your first five friends.
  update private.profiles set boxes = boxes + 1, friend_boxes = friend_boxes + 1
  where id in (x, y) and friend_boxes < 5;
end $$;

create or replace function private.friend_ask(h text) returns jsonb
language plpgsql security definer set search_path = '' as $$
declare
  p private.profiles := private.me_row();
  o private.profiles := private.profile_by_handle(h);
  f private.friends;
begin
  perform private.need_handle(p);
  if o.id = p.id or private.blocked(p.id, o.id) then raise exception 'not_found'; end if;
  select * into f from private.friends where a = least(p.id, o.id) and b = greatest(p.id, o.id) for update;
  if found then
    if f.accepted_at is null and f.asked_by = o.id then
      perform private.befriend(p.id, o.id);       -- they asked first: that's a yes
    end if;
  else
    if (select count(*) from private.friends
        where (a = p.id or b = p.id) and asked_by = p.id and accepted_at is null) >= 30
       or (select count(*) from private.friends where a = p.id or b = p.id) >= 200 then
      raise exception 'limit';
    end if;
    insert into private.friends (a, b, asked_by) values (least(p.id, o.id), greatest(p.id, o.id), p.id);
  end if;
  return private.friend_list();
end $$;

create or replace function private.friend_answer(h text, yes boolean) returns jsonb
language plpgsql security definer set search_path = '' as $$
declare
  p private.profiles := private.me_row();
  o private.profiles := private.profile_by_handle(h);
begin
  perform 1 from private.friends
  where a = least(p.id, o.id) and b = greatest(p.id, o.id) and accepted_at is null and asked_by = o.id
  for update;
  if not found then raise exception 'gone'; end if;
  if coalesce(yes, false) and not private.blocked(p.id, o.id) then
    perform private.need_handle(p);
    perform private.befriend(p.id, o.id);
  else
    delete from private.friends where a = least(p.id, o.id) and b = greatest(p.id, o.id);
  end if;
  return private.friend_list();
end $$;

create or replace function private.unfriend(x uuid, y uuid) returns void
language sql security definer set search_path = '' as $$
  delete from private.friends where a = least(x, y) and b = greatest(x, y);
  update private.trades set status = 'cancelled', decided_at = now()
  where status = 'open' and ((from_user = x and to_user = y) or (from_user = y and to_user = x));
$$;

create or replace function private.friend_remove(h text) returns jsonb
language plpgsql security definer set search_path = '' as $$
declare
  p private.profiles := private.me_row();
  o private.profiles := private.profile_by_handle(h);
begin
  perform private.unfriend(p.id, o.id);
  return private.friend_list();
end $$;

create or replace function private.friend_list() returns jsonb
language plpgsql security definer set search_path = '' as $$
declare p private.profiles := private.me_row();
begin
  return coalesce((
    select jsonb_agg(jsonb_build_object(
             'handle', o.handle,
             'state', case when f.accepted_at is not null then 'friend'
                           when f.asked_by = p.id then 'asked' else 'asks_you' end,
             'since', coalesce(f.accepted_at, f.created_at),
             'owned', (select count(*) from private.creatures c where c.owner = o.id))
           order by (f.accepted_at is null and f.asked_by <> p.id) desc, o.handle)
    from private.friends f
    join private.profiles o on o.id = case when f.a = p.id then f.b else f.a end
    where f.a = p.id or f.b = p.id), '[]'::jsonb);
end $$;

-- ───────────────────────────── block & report ─────────────────────────────

create or replace function private.block(h text) returns jsonb
language plpgsql security definer set search_path = '' as $$
declare
  p private.profiles := private.me_row();
  o private.profiles := private.profile_by_handle(h);
begin
  if o.id = p.id then raise exception 'not_found'; end if;
  insert into private.blocks (who, whom) values (p.id, o.id) on conflict do nothing;
  perform private.unfriend(p.id, o.id);
  return private.blocked_list();
end $$;

create or replace function private.unblock(h text) returns jsonb
language plpgsql security definer set search_path = '' as $$
declare p private.profiles := private.me_row();
begin
  delete from private.blocks b using private.profiles o
  where b.who = p.id and b.whom = o.id and o.handle = lower(trim(coalesce(h, '')));
  return private.blocked_list();
end $$;

create or replace function private.blocked_list() returns jsonb
language sql stable security definer set search_path = '' as $$
  select coalesce(jsonb_agg(o.handle order by o.handle), '[]'::jsonb)
  from private.blocks b join private.profiles o on o.id = b.whom
  where b.who = private.uid()
$$;

create or replace function private.report(h text, reason text) returns void
language plpgsql security definer set search_path = '' as $$
declare
  p private.profiles := private.me_row();
  o private.profiles := private.profile_by_handle(h);
begin
  if (select count(*) from private.reports where who = p.id and created_at > now() - interval '1 day') >= 10 then
    raise exception 'limit';
  end if;
  insert into private.reports (who, whom, handle, reason)
  values (p.id, o.id, o.handle, left(coalesce(nullif(trim(reason), ''), 'name'), 300));
end $$;

-- ───────────────────────────── trades ─────────────────────────────
-- Friends only, same tier for same tier.
-- Epic and secret: you must have been friends for a day, and each of you may make one such trade a day.
-- Five trades a day in all. A creature that just changed hands rests for 7 days.
-- A secret changes hands once. Offers wait three days.

create or replace function private.tradable(c private.creatures, t smallint) returns void
language plpgsql stable set search_path = '' as $$
begin
  if t = 3 and c.trades >= 1 then raise exception 'once'; end if;
  if c.trades > 0 and c.got_at > now() - interval '7 days' then raise exception 'resting'; end if;
end $$;

create or replace function private.trades_today(u uuid, min_tier smallint) returns integer
language sql stable security definer set search_path = '' as $$
  select count(*)::integer from private.trades r
  join private.creatures c on c.id = r.give
  join private.species s on s.kind = c.kind
  where r.status = 'done' and r.decided_at > now() - interval '1 day'
    and (r.from_user = u or r.to_user = u) and s.tier >= min_tier
$$;

create or replace function private.trade_json(r private.trades, me uuid) returns jsonb
language sql stable security definer set search_path = '' as $$
  select jsonb_build_object(
    'id', r.id, 'status', r.status, 'created_at', r.created_at, 'decided_at', r.decided_at,
    'expires_at', r.created_at + interval '3 days',
    'mine', r.from_user = me,
    'with', private.handle_of(case when r.from_user = me then r.to_user else r.from_user end),
    'give', (select private.creature_json(c, s.tier) from private.creatures c
             join private.species s on s.kind = c.kind where c.id = r.give),
    'want', (select private.creature_json(c, s.tier) from private.creatures c
             join private.species s on s.kind = c.kind where c.id = r.want))
$$;

create or replace function private.trade_offer(give_id bigint, want_id bigint) returns jsonb
language plpgsql security definer set search_path = '' as $$
declare
  p private.profiles := private.me_row();
  g private.creatures;
  w private.creatures;
  tg smallint;
  tw smallint;
  since timestamptz;
  r private.trades;
begin
  perform private.need_handle(p);
  perform private.expire();
  select * into g from private.creatures where id = give_id and owner = p.id;
  if not found then raise exception 'not_yours'; end if;
  select * into w from private.creatures where id = want_id;
  if not found or w.owner = p.id then raise exception 'gone'; end if;
  if private.blocked(p.id, w.owner) then raise exception 'gone'; end if;
  since := private.friend_since(p.id, w.owner);
  if since is null then raise exception 'not_friends'; end if;
  select tier into tg from private.species where kind = g.kind;
  select tier into tw from private.species where kind = w.kind;
  if tg <> tw then raise exception 'tier'; end if;
  if tg >= 2 and since > now() - interval '1 day' then raise exception 'too_new'; end if;
  perform private.tradable(g, tg);
  perform private.tradable(w, tw);
  if (select count(*) from private.trades where from_user = p.id and status = 'open') >= 5 then
    raise exception 'limit';
  end if;
  begin
    insert into private.trades (from_user, to_user, give, want)
    values (p.id, w.owner, g.id, w.id) returning * into r;
  exception when unique_violation then
    raise exception 'offered';
  end;
  return private.trade_json(r, p.id);
end $$;

create or replace function private.trade_answer(tid bigint, yes boolean) returns jsonb
language plpgsql security definer set search_path = '' as $$
declare
  p private.profiles := private.me_row();
  r private.trades;
  g private.creatures;
  w private.creatures;
  t smallint;
begin
  perform private.expire();
  select * into r from private.trades where id = tid and to_user = p.id for update;
  if not found or r.status <> 'open' then raise exception 'gone'; end if;

  if not coalesce(yes, false) then
    update private.trades set status = 'declined', decided_at = now() where id = r.id returning * into r;
    return private.trade_json(r, p.id);
  end if;

  -- Lock both creatures in a fixed order so two trades can never cross.
  perform 1 from private.creatures where id in (r.give, r.want) order by id for update;
  select * into g from private.creatures where id = r.give;
  select * into w from private.creatures where id = r.want;
  if g.owner <> r.from_user or w.owner <> p.id or private.blocked(r.from_user, p.id)
     or private.friend_since(r.from_user, p.id) is null then
    update private.trades set status = 'gone', decided_at = now() where id = r.id;
    raise exception 'gone';
  end if;
  select tier into t from private.species where kind = g.kind;
  perform private.tradable(g, t);
  perform private.tradable(w, t);
  if private.trades_today(p.id, 0::smallint) >= 5 or private.trades_today(r.from_user, 0::smallint) >= 5
     or (t >= 2 and (private.trades_today(p.id, 2::smallint) >= 1 or private.trades_today(r.from_user, 2::smallint) >= 1))
  then raise exception 'limit'; end if;

  update private.creatures set owner = p.id, got_at = now(), trades = trades + 1 where id = g.id;
  update private.creatures set owner = r.from_user, got_at = now(), trades = trades + 1 where id = w.id;
  update private.trades set status = 'done', decided_at = now() where id = r.id returning * into r;
  -- Any other open offer for these two creatures can't happen any more.
  update private.trades set status = 'gone', decided_at = now()
  where status = 'open' and id <> r.id and (give in (g.id, w.id) or want in (g.id, w.id));
  return private.trade_json(r, p.id);
end $$;

create or replace function private.trade_cancel(tid bigint) returns jsonb
language plpgsql security definer set search_path = '' as $$
declare
  p private.profiles := private.me_row();
  r private.trades;
begin
  update private.trades set status = 'cancelled', decided_at = now()
  where id = tid and from_user = p.id and status = 'open' returning * into r;
  if not found then raise exception 'gone'; end if;
  return private.trade_json(r, p.id);
end $$;

create or replace function private.my_trades() returns jsonb
language plpgsql security definer set search_path = '' as $$
declare p private.profiles := private.me_row();
begin
  perform private.expire();
  return coalesce((
    select jsonb_agg(private.trade_json(r, p.id) order by (r.status = 'open') desc, r.id desc)
    from (select * from private.trades
          where (from_user = p.id or to_user = p.id)
            and (status = 'open' or decided_at > now() - interval '14 days')
          order by id desc limit 60) r), '[]'::jsonb);
end $$;

-- ───────────────────────────── leaving ─────────────────────────────

-- Deletes the account and everything in it. Creatures others found stay with their owners.
create or replace function private.delete_me() returns void
language plpgsql security definer set search_path = '' as $$
declare u uuid := private.uid();
begin
  delete from private.profiles where id = u;
  delete from auth.users where id = u;
end $$;

-- ───────────────────────────── the app's door ─────────────────────────────
-- Thin functions in public, run with the caller's rights. Only signed-in players may call them,
-- except collection_of, which the website uses to show a shared collection.

create or replace function public.me() returns jsonb
language sql security invoker set search_path = '' as $$ select private.me() $$;
create or replace function public.claim_handle(handle text) returns jsonb
language sql security invoker set search_path = '' as $$ select private.claim_handle(handle) $$;
create or replace function public.set_public(share boolean) returns jsonb
language sql security invoker set search_path = '' as $$ select private.set_public(share) $$;
create or replace function public.open_box() returns jsonb
language sql security invoker set search_path = '' as $$ select private.open_box() $$;
create or replace function public.my_creatures() returns jsonb
language sql security invoker set search_path = '' as $$ select private.my_creatures() $$;
create or replace function public.grow(id bigint) returns jsonb
language sql security invoker set search_path = '' as $$ select private.grow(id) $$;
create or replace function public.collection_of(handle text) returns jsonb
language sql stable security invoker set search_path = '' as $$ select private.collection_of(handle) $$;
create or replace function public.friend_ask(handle text) returns jsonb
language sql security invoker set search_path = '' as $$ select private.friend_ask(handle) $$;
create or replace function public.friend_answer(handle text, yes boolean) returns jsonb
language sql security invoker set search_path = '' as $$ select private.friend_answer(handle, yes) $$;
create or replace function public.friend_remove(handle text) returns jsonb
language sql security invoker set search_path = '' as $$ select private.friend_remove(handle) $$;
create or replace function public.friends() returns jsonb
language sql security invoker set search_path = '' as $$ select private.friend_list() $$;
create or replace function public.block(handle text) returns jsonb
language sql security invoker set search_path = '' as $$ select private.block(handle) $$;
create or replace function public.unblock(handle text) returns jsonb
language sql security invoker set search_path = '' as $$ select private.unblock(handle) $$;
create or replace function public.blocked() returns jsonb
language sql security invoker set search_path = '' as $$ select private.blocked_list() $$;
create or replace function public.report(handle text, reason text) returns void
language sql security invoker set search_path = '' as $$ select private.report(handle, reason) $$;
create or replace function public.trade_offer(give bigint, want bigint) returns jsonb
language sql security invoker set search_path = '' as $$ select private.trade_offer(give, want) $$;
create or replace function public.trade_answer(id bigint, yes boolean) returns jsonb
language sql security invoker set search_path = '' as $$ select private.trade_answer(id, yes) $$;
create or replace function public.trade_cancel(id bigint) returns jsonb
language sql security invoker set search_path = '' as $$ select private.trade_cancel(id) $$;
create or replace function public.my_trades() returns jsonb
language sql security invoker set search_path = '' as $$ select private.my_trades() $$;
create or replace function public.delete_me() returns void
language sql security invoker set search_path = '' as $$ select private.delete_me() $$;

-- Nobody runs anything by default; then open exactly the doors above.
revoke all on all functions in schema private from public, anon, authenticated;
revoke all on function
  public.me(), public.claim_handle(text), public.set_public(boolean), public.open_box(),
  public.my_creatures(), public.grow(bigint), public.collection_of(text),
  public.friend_ask(text), public.friend_answer(text, boolean), public.friend_remove(text), public.friends(),
  public.block(text), public.unblock(text), public.blocked(), public.report(text, text),
  public.trade_offer(bigint, bigint), public.trade_answer(bigint, boolean), public.trade_cancel(bigint),
  public.my_trades(), public.delete_me()
from public, anon, authenticated;

grant execute on function
  public.me(), public.claim_handle(text), public.set_public(boolean), public.open_box(),
  public.my_creatures(), public.grow(bigint), public.collection_of(text),
  public.friend_ask(text), public.friend_answer(text, boolean), public.friend_remove(text), public.friends(),
  public.block(text), public.unblock(text), public.blocked(), public.report(text, text),
  public.trade_offer(bigint, bigint), public.trade_answer(bigint, boolean), public.trade_cancel(bigint),
  public.my_trades(), public.delete_me(),
  private.me(), private.claim_handle(text), private.set_public(boolean), private.open_box(),
  private.my_creatures(), private.grow(bigint), private.collection_of(text),
  private.friend_ask(text), private.friend_answer(text, boolean), private.friend_remove(text), private.friend_list(),
  private.block(text), private.unblock(text), private.blocked_list(), private.report(text, text),
  private.trade_offer(bigint, bigint), private.trade_answer(bigint, boolean), private.trade_cancel(bigint),
  private.my_trades(), private.delete_me()
to authenticated;

grant execute on function public.collection_of(text), private.collection_of(text) to anon;
