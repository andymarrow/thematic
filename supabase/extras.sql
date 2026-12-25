-- Floofs: wishes and feedback, the inbox for whoever runs the app, and the pass (paid once, everything open).
--
-- Run collect.sql first. Then paste this whole file into Supabase > SQL Editor and press Run.
-- It is safe to run again after an update: nothing is deleted.
--
-- Two things are done once, by hand, in the SQL Editor (see SETUP.md):
--   insert into private.admins select id from auth.users where email = 'you@example.com' on conflict do nothing;
--   select private.set_hook_key('a long random text, the same one the website keeps');

-- ───────────────────────────── tables ─────────────────────────────

-- Who may read the inbox.
create table if not exists private.admins (
  id uuid primary key references auth.users (id) on delete cascade
);

-- What people send from Settings: a character they wish for, or anything else they want to say.
create table if not exists private.notes (
  id         bigint generated always as identity primary key,
  who        uuid references auth.users (id) on delete set null,   -- null when they aren't signed in
  device     text,                                                 -- a random id the phone made up, only to stop floods
  kind       text not null check (kind in ('wish', 'feedback')),
  body       text not null check (char_length(body) between 3 and 600),
  app        text,                                                 -- the app's version
  created_at timestamptz not null default now(),
  done_at    timestamptz
);
create index if not exists notes_new on private.notes (created_at desc);
create index if not exists notes_device on private.notes (device, created_at);

-- Who has the pass. A refund sets ended_at.
create table if not exists private.passes (
  id       uuid primary key references auth.users (id) on delete cascade,
  since    timestamptz not null default now(),
  source   text not null default 'polar',
  ref      text,
  ended_at timestamptz
);

-- Paid with an email nobody has signed in with yet: the pass waits here until they do.
create table if not exists private.passes_waiting (
  email text primary key,
  since timestamptz not null default now(),
  ref   text
);

-- The website's key, kept only as a fingerprint.
create table if not exists private.keys (
  name text primary key,
  hash text not null
);

alter table private.admins         enable row level security;
alter table private.notes          enable row level security;
alter table private.passes         enable row level security;
alter table private.passes_waiting enable row level security;
alter table private.keys           enable row level security;
revoke all on private.admins, private.notes, private.passes, private.passes_waiting, private.keys from public, anon, authenticated;

-- ───────────────────────────── wishes and feedback ─────────────────────────────

create or replace function private.is_admin() returns boolean
language sql stable security definer set search_path = '' as $$
  select exists (select 1 from private.admins where id = auth.uid())
$$;

create or replace function private.need_admin() returns void
language plpgsql stable security definer set search_path = '' as $$
begin
  if not private.is_admin() then raise exception 'not_allowed'; end if;
end $$;

-- Anyone may write, signed in or not. Five a day each, and a ceiling on strangers so nobody can fill the inbox.
create or replace function private.note_send(what text, said text, phone text, ver text) returns void
language plpgsql security definer set search_path = '' as $$
declare
  u uuid := auth.uid();
  t text := trim(coalesce(said, ''));
  d text := left(nullif(trim(coalesce(phone, '')), ''), 64);
  k text := case when what = 'wish' then 'wish' else 'feedback' end;
begin
  if char_length(t) < 3 then raise exception 'too_short'; end if;
  if u is null and d is null then raise exception 'limit'; end if;
  if (select count(*) from private.notes n
      where n.created_at > now() - interval '1 day'
        and ((u is not null and n.who = u) or (d is not null and n.device = d))) >= 5 then
    raise exception 'limit';
  end if;
  if u is null and (select count(*) from private.notes n
                    where n.who is null and n.created_at > now() - interval '1 day') >= 400 then
    raise exception 'limit';
  end if;
  insert into private.notes (who, device, kind, body, app)
  values (u, d, k, left(t, 600), left(nullif(trim(coalesce(ver, '')), ''), 24));
end $$;

create or replace function private.notes_list(open_only boolean, before bigint) returns jsonb
language plpgsql stable security definer set search_path = '' as $$
begin
  perform private.need_admin();
  return coalesce((
    select jsonb_agg(x order by (x ->> 'id')::bigint desc) from (
      select jsonb_build_object(
        'id', n.id, 'kind', n.kind, 'body', n.body, 'app', n.app, 'at', n.created_at,
        'done', n.done_at is not null,
        'from', (select p.handle from private.profiles p where p.id = n.who),
        'pass', exists (select 1 from private.passes s where s.id = n.who and s.ended_at is null)) as x
      from private.notes n
      where (not coalesce(open_only, false) or n.done_at is null)
        and (before is null or n.id < before)
      order by n.id desc
      limit 60
    ) q), '[]'::jsonb);
end $$;

create or replace function private.note_done(nid bigint, done boolean) returns void
language plpgsql security definer set search_path = '' as $$
begin
  perform private.need_admin();
  update private.notes set done_at = case when done then now() end where id = nid;
end $$;

create or replace function private.note_delete(nid bigint) returns void
language plpgsql security definer set search_path = '' as $$
begin
  perform private.need_admin();
  delete from private.notes where id = nid;
