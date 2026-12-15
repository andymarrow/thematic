-- Tests for extras.sql. Run through run.sh, after test.sql (which makes schema t and the players).
\set ON_ERROR_STOP 1
\set QUIET 1
set client_min_messages = warning;

insert into auth.users (id, email) values
  ('00000000-0000-0000-0000-0000000000e1', 'Boss@Example.com'),
  ('00000000-0000-0000-0000-0000000000e2', 'buyer@example.com'),
  ('00000000-0000-0000-0000-0000000000e3', 'Later@Example.com');
insert into private.admins values ('00000000-0000-0000-0000-0000000000e1');
select t.fails('select private.set_hook_key(''short'')', 'Make the key');
select private.set_hook_key('the-website-key-0123456789abcdef');
select private.set_hook_key('the-website-key-0123456789abcdef');   -- again is fine

\echo '· writing in'
set role anon;
select t.as_user(null);
select t.fails('select public.note_send(''wish'', ''a'', ''phone-1'', ''0.8.4'')', 'too_short');
select t.fails('select public.note_send(''wish'', ''A sleepy sloth please'', null, ''0.8.4'')', 'limit');
select public.note_send('wish', '  A sleepy sloth please  ', 'phone-1', '0.8.4');
select public.note_send('nonsense', 'The clock one sits too high', 'phone-1', '0.8.4');
select public.note_send('wish', 'three', 'phone-1');
select public.note_send('wish', 'four', 'phone-1');
select public.note_send('wish', 'five', 'phone-1');
select t.fails('select public.note_send(''wish'', ''six in a day'', ''phone-1'')', 'limit');
select public.note_send('wish', repeat('x', 5000), 'phone-2', repeat('v', 99));
select t.fails('select public.notes_list()', 'permission denied');
select t.fails('select public.my_pass()', 'permission denied');
select t.fails('select public.note_done(1)', 'permission denied');
select t.fails('select public.pass_gift(''anyone'')', 'permission denied');
select t.fails('select * from private.notes', 'permission denied');
select t.fails('select * from private.passes', 'permission denied');
select t.fails('select * from private.keys', 'permission denied');
select t.fails('select private.set_hook_key(''012345678901234567890123456789'')', 'permission denied');
reset role;
select t.ok((select body from private.notes order by id limit 1) = 'A sleepy sloth please', 'the note is trimmed');
select t.ok((select kind from private.notes order by id offset 1 limit 1) = 'feedback', 'an unknown kind is feedback');
select t.ok((select count(*) from private.notes) = 6, 'six notes kept');
select t.ok((select char_length(body) = 600 and char_length(app) = 24 from private.notes order by id desc limit 1), 'long notes are cut');

\echo '· strangers cannot fill the inbox'
insert into private.notes (device, kind, body) select 'flood-' || g, 'wish', 'flood' from generate_series(1, 400) g;
set role anon;
select t.fails('select public.note_send(''wish'', ''one more stranger'', ''phone-77'')', 'limit');
reset role;
set role authenticated;
select t.as_user('00000000-0000-0000-0000-00000000000a');
select public.note_send('feedback', 'Signed in still gets through', 'phone-77', '0.8.4');
reset role;
delete from private.notes where body = 'flood';

\echo '· the inbox is for admins'
set role authenticated;
select t.as_user('00000000-0000-0000-0000-00000000000a');
select t.fails('select public.notes_list()', 'not_allowed');
select t.fails('select public.note_done(1)', 'not_allowed');
select t.fails('select public.note_delete(1)', 'not_allowed');
select t.fails('select public.inbox_counts()', 'not_allowed');
select t.fails('select public.pass_gift(''anyone'')', 'not_allowed');
select t.ok((public.my_pass() ->> 'admin')::boolean = false, 'a player is not an admin');

select t.as_user('00000000-0000-0000-0000-0000000000e1');
select t.ok((public.my_pass() ->> 'admin')::boolean, 'the admin is told so');
select t.ok(jsonb_array_length(public.notes_list()) = 7, 'the admin sees every open note');
select t.ok((public.notes_list() -> 0 ->> 'body') = 'Signed in still gets through', 'newest first');
select t.ok((public.inbox_counts() ->> 'open')::int = 7 and (public.inbox_counts() ->> 'wishes')::int = 5, 'counts');
select public.note_done((public.notes_list() -> 0 ->> 'id')::bigint);
select t.ok(jsonb_array_length(public.notes_list()) = 6, 'done notes leave the open list');
select t.ok(jsonb_array_length(public.notes_list(false)) = 7, 'and stay in the full one');
select t.ok((public.notes_list(false) -> 0 ->> 'done')::boolean, 'marked done');
select public.note_done((public.notes_list(false) -> 0 ->> 'id')::bigint, false);
select t.ok(jsonb_array_length(public.notes_list()) = 7, 'and can be opened again');
select public.note_delete((public.notes_list() -> 0 ->> 'id')::bigint);
select t.ok(jsonb_array_length(public.notes_list(false)) = 6, 'deleted for good');
select t.ok(jsonb_array_length(public.notes_list(false, (public.notes_list() -> 0 ->> 'id')::bigint)) = 5, 'older ones, page by page');
reset role;

