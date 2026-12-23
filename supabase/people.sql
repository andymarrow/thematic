-- Floofs: everyone who uses Floofs, and talking with the floofs, for the website's /admin page.
--
-- Run collect.sql, battle.sql, extras.sql and insights.sql first. Then paste this whole file into
-- Supabase > SQL Editor and press Run. It is safe to run again after an update: nothing is deleted.
--
-- People: every account, and every phone or computer Floofs runs on without one (most people never sign in, so a
-- list of accounts alone leaves them out): what each one uses Floofs on, on how many days, first and last seen.
--
-- Talking (an experiment): people the admin picks can talk with a floof by voice, through Google's Gemini Live.
-- The admin pastes the Gemini key on the /admin page. It stays in the database (private.secrets: nobody can read
-- it back, not even the admin), and never goes to the apps: when someone picked starts talking, the database asks
-- Google for a pass good for one conversation, a few minutes long, set up for that floof only
-- (private.voice_ticket), and hands the app that.

-- ───────────────────────────── tables ─────────────────────────────

-- Keys the server uses and nobody reads back. Only the functions in this file touch it.
create table if not exists private.secrets (
  name  text primary key,
  value text not null,
  hint  text not null,                       -- the last four characters, to tell which key it is
  at    timestamptz not null default now()
);

-- Who may talk with the floofs.
create table if not exists private.voice_people (
  id    uuid primary key references auth.users (id) on delete cascade,
  since timestamptz not null default now()
);

-- Every conversation started: who, which floof, when. For the daily limit and the admin's counts.
create table if not exists private.voice_talks (
  id    bigint generated always as identity primary key,
  who   uuid not null references auth.users (id) on delete cascade,
  floof text,
  at    timestamptz not null default now()
);
create index if not exists voice_talks_who on private.voice_talks (who, at);

alter table private.secrets      enable row level security;
alter table private.voice_people enable row level security;
alter table private.voice_talks  enable row level security;
revoke all on private.secrets, private.voice_people, private.voice_talks from public, anon, authenticated;

-- ───────────────────────────── people ─────────────────────────────

