-- Floofs: giving the pass to someone else. Run in the Supabase SQL Editor after extras.sql (it needs the pass
-- tables and the payment hook's pass_set). Running it again is harmless.
--
-- How it goes:
--   1. The giver signs in on the website and starts a gift (gift_start: who it's for and a short note, both optional).
--   2. They pay at the same checkout as the pass ($4.99, once), with the gift's id as the payment's reference. The
--      payment hook's pass_set (extras.sql) sees a gift there: the gift is paid, and the giver gets nothing new.
--   3. The giver sends the link, /gift?c=CODE, any way they like. Their gifts and links: my_gifts.
--   4. The friend opens it (gift_peek shows it to anyone holding the link), signs in, and gift_open gives them the
--      pass, on every device they sign in to. Someone who already has it is told to pass the link on: the gift stays.
--   5. A refund ends the gift, and the pass it gave if it was opened.
-- A gift's link is its code: 12 letters and digits (no I, O, 0 or 1), about 60 bits, so it can't be guessed.

create table if not exists private.gifts (
  id          uuid primary key default gen_random_uuid(),
  code        text not null unique check (code ~ '^[A-HJ-NP-Z2-9]{12}$'),
  giver       uuid not null references auth.users (id) on delete cascade,
  for_name    text check (char_length(for_name) <= 40),
  note        text check (char_length(note) <= 160),
  created_at  timestamptz not null default now(),
  paid_at     timestamptz,
  ref         text,                                                  -- the payment (the Polar order)
  opened_by   uuid references auth.users (id) on delete set null,
  opened_at   timestamptz,
  refunded_at timestamptz
);
create index if not exists gifts_giver on private.gifts (giver, created_at desc);
create index if not exists gifts_ref on private.gifts (ref);
alter table private.gifts enable row level security;
revoke all on private.gifts from public, anon, authenticated;

-- A new code: 12 of the 32 easy-to-read letters and digits.
create or replace function private.gift_code() returns text
language plpgsql volatile set search_path = '' as $$
declare
  a constant text := 'ABCDEFGHJKLMNPQRSTUVWXYZ23456789';
  b bytea := extensions.gen_random_bytes(12);
  s text := '';
begin
  for i in 0..11 loop s := s || substr(a, (get_byte(b, i) % 32) + 1, 1); end loop;
  return s;
end $$;

-- A code as people type or paste it: any case, with dashes or spaces, or the whole link.
create or replace function private.gift_norm(c text) returns text
language sql immutable set search_path = '' as $$
  select upper(regexp_replace(regexp_replace(coalesce(c, ''), '^.*[?&]c=', ''), '[^A-Za-z0-9]', '', 'g'))
$$;

-- Words a person wrote, kept plain: one line, no control characters, at most n characters.
create or replace function private.gift_words(t text, n integer) returns text
language sql immutable set search_path = '' as $$
  select nullif(left(btrim(regexp_replace(regexp_replace(coalesce(t, ''), '[[:cntrl:]]', ' ', 'g'), '\s+', ' ', 'g')), n), '')
$$;

-- The giver starts a gift, just before paying. Answers its id (the payment's reference) and code.
create or replace function private.gift_start(for_name text, note text) returns jsonb
language plpgsql security definer set search_path = '' as $$
declare
  u uuid := private.uid();
  g private.gifts;
begin
  -- gifts never paid for go after a few days
  delete from private.gifts x where x.giver = u and x.paid_at is null and x.created_at < now() - interval '3 days';
  if (select count(*) from private.gifts x where x.giver = u and x.paid_at is null) >= 20 then
    raise exception 'slow_down';
  end if;
  for i in 1..5 loop
    begin
      insert into private.gifts (code, giver, for_name, note)
      values (private.gift_code(), u, private.gift_words(for_name, 40), private.gift_words(note, 160))
      returning * into g;
      exit;
    exception when unique_violation then
      if i = 5 then raise; end if;
    end;
  end loop;
  return jsonb_build_object('id', g.id, 'code', g.code);
end $$;

-- What a gift is now: unpaid, ready (paid, waiting to be opened), opened, refunded.
create or replace function private.gift_state(g private.gifts) returns text
language sql immutable set search_path = '' as $$
  select case when g.refunded_at is not null then 'refunded' when g.opened_at is not null then 'opened'
              when g.paid_at is not null then 'ready' else 'unpaid' end
$$;

-- The giver's gifts, newest first: paid ones, and ones started in the last day (a payment can take a moment).
create or replace function private.my_gifts() returns jsonb
language plpgsql stable security definer set search_path = '' as $$
declare u uuid := private.uid();
begin
  return coalesce((
    select jsonb_agg(jsonb_build_object(
      'id', x.id, 'code', x.code, 'for', x.for_name, 'note', x.note, 'at', x.created_at,
      'state', private.gift_state(x), 'opened', x.opened_at) order by x.created_at desc)
    from (select * from private.gifts g
          where g.giver = u and (g.paid_at is not null or g.created_at > now() - interval '1 day')
          order by g.created_at desc limit 50) x), '[]'::jsonb);
end $$;

-- A gift as its link shows it, to anyone holding the link (signed in or not): who it's for, the note, and who it's
-- from (their Floofs name, if they have one). Signed in, it also says whether it's theirs to give or already theirs,
-- and whether they have the pass already.
create or replace function private.gift_peek(c text) returns jsonb
language plpgsql stable security definer set search_path = '' as $$
declare
  u uuid := auth.uid();
  g private.gifts;
  st text;
begin
  select * into g from private.gifts x where x.code = private.gift_norm(c);
  if g.id is null then return jsonb_build_object('state', 'none'); end if;
  st := private.gift_state(g);
  if st = 'unpaid' then return jsonb_build_object('state', 'unpaid'); end if;
  return jsonb_build_object(
    'state', st,
    'for', g.for_name,
    'note', case when st = 'refunded' then null else g.note end,
    'from', (select p.handle from private.profiles p where p.id = g.giver),
    'mine', u is not null and g.giver = u,
    'yours', u is not null and g.opened_by = u,
    'have', u is not null and (exists (select 1 from private.passes x where x.id = u and x.ended_at is null) or private.is_admin()));
end $$;

-- The friend opens the gift: the pass is theirs. Answers how:
--   opened (it's theirs now), yours (they opened it before), taken (someone else did), mine (it's the gift they're
--   giving), have (they have everything already: the gift stays, to pass on), refunded, none (no such gift, or unpaid).
create or replace function private.gift_open(c text) returns jsonb
language plpgsql security definer set search_path = '' as $$
declare
  u uuid := private.uid();
  g private.gifts;
begin
  select * into g from private.gifts x where x.code = private.gift_norm(c) for update;
  if g.id is null or g.paid_at is null then return jsonb_build_object('how', 'none'); end if;
  if g.refunded_at is not null then return jsonb_build_object('how', 'refunded'); end if;
  if g.opened_by is not null then return jsonb_build_object('how', case when g.opened_by = u then 'yours' else 'taken' end); end if;
  if g.opened_at is not null then return jsonb_build_object('how', 'taken'); end if;   -- opened by an account since deleted
  if g.giver = u then return jsonb_build_object('how', 'mine'); end if;
  if exists (select 1 from private.passes x where x.id = u and x.ended_at is null) or private.is_admin() then
    return jsonb_build_object('how', 'have');
  end if;
  insert into private.passes as x (id, source, ref) values (u, 'gifted', g.ref)
  on conflict (id) do update set ended_at = null, source = 'gifted', ref = excluded.ref, since = now();
  update private.gifts x set opened_by = u, opened_at = now() where x.id = g.id;
  return jsonb_build_object('how', 'opened');
end $$;

-- The payment hook's part (called by pass_set, after it has checked the website's key): a payment or refund whose
-- reference is a gift. Answers null when it isn't one, so pass_set carries on as for a pass of one's own.
create or replace function private.gift_paid(who uuid, bought text, give boolean) returns jsonb
language plpgsql security definer set search_path = '' as $$
declare g private.gifts;
begin
  select * into g from private.gifts x
  where (who is not null and x.id = who) or (not give and bought is not null and x.ref = left(bought, 80))
  limit 1 for update;
  if g.id is null then return null; end if;
  if give then
    if g.refunded_at is null then
      update private.gifts x set paid_at = coalesce(x.paid_at, now()), ref = coalesce(x.ref, left(bought, 80)) where x.id = g.id;
    end if;
    return jsonb_build_object('ok', true, 'how', 'gift');
  end if;
  update private.gifts x set refunded_at = coalesce(x.refunded_at, now()) where x.id = g.id;
  if g.ref is not null then
    update private.passes x set ended_at = now() where x.ref = g.ref and x.source = 'gifted' and x.ended_at is null;
  end if;
  return jsonb_build_object('ok', true, 'how', 'ended');
end $$;

-- The payment hook's function from extras.sql, the same word for word (run.sh checks), so that running this file is
-- all it takes: running extras.sql again on its own would undo notes_pics.sql's notes list.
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

-- ───────────────────────────── the admin's Gifts ─────────────────────────────
-- Who someone is, for the admin's lists: name, email, Floofs name. Null for nobody.
create or replace function private.gift_person(u uuid) returns jsonb
language sql stable security definer set search_path = '' as $$
  select case when u is null then null else (
    select jsonb_build_object('id', x.id, 'email', x.email, 'handle', pr.handle,
      'name', coalesce(nullif(x.raw_user_meta_data ->> 'full_name', ''), pr.handle, split_part(coalesce(x.email, ''), '@', 1)))
    from auth.users x left join private.profiles pr on pr.id = x.id where x.id = u) end
$$;

-- Every gift, newest first: who gave it, who it's for and the note, who opened it and when, its payment.
-- state: all (every paid one), ready (not opened yet), opened, refunded, unpaid (started, never paid).
-- q finds a giver or an opener (name, email, Floofs name), who it's for, or a code (as typed, with or without dashes).
create or replace function private.gifts_list(q text, state text, lim integer, skip integer) returns jsonb
language plpgsql stable security definer set search_path = '' as $$
declare
  w text := nullif(lower(btrim(coalesce(q, ''))), '');
  c text := nullif(private.gift_norm(q), '');
  s text := coalesce(nullif(state, ''), 'all');
begin
  perform private.need_admin();
  return coalesce((
    select jsonb_agg(jsonb_build_object(
      'id', x.id, 'code', x.code, 'for', x.for_name, 'note', x.note, 'state', x.st,
      'started', x.created_at, 'paid', x.paid_at, 'opened', x.opened_at, 'refunded', x.refunded_at, 'ref', x.ref,
      'from', private.gift_person(x.giver), 'to', private.gift_person(x.opened_by)) order by x.at desc)
    from (
      select g.*, private.gift_state(g) as st, coalesce(g.paid_at, g.created_at) as at
      from private.gifts g
      left join auth.users a on a.id = g.giver left join private.profiles ap on ap.id = g.giver
      left join auth.users b on b.id = g.opened_by left join private.profiles bp on bp.id = g.opened_by
      where (case s when 'all' then g.paid_at is not null else private.gift_state(g) = s end)
        and (w is null or g.code = c or position(w in lower(concat_ws(' ',
              a.email, a.raw_user_meta_data ->> 'full_name', ap.handle, g.for_name,
              b.email, b.raw_user_meta_data ->> 'full_name', bp.handle))) > 0)
      order by coalesce(g.paid_at, g.created_at) desc
      limit least(greatest(coalesce(lim, 50), 1), 200) offset greatest(coalesce(skip, 0), 0)
    ) x), '[]'::jsonb);
end $$;

-- The numbers at the top: given (paid, kept), opened, not opened yet, refunded, started and never paid, given this
-- week, and how many people gave.
create or replace function private.gifts_counts() returns jsonb
language plpgsql stable security definer set search_path = '' as $$
begin
  perform private.need_admin();
  return (select jsonb_build_object(
    'given',    count(*) filter (where g.paid_at is not null and g.refunded_at is null),
    'opened',   count(*) filter (where g.opened_at is not null and g.refunded_at is null),
    'waiting',  count(*) filter (where g.paid_at is not null and g.opened_at is null and g.refunded_at is null),
    'refunded', count(*) filter (where g.refunded_at is not null),
    'unpaid',   count(*) filter (where g.paid_at is null),
    'week',     count(*) filter (where g.paid_at > now() - interval '7 days' and g.refunded_at is null),
    'givers',   count(distinct g.giver) filter (where g.paid_at is not null and g.refunded_at is null))
  from private.gifts g);
end $$;

-- ───────────────────────────── the apps' and the website's door ─────────────────────────────
create or replace function public.gift_start(for_name text default null, note text default null) returns jsonb
language sql security invoker set search_path = '' as $$ select private.gift_start(for_name, note) $$;
create or replace function public.my_gifts() returns jsonb
language sql stable security invoker set search_path = '' as $$ select private.my_gifts() $$;
create or replace function public.gift_peek(code text) returns jsonb
language sql stable security invoker set search_path = '' as $$ select private.gift_peek(code) $$;
create or replace function public.gift_open(code text) returns jsonb
language sql security invoker set search_path = '' as $$ select private.gift_open(code) $$;
create or replace function public.gifts_list(q text default null, state text default 'all', lim integer default 50, skip integer default 0) returns jsonb
language sql stable security invoker set search_path = '' as $$ select private.gifts_list(q, state, lim, skip) $$;
create or replace function public.gifts_counts() returns jsonb
language sql stable security invoker set search_path = '' as $$ select private.gifts_counts() $$;

revoke all on function
  private.gift_code(), private.gift_norm(text), private.gift_words(text, integer), private.gift_start(text, text),
  private.gift_state(private.gifts), private.my_gifts(), private.gift_peek(text), private.gift_open(text),
  private.gift_paid(uuid, text, boolean), private.gift_person(uuid), private.gifts_list(text, text, integer, integer),
  private.gifts_counts(),
  public.gift_start(text, text), public.my_gifts(), public.gift_peek(text), public.gift_open(text),
  public.gifts_list(text, text, integer, integer), public.gifts_counts()
from public, anon, authenticated;

grant execute on function
  public.gift_start(text, text), public.my_gifts(), public.gift_open(text),
  private.gift_start(text, text), private.my_gifts(), private.gift_open(text),
  -- the admin's (each checks the caller is one)
  public.gifts_list(text, text, integer, integer), public.gifts_counts(),
  private.gifts_list(text, text, integer, integer), private.gifts_counts()
to authenticated;

-- A gift's link shows the gift to whoever holds it, before they sign in.
grant execute on function public.gift_peek(text), private.gift_peek(text) to anon, authenticated;
