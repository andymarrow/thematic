-- Tests for notes_pics.sql. Run through run.sh, after extras_test.sql (which makes the admin, ...e1).
\set ON_ERROR_STOP 1
\set QUIET 1
set client_min_messages = warning;

delete from private.notes;

-- tiny pictures: the first bytes of a JPEG, a PNG and a WebP are all the server looks at
create function t.pic(head text, size int default 64) returns text language sql as $$
  select encode(decode(head, 'hex') || decode(repeat('00', greatest(size - length(head) / 2, 0)), 'hex'), 'base64')
$$;
grant execute on function t.pic(text, int) to anon, authenticated;

\echo '· pictures with a note'
set role anon;
select t.as_user(null);
select public.note_send('wish', 'A hat like this one', 'phone-p', '1.3.0', array[t.pic('ffd8ffe0'), t.pic('89504e470d0a1a0a')]);
select public.note_send('feedback', '', 'phone-p', '1.3.0', array[t.pic('52494646000000005745425056503820')]);
select public.note_send('wish', 'No pictures this time', 'phone-p', '1.3.0', '{}');
select public.note_send('wish', 'Older apps still get through', 'phone-p', '1.2.0');
select t.fails('select public.note_send(''wish'', ''four'', ''phone-q'', null, array[t.pic(''ffd8ff''), t.pic(''ffd8ff''), t.pic(''ffd8ff''), t.pic(''ffd8ff'')])', 'too_many');
select t.fails('select public.note_send(''wish'', ''not a picture'', ''phone-q'', null, array[t.pic(''25504446'')])', 'bad_picture');
select t.fails('select public.note_send(''wish'', ''not base64'', ''phone-q'', null, array[''%%%%''])', 'bad_picture');
select t.fails('select public.note_send(''wish'', ''empty'', ''phone-q'', null, array[''''])', 'bad_picture');
select t.fails('select public.note_send(''wish'', ''nothing'', ''phone-q'', null, array[null])', 'bad_picture');
select t.fails('select public.note_send(''wish'', ''too big'', ''phone-q'', null, array[t.pic(''ffd8ff'', 716801)])', 'too_big');
select public.note_send('wish', 'just under the size', 'phone-q', null, array[t.pic('ffd8ff', 716800)]);
select public.note_send('wish', 'ok', 'phone-q', null, array[t.pic('ffd8ff')]);
select t.fails('select public.note_send(''wish'', '''', ''phone-q'', null, ''{}'')', 'too_short');
select t.fails('select public.note_send(''wish'', ''no device'', null, null, array[t.pic(''ffd8ff'')])', 'limit');
-- the same five a day, pictures or not
select public.note_send('wish', 'five', 'phone-p', null, array[t.pic('ffd8ff')]);
select t.fails('select public.note_send(''wish'', ''six'', ''phone-p'', null, array[t.pic(''ffd8ff'')])', 'limit');
select t.fails('select public.note_pic(1)', 'permission denied');
select t.fails('select * from private.note_pics', 'permission denied');
reset role;
select t.ok((select count(*) from private.notes) = 7, 'seven notes kept');
select t.ok((select count(*) from private.note_pics) = 6, 'six pictures kept');
select t.ok((select array_agg(mime order by id) from private.note_pics) = array['image/jpeg', 'image/png', 'image/webp', 'image/jpeg', 'image/jpeg', 'image/jpeg'], 'told apart by their first bytes');
select t.ok(exists (select 1 from private.notes where body = 'ok (picture)'), 'a word or two is kept with a picture');
select t.ok((select body from private.notes n where exists (select 1 from private.note_pics q where q.note_id = n.id and q.mime = 'image/webp')) = '(picture)', 'a note can be only a picture');
select t.ok(not exists (select 1 from private.notes where body in ('four', 'not a picture', 'too big', 'six')), 'nothing half-kept when a picture is refused');

\echo '· strangers cannot fill it with pictures'
insert into private.notes (device, kind, body) select 'flood-' || g, 'wish', 'flood' from generate_series(1, 33) g;
insert into private.note_pics (note_id, mime, data)
select n.id, 'image/jpeg', '\xffd8ff00'::bytea from private.notes n cross join generate_series(1, 3) where n.body = 'flood';
set role anon;
select t.fails('select public.note_send(''wish'', ''one more'', ''phone-r'', null, array[t.pic(''ffd8ff'')])', 'limit');
select public.note_send('wish', 'Words alone still get through', 'phone-r', null);
reset role;
set role authenticated;
select t.as_user('00000000-0000-0000-0000-00000000000b');
select public.note_send('wish', 'Signed in, a picture still gets through', 'phone-s', null, array[t.pic('ffd8ff')]);
reset role;
delete from private.notes where body = 'flood';

\echo '· only the admin sees them'
select min(id) as big, (select data from private.note_pics where octet_length(data) = 716800) as big_data
from private.note_pics where octet_length(data) = 716800 \gset
set role authenticated;
select t.as_user('00000000-0000-0000-0000-00000000000a');
select t.fails('select public.note_pic(1)', 'not_allowed');
select t.fails('select * from private.note_pics', 'permission denied');
select t.as_user('00000000-0000-0000-0000-0000000000e1');
select t.ok(jsonb_array_length(public.notes_list() -> 0 -> 'pics') = 1, 'the newest has its picture');
select t.ok((select jsonb_array_length(x -> 'pics') from jsonb_array_elements(public.notes_list()) x where x ->> 'body' = 'A hat like this one') = 2, 'two pictures, listed');
select t.ok((select jsonb_array_length(x -> 'pics') from jsonb_array_elements(public.notes_list()) x where x ->> 'body' = 'Older apps still get through') = 0, 'none for a note without');
select t.ok((public.note_pic((select (x -> 'pics' ->> 1)::bigint from jsonb_array_elements(public.notes_list()) x where x ->> 'body' = 'A hat like this one')) ->> 'mime') = 'image/png', 'one picture, with what it is');
select t.ok((public.note_pic(:big) ->> 'data') !~ '\n', 'on one line');
select t.ok(decode(public.note_pic(:big) ->> 'data', 'base64') = :'big_data'::bytea, 'and the same bytes');
select t.fails('select public.note_pic(-1)', 'not_found');
select public.note_delete((select (x ->> 'id')::bigint from jsonb_array_elements(public.notes_list()) x where x ->> 'body' = 'A hat like this one'));
reset role;
select t.ok((select count(*) from private.note_pics q join private.notes n on n.id = q.note_id where n.body = 'A hat like this one') = 0
  and not exists (select 1 from private.note_pics q where not exists (select 1 from private.notes n where n.id = q.note_id)), 'deleting a note deletes its pictures');
delete from private.notes;
