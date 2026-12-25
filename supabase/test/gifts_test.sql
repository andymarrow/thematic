-- Tests for gifts.sql. Run through run.sh, after extras_test.sql (which sets the website's key; admin e1).
\set ON_ERROR_STOP 1
\set QUIET 1
set client_min_messages = warning;

-- Gina gives; Fred and Ivo receive; Hana has the pass already.
insert into auth.users (id, email) values
  ('00000000-0000-0000-0000-0000000000a1', 'gina@example.com'),
  ('00000000-0000-0000-0000-0000000000a2', 'fred@example.com'),
  ('00000000-0000-0000-0000-0000000000a3', 'hana@example.com'),
  ('00000000-0000-0000-0000-0000000000a4', 'ivo@example.com');
insert into private.profiles (id, handle) values ('00000000-0000-0000-0000-0000000000a1', 'gina');
select public.pass_set('the-website-key-0123456789abcdef', '00000000-0000-0000-0000-0000000000a3', null, 'order-hana', true);
create temp table g (id uuid, code text);
create temp table z (id uuid, code text);
grant all on g, z to anon, authenticated;

\echo '· gifts: who may do what'
set role anon;
select t.as_user(null);
select t.fails('select public.gift_start(''Fred'', null)', 'permission denied');
select t.fails('select public.my_gifts()', 'permission denied');
select t.fails('select public.gift_open(''ABCDEFGHJKLM'')', 'permission denied');
select t.ok((public.gift_peek('ABCDEFGHJKLM') ->> 'state') = 'none', 'no such gift');
select t.fails('select * from private.gifts', 'permission denied');
select t.fails('select private.gift_paid(null, ''x'', true)', 'permission denied');
reset role;
set role authenticated;
select t.as_user(null);
select t.fails('select public.gift_start(''Fred'', null)', 'signed_out');
select t.fails('select public.gift_open(''ABCDEFGHJKLM'')', 'signed_out');
select t.fails('select private.gift_paid(null, ''x'', true)', 'permission denied');
reset role;

\echo '· gifts: Gina starts one'
set role authenticated;
select t.as_user('00000000-0000-0000-0000-0000000000a1');
insert into g select (r ->> 'id')::uuid, r ->> 'code' from public.gift_start(E'  Fred\n ', repeat('Merry Christmas! ', 20)) r;
select t.ok((select code ~ '^[A-HJ-NP-Z2-9]{12}$' from g), 'a code of 12 easy letters and digits');
select t.ok(jsonb_array_length(public.my_gifts()) = 1 and (public.my_gifts() -> 0 ->> 'state') = 'unpaid', 'waiting for the payment');
select t.ok((public.my_gifts() -> 0 ->> 'for') = 'Fred', 'the name, kept plain');
select t.ok(char_length(public.my_gifts() -> 0 ->> 'note') = 160, 'the note, cut to 160');
reset role;
set role anon;
select t.as_user(null);
select t.ok((public.gift_peek((select code from g)) ->> 'state') = 'unpaid', 'not paid yet');
select t.ok(public.gift_peek((select code from g)) ->> 'note' is null, 'and nothing shown');
reset role;
set role authenticated;
select t.as_user('00000000-0000-0000-0000-0000000000a2');
select t.ok((public.gift_open((select code from g)) ->> 'how') = 'none', 'an unpaid gift opens nothing');
select t.ok(not (public.my_pass() ->> 'on')::boolean, 'Fred has no pass');
reset role;

\echo '· gifts: paid through the payment hook'
set role anon;
select t.ok((public.pass_set('the-website-key-0123456789abcdef', (select id from g), 'gina@example.com', 'order-g1', true) ->> 'how') = 'gift', 'the hook sees a gift');
select t.ok((public.pass_set('the-website-key-0123456789abcdef', (select id from g), 'gina@example.com', 'order-g1', true) ->> 'how') = 'gift', 'the same payment twice is harmless');
select t.fails('select public.pass_set(''wrong key'', (select id from g), null, ''order-g1'', false)', 'not_allowed');
reset role;
select t.ok(not exists (select 1 from private.passes where id = '00000000-0000-0000-0000-0000000000a1'), 'the giver gets nothing new');
select t.ok(not exists (select 1 from private.passes_waiting where email = 'gina@example.com'), 'nothing waits for the giver either');
set role anon;
select t.as_user(null);
select t.ok((public.gift_peek((select code from g)) ->> 'state') = 'ready', 'ready to open');
select t.ok((public.gift_peek((select code from g)) ->> 'for') = 'Fred' and (public.gift_peek((select code from g)) ->> 'from') = 'gina', 'for Fred, from @gina');
select t.ok(not (public.gift_peek((select code from g)) ->> 'have')::boolean, 'signed out: nothing about the one looking');
reset role;
set role authenticated;
select t.as_user('00000000-0000-0000-0000-0000000000a1');
select t.ok((public.my_gifts() -> 0 ->> 'state') = 'ready', 'the giver sees it ready');
select t.ok((public.gift_peek((select code from g)) ->> 'mine')::boolean, 'the giver sees it is theirs to give');
select t.ok((public.gift_open((select code from g)) ->> 'how') = 'mine', 'and can''t open it themselves');

\echo '· gifts: opening'
select t.as_user('00000000-0000-0000-0000-0000000000a3');
select t.ok((public.gift_peek((select code from g)) ->> 'have')::boolean, 'Hana has everything already');
select t.ok((public.gift_open((select code from g)) ->> 'how') = 'have', 'so it stays, to pass on');
select t.as_user('00000000-0000-0000-0000-0000000000e1');
select t.ok((public.gift_open((select code from g)) ->> 'how') = 'have', 'an admin has everything too');
select t.as_user('00000000-0000-0000-0000-0000000000a2');
select t.ok((public.gift_open('https://floofs-world.miheretab.space/gift?c=' || lower(substr((select code from g), 1, 4)) || '-' || substr((select code from g), 5, 4) || ' ' || substr((select code from g), 9)) ->> 'how') = 'opened', 'Fred opens it (the whole link, any case, dashes and spaces)');
select t.ok((public.my_pass() ->> 'on')::boolean, 'Fred has the pass');
select t.ok((public.gift_open((select code from g)) ->> 'how') = 'yours', 'opening again: it''s his already');
select t.ok((public.gift_peek((select code from g)) ->> 'yours')::boolean, 'and the link says so');
select t.as_user('00000000-0000-0000-0000-0000000000a4');
select t.ok((public.gift_open((select code from g)) ->> 'how') = 'taken', 'nobody else can open it');
select t.ok(not (public.my_pass() ->> 'on')::boolean, 'Ivo has no pass');
select t.as_user('00000000-0000-0000-0000-0000000000a1');
select t.ok((public.my_gifts() -> 0 ->> 'state') = 'opened' and public.my_gifts() -> 0 ->> 'opened' is not null, 'the giver sees it opened');
reset role;
select t.ok((select source = 'gifted' and ref = 'order-g1' from private.passes where id = '00000000-0000-0000-0000-0000000000a2'), 'kept as a gift, with its payment');

\echo '· gifts: refunds'
set role anon;
select t.ok((public.pass_set('the-website-key-0123456789abcdef', (select id from g), null, 'order-g1', false) ->> 'how') = 'ended', 'refunded');
reset role;
select t.ok((select ended_at is not null from private.passes where id = '00000000-0000-0000-0000-0000000000a2'), 'Fred''s pass ends with it');
select t.ok((select ended_at is null from private.passes where id = '00000000-0000-0000-0000-0000000000a3'), 'Hana''s own pass doesn''t');
set role anon;
select t.as_user(null);
select t.ok((public.gift_peek((select code from g)) ->> 'state') = 'refunded' and public.gift_peek((select code from g)) ->> 'note' is null, 'the link says so, without the note');
reset role;
-- a second gift, opened by Ivo, refunded with only the order to go by
delete from g;
set role authenticated;
select t.as_user('00000000-0000-0000-0000-0000000000a1');
insert into g select (r ->> 'id')::uuid, r ->> 'code' from public.gift_start(null, null) r;
reset role;
set role anon;
select public.pass_set('the-website-key-0123456789abcdef', (select id from g), 'gina@example.com', 'order-g2', true);
reset role;
set role authenticated;
select t.as_user('00000000-0000-0000-0000-0000000000a4');
select t.ok((public.gift_peek((select code from g)) ->> 'for') is null, 'a gift for nobody in particular');
select t.ok((public.gift_open((select code from g)) ->> 'how') = 'opened', 'Ivo opens it');
reset role;
set role anon;
select t.ok((public.pass_set('the-website-key-0123456789abcdef', null, null, 'order-g2', false) ->> 'how') = 'ended', 'refunded by the order alone');
reset role;
set role authenticated;
select t.as_user('00000000-0000-0000-0000-0000000000a4');
select t.ok(not (public.my_pass() ->> 'on')::boolean, 'Ivo''s pass ends');
select t.ok((public.gift_open((select code from g)) ->> 'how') = 'refunded', 'and its link says it was refunded');
reset role;

\echo '· gifts: a pass of one''s own still works the same'
set role anon;
select t.ok((public.pass_set('the-website-key-0123456789abcdef', '00000000-0000-0000-0000-0000000000a4', null, 'order-ivo', true) ->> 'how') = 'given', 'Ivo buys his own');
select t.ok((public.pass_set('the-website-key-0123456789abcdef', null, null, 'order-ivo', false) ->> 'how') = 'ended', 'and a refund of it ends it');
reset role;

\echo '· gifts: no piling up of unpaid ones'
set role authenticated;
select t.as_user('00000000-0000-0000-0000-0000000000a2');
select public.gift_start('x', null) from generate_series(1, 20);
select t.fails('select public.gift_start(''one more'', null)', 'slow_down');
reset role;
update private.gifts set created_at = now() - interval '4 days' where giver = '00000000-0000-0000-0000-0000000000a2' and paid_at is null;
set role authenticated;
select t.ok((public.gift_start('again', null) ->> 'code') is not null, 'old unpaid ones go after a few days');
select t.ok(jsonb_array_length(public.my_gifts()) = 1, 'and only the new one shows');
reset role;
select t.ok((select count(distinct code) = count(*) from private.gifts), 'every code is different');

\echo '· gifts: the admin sees them all'
set role authenticated;
select t.as_user('00000000-0000-0000-0000-0000000000a1');
insert into z select (r ->> 'id')::uuid, r ->> 'code' from public.gift_start('Zoe', 'Happy birthday!') r;
select t.fails('select public.gifts_list()', 'not_allowed');
select t.fails('select public.gifts_counts()', 'not_allowed');
reset role;
set role anon;
select t.as_user(null);
select t.fails('select public.gifts_list()', 'permission denied');
select t.fails('select public.gifts_counts()', 'permission denied');
select t.fails('select private.gift_person(''00000000-0000-0000-0000-0000000000a1'')', 'permission denied');
-- Zoe's is paid, and nobody has opened it yet
select t.ok((public.pass_set('the-website-key-0123456789abcdef', (select id from z), 'gina@example.com', 'order-g3', true) ->> 'how') = 'gift', 'Zoe''s is paid');
reset role;
set role authenticated;
select t.as_user('00000000-0000-0000-0000-0000000000e1');
select t.ok((public.gifts_counts() ->> 'given')::int = 1, 'given: one kept (two were refunded)');
select t.ok((public.gifts_counts() ->> 'refunded')::int = 2, 'refunded: two');
select t.ok((public.gifts_counts() ->> 'waiting')::int = 1 and (public.gifts_counts() ->> 'opened')::int = 0, 'one not opened yet, none opened and kept');
select t.ok((public.gifts_counts() ->> 'unpaid')::int >= 1 and (public.gifts_counts() ->> 'givers')::int = 1, 'started and never paid; one person gave');
select t.ok(jsonb_array_length(public.gifts_list()) = 3, 'every paid gift');
select t.ok((public.gifts_list() -> 0 ->> 'for') = 'Zoe' and (public.gifts_list() -> 0 ->> 'state') = 'ready', 'newest first: Zoe''s, not opened yet');
select t.ok((public.gifts_list() -> 0 -> 'from' ->> 'email') = 'gina@example.com' and (public.gifts_list() -> 0 -> 'from' ->> 'handle') = 'gina', 'from Gina, by email and Floofs name');
select t.ok(public.gifts_list() -> 0 -> 'to' = 'null'::jsonb and (public.gifts_list() -> 0 ->> 'ref') = 'order-g3', 'nobody opened it; its payment');
select t.ok(jsonb_array_length(public.gifts_list(null, 'refunded')) = 2, 'only the refunded');
select t.ok((select bool_or(x -> 'to' ->> 'email' = 'fred@example.com') from jsonb_array_elements(public.gifts_list(null, 'refunded')) x), 'who opened them');
select t.ok(jsonb_array_length(public.gifts_list(null, 'unpaid')) >= 1, 'the ones never paid');
select t.ok(jsonb_array_length(public.gifts_list('ZOE')) = 1, 'found by who it''s for');
select t.ok(jsonb_array_length(public.gifts_list('ivo@')) = 1, 'found by who opened it');
select t.ok(jsonb_array_length(public.gifts_list('gina')) = 3, 'found by who gave them');
select t.ok(jsonb_array_length(public.gifts_list(
  substr((select code from z), 1, 4) || '-' || lower(substr((select code from z), 5)))) = 1, 'found by its code, as typed');
select t.ok(jsonb_array_length(public.gifts_list(null, 'all', 1, 1)) = 1 and (public.gifts_list(null, 'all', 1, 1) -> 0 ->> 'for') is distinct from 'Zoe', 'a page at a time');
reset role;

\echo '· gifts: an account that goes takes its gifts'
delete from auth.users where id = '00000000-0000-0000-0000-0000000000a2';
select t.ok(not exists (select 1 from private.gifts where giver = '00000000-0000-0000-0000-0000000000a2'), 'its gifts are gone');