\echo '· the pass'
set role anon;
select t.as_user(null);
select t.fails('select public.pass_set(''wrong key'', ''00000000-0000-0000-0000-0000000000e2'', null, ''order-1'', true)', 'not_allowed');
select t.fails('select public.pass_set(null, ''00000000-0000-0000-0000-0000000000e2'', null, ''order-1'', true)', 'not_allowed');
reset role;
set role authenticated;
select t.as_user('00000000-0000-0000-0000-0000000000e2');
select t.ok((public.my_pass() ->> 'on')::boolean = false, 'no pass before paying');
reset role;

set role anon;
select t.ok((public.pass_set('the-website-key-0123456789abcdef', '00000000-0000-0000-0000-0000000000e2', null, 'order-1', true) ->> 'how') = 'given', 'paid: given by id');
select t.ok((public.pass_set('the-website-key-0123456789abcdef', '00000000-0000-0000-0000-0000000000e2', null, 'order-1', true) ->> 'how') = 'given', 'the same payment twice is harmless');
reset role;
set role authenticated;
select t.ok((public.my_pass() ->> 'on')::boolean, 'the pass is on');
select t.as_user('00000000-0000-0000-0000-00000000000a');
select t.ok((public.my_pass() ->> 'on')::boolean = false, 'and only for the one who paid');
reset role;

set role anon;
select t.ok((public.pass_set('the-website-key-0123456789abcdef', null, null, 'order-1', false) ->> 'how') = 'ended', 'refund by order');
reset role;
set role authenticated;
select t.as_user('00000000-0000-0000-0000-0000000000e2');
select t.ok((public.my_pass() ->> 'on')::boolean = false, 'a refund ends the pass');
reset role;
set role anon;
select public.pass_set('the-website-key-0123456789abcdef', null, 'BUYER@example.com', 'order-2', true);
reset role;
set role authenticated;
select t.ok((public.my_pass() ->> 'on')::boolean, 'buying again by email brings it back');
reset role;

-- an id nobody has, an email nobody has signed in with: it waits
set role anon;
select t.ok((public.pass_set('the-website-key-0123456789abcdef', '00000000-0000-0000-0000-00000000dead', 'New@Person.com', 'order-3', true) ->> 'how') = 'waiting', 'waits for the email');
select t.ok((public.pass_set('the-website-key-0123456789abcdef', null, null, 'order-4', true) ->> 'ok')::boolean = false, 'nobody to give it to');
reset role;
insert into auth.users (id, email) values ('00000000-0000-0000-0000-0000000000e4', 'new@person.com');
set role authenticated;
select t.as_user('00000000-0000-0000-0000-0000000000e4');
select t.ok((public.my_pass() ->> 'on')::boolean, 'picked up on first sign-in');
reset role;
select t.ok((select count(*) from private.passes_waiting) = 0, 'nothing left waiting');

-- a refund before they ever signed in
set role anon;
select public.pass_set('the-website-key-0123456789abcdef', null, 'ghost@example.com', 'order-5', true);
select public.pass_set('the-website-key-0123456789abcdef', null, null, 'order-5', false);
reset role;
select t.ok((select count(*) from private.passes_waiting) = 0, 'a waiting pass can be refunded');

\echo '· gifts'
set role authenticated;
select t.as_user('00000000-0000-0000-0000-0000000000e3');
select public.claim_handle('later_gator');
select t.ok((public.my_pass() ->> 'on')::boolean = false, 'no gift yet');
select t.as_user('00000000-0000-0000-0000-0000000000e1');
select t.fails('select public.pass_gift(''nobody_here'')', 'not_found');
select public.pass_gift('Later_Gator');
select t.as_user('00000000-0000-0000-0000-0000000000e3');
select t.ok((public.my_pass() ->> 'on')::boolean, 'gifted');
select t.as_user('00000000-0000-0000-0000-0000000000e1');
select public.pass_gift('later_gator', false);
select t.ok((public.inbox_counts() ->> 'passes')::int = 2, 'two passes on');
select t.as_user('00000000-0000-0000-0000-0000000000e3');
select t.ok((public.my_pass() ->> 'on')::boolean = false, 'taken back');
reset role;