end $$;

-- A few numbers for the top of the inbox.
create or replace function private.inbox_counts() returns jsonb
language plpgsql stable security definer set search_path = '' as $$
begin
  perform private.need_admin();
  return jsonb_build_object(
    'open',    (select count(*) from private.notes where done_at is null),
    'wishes',  (select count(*) from private.notes where done_at is null and kind = 'wish'),
    'players', (select count(*) from private.profiles),
    'passes',  (select count(*) from private.passes where ended_at is null));
end $$;

-- ───────────────────────────── the pass ─────────────────────────────

create or replace function private.fingerprint(t text) returns text
language sql immutable set search_path = '' as $$
  select encode(extensions.digest(t, 'sha256'), 'hex')
$$;

-- Run once by hand in the SQL Editor. Nobody else can.
create or replace function private.set_hook_key(k text) returns void
language plpgsql security definer set search_path = '' as $$
begin
  if char_length(coalesce(k, '')) < 24 then raise exception 'Make the key at least 24 characters long'; end if;
  insert into private.keys (name, hash) values ('hook', private.fingerprint(k))
  on conflict (name) do update set hash = excluded.hash;
end $$;

-- Does the signed-in player have the pass? A pass that was waiting for their email is picked up here.
create or replace function private.my_pass() returns jsonb
language plpgsql security definer set search_path = '' as $$
declare
  u uuid := private.uid();
  e text;
  w private.passes_waiting;
  p private.passes;
begin
  select lower(email) into e from auth.users where id = u;
  if e is not null then
    delete from private.passes_waiting where email = e returning * into w;
    if w.email is not null then
      -- paid for on the website, or given by an admin (ref 'gift'), before they had an account
      insert into private.passes as x (id, since, source, ref)
      values (u, w.since, case when w.ref = 'gift' then 'gift' else 'polar' end, nullif(w.ref, 'gift'))
      on conflict (id) do update set ended_at = null, ref = coalesce(excluded.ref, x.ref);
    end if;
  end if;
  select * into p from private.passes where id = u;
  -- whoever runs Floofs has everything, always
  return jsonb_build_object(
    'on', (p.id is not null and p.ended_at is null) or private.is_admin(),
    'since', p.since,
    'admin', private.is_admin());
end $$;

-- The website calls this when a payment comes in (give = true) or is refunded (give = false).
-- It must bring the key set with set_hook_key. who: the player's id, or null to go by email.
create or replace function private.pass_set(k text, who uuid, mail text, bought text, give boolean) returns jsonb
language plpgsql security definer set search_path = '' as $$
declare
  h text;
  u uuid := who;
  e text := lower(nullif(trim(coalesce(mail, '')), ''));
  g jsonb;
begin
  select hash into h from private.keys where name = 'hook';
  if h is null or k is null or h <> private.fingerprint(k) then raise exception 'not_allowed'; end if;

  -- bought as a gift for someone else (gifts.sql): the gift is paid, or refunded; the buyer gets nothing new
  if to_regprocedure('private.gift_paid(uuid, text, boolean)') is not null then
    g := private.gift_paid(who, bought, give);
    if g is not null then return g; end if;
  end if;

  if u is not null and not exists (select 1 from auth.users where id = u) then u := null; end if;
  if u is null and e is not null then
    select x.id into u from auth.users x where lower(x.email) = e limit 1;
  end if;

  if give then
    if u is not null then
      insert into private.passes (id, source, ref) values (u, 'polar', left(bought, 80))
      on conflict (id) do update set ended_at = null, source = 'polar', ref = excluded.ref;
      return jsonb_build_object('ok', true, 'how', 'given');
    elsif e is not null then
      insert into private.passes_waiting (email, ref) values (e, left(bought, 80))
      on conflict (email) do update set ref = excluded.ref;
      return jsonb_build_object('ok', true, 'how', 'waiting');
    end if;
    return jsonb_build_object('ok', false, 'how', 'nobody');
  end if;

  -- a refund: by the order it was bought with, else by the player
  update private.passes p set ended_at = now()
  where p.ended_at is null and ((bought is not null and p.ref = left(bought, 80)) or (u is not null and p.id = u));
  delete from private.passes_waiting w
  where (bought is not null and w.ref = left(bought, 80)) or (e is not null and w.email = e);
  return jsonb_build_object('ok', true, 'how', 'ended');
end $$;

-- A gift from the inbox: give (or take back) the pass by Floofs name.
create or replace function private.pass_gift(h text, give boolean) returns void
language plpgsql security definer set search_path = '' as $$
declare u uuid;
begin
  perform private.need_admin();
  select id into u from private.profiles where handle = lower(trim(h));
  if u is null then raise exception 'not_found'; end if;
  if give then
    insert into private.passes (id, source) values (u, 'gift')
    on conflict (id) do update set ended_at = null;
  else
    update private.passes set ended_at = now() where id = u and ended_at is null;
  end if;
end $$;

