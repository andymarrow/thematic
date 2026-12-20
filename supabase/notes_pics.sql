-- Floofs: pictures with a note. "Tell us" lets people add up to three (a hat they like, something that looks wrong).
--
-- Run extras.sql first. Then paste this whole file into Supabase > SQL Editor and press Run.
-- It is safe to run again: nothing is deleted. Whenever extras.sql is run again, run this one after it
-- (extras.sql puts back the inbox list without the pictures).
--
-- The pictures come with the note itself, already made small by the app, through the same door and the same daily
-- limits as the words. They are kept here, never in a public place, and only an admin can look at them.
-- Deleting a note deletes its pictures.

-- ───────────────────────────── the table ─────────────────────────────

create table if not exists private.note_pics (
  id         bigint generated always as identity primary key,
  note_id    bigint not null references private.notes (id) on delete cascade,
  mime       text not null check (mime in ('image/jpeg', 'image/png', 'image/webp')),
  data       bytea not null check (octet_length(data) between 1 and 716800),   -- 700 KB at most
  created_at timestamptz not null default now()
);
create index if not exists note_pics_note on private.note_pics (note_id);
create index if not exists note_pics_new on private.note_pics (created_at);

alter table private.note_pics enable row level security;
revoke all on private.note_pics from public, anon, authenticated;

-- ───────────────────────────── writing in, with pictures ─────────────────────────────

-- The same as note_send (same five a day each, same ceiling on strangers) with up to three pictures, each sent as
-- base64. A note may be only pictures. On top of the notes' limits, pictures have their own: strangers may send 100
-- a day between them, everyone 300 a day, and nothing more is taken once the pictures kept reach 250 MB (delete
-- old notes in the inbox to make room).
create or replace function private.note_send(what text, said text, phone text, ver text, pics text[]) returns void
language plpgsql security definer set search_path = '' as $$
declare
  u    uuid := auth.uid();
  t    text := trim(coalesce(said, ''));
  n    int := coalesce(cardinality(pics), 0);
  p    text;
  x    bytea;
  kind text;
  bs   bytea[] := '{}';
  ms   text[] := '{}';
  nid  bigint;
begin
  if n > 3 then raise exception 'too_many'; end if;
  foreach p in array coalesce(pics, '{}'::text[]) loop
    if p is null then raise exception 'bad_picture'; end if;
    begin
      x := decode(p, 'base64');
    exception when others then
      raise exception 'bad_picture';
    end;
    if octet_length(x) = 0 then raise exception 'bad_picture'; end if;
    if octet_length(x) > 716800 then raise exception 'too_big'; end if;
    -- what it is, from its first bytes: never from what the sender says
    kind := case
      when substring(x from 1 for 3) = '\xffd8ff'::bytea then 'image/jpeg'
      when substring(x from 1 for 8) = '\x89504e470d0a1a0a'::bytea then 'image/png'
      when substring(x from 1 for 4) = '\x52494646'::bytea and substring(x from 9 for 4) = '\x57454250'::bytea then 'image/webp'
    end;
    if kind is null then raise exception 'bad_picture'; end if;
    bs := array_append(bs, x);
    ms := array_append(ms, kind);
  end loop;

  if n > 0 then
    if char_length(t) < 3 then t := trim(t || ' (picture)'); end if;   -- the words are optional with a picture
    if u is null and (select count(*) from private.note_pics q join private.notes o on o.id = q.note_id
                      where o.who is null and q.created_at > now() - interval '1 day') + n > 100 then
      raise exception 'limit';
    end if;
    if (select count(*) from private.note_pics q where q.created_at > now() - interval '1 day') + n > 300 then
      raise exception 'limit';
    end if;
    if (select coalesce(sum(octet_length(q.data)), 0) from private.note_pics q) > 250 * 1024 * 1024 then
      raise exception 'limit';
    end if;
  end if;

  -- the words, their checks and their limits: exactly as without pictures
  perform private.note_send(what, t, phone, ver);
  if n = 0 then return; end if;

  -- the note just written, by this connection (nobody else's can come between)
  nid := currval(pg_get_serial_sequence('private.notes', 'id'));
  insert into private.note_pics (note_id, mime, data)
  select nid, ms[i], bs[i] from generate_subscripts(bs, 1) i order by i;
end $$;

-- ───────────────────────────── the inbox, with pictures ─────────────────────────────

-- As in extras.sql, plus 'pics': the ids of the note's pictures, oldest first (empty when it has none).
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
        'pass', exists (select 1 from private.passes s where s.id = n.who and s.ended_at is null),
        'pics', coalesce((select jsonb_agg(q.id order by q.id) from private.note_pics q where q.note_id = n.id), '[]'::jsonb)) as x
      from private.notes n
      where (not coalesce(open_only, false) or n.done_at is null)
        and (before is null or n.id < before)
      order by n.id desc
      limit 60
    ) q), '[]'::jsonb);
end $$;

-- One picture, for an admin: { id, mime, data } with data in base64 on one line.
create or replace function private.note_pic(pid bigint) returns jsonb
language plpgsql stable security definer set search_path = '' as $$
declare r private.note_pics;
begin
  perform private.need_admin();
  select * into r from private.note_pics where id = pid;
  if r.id is null then raise exception 'not_found'; end if;
  return jsonb_build_object('id', r.id, 'note', r.note_id, 'mime', r.mime,
                            'data', translate(encode(r.data, 'base64'), E'\n', ''));
end $$;

-- ───────────────────────────── the app's door ─────────────────────────────

-- A second note_send: the same name with one more word, pics. Older apps keep using the first one.
-- (No defaults here, so the two never get mixed up: a call with pics can only mean this one.)
create or replace function public.note_send(kind text, body text, device text, app text, pics text[]) returns void
language sql security invoker set search_path = '' as $$ select private.note_send(kind, body, device, app, pics) $$;
create or replace function public.note_pic(id bigint) returns jsonb
language sql stable security invoker set search_path = '' as $$ select private.note_pic(id) $$;

revoke all on function
  private.note_send(text, text, text, text, text[]), private.note_pic(bigint),
  public.note_send(text, text, text, text, text[]), public.note_pic(bigint)
from public, anon, authenticated;

grant execute on function public.note_pic(bigint), private.note_pic(bigint) to authenticated;

-- Writing in is open to everyone, as without pictures.
grant execute on function
  public.note_send(text, text, text, text, text[]), private.note_send(text, text, text, text, text[])
to anon, authenticated;
