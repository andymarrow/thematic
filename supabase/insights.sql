-- Floofs: insights for whoever runs the app.
--
-- Run collect.sql, battle.sql and extras.sql first. Then paste this whole file into
-- Supabase > SQL Editor and press Run. It is safe to run again after an update: nothing is deleted.
--
-- What is collected (and said on the privacy page):
--   · the app checks in when it opens, and once a day while the characters are out: a random number
--     made up on the phone, the app version, the phone's make, model and Android version, and which
--     characters, squads and look are on. Signed in, it is kept with the account.
--   · the website counts visits per page and day, where people came from, and which download button
--     was pressed (phone, Mac or Windows). Nothing that tells one visitor from another is kept.
-- Only an admin (private.admins, see extras.sql) can read any of it: in the app (Settings → Insights)
-- and on the website's /admin page.

-- ───────────────────────────── tables ─────────────────────────────

-- Every phone Floofs has run on, as it was last time.
create table if not exists private.phones (
  device     uuid primary key,
  who        uuid references auth.users (id) on delete set null,
  first_seen timestamptz not null default now(),
  last_seen  timestamptz not null default now(),
  ver        text,
  maker      text,
  model      text,
  sdk        smallint,
  squad      jsonb not null default '[]',      -- [{"m": member id, "p": squad id}]
  look       text
);
create index if not exists phones_who on private.phones (who);
create index if not exists phones_first on private.phones (first_seen);

-- One row per phone per day it was used (UTC days).
create table if not exists private.app_days (
  day    date not null,
  device uuid not null references private.phones (device) on delete cascade,
  who    uuid references auth.users (id) on delete set null,
  opens  integer not null default 0,              -- times the app was opened
  live   boolean not null default false,          -- the characters were out on the phone
  squad  jsonb not null default '[]',
  look   text,
  ver    text,
  primary key (day, device)
);
create index if not exists app_days_who on private.app_days (who, day);
create index if not exists app_days_device on private.app_days (device, day);

-- Website visits: counts only.
create table if not exists private.site_days (
  day   date not null,
  page  text not null,            -- "index", "pricing", "download"… or "get" (download pressed), "checkout"
  src   text not null default '', -- the site people came from, if any
  views integer not null default 0,
  fresh integer not null default 0,   -- first visit on that browser
  primary key (day, page, src)
);

alter table private.phones    enable row level security;
alter table private.app_days  enable row level security;
alter table private.site_days enable row level security;
revoke all on private.phones, private.app_days, private.site_days from public, anon, authenticated;

-- ───────────────────────────── writing in ─────────────────────────────

create or replace function private.utc_today() returns date
language sql stable set search_path = '' as $$ select (now() at time zone 'utc')::date $$;

-- A squad as the app sends it, kept to what is useful: at most 12 of {"m", "p"}.
create or replace function private.clean_squad(j jsonb) returns jsonb
language sql immutable set search_path = '' as $$
  select coalesce(jsonb_agg(jsonb_build_object('m', e ->> 'm', 'p', coalesce(e ->> 'p', '')) order by i), '[]'::jsonb)
  from jsonb_array_elements(case when jsonb_typeof(j) = 'array' then j else '[]'::jsonb end) with ordinality as x(e, i)
  where i <= 12
    and jsonb_typeof(e) = 'object'
    and char_length(coalesce(e ->> 'm', '')) between 1 and 48 and (e ->> 'm') !~ '[[:cntrl:][:space:]"\\]'
    and char_length(coalesce(e ->> 'p', '')) <= 48 and coalesce(e ->> 'p', '') !~ '[[:cntrl:][:space:]"\\]'
$$;

create or replace function private.short(t text, n int) returns text
language sql immutable set search_path = '' as $$
  select left(nullif(regexp_replace(trim(coalesce(t, '')), '[[:cntrl:]]', '', 'g'), ''), n)
$$;

-- A press of a download button: 'get-phone', 'get-mac', 'get-win', 'get-linux', or 'get' from before they were told apart.
create or replace function private.is_download(page text) returns boolean
language sql immutable set search_path = '' as $$ select page = 'get' or page like 'get-%' $$;

-- Which Floofs checked in: the Mac, Windows and Linux apps call themselves "Apple" "Mac", "PC" "Windows PC" and
-- "PC" "Linux PC".
create or replace function private.kind_of(maker text, model text) returns text
language sql immutable set search_path = '' as $$
  select case when model = 'Windows PC' then 'windows' when model = 'Linux PC' then 'linux'
    when maker = 'Apple' and model = 'Mac' then 'mac' else 'phone' end
$$;

-- what: 'open' (the app was opened) or 'out' (the daily check-in while the characters are out).
create or replace function private.app_ping(
  phone uuid, what text, ver text, squad jsonb, look text, maker text, model text, sdk int, live boolean
) returns void
language plpgsql security definer set search_path = '' as $$
declare
  u uuid := auth.uid();
  s jsonb := private.clean_squad(squad);
  v text := private.short(ver, 24);
  l text := private.short(look, 24);
  opened int := case when what = 'open' then 1 else 0 end;