-- An admin gives (or takes back) the pass from the app. who: a Floofs name (with or without @), an
-- email, or an account id. An email nobody has signed up with yet waits until they do. Only a given
-- pass can be taken back: one that was paid for ends with a refund on the website.
-- Answers how: given, already, waiting, ended, none, paid.
create or replace function private.pass_give(who text, give boolean) returns jsonb
language plpgsql security definer set search_path = '' as $$
declare
  w text := lower(trim(coalesce(who, '')));
  u uuid;
  e text;
  p private.passes;
begin
  perform private.need_admin();
  if w ~ '^[0-9a-f]{8}-[0-9a-f]{4}-[0-9a-f]{4}-[0-9a-f]{4}-[0-9a-f]{12}$' then
    select id into u from auth.users where id = w::uuid;
  elsif w ~ '^[^@\s]+@[^@\s]+\.[^@\s]+$' then
    e := w;
    select id into u from auth.users where lower(email) = e limit 1;
  elsif w <> '' then
    select id into u from private.profiles where handle = ltrim(w, '@');
  end if;
  if u is null and e is null then raise exception 'not_found'; end if;

  if u is null then
    if give then
      if exists (select 1 from private.passes_waiting where email = e) then return jsonb_build_object('how', 'already'); end if;
      insert into private.passes_waiting (email, ref) values (e, 'gift');
      return jsonb_build_object('how', 'waiting');
    end if;
    delete from private.passes_waiting where email = e and ref = 'gift';
    return jsonb_build_object('how', case when found then 'ended' else 'none' end);
  end if;

  select * into p from private.passes where id = u;
  if give then
    if p.id is not null and p.ended_at is null then return jsonb_build_object('how', 'already'); end if;
    insert into private.passes (id, source) values (u, 'gift')
    on conflict (id) do update set ended_at = null, source = 'gift', since = now(), ref = null;
    return jsonb_build_object('how', 'given');
  end if;
  if p.id is null or p.ended_at is not null then return jsonb_build_object('how', 'none'); end if;
  if p.source <> 'gift' then return jsonb_build_object('how', 'paid'); end if;
  update private.passes set ended_at = now() where id = u;
  return jsonb_build_object('how', 'ended');
end $$;

-- ───────────────────────────── the app's door ─────────────────────────────

create or replace function public.note_send(kind text, body text, device text default null, app text default null) returns void
language sql security invoker set search_path = '' as $$ select private.note_send(kind, body, device, app) $$;
create or replace function public.notes_list(open_only boolean default true, before bigint default null) returns jsonb
language sql stable security invoker set search_path = '' as $$ select private.notes_list(open_only, before) $$;
create or replace function public.note_done(id bigint, done boolean default true) returns void
language sql security invoker set search_path = '' as $$ select private.note_done(id, done) $$;
create or replace function public.note_delete(id bigint) returns void
language sql security invoker set search_path = '' as $$ select private.note_delete(id) $$;
create or replace function public.inbox_counts() returns jsonb
language sql stable security invoker set search_path = '' as $$ select private.inbox_counts() $$;
create or replace function public.my_pass() returns jsonb
language sql security invoker set search_path = '' as $$ select private.my_pass() $$;
create or replace function public.pass_set(key text, who uuid, email text, ref text, give boolean) returns jsonb
language sql security invoker set search_path = '' as $$ select private.pass_set(key, who, email, ref, give) $$;
create or replace function public.pass_gift(handle text, give boolean default true) returns void
language sql security invoker set search_path = '' as $$ select private.pass_gift(handle, give) $$;
create or replace function public.pass_give(who text, give boolean default true) returns jsonb
language sql security invoker set search_path = '' as $$ select private.pass_give(who, give) $$;

revoke all on function
  private.is_admin(), private.need_admin(), private.fingerprint(text), private.set_hook_key(text),
  private.note_send(text, text, text, text), private.notes_list(boolean, bigint), private.note_done(bigint, boolean),
  private.note_delete(bigint), private.inbox_counts(), private.my_pass(),
  private.pass_set(text, uuid, text, text, boolean), private.pass_gift(text, boolean), private.pass_give(text, boolean),
  public.note_send(text, text, text, text), public.notes_list(boolean, bigint), public.note_done(bigint, boolean),
  public.note_delete(bigint), public.inbox_counts(), public.my_pass(),
  public.pass_set(text, uuid, text, text, boolean), public.pass_gift(text, boolean), public.pass_give(text, boolean)
from public, anon, authenticated;

grant execute on function
  public.notes_list(boolean, bigint), public.note_done(bigint, boolean), public.note_delete(bigint),
  public.inbox_counts(), public.my_pass(), public.pass_gift(text, boolean), public.pass_give(text, boolean),
  private.notes_list(boolean, bigint), private.note_done(bigint, boolean), private.note_delete(bigint),
  private.inbox_counts(), private.my_pass(), private.pass_gift(text, boolean), private.pass_give(text, boolean)
to authenticated;

-- Writing in, and the website's payment door (guarded by its key), are open to everyone.
grant execute on function
  public.note_send(text, text, text, text), private.note_send(text, text, text, text),
  public.pass_set(text, uuid, text, text, boolean), private.pass_set(text, uuid, text, text, boolean)
to anon, authenticated;