\echo '· the admin gives the pass from the app'
begin;   -- leaves everything as it was for the tests after this one
set role authenticated;
select t.as_user('00000000-0000-0000-0000-0000000000e1');
select t.ok((public.my_pass() ->> 'on')::boolean, 'the admin always has everything');
select t.as_user('00000000-0000-0000-0000-00000000000a');
select t.ok((public.my_pass() ->> 'on')::boolean = false, 'a player does not');
select t.fails('select public.pass_give(''later_gator'')', 'not_allowed');
select t.as_user('00000000-0000-0000-0000-0000000000e1');
select t.fails('select public.pass_give(''nobody_here'')', 'not_found');
select t.fails('select public.pass_give(''  '')', 'not_found');
select t.ok((public.pass_give('@Later_Gator') ->> 'how') = 'given', 'by Floofs name, with an @');
select t.ok((public.pass_give('later_gator') ->> 'how') = 'already', 'twice is still one pass');
select t.ok((public.pass_give(' LATER@example.com ', false) ->> 'how') = 'ended', 'taken back by email');
select t.ok((public.pass_give('00000000-0000-0000-0000-0000000000e3') ->> 'how') = 'given', 'given by account');
select t.as_user('00000000-0000-0000-0000-0000000000e3');
select t.ok((public.my_pass() ->> 'on')::boolean, 'they have it');
select t.as_user('00000000-0000-0000-0000-0000000000e1');
select t.ok((public.pass_give('later_gator', false) ->> 'how') = 'ended', 'taken back');
select t.ok((public.pass_give('later_gator', false) ->> 'how') = 'none', 'nothing left to take');
select t.ok((public.pass_give('later_gator') ->> 'how') = 'given', 'a gift again');
reset role;
select t.ok((public.pass_set('the-website-key-0123456789abcdef', '00000000-0000-0000-0000-0000000000e3', null, 'order-9', true) ->> 'how') = 'given', 'then they pay');
set role authenticated;
select t.as_user('00000000-0000-0000-0000-0000000000e1');
select t.ok((public.pass_give('later_gator', false) ->> 'how') = 'paid', 'a gift they paid for is theirs');
reset role;
select t.ok((public.pass_set('the-website-key-0123456789abcdef', null, null, 'order-9', false) ->> 'how') = 'ended', 'refunded');
set role authenticated;
select t.as_user('00000000-0000-0000-0000-0000000000e1');
select t.ok((public.pass_give('buyer@example.com', false) ->> 'how') = 'paid', 'a paid pass is not taken back here');
select t.ok((public.pass_give('Buyer@Example.com') ->> 'how') = 'already', 'nor turned into a gift');
select t.ok((public.pass_give('Friend@Mail.com') ->> 'how') = 'waiting', 'an email with no account waits');
select t.ok((public.pass_give('friend@mail.com') ->> 'how') = 'already', 'only once');
reset role;
insert into auth.users (id, email) values ('00000000-0000-0000-0000-0000000000e5', 'friend@mail.com');
set role authenticated;
select t.as_user('00000000-0000-0000-0000-0000000000e5');
select t.ok((public.my_pass() ->> 'on')::boolean, 'picked up when they sign up');
reset role;
select t.ok((select source = 'gift' and ref is null from private.passes where id = '00000000-0000-0000-0000-0000000000e5'), 'counted as a gift, not a sale');
set role authenticated;
select t.as_user('00000000-0000-0000-0000-0000000000e1');
select t.ok((public.pass_give('sam@mail.com') ->> 'how') = 'waiting', 'another one waiting');
select t.ok((public.pass_give('sam@mail.com', false) ->> 'how') = 'ended', 'a waiting gift can be taken back');
select t.ok((public.pass_give('sam@mail.com', false) ->> 'how') = 'none', 'and then there is nothing');
reset role;
select t.ok((select count(*) from private.passes_waiting) = 0, 'nothing left waiting');
rollback;

\echo '· leaving takes the pass and keeps the note'
set role authenticated;
select t.as_user('00000000-0000-0000-0000-0000000000e2');
select public.note_send('wish', 'From someone about to leave', null, '0.8.4');
select public.me();
select public.delete_me();
reset role;
select t.ok((select count(*) from private.passes where id = '00000000-0000-0000-0000-0000000000e2') = 0, 'the pass went with the account');
select t.ok((select who is null from private.notes where body = 'From someone about to leave'), 'the note stays, with no name on it');