begin
  if phone is null then raise exception 'bad_phone'; end if;
  if u is not null and not exists (select 1 from auth.users x where x.id = u) then u := null; end if;
  if not exists (select 1 from private.phones p where p.device = phone) then
    -- a lid on brand-new phones a day, so nobody can flood it
    if (select count(*) from private.phones p where p.first_seen > now() - interval '1 day') >= 5000 then return; end if;
  end if;

  insert into private.phones as p (device, who, ver, maker, model, sdk, squad, look)
  values (phone, u, v, private.short(maker, 40), private.short(model, 60),
          case when sdk between 1 and 99 then sdk end, s, l)
  on conflict (device) do update set
    last_seen = now(),
    who   = coalesce(excluded.who, p.who),
    ver   = coalesce(excluded.ver, p.ver),
    maker = coalesce(excluded.maker, p.maker),
    model = coalesce(excluded.model, p.model),
    sdk   = coalesce(excluded.sdk, p.sdk),
    squad = case when jsonb_array_length(excluded.squad) > 0 then excluded.squad else p.squad end,
    look  = coalesce(excluded.look, p.look);

  insert into private.app_days as a (day, device, who, opens, live, squad, look, ver)
  values (private.utc_today(), phone, u, opened, coalesce(live, false) or what = 'out', s, l, v)
  on conflict (day, device) do update set
    opens = least(a.opens + excluded.opens, 1000),
    live  = a.live or excluded.live,
    who   = coalesce(excluded.who, a.who),
    squad = case when jsonb_array_length(excluded.squad) > 0 then excluded.squad else a.squad end,
    look  = coalesce(excluded.look, a.look),
    ver   = coalesce(excluded.ver, a.ver);
end $$;

create or replace function private.site_hit(what text, came text, first_visit boolean) returns void
language plpgsql security definer set search_path = '' as $$
declare
  pg text := lower(coalesce(what, ''));
  sr text := lower(coalesce(came, ''));
  d date := private.utc_today();
begin
  -- a page, or a blog post as "blog-<its address>"
  if pg !~ '^[a-z0-9-]{1,90}$' then return; end if;
  sr := regexp_replace(sr, '^www\.', '');
  if sr !~ '^[a-z0-9.-]{0,60}$' then sr := 'other'; end if;
  -- a lid on rows a day
  if (select count(*) from private.site_days s where s.day = d) >= 2000
     and not exists (select 1 from private.site_days s where s.day = d and s.page = pg and s.src = sr) then
    return;
  end if;
  insert into private.site_days as s (day, page, src, views, fresh)
  values (d, pg, sr, 1, case when first_visit then 1 else 0 end)
  on conflict (day, page, src) do update set
    views = s.views + 1,
    fresh = s.fresh + excluded.fresh;
end $$;

-- ───────────────────────────── reading (admins only) ─────────────────────────────

-- Everything at a glance for the last `span` days, with the span before it to compare.
create or replace function private.insights_overview(span int) returns jsonb
language plpgsql stable security definer set search_path = '' as $$
declare
  n int := least(greatest(coalesce(span, 30), 1), 365);
  today date := private.utc_today();
  f date := today - (n - 1);          -- first day of this span
  pf date := f - n;                   -- first day of the span before
  t0 timestamptz := f::timestamp at time zone 'utc';
  pt0 timestamptz := pf::timestamp at time zone 'utc';
  res jsonb;