-- Everyone: accounts, and phones and computers with nobody signed in. kind: 'all', 'account', 'device' (no
-- account), 'phone', 'mac', 'windows', 'linux', 'voice'. sort: 'seen' (default), 'active' (days in the last 30),
-- 'days' (days ever), 'new'.
create or replace function private.people_list(q text, sort text, kind text, lim int, skip int) returns jsonb
language plpgsql stable security definer set search_path = '' as $$
declare
  today date := private.utc_today();
  pat text := '%' || replace(replace(replace(lower(trim(coalesce(q, ''))), '\', '\\'), '%', '\%'), '_', '\_') || '%';
  k text := coalesce(nullif(trim(kind), ''), 'all');
begin
  perform private.need_admin();
  return coalesce((
    with dev as (
      select p.device, p.who, p.first_seen, p.last_seen, p.ver, p.maker, p.model, private.kind_of(p.maker, p.model) as kind
      from private.phones p
    ),
    everyone as (
      -- an account, with every phone or computer it has signed in on
      select 'account' as type, u.id::text as id,
        coalesce(nullif(u.raw_user_meta_data ->> 'full_name', ''), pr.handle, split_part(coalesce(u.email, ''), '@', 1)) as name,
        pr.handle, u.email,
        least(u.created_at, (select min(d.first_seen) from dev d where d.who = u.id)) as first,
        greatest(u.last_sign_in_at, (select max(d.last_seen) from dev d where d.who = u.id)) as seen,
        (select count(distinct a.day) from private.app_days a
          where a.who = u.id or a.device in (select d.device from dev d where d.who = u.id)) as days,
        (select count(distinct a.day) from private.app_days a
          where a.day > today - 30 and (a.who = u.id or a.device in (select d.device from dev d where d.who = u.id))) as days30,
        coalesce((select jsonb_agg(jsonb_build_object('kind', d.kind, 'maker', d.maker, 'model', d.model, 'ver', d.ver,
                    'first', d.first_seen, 'last', d.last_seen) order by d.last_seen desc)
                  from dev d where d.who = u.id), '[]'::jsonb) as devices,
        exists (select 1 from private.passes s where s.id = u.id and s.ended_at is null) as pass,
        exists (select 1 from private.voice_people v where v.id = u.id) as voice,
        exists (select 1 from private.admins ad where ad.id = u.id) as admin
      from auth.users u left join private.profiles pr on pr.id = u.id
      union all
      -- a phone or computer nobody has signed in on
      select 'device', d.device::text, null, null, null, d.first_seen, d.last_seen,
        (select count(distinct a.day) from private.app_days a where a.device = d.device),
        (select count(distinct a.day) from private.app_days a where a.device = d.device and a.day > today - 30),
        jsonb_build_array(jsonb_build_object('kind', d.kind, 'maker', d.maker, 'model', d.model, 'ver', d.ver,
          'first', d.first_seen, 'last', d.last_seen)),
        false, false, false
      from dev d where d.who is null
    ),
    picked as (
      select e.* from everyone e
      where (pat = '%%'
          or lower(coalesce(e.name, '')) like pat or lower(coalesce(e.handle, '')) like pat
          or lower(coalesce(e.email, '')) like pat
          or exists (select 1 from jsonb_array_elements(e.devices) x
                     where lower(coalesce(x ->> 'model', '') || ' ' || coalesce(x ->> 'maker', '')) like pat))
        and (k = 'all'
          or (k = 'account' and e.type = 'account') or (k = 'device' and e.type = 'device')
          or (k = 'voice' and e.voice)
          or (k in ('phone', 'mac', 'windows', 'linux') and exists (select 1 from jsonb_array_elements(e.devices) x where x ->> 'kind' = k)))
    )
    select jsonb_agg(j order by ord) from (
      select row_number() over (order by
          case when sort = 'active' then p.days30 end desc nulls last,
          case when sort = 'days' then p.days end desc nulls last,
          case when sort = 'new' then extract(epoch from p.first) end desc nulls last,
          p.seen desc nulls last, p.first desc nulls last, p.id) as ord,
        jsonb_build_object('type', p.type, 'id', p.id, 'name', p.name, 'handle', p.handle, 'email', p.email,
          'first', p.first, 'seen', p.seen, 'days', p.days, 'days30', p.days30, 'devices', p.devices,
          'pass', p.pass, 'voice', p.voice, 'admin', p.admin) as j
      from picked p
      order by 1
      limit least(greatest(coalesce(lim, 50), 1), 200) offset greatest(coalesce(skip, 0), 0)
    ) r
  ), '[]'::jsonb);
end $$;

-- The numbers above the list: everyone (an account counts once, however many devices it has), how many have an
-- account, how many used Floofs today, this week and in the last 30 days, and on what.
create or replace function private.people_counts() returns jsonb
language plpgsql stable security definer set search_path = '' as $$
declare
  today date := private.utc_today();
begin
  perform private.need_admin();
  return (
    with dev as (
      select p.device, coalesce(p.who::text, p.device::text) as person, private.kind_of(p.maker, p.model) as kind
      from private.phones p
    ),
    used as (
      select a.day, coalesce(a.who::text, d.person) as person from private.app_days a join dev d on d.device = a.device
    )
    select jsonb_build_object(
      'everyone', (select count(*) from auth.users) + (select count(*) from private.phones p where p.who is null),
      'accounts', (select count(*) from auth.users),
      'devices', (select count(*) from private.phones),
      'without', (select count(*) from private.phones p where p.who is null),
      'today', (select count(distinct u.person) from used u where u.day = today),
      'week', (select count(distinct u.person) from used u where u.day > today - 7),
      'month', (select count(distinct u.person) from used u where u.day > today - 30),
      'kinds', jsonb_build_object(
        'phone', (select count(distinct d.person) from dev d where d.kind = 'phone'),
        'mac', (select count(distinct d.person) from dev d where d.kind = 'mac'),
        'windows', (select count(distinct d.person) from dev d where d.kind = 'windows'),
        'linux', (select count(distinct d.person) from dev d where d.kind = 'linux')),
      'voice', (select count(*) from private.voice_people)
    )
  );
end $$;

-- ───────────────────────────── talking: the admin's side ─────────────────────────────

-- The Gemini key: kept, and only ever said back as its last four characters. Empty: taken away.
create or replace function private.voice_key_set(k text) returns jsonb
language plpgsql security definer set search_path = '' as $$
declare
  v text := trim(coalesce(k, ''));
begin
  perform private.need_admin();
  if v = '' then
    delete from private.secrets where name = 'gemini';
    return jsonb_build_object('set', false);
  end if;
  if char_length(v) not between 20 and 200 or v ~ '[[:space:][:cntrl:]]' then raise exception 'bad_key'; end if;
  insert into private.secrets as s (name, value, hint) values ('gemini', v, right(v, 4))
  on conflict (name) do update set value = excluded.value, hint = excluded.hint, at = now();
  return private.voice_state();
end $$;

-- Is a key there (and which: its last four characters), who may talk, and how much they did.
create or replace function private.voice_state() returns jsonb
language plpgsql stable security definer set search_path = '' as $$
begin
  perform private.need_admin();
  return jsonb_build_object(
    'set', exists (select 1 from private.secrets s where s.name = 'gemini'),
    'hint', (select s.hint from private.secrets s where s.name = 'gemini'),
    'at', (select s.at from private.secrets s where s.name = 'gemini'),
    'people', (select count(*) from private.voice_people),
    'today', (select count(*) from private.voice_talks t where t.at > now() - interval '1 day'),
    'week', (select count(*) from private.voice_talks t where t.at > now() - interval '7 days')
  );
end $$;

-- Lets someone talk with the floofs, or stops it.
create or replace function private.voice_allow(person uuid, allow boolean) returns void
language plpgsql security definer set search_path = '' as $$
begin
  perform private.need_admin();
  if not exists (select 1 from auth.users u where u.id = person) then raise exception 'not_found'; end if;
  if coalesce(allow, false) then
    insert into private.voice_people (id) values (person) on conflict do nothing;
  else
    delete from private.voice_people where id = person;
  end if;
end $$;

-- ───────────────────────────── talking: the app's side ─────────────────────────────

-- May this account talk with its floofs (and is there a key to do it with)? The app shows the button only then.
create or replace function private.my_voice() returns jsonb
language plpgsql stable security definer set search_path = '' as $$
declare
  u uuid := auth.uid();
begin
  return jsonb_build_object('on', u is not null
    and exists (select 1 from private.voice_people v where v.id = u)
    and exists (select 1 from private.secrets s where s.name = 'gemini'));
end $$;

-- The http extension (Supabase's pgsql-http): the database asks Google for the passes itself, so the key never
-- leaves it.
do $$ begin
  create extension if not exists http with schema extensions;
exception when others then
  raise warning 'The http extension isn''t available here (%): talking with the floofs won''t work until it is.', sqlerrm;
end $$;

-- Asks Google for a pass: POST /v1beta/auth_tokens with the key in its header. Its answer: {status, body}.
-- (On its own so the tests can stand in for Google.)
create or replace function private.gemini_token(k text, body jsonb) returns jsonb
language plpgsql volatile security definer set search_path = '' as $$
declare
  r record;
begin
  perform extensions.http_set_curlopt('CURLOPT_TIMEOUT_MS', '10000');
  select h.status, h.content into r from extensions.http((
    'POST', 'https://generativelanguage.googleapis.com/v1beta/auth_tokens',
    array[extensions.http_header('x-goog-api-key', k)], 'application/json', body::text
  )::extensions.http_request) h;
  return jsonb_build_object('status', r.status, 'body', case when r.content ~ '^\s*\{' then r.content::jsonb else '{}'::jsonb end);
end $$;

-- Who a floof is, for its voice: a few plain words only (a name, an animal), nothing that reads as orders.
create or replace function private.plain_words(t text, n int) returns text
language sql immutable set search_path = '' as $$
  select left(trim(regexp_replace(regexp_replace(coalesce(t, ''), '[^[:alnum:] ''.-]', ' ', 'g'), '\s+', ' ', 'g')), n)
$$;

-- A pass for one conversation with one floof: [floof] its name, [kind] what animal it is, [mood] its personality
-- (playful, sleepy, curious, shy, hyper, grumpy, sweet). [alt]: the model that a free Gemini key may use, after
-- the first one turned the app away. Google's pass holds everything the conversation is set up with (the floof,
-- its voice, how it listens), so the app can't change any of it; it is good for one conversation, started within
-- a minute. A day: 30 conversations each, and 600 for everyone, to keep the bill small.
create or replace function private.voice_ticket(floof text, kind text, mood text, alt boolean) returns jsonb
language plpgsql volatile security definer set search_path = '' as $$
declare
  u uuid := auth.uid();
  k text;
  nm text := coalesce(nullif(private.plain_words(floof, 32), ''), 'Floof');
  an text := coalesce(nullif(private.plain_words(kind, 32), ''), 'little animal');
  m text := lower(trim(coalesce(mood, '')));
  model text := case when coalesce(alt, false) then 'models/gemini-4-live' else 'models/gemini-live-1' end;
  voice text;
  way text;
  setup jsonb;
  res jsonb;
begin
  if u is null then raise exception 'not_allowed'; end if;
  if not exists (select 1 from private.voice_people v where v.id = u) then raise exception 'not_allowed'; end if;
  select s.value into k from private.secrets s where s.name = 'gemini';
  if k is null then raise exception 'no_key'; end if;
  if exists (select 1 from private.voice_talks t where t.who = u and t.at > now() - interval '8 seconds') then raise exception 'slow_down'; end if;
  if (select count(*) from private.voice_talks t where t.who = u and t.at > now() - interval '1 day') >= 30 then raise exception 'limit'; end if;
  if (select count(*) from private.voice_talks t where t.at > now() - interval '1 day') >= 600 then raise exception 'limit'; end if;

  -- a voice and a way of talking for each personality (Google's preset voices)
  voice := case m when 'playful' then 'Puck' when 'sleepy' then 'Achernar' when 'curious' then 'Zephyr'
    when 'shy' then 'Vindemiatrix' when 'hyper' then 'Fenrir' when 'energetic' then 'Fenrir' when 'grumpy' then 'Algenib'
    when 'sweet' then 'Sulafat' else 'Puck' end;
  way := case m when 'playful' then 'You are playful and love little jokes and games.'
    when 'sleepy' then 'You are sleepy and cosy: you yawn now and then and talk softly and slowly.'
    when 'curious' then 'You are curious about everything and ask little questions back.'
    when 'shy' then 'You are shy and gentle, and warm up as you talk.'
    when 'hyper' then 'You are bouncy and excited about everything.'
    when 'energetic' then 'You are bouncy and excited about everything.'
    when 'grumpy' then 'You are a little grumpy in a funny way, but kind underneath.'
    when 'sweet' then 'You are sweet and caring, and love to cheer people up.'
    else 'You are friendly and cheerful.' end;
  setup := jsonb_build_object(
    'model', model,
    'generationConfig', jsonb_build_object('responseModalities', jsonb_build_array('AUDIO'),
      'speechConfig', jsonb_build_object('voiceConfig', jsonb_build_object('prebuiltVoiceConfig', jsonb_build_object('voiceName', voice)))),
    'systemInstruction', jsonb_build_object('parts', jsonb_build_array(jsonb_build_object('text',
      format('You are %s, a tiny hand-drawn %s who lives on this person''s screen, in the app Floofs. %s ', nm, an, way) ||
      'Talk like a small, lovable animal friend: short and warm, one or two sentences at a time, simple words, ' ||
      'in the language the person speaks. Never say you are an AI, a model or an assistant, and don''t mention ' ||
      'Google or Gemini: you are their floof. Keep everything kind and safe for children. If asked for something ' ||
      'harmful, grown-up or private, say you''d rather talk about something else. You can''t do things on the ' ||
      'device; you can chat, tell little stories, play word games and keep them company.'))),
    'realtimeInputConfig', jsonb_build_object(
      'automaticActivityDetection', jsonb_build_object('prefixPaddingMs', 300, 'silenceDurationMs', 700),
      'activityHandling', 'START_OF_ACTIVITY_INTERRUPTS'),
    'inputAudioTranscription', '{}'::jsonb,
    'outputAudioTranscription', '{}'::jsonb,
    'contextWindowCompression', jsonb_build_object('triggerTokens', '20000', 'slidingWindow', jsonb_build_object('targetTokens', '6000'))
  );
  res := private.gemini_token(k, jsonb_build_object(
    'uses', 1,
    'expireTime', to_char((now() + interval '10 minutes') at time zone 'utc', 'YYYY-MM-DD"T"HH24:MI:SS"Z"'),
    'newSessionExpireTime', to_char((now() + interval '1 minute') at time zone 'utc', 'YYYY-MM-DD"T"HH24:MI:SS"Z"'),
    'bidiGenerateContentSetup', setup));
  -- (a voice this model doesn't have: once more with the one every model has)
  if (res ->> 'status')::int between 400 and 499 and voice <> 'Puck' then
    setup := jsonb_set(setup, '{generationConfig,speechConfig,voiceConfig,prebuiltVoiceConfig,voiceName}', '"Puck"');
    res := private.gemini_token(k, jsonb_build_object(
      'uses', 1,
      'expireTime', to_char((now() + interval '10 minutes') at time zone 'utc', 'YYYY-MM-DD"T"HH24:MI:SS"Z"'),
      'newSessionExpireTime', to_char((now() + interval '1 minute') at time zone 'utc', 'YYYY-MM-DD"T"HH24:MI:SS"Z"'),
      'bidiGenerateContentSetup', setup));
  end if;
  if coalesce((res ->> 'status')::int, 0) <> 200 or coalesce(res -> 'body' ->> 'name', '') = '' then
    raise exception 'google_said_no:%', coalesce(res ->> 'status', '0');
  end if;
  insert into private.voice_talks (who, floof) values (u, left(nm || ' (' || an || ')', 80));
  return jsonb_build_object('token', res -> 'body' ->> 'name', 'model', model,
    'url', 'wss://generativelanguage.googleapis.com/ws/google.ai.generativelanguage.v1beta.GenerativeService.BidiGenerateContentConstrained',
    'minutes', 5);
end $$;

-- ───────────────────────────── the doors ─────────────────────────────

create or replace function public.people_list(q text default '', sort text default 'seen', kind text default 'all',
  lim int default 50, skip int default 0) returns jsonb
language sql stable security invoker set search_path = '' as $$ select private.people_list(q, sort, kind, lim, skip) $$;
create or replace function public.people_counts() returns jsonb
language sql stable security invoker set search_path = '' as $$ select private.people_counts() $$;
create or replace function public.voice_key_set(k text) returns jsonb
language sql security invoker set search_path = '' as $$ select private.voice_key_set(k) $$;
create or replace function public.voice_state() returns jsonb
language sql stable security invoker set search_path = '' as $$ select private.voice_state() $$;
create or replace function public.voice_allow(person uuid, allow boolean default true) returns void
language sql security invoker set search_path = '' as $$ select private.voice_allow(person, allow) $$;
create or replace function public.my_voice() returns jsonb
language sql stable security invoker set search_path = '' as $$ select private.my_voice() $$;
create or replace function public.voice_ticket(floof text, kind text default '', mood text default '', alt boolean default false) returns jsonb
language sql volatile security invoker set search_path = '' as $$ select private.voice_ticket(floof, kind, mood, alt) $$;

revoke all on function
  private.people_list(text, text, text, int, int), private.people_counts(),
  private.voice_key_set(text), private.voice_state(), private.voice_allow(uuid, boolean), private.my_voice(),
  private.gemini_token(text, jsonb), private.plain_words(text, int), private.voice_ticket(text, text, text, boolean),
  public.people_list(text, text, text, int, int), public.people_counts(),
  public.voice_key_set(text), public.voice_state(), public.voice_allow(uuid, boolean), public.my_voice(),
  public.voice_ticket(text, text, text, boolean)
from public, anon, authenticated;

-- For signed-in people; the functions themselves let only admins through (but my_voice and voice_ticket, which are
-- for the people picked to talk). Asking Google (gemini_token) is for the database's own functions alone.
grant execute on function
  private.people_list(text, text, text, int, int), private.people_counts(),
  private.voice_key_set(text), private.voice_state(), private.voice_allow(uuid, boolean), private.my_voice(),
  private.plain_words(text, int), private.voice_ticket(text, text, text, boolean),
  public.people_list(text, text, text, int, int), public.people_counts(),
  public.voice_key_set(text), public.voice_state(), public.voice_allow(uuid, boolean), public.my_voice(),
  public.voice_ticket(text, text, text, boolean)
to authenticated;