begin
  perform private.need_admin();

  with
  ad as (select * from private.app_days a where a.day >= pf),
  sd as (select * from private.site_days s where s.day >= pf),
  span_days as (select g::date as d from generate_series(f, today, interval '1 day') g),
  days as (
    select jsonb_agg(jsonb_build_object(
      'd', sd0.d,
      'active', (select count(*) from ad where ad.day = sd0.d),
      'opens', (select coalesce(sum(ad.opens), 0) from ad where ad.day = sd0.d),
      'out', (select count(*) from ad where ad.day = sd0.d and ad.live),
      'phones', (select count(*) from private.phones p where (p.first_seen at time zone 'utc')::date = sd0.d),
      'signups', (select count(*) from auth.users u where (u.created_at at time zone 'utc')::date = sd0.d),
      'passes', (select count(*) from private.passes x where (x.since at time zone 'utc')::date = sd0.d),
      'visits', (select coalesce(sum(s.views), 0) from sd s where s.day = sd0.d and s.page <> 'checkout' and not private.is_download(s.page)),
      'visitors', (select coalesce(sum(s.fresh), 0) from sd s where s.day = sd0.d),
      'downloads', (select coalesce(sum(s.views), 0) from sd s where s.day = sd0.d and private.is_download(s.page)),
      'found', (select count(*) from private.creatures c where (c.found_at at time zone 'utc')::date = sd0.d),
      'battles', (select count(*) from private.battles b where (b.created_at at time zone 'utc')::date = sd0.d)
    ) order by sd0.d) as j
    from span_days sd0
  ),
  -- squads, characters and looks people had on, counted once per phone
  used as (
    select distinct ad.device, e ->> 'p' as p, e ->> 'm' as m
    from ad cross join lateral jsonb_array_elements(ad.squad) e
    where ad.day >= f
  ),
  packs as (
    select coalesce(jsonb_agg(jsonb_build_object('id', p, 'phones', c) order by c desc, p), '[]'::jsonb) as j
    from (select p, count(distinct device) c from used where p <> '' group by p order by c desc, p limit 40) z
  ),
  members as (
    select coalesce(jsonb_agg(jsonb_build_object('id', m, 'pack', p, 'phones', c) order by c desc, m), '[]'::jsonb) as j
    from (select m, min(p) p, count(distinct device) c from used group by m order by c desc, m limit 24) z
  ),
  looks as (
    select coalesce(jsonb_agg(jsonb_build_object('id', look, 'phones', c) order by c desc), '[]'::jsonb) as j
    from (select ad.look, count(distinct ad.device) c from ad where ad.day >= f and ad.look is not null group by ad.look) z
  ),
  seen as (select * from private.phones p where p.last_seen >= t0),
  versions as (
    select coalesce(jsonb_agg(jsonb_build_object('id', ver, 'phones', c) order by c desc), '[]'::jsonb) as j
    from (select coalesce(ver, '?') ver, count(*) c from seen group by 1 order by 2 desc limit 8) z
  ),
  makers as (
    select coalesce(jsonb_agg(jsonb_build_object('id', maker, 'phones', c) order by c desc), '[]'::jsonb) as j
    from (select coalesce(initcap(maker), '?') maker, count(*) c from seen group by 1 order by 2 desc limit 10) z
  ),
  androids as (
    select coalesce(jsonb_agg(jsonb_build_object('sdk', sdk, 'phones', c) order by sdk desc), '[]'::jsonb) as j
    from (select sdk, count(*) c from seen where sdk is not null group by sdk) z
  ),
  pages as (
    select coalesce(jsonb_agg(jsonb_build_object('id', page, 'views', v) order by v desc), '[]'::jsonb) as j
    from (select page, sum(views) v from sd where day >= f group by page order by 2 desc limit 12) z
  ),
  sources as (
    select coalesce(jsonb_agg(jsonb_build_object('id', src, 'views', v) order by v desc), '[]'::jsonb) as j
    from (select src, sum(views) v from sd where day >= f and src <> '' group by src order by 2 desc limit 10) z
  ),
  species as (
    select coalesce(jsonb_agg(jsonb_build_object('id', kind, 'tier', tier, 'owned', c, 'gold', g) order by c desc, kind), '[]'::jsonb) as j
    from (select c.kind, s.tier, count(*) c, count(*) filter (where c.gold) g
          from private.creatures c join private.species s on s.kind = c.kind
          group by c.kind, s.tier order by 3 desc, 1 limit 16) z
  ),
  -- of phones old enough, how many came back
  firsts as (select p.device, (p.first_seen at time zone 'utc')::date as d0 from private.phones p),
  ret as (
    select jsonb_build_object(
      'd1', (select round(100.0 * count(*) filter (where exists (
                select 1 from private.app_days a where a.device = x.device and a.day = x.d0 + 1)) / nullif(count(*), 0))
             from firsts x where x.d0 <= today - 1),
      'd7', (select round(100.0 * count(*) filter (where exists (
                select 1 from private.app_days a where a.device = x.device and a.day between x.d0 + 7 and x.d0 + 13)) / nullif(count(*), 0))
             from firsts x where x.d0 <= today - 13),
      'd30', (select round(100.0 * count(*) filter (where exists (
                select 1 from private.app_days a where a.device = x.device and a.day between x.d0 + 30 and x.d0 + 59)) / nullif(count(*), 0))
             from firsts x where x.d0 <= today - 59),
      'd1_of', (select count(*) from firsts x where x.d0 <= today - 1),
      'd7_of', (select count(*) from firsts x where x.d0 <= today - 13),
      'd30_of', (select count(*) from firsts x where x.d0 <= today - 59)
    ) as j
  )
  select jsonb_build_object(
    'span', n, 'from', f, 'to', today,
    'totals', jsonb_build_object(
      'accounts',     (select count(*) from auth.users),
      'collectors',   (select count(*) from private.profiles),
      'phones',       (select count(*) from private.phones),
      'phones_alone', (select count(*) from private.phones p where p.who is null),
      'passes',       (select count(*) from private.passes x where x.ended_at is null),
      'paid',         (select count(*) from private.passes x where x.ended_at is null and x.source in ('polar', 'gifted')),
      'waiting',      (select count(*) from private.passes_waiting),
      'today',        (select count(*) from ad where ad.day = today),
      'week',         (select count(distinct ad.device) from ad where ad.day > today - 7),
      'month',        (select count(distinct a.device) from private.app_days a where a.day > today - 30),
      'creatures',    (select count(*) from private.creatures),
      'friendships',  (select count(*) from private.friends fr where fr.accepted_at is not null),
      'wishes_open',  (select count(*) from private.notes nt where nt.done_at is null)
    ),
    -- this span, and the one before it
    'now', jsonb_build_object(
      'active',    (select count(distinct ad.device) from ad where ad.day >= f),
      'opens',     (select coalesce(sum(ad.opens), 0) from ad where ad.day >= f),
      'phones',    (select count(*) from private.phones p where p.first_seen >= t0),
      'signups',   (select count(*) from auth.users u where u.created_at >= t0),
      'passes',    (select count(*) from private.passes x where x.since >= t0),
      'visits',    (select coalesce(sum(s.views), 0) from sd s where s.day >= f and s.page <> 'checkout' and not private.is_download(s.page)),
      'visitors',  (select coalesce(sum(s.fresh), 0) from sd s where s.day >= f),
      'downloads', (select coalesce(sum(s.views), 0) from sd s where s.day >= f and private.is_download(s.page)),
      'checkouts', (select coalesce(sum(s.views), 0) from sd s where s.day >= f and s.page = 'checkout'),
      'found',     (select count(*) from private.creatures c where c.found_at >= t0),
      'battles',   (select count(*) from private.battles b where b.created_at >= t0),
      'trades',    (select count(*) from private.trades tr where tr.status = 'done' and tr.decided_at >= t0),
      'wishes',    (select count(*) from private.notes nt where nt.created_at >= t0)
    ),
    'before', jsonb_build_object(
      'active',    (select count(distinct ad.device) from ad where ad.day >= pf and ad.day < f),
      'opens',     (select coalesce(sum(ad.opens), 0) from ad where ad.day >= pf and ad.day < f),
      'phones',    (select count(*) from private.phones p where p.first_seen >= pt0 and p.first_seen < t0),
      'signups',   (select count(*) from auth.users u where u.created_at >= pt0 and u.created_at < t0),
      'passes',    (select count(*) from private.passes x where x.since >= pt0 and x.since < t0),
      'visits',    (select coalesce(sum(s.views), 0) from sd s where s.day >= pf and s.day < f and s.page <> 'checkout' and not private.is_download(s.page)),
      'visitors',  (select coalesce(sum(s.fresh), 0) from sd s where s.day >= pf and s.day < f),
      'downloads', (select coalesce(sum(s.views), 0) from sd s where s.day >= pf and s.day < f and private.is_download(s.page)),
      'checkouts', (select coalesce(sum(s.views), 0) from sd s where s.day >= pf and s.day < f and s.page = 'checkout'),
      'found',     (select count(*) from private.creatures c where c.found_at >= pt0 and c.found_at < t0),
      'battles',   (select count(*) from private.battles b where b.created_at >= pt0 and b.created_at < t0),
      'trades',    (select count(*) from private.trades tr where tr.status = 'done' and tr.decided_at >= pt0 and tr.decided_at < t0),
      'wishes',    (select count(*) from private.notes nt where nt.created_at >= pt0 and nt.created_at < t0)
    ),
    'days', (select coalesce(j, '[]'::jsonb) from days),
    'packs', (select j from packs), 'members', (select j from members), 'looks', (select j from looks),
    'versions', (select j from versions), 'makers', (select j from makers), 'androids', (select j from androids),
    'pages', (select j from pages), 'sources', (select j from sources), 'species', (select j from species),
    'retention', (select j from ret)
  ) into res;
  return res;
end $$;

-- Everyone with an account. sort: 'seen' (default), 'new', 'active', 'collection', 'pass'.
create or replace function private.insights_people(q text, sort text, lim int, skip int) returns jsonb
language plpgsql stable security definer set search_path = '' as $$
declare
  today date := private.utc_today();
  pat text := '%' || replace(replace(replace(lower(trim(coalesce(q, ''))), '\', '\\'), '%', '\%'), '_', '\_') || '%';
begin
  perform private.need_admin();
  return coalesce((
    select jsonb_agg(row_j order by ord) from (
      select row_number() over (order by
          case when sort = 'new' then extract(epoch from z.joined) end desc nulls last,
          case when sort = 'active' then z.days30 end desc nulls last,
          case when sort = 'collection' then z.creatures end desc nulls last,
          case when sort = 'pass' then (z.pass_on)::int end desc nulls last,
          z.seen desc nulls last, z.joined desc) as ord,
        jsonb_build_object(
          'id', z.id, 'handle', z.handle, 'name', z.name, 'email', z.email, 'joined', z.joined, 'seen', z.seen,
          'days30', z.days30, 'pass', z.pass_on, 'creatures', z.creatures, 'battles', z.battles, 'pack', z.pack
        ) as row_j
      from (
        select u.id, pr.handle, u.raw_user_meta_data ->> 'full_name' as name, u.email, u.created_at as joined,
          greatest((select max(p.last_seen) from private.phones p where p.who = u.id), u.last_sign_in_at) as seen,
          (select count(distinct a.day) from private.app_days a where a.who = u.id and a.day > today - 30) as days30,
          exists (select 1 from private.passes x where x.id = u.id and x.ended_at is null) as pass_on,
          (select count(*) from private.creatures c where c.owner = u.id) as creatures,
          (select count(*) from private.battles b where b.a = u.id or b.b = u.id) as battles,
          (select e ->> 'p' from private.app_days a cross join lateral jsonb_array_elements(a.squad) e
            where a.who = u.id and coalesce(e ->> 'p', '') <> ''
            group by 1 order by count(*) desc limit 1) as pack
        from auth.users u
        left join private.profiles pr on pr.id = u.id
        where pat = '%%'
           or lower(coalesce(pr.handle, '')) like pat
           or lower(coalesce(u.email, '')) like pat
           or lower(coalesce(u.raw_user_meta_data ->> 'full_name', '')) like pat
      ) z
      order by 1
      limit least(greatest(coalesce(lim, 50), 1), 200) offset greatest(coalesce(skip, 0), 0)
    ) r
  ), '[]'::jsonb);
end $$;

-- One person, in detail.
create or replace function private.insights_person(person uuid) returns jsonb
language plpgsql stable security definer set search_path = '' as $$
declare
  today date := private.utc_today();
  u record;
begin
  perform private.need_admin();
  select x.id, x.email, x.created_at, x.last_sign_in_at, x.raw_user_meta_data as meta into u
  from auth.users x where x.id = person;
  if u.id is null then raise exception 'not_found'; end if;

  return jsonb_build_object(
    'id', u.id, 'email', u.email, 'name', u.meta ->> 'full_name', 'picture', u.meta ->> 'avatar_url',
    'joined', u.created_at, 'signed_in', u.last_sign_in_at,
    'handle', (select pr.handle from private.profiles pr where pr.id = u.id),
    'public', (select pr.is_public from private.profiles pr where pr.id = u.id),
    'boxes', (select pr.boxes from private.profiles pr where pr.id = u.id),
    'admin', exists (select 1 from private.admins ad where ad.id = u.id),
    'pass', (select jsonb_build_object('on', x.ended_at is null, 'since', x.since, 'source', x.source, 'ref', x.ref, 'ended', x.ended_at)
             from private.passes x where x.id = u.id),
    'phones', coalesce((select jsonb_agg(jsonb_build_object(
        'maker', p.maker, 'model', p.model, 'sdk', p.sdk, 'ver', p.ver, 'first', p.first_seen, 'last', p.last_seen,
        'squad', p.squad, 'look', p.look) order by p.last_seen desc)
      from private.phones p where p.who = u.id), '[]'::jsonb),
    'days', coalesce((select jsonb_agg(jsonb_build_object('d', a.day, 'opens', a.opens, 'out', a.live) order by a.day)
      from (select a.day, sum(a.opens) as opens, bool_or(a.live) as live from private.app_days a
            where a.who = u.id and a.day > today - 90 group by a.day) a), '[]'::jsonb),
    'active', jsonb_build_object(
      'days', (select count(distinct a.day) from private.app_days a where a.who = u.id),
      'days30', (select count(distinct a.day) from private.app_days a where a.who = u.id and a.day > today - 30),
      'opens', (select coalesce(sum(a.opens), 0) from private.app_days a where a.who = u.id),
      'first', (select min(a.day) from private.app_days a where a.who = u.id),
      'last', (select max(a.day) from private.app_days a where a.who = u.id)
    ),
    -- what they keep on their phone, by number of days
    'packs', coalesce((select jsonb_agg(jsonb_build_object('id', p, 'days', c) order by c desc, p) from (
        select e ->> 'p' p, count(distinct a.day) c from private.app_days a cross join lateral jsonb_array_elements(a.squad) e
        where a.who = u.id and coalesce(e ->> 'p', '') <> '' group by 1) z), '[]'::jsonb),
    'members', coalesce((select jsonb_agg(jsonb_build_object('id', m, 'pack', p, 'days', c) order by c desc, m) from (
        select e ->> 'm' m, min(e ->> 'p') p, count(distinct a.day) c from private.app_days a cross join lateral jsonb_array_elements(a.squad) e
        where a.who = u.id group by 1 order by 3 desc, 1 limit 16) z), '[]'::jsonb),
    'looks', coalesce((select jsonb_agg(jsonb_build_object('id', look, 'days', c) order by c desc) from (
        select a.look, count(distinct a.day) c from private.app_days a where a.who = u.id and a.look is not null group by 1) z), '[]'::jsonb),
    'collection', jsonb_build_object(
      'total', (select count(*) from private.creatures c where c.owner = u.id),
      'gold', (select count(*) from private.creatures c where c.owner = u.id and c.gold),
      'kinds', (select count(distinct c.kind) from private.creatures c where c.owner = u.id),
      'found', (select count(*) from private.creatures c where c.finder = u.id),
      'firsts', (select count(*) from private.creatures c where c.finder = u.id and c.serial = 1),
      'tiers', coalesce((select jsonb_agg(jsonb_build_object('tier', tier, 'n', n) order by tier) from (
          select s.tier, count(*) n from private.creatures c join private.species s on s.kind = c.kind
          where c.owner = u.id group by s.tier) z), '[]'::jsonb),
      'top', coalesce((select jsonb_agg(jsonb_build_object('id', kind, 'tier', tier, 'n', n, 'gold', g, 'form', fm) order by tier desc, n desc) from (
          select c.kind, s.tier, count(*) n, count(*) filter (where c.gold) g, max(c.form) fm
          from private.creatures c join private.species s on s.kind = c.kind
          where c.owner = u.id group by c.kind, s.tier order by s.tier desc, 3 desc limit 24) z), '[]'::jsonb)
    ),
    'battles', jsonb_build_object(
      'total', (select count(*) from private.battles b where b.a = u.id or b.b = u.id),
      'wins', (select count(*) from private.battles b where (b.a = u.id and b.winner = 0) or (b.b = u.id and b.winner = 1)),
      'wild', (select count(*) from private.battles b where b.a = u.id and b.wild),
      'friendly', (select count(*) from private.battles b where (b.a = u.id or b.b = u.id) and b.friendly),
      'recent', coalesce((select jsonb_agg(r order by (r ->> 'at') desc) from (
          select jsonb_build_object(
            'at', b.created_at, 'wild', b.wild, 'friendly', b.friendly, 'rounds', b.rounds,
            'started', b.a = u.id,
            'won', (b.a = u.id and b.winner = 0) or (b.b = u.id and b.winner = 1),
            'foe', case when b.a = u.id then b.b else b.a end,
            'foe_handle', (select pr.handle from private.profiles pr where pr.id = case when b.a = u.id then b.b else b.a end)
          ) r
          from private.battles b where b.a = u.id or b.b = u.id order by b.created_at desc limit 12) z), '[]'::jsonb),
      'foes', coalesce((select jsonb_agg(jsonb_build_object('id', foe, 'handle', (select pr.handle from private.profiles pr where pr.id = foe),
                                                           'n', n, 'wins', w) order by n desc) from (
          select case when b.a = u.id then b.b else b.a end foe, count(*) n,
                 count(*) filter (where (b.a = u.id and b.winner = 0) or (b.b = u.id and b.winner = 1)) w
          from private.battles b where (b.a = u.id or b.b = u.id) and not b.wild
            and (case when b.a = u.id then b.b else b.a end) is not null
          group by 1 order by 2 desc limit 8) z), '[]'::jsonb)
    ),
    'trades', jsonb_build_object(
      'done', (select count(*) from private.trades tr where (tr.from_user = u.id or tr.to_user = u.id) and tr.status = 'done'),
      'open', (select count(*) from private.trades tr where (tr.from_user = u.id or tr.to_user = u.id) and tr.status = 'open'),
      'said_no', (select count(*) from private.trades tr where tr.to_user = u.id and tr.status = 'declined'),
      'partners', coalesce((select jsonb_agg(jsonb_build_object('id', other, 'handle', (select pr.handle from private.profiles pr where pr.id = other), 'n', n) order by n desc) from (
          select case when tr.from_user = u.id then tr.to_user else tr.from_user end other, count(*) n
          from private.trades tr where (tr.from_user = u.id or tr.to_user = u.id) and tr.status = 'done'
          group by 1 order by 2 desc limit 8) z), '[]'::jsonb)
    ),
    'friends', coalesce((select jsonb_agg(jsonb_build_object('id', other, 'handle', (select pr.handle from private.profiles pr where pr.id = other), 'since', since) order by since desc) from (
        select case when fr.a = u.id then fr.b else fr.a end other, fr.accepted_at since
        from private.friends fr where (fr.a = u.id or fr.b = u.id) and fr.accepted_at is not null) z), '[]'::jsonb),
    'asks', (select count(*) from private.friends fr where (fr.a = u.id or fr.b = u.id) and fr.accepted_at is null),
    'blocked', (select count(*) from private.blocks bl where bl.who = u.id),
    'blocked_by', (select count(*) from private.blocks bl where bl.whom = u.id),
    'reported', (select count(*) from private.reports rp where rp.who = u.id),
    'reported_by', (select count(*) from private.reports rp where rp.whom = u.id),
    'notes', coalesce((select jsonb_agg(jsonb_build_object('at', nt.created_at, 'kind', nt.kind, 'body', nt.body) order by nt.created_at desc)
      from (select * from private.notes nt where nt.who = u.id order by nt.created_at desc limit 20) nt), '[]'::jsonb)
  );
end $$;

-- For the website's /admin page: visits, presses of each download button, and how many Floofs opened for the
-- first time or were used, on phones, Macs and Windows PCs, for the last `span` days and the span before it.
create or replace function private.site_report(span int) returns jsonb
language plpgsql stable security definer set search_path = '' as $$
declare
  n int := least(greatest(coalesce(span, 30), 1), 365);
  today date := private.utc_today();
  f date := today - (n - 1);          -- first day of this span
  pf date := f - n;                   -- first day of the span before
  t0 timestamptz := f::timestamp at time zone 'utc';
  pt0 timestamptz := pf::timestamp at time zone 'utc';
  res jsonb;
begin
  perform private.need_admin();

  with
  sd as (
    select s.day, s.page, s.src, s.views, s.fresh,
      case s.page when 'get-phone' then 'phone' when 'get-mac' then 'mac' when 'get-win' then 'windows' when 'get-linux' then 'linux'
        when 'get' then 'any' end as dl
    from private.site_days s where s.day >= pf
  ),
  dev as (
    select p.device, private.kind_of(p.maker, p.model) as kind, p.first_seen, (p.first_seen at time zone 'utc')::date as d0
    from private.phones p
  ),
  ad as (select a.day, a.device, dev.kind from private.app_days a join dev on dev.device = a.device where a.day >= pf),
  kinds as (select x.k, x.i from unnest(array['phone', 'mac', 'windows', 'linux']) with ordinality as x(k, i)),
  -- passes bought on the website: kept, or waiting for their buyer to sign in
  sold as (
    select x.since from private.passes x where x.source in ('polar', 'gifted') and x.ended_at is null
    union all
    select w.since from private.passes_waiting w where coalesce(w.ref, '') <> 'gift'
  ),
  span_days as (select g::date as d from generate_series(f, today, interval '1 day') g),
  dsite as (
    select sd.day,
      coalesce(sum(sd.views) filter (where sd.page <> 'checkout' and sd.dl is null), 0) as visits,
      coalesce(sum(sd.fresh), 0) as visitors,
      coalesce(sum(sd.views) filter (where sd.dl = 'phone'), 0) as phone,
      coalesce(sum(sd.views) filter (where sd.dl = 'mac'), 0) as mac,
      coalesce(sum(sd.views) filter (where sd.dl = 'windows'), 0) as windows,
      coalesce(sum(sd.views) filter (where sd.dl = 'linux'), 0) as linux,
      coalesce(sum(sd.views) filter (where sd.dl = 'any'), 0) as anyk
    from sd where sd.day >= f group by sd.day
  ),
  dnew as (select dev.d0 as day, count(*) as installs from dev where dev.d0 >= f group by dev.d0),
  dact as (select ad.day, count(distinct ad.device) as active from ad where ad.day >= f group by ad.day),
  days as (
    select coalesce(jsonb_agg(jsonb_build_object(
      'd', x.d, 'visits', coalesce(s.visits, 0), 'visitors', coalesce(s.visitors, 0),
      'phone', coalesce(s.phone, 0), 'mac', coalesce(s.mac, 0), 'windows', coalesce(s.windows, 0), 'linux', coalesce(s.linux, 0), 'any', coalesce(s.anyk, 0),
      'installs', coalesce(nw.installs, 0), 'active', coalesce(a.active, 0)
    ) order by x.d), '[]'::jsonb) as j
    from span_days x left join dsite s on s.day = x.d left join dnew nw on nw.day = x.d left join dact a on a.day = x.d
  ),
  pages as (
    select coalesce(jsonb_agg(jsonb_build_object('id', z.page, 'views', z.v) order by z.v desc, z.page), '[]'::jsonb) as j
    from (select sd.page, sum(sd.views) v from sd where sd.day >= f and sd.dl is null and sd.page <> 'checkout'
          group by sd.page order by 2 desc, 1 limit 12) z
  ),
  sources as (
    select coalesce(jsonb_agg(jsonb_build_object('id', z.src, 'views', z.v) order by z.v desc, z.src), '[]'::jsonb) as j
    from (select sd.src, sum(sd.views) v from sd where sd.day >= f and sd.src <> '' and sd.dl is null and sd.page <> 'checkout'
          group by sd.src order by 2 desc, 1 limit 10) z
  ),
  per_kind as (
    select coalesce(jsonb_agg(jsonb_build_object(
      'id', kinds.k,
      'downloads',        (select coalesce(sum(sd.views), 0) from sd where sd.dl = kinds.k and sd.day >= f),
      'downloads_before', (select coalesce(sum(sd.views), 0) from sd where sd.dl = kinds.k and sd.day >= pf and sd.day < f),
      'installs',         (select count(*) from dev where dev.kind = kinds.k and dev.first_seen >= t0),
      'installs_before',  (select count(*) from dev where dev.kind = kinds.k and dev.first_seen >= pt0 and dev.first_seen < t0),
      'active',           (select count(distinct ad.device) from ad where ad.kind = kinds.k and ad.day >= f),
      'active_before',    (select count(distinct ad.device) from ad where ad.kind = kinds.k and ad.day >= pf and ad.day < f),
      'ever_downloads',   (select coalesce(sum(s.views), 0) from private.site_days s
                           where s.page = 'get-' || case kinds.k when 'windows' then 'win' else kinds.k end),
      'ever_installs',    (select count(*) from dev where dev.kind = kinds.k)
    ) order by kinds.i), '[]'::jsonb) as j
    from kinds
  )
  select jsonb_build_object(
    'span', n, 'from', f, 'to', today,
    'now', jsonb_build_object(
      'visits',    (select coalesce(sum(sd.views), 0) from sd where sd.day >= f and sd.page <> 'checkout' and sd.dl is null),
      'visitors',  (select coalesce(sum(sd.fresh), 0) from sd where sd.day >= f),
      'downloads', (select coalesce(sum(sd.views), 0) from sd where sd.day >= f and sd.dl is not null),
      'installs',  (select count(*) from dev where dev.first_seen >= t0),
      'active',    (select count(distinct ad.device) from ad where ad.day >= f),
      'sold',      (select count(*) from sold where sold.since >= t0),
      'checkouts', (select coalesce(sum(sd.views), 0) from sd where sd.day >= f and sd.page = 'checkout')
    ),
    'before', jsonb_build_object(
      'visits',    (select coalesce(sum(sd.views), 0) from sd where sd.day >= pf and sd.day < f and sd.page <> 'checkout' and sd.dl is null),
      'visitors',  (select coalesce(sum(sd.fresh), 0) from sd where sd.day >= pf and sd.day < f),
      'downloads', (select coalesce(sum(sd.views), 0) from sd where sd.day >= pf and sd.day < f and sd.dl is not null),
      'installs',  (select count(*) from dev where dev.first_seen >= pt0 and dev.first_seen < t0),
      'active',    (select count(distinct ad.device) from ad where ad.day >= pf and ad.day < f),
      'sold',      (select count(*) from sold where sold.since >= pt0 and sold.since < t0),
      'checkouts', (select coalesce(sum(sd.views), 0) from sd where sd.day >= pf and sd.day < f and sd.page = 'checkout')
    ),
    'kinds', (select j from per_kind),
    -- presses from before the buttons were told apart
    'unsplit', jsonb_build_object(
      'now',    (select coalesce(sum(sd.views), 0) from sd where sd.day >= f and sd.dl = 'any'),
      'before', (select coalesce(sum(sd.views), 0) from sd where sd.day >= pf and sd.day < f and sd.dl = 'any'),
      'ever',   (select coalesce(sum(s.views), 0) from private.site_days s where s.page = 'get')
    ),
    'days', (select j from days), 'pages', (select j from pages), 'sources', (select j from sources)
  ) into res;
  return res;
end $$;

-- ───────────────────────────── the doors ─────────────────────────────

create or replace function public.app_ping(
  phone uuid, what text default 'open', ver text default null, squad jsonb default '[]',
  look text default null, maker text default null, model text default null, sdk int default null, live boolean default false
) returns void
language sql security invoker set search_path = '' as $$
  select private.app_ping(phone, what, ver, squad, look, maker, model, sdk, live)
$$;
create or replace function public.site_hit(page text, src text default '', fresh boolean default false) returns void
language sql security invoker set search_path = '' as $$ select private.site_hit(page, src, fresh) $$;
create or replace function public.insights_overview(span int default 30) returns jsonb
language sql stable security invoker set search_path = '' as $$ select private.insights_overview(span) $$;
create or replace function public.insights_people(q text default '', sort text default 'seen', lim int default 50, skip int default 0) returns jsonb
language sql stable security invoker set search_path = '' as $$ select private.insights_people(q, sort, lim, skip) $$;
create or replace function public.insights_person(person uuid) returns jsonb
language sql stable security invoker set search_path = '' as $$ select private.insights_person(person) $$;
create or replace function public.site_report(span int default 30) returns jsonb
language sql stable security invoker set search_path = '' as $$ select private.site_report(span) $$;

revoke all on function
  private.utc_today(), private.clean_squad(jsonb), private.short(text, int),
  private.is_download(text), private.kind_of(text, text),
  private.app_ping(uuid, text, text, jsonb, text, text, text, int, boolean), private.site_hit(text, text, boolean),
  private.insights_overview(int), private.insights_people(text, text, int, int), private.insights_person(uuid),
  private.site_report(int),
  public.app_ping(uuid, text, text, jsonb, text, text, text, int, boolean), public.site_hit(text, text, boolean),
  public.insights_overview(int), public.insights_people(text, text, int, int), public.insights_person(uuid),
  public.site_report(int)
from public, anon, authenticated;

-- Checking in and counting visits are open to everyone.
grant execute on function
  public.app_ping(uuid, text, text, jsonb, text, text, text, int, boolean), private.app_ping(uuid, text, text, jsonb, text, text, text, int, boolean),
  public.site_hit(text, text, boolean), private.site_hit(text, text, boolean),
  private.utc_today(), private.clean_squad(jsonb), private.short(text, int)
to anon, authenticated;

-- Reading is for signed-in people, and the functions themselves let only admins through.
grant execute on function
  public.insights_overview(int), public.insights_people(text, text, int, int), public.insights_person(uuid),
  private.insights_overview(int), private.insights_people(text, text, int, int), private.insights_person(uuid),
  public.site_report(int), private.site_report(int), private.is_download(text), private.kind_of(text, text)
to authenticated;

-- ───────────────────────────── tidying up ─────────────────────────────

-- Until 17 December 2026 the Mac and Windows apps also checked in from Floofs' own test runs on GitHub's build
-- machines (the apps stay quiet there now). Those machines aren't people, so they're taken out: a Mac or a PC
-- with no account, first seen during one of those runs and not after. Running this again changes nothing.
delete from private.phones p
using (values
    ('mac', '2026-12-15T17:40:52Z', '2026-12-15T17:55:56Z'),
    ('mac', '2026-12-15T17:43:17Z', '2026-12-15T17:58:20Z'),
    ('mac', '2026-12-15T17:54:11Z', '2026-12-15T18:02:54Z'),
    ('mac', '2026-12-15T17:57:24Z', '2026-12-15T18:03:24Z'),
    ('mac', '2026-12-15T18:03:22Z', '2026-12-15T18:18:26Z'),
    ('mac', '2026-12-15T19:06:19Z', '2026-12-15T19:16:29Z'),
    ('mac', '2026-12-15T19:44:37Z', '2026-12-15T19:53:21Z'),
    ('mac', '2026-12-15T19:55:36Z', '2026-12-15T19:55:55Z'),
    ('mac', '2026-12-15T19:55:49Z', '2026-12-15T20:09:29Z'),
    ('mac', '2026-12-15T20:46:29Z', '2026-12-15T21:01:35Z'),
    ('mac', '2026-12-15T21:18:31Z', '2026-12-15T21:21:59Z'),
    ('mac', '2026-12-15T21:21:57Z', '2026-12-15T21:37:01Z'),
    ('mac', '2026-12-15T21:47:29Z', '2026-12-15T21:53:51Z'),
    ('mac', '2026-12-15T21:53:49Z', '2026-12-15T22:08:53Z'),
    ('mac', '2026-12-15T22:29:48Z', '2026-12-15T22:38:17Z'),
    ('mac', '2026-12-15T22:41:05Z', '2026-12-15T22:56:08Z'),
    ('mac', '2026-12-15T23:08:08Z', '2026-12-15T23:16:36Z'),
    ('mac', '2026-12-15T23:16:30Z', '2026-12-15T23:24:09Z'),
    ('mac', '2026-12-15T23:36:07Z', '2026-12-15T23:47:28Z'),
    ('mac', '2026-12-15T23:47:51Z', '2026-12-15T23:50:24Z'),
    ('mac', '2026-12-15T23:50:06Z', '2026-12-15T23:59:07Z'),
    ('mac', '2026-12-16T00:02:34Z', '2026-12-16T00:12:48Z'),
    ('mac', '2026-12-16T00:46:04Z', '2026-12-16T00:55:16Z'),
    ('mac', '2026-12-16T09:19:51Z', '2026-12-16T09:24:30Z'),
    ('mac', '2026-12-16T09:29:37Z', '2026-12-16T09:36:52Z'),
    ('mac', '2026-12-16T10:18:46Z', '2026-12-16T10:43:48Z'),
    ('mac', '2026-12-16T10:43:47Z', '2026-12-16T10:57:26Z'),
    ('mac', '2026-12-16T18:38:36Z', '2026-12-16T18:53:22Z'),
    ('mac', '2026-12-16T19:26:43Z', '2026-12-16T19:31:49Z'),
    ('mac', '2026-12-16T19:31:25Z', '2026-12-16T19:49:01Z'),
    ('mac', '2026-12-16T21:01:10Z', '2026-12-16T21:06:19Z'),
    ('mac', '2026-12-16T21:06:19Z', '2026-12-16T21:14:04Z'),
    ('mac', '2026-12-16T22:03:31Z', '2026-12-16T22:17:13Z'),
    ('mac', '2026-12-16T23:23:36Z', '2026-12-16T23:23:56Z'),
    ('mac', '2026-12-16T23:23:50Z', '2026-12-16T23:47:04Z'),
    ('mac', '2026-12-17T07:22:10Z', '2026-12-17T07:41:57Z'),
    ('mac', '2026-12-17T10:30:31Z', '2026-12-17T10:40:15Z'),
    ('mac', '2026-12-17T10:40:09Z', '2026-12-17T10:50:47Z'),
    ('mac', '2026-12-17T10:50:40Z', '2026-12-17T11:07:06Z'),
    ('mac', '2026-12-17T11:07:04Z', '2026-12-17T11:15:31Z'),
    ('mac', '2026-12-17T11:15:15Z', '2026-12-17T11:36:58Z'),
    ('mac', '2026-12-17T11:36:57Z', '2026-12-17T12:05:40Z'),
    ('mac', '2026-12-17T12:06:49Z', '2026-12-17T12:30:28Z'),
    ('mac', '2026-12-17T12:49:27Z', '2026-12-17T13:17:36Z'),
    ('mac', '2026-12-17T13:47:04Z', '2026-12-17T14:08:37Z'),
    ('windows', '2026-12-17T10:30:31Z', '2026-12-17T10:36:22Z'),
    ('windows', '2026-12-17T10:40:09Z', '2026-12-17T10:45:00Z'),
    ('windows', '2026-12-17T10:50:40Z', '2026-12-17T10:56:08Z'),
    ('windows', '2026-12-17T11:07:04Z', '2026-12-17T11:12:23Z'),
    ('windows', '2026-12-17T11:15:15Z', '2026-12-17T11:19:55Z'),
    ('windows', '2026-12-17T11:36:56Z', '2026-12-17T11:42:20Z'),
    ('windows', '2026-12-17T12:06:49Z', '2026-12-17T12:16:32Z'),
    ('windows', '2026-12-17T12:49:27Z', '2026-12-17T13:00:52Z'),
    ('windows', '2026-12-17T13:47:04Z', '2026-12-17T13:56:39Z')
) as run(kind, began, ended)
where p.who is null
  and private.kind_of(p.maker, p.model) = run.kind
  and p.first_seen between run.began::timestamptz and run.ended::timestamptz
  and p.last_seen < run.ended::timestamptz + interval '1 hour';
