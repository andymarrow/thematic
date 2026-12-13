-- Tests for collect.sql. Run through run.sh.
\set ON_ERROR_STOP 1
\set QUIET 1
set client_min_messages = warning;

create schema t;
grant usage on schema t to anon, authenticated;

create function t.ok(cond boolean, what text) returns void language plpgsql as $$
begin
  if not coalesce(cond, false) then raise exception 'FAILED: %', what; end if;
end $$;

-- Runs q and checks that it fails with a message starting with want.
create function t.fails(q text, want text) returns void language plpgsql as $$
declare got text;
begin
  begin
    execute q;
  exception when others then
    got := sqlerrm;
  end;
  if got is null then raise exception 'FAILED: expected "%" from %', want, q; end if;
  if got not like want || '%' then raise exception 'FAILED: expected "%" but got "%" from %', want, got, q; end if;
end $$;

create function t.as_user(u uuid) returns void language plpgsql as $$
begin
  perform set_config('request.jwt.claim.sub', coalesce(u::text, ''), false);
end $$;
grant execute on all functions in schema t to anon, authenticated;

insert into auth.users (id) values
  ('00000000-0000-0000-0000-00000000000a'), ('00000000-0000-0000-0000-00000000000b'),
  ('00000000-0000-0000-0000-00000000000c'), ('00000000-0000-0000-0000-00000000000d');

\echo '· locked doors'
set role anon;
select t.fails('select public.me()', 'permission denied');
select t.fails('select public.open_box()', 'permission denied');
select t.fails('select * from private.profiles', 'permission denied');
select t.fails('select private.dice(10)', 'permission denied');
select t.fails('select public.collection_of(''nobody'')', 'not_found');
reset role;

set role authenticated;
select t.as_user(null);
select t.fails('select public.me()', 'signed_out');
select t.as_user('00000000-0000-0000-0000-00000000000a');
select t.fails('select * from private.creatures', 'permission denied');
select t.fails('update private.profiles set boxes = 99', 'permission denied');
select t.fails('insert into private.creatures (owner, kind, serial) values (auth.uid(), ''wild.nimbus'', 1)', 'permission denied');
select t.fails('select private.befriend(auth.uid(), auth.uid())', 'permission denied');
select t.fails('select private.me_row()', 'permission denied');

\echo '· first visit: three boxes'
select t.ok((public.me() ->> 'boxes')::int = 3, 'three boxes to start');
select t.ok(public.me() ->> 'handle' is null, 'no name yet');
select t.ok((public.open_box() ->> 'new')::boolean, 'first creature is new');
select public.open_box();
select t.ok((public.me() ->> 'boxes')::int = 1, 'one left');
select t.ok(public.me() ->> 'next_box' is not null, 'timer running');
select public.open_box();
select t.fails('select public.open_box()', 'no_boxes');
select t.ok(jsonb_array_length(public.my_creatures()) = 3, 'three creatures');

\echo '· names'
select t.fails('select public.claim_handle(''ab'')', 'bad_name');
select t.fails('select public.claim_handle(''Has Space'')', 'bad_name');
select t.fails('select public.claim_handle(''admin'')', 'bad_name');
select t.fails('select public.claim_handle(''xxfuckxx'')', 'bad_name');
select t.ok(public.claim_handle(' Ann ') ->> 'handle' = 'ann', 'name is trimmed and lowered');
select t.fails('select public.claim_handle(''ann2'')', 'wait');
select t.as_user('00000000-0000-0000-0000-00000000000b');
select t.fails('select public.claim_handle(''ann'')', 'taken');
select public.claim_handle('bob');

\echo '· free boxes come back every 12 hours, up to three'
reset role;
update private.profiles set boxes = 0, box_clock = now() - interval '25 hours' where handle = 'ann';
set role authenticated;
select t.as_user('00000000-0000-0000-0000-00000000000a');
select t.ok((public.me() ->> 'boxes')::int = 2, 'two boxes after 25 hours');
select t.ok((public.me() ->> 'next_box')::timestamptz between now() + interval '10 hours' and now() + interval '12 hours',
            'next box keeps the leftover hour');
reset role;
update private.profiles set boxes = 0, box_clock = now() - interval '100 hours' where handle = 'ann';
set role authenticated;
select t.ok((public.me() ->> 'boxes')::int = 3, 'never more than three');
select t.ok(public.me() ->> 'next_box' is null, 'timer stops when full');
select public.open_box();
select t.ok((public.me() ->> 'next_box')::timestamptz > now() + interval '11 hours', 'timer starts when one is opened');

\echo '· sure things'
reset role;
update private.profiles set boxes = 1, since_epic = 11 where handle = 'ann';
set role authenticated;
select t.ok((public.open_box() ->> 'tier')::int >= 2, 'twelfth box is epic or better');
reset role;
update private.profiles set boxes = 1, since_secret = 49 where handle = 'ann';
set role authenticated;
select t.ok((public.open_box() ->> 'tier')::int = 3, 'fiftieth box is a secret');
select t.ok((public.me() ->> 'secret_within')::int = 50, 'secret count restarts');

\echo '· odds over 6000 boxes'
reset role;
update private.profiles set boxes = 6000 where handle = 'bob';
set role authenticated;
select t.as_user('00000000-0000-0000-0000-00000000000b');
do $$ begin for i in 1..6000 loop perform public.open_box(); end loop; end $$;
reset role;
create temp table odds as
  select s.tier, count(*)::numeric / 6000 as share, sum(c.gold::int) as gold
  from private.creatures c join private.species s using (kind)
  join private.profiles p on p.id = c.owner where p.handle = 'bob' group by s.tier;
select string_agg(tier || ': ' || round(share * 100, 1) || '%', '  ' order by tier) as odds_line from odds \gset
\echo '  ' :odds_line
-- With the sure things: common ≈ 53%, rare ≈ 29%, epic ≈ 15%, secret ≈ 3%.
select t.ok((select share from odds where tier = 0) between 0.48 and 0.59, 'common share');
select t.ok((select share from odds where tier = 1) between 0.25 and 0.33, 'rare share');
select t.ok((select share from odds where tier = 2) between 0.12 and 0.19, 'epic share');
select t.ok((select share from odds where tier = 3) between 0.020 and 0.045, 'secret share');
select t.ok((select sum(gold) from odds) between 90 and 220, 'about one in forty golden');
select t.ok((select bool_and(found = (select count(*) from private.creatures c where c.kind = s.kind))
             from private.species s), 'serial counters match');
select t.ok((select count(distinct serial) = count(*) from private.creatures where kind = 'wild.toffee'),
            'serials are unique');
select t.ok((select count(distinct c.kind) from private.creatures c join private.species s using (kind)
             join private.profiles p on p.id = c.owner where p.handle = 'bob' and s.tier >= 1)
             = (select count(*) from private.species where tier >= 1),
            'every rare, epic and secret found');
reset role;
update private.profiles set boxes = 0 where handle = 'bob';

\echo '· growing'
set role authenticated;
select t.as_user('00000000-0000-0000-0000-00000000000a');
reset role;
insert into private.creatures (owner, kind, serial, finder)
  select id, 'wild.acorn', 900, id from private.profiles where handle = 'ann';
create temp table pick as
  select (select c.id from private.creatures c where c.serial = 900) as common,
         (select c.id from private.creatures c join private.species s using (kind)
          join private.profiles p on p.id = c.owner where p.handle = 'ann' and s.tier = 3 limit 1) as secret;
grant select on pick to authenticated;
set role authenticated;
select t.fails('select public.grow((select common from pick))', 'too_soon');
reset role;
update private.creatures set got_at = now() - interval '3 days' where id in (select common from pick union select secret from pick);
set role authenticated;
select t.ok((public.grow((select common from pick)) ->> 'form')::int = 1, 'little to grown');
select t.fails('select public.grow((select common from pick))', 'max');
select t.ok((public.grow((select secret from pick)) ->> 'form')::int = 1, 'secret to grown');
select t.fails('select public.grow((select secret from pick))', 'too_soon');
reset role;
update private.creatures set got_at = now() - interval '8 days' where id = (select secret from pick);
set role authenticated;
select t.ok((public.grow((select secret from pick)) ->> 'form')::int = 2, 'grown to mighty');
select t.as_user('00000000-0000-0000-0000-00000000000b');
select t.fails('select public.grow((select common from pick))', 'not_yours');

\echo '· friends'
select t.as_user('00000000-0000-0000-0000-00000000000c');
select t.fails('select public.friend_ask(''ann'')', 'need_name');
select public.claim_handle('cat');
select t.fails('select public.friend_ask(''cat'')', 'not_found');
select t.fails('select public.friend_ask(''nobody'')', 'not_found');
select t.as_user('00000000-0000-0000-0000-00000000000a');
select t.ok(public.friend_ask('bob') -> 0 ->> 'state' = 'asked', 'ann asked bob');
select t.as_user('00000000-0000-0000-0000-00000000000b');
select t.ok((public.me() ->> 'asks')::int = 1, 'bob sees one ask');
select t.ok(public.friends() -> 0 ->> 'state' = 'asks_you', 'bob is asked');
select t.ok(public.friend_answer('ann', true) -> 0 ->> 'state' = 'friend', 'bob says yes');
select t.ok((public.me() ->> 'boxes')::int = 1, 'bob got a box for a new friend');
select t.as_user('00000000-0000-0000-0000-00000000000a');
select t.ok(public.friends() -> 0 ->> 'state' = 'friend', 'ann sees bob as a friend');
select t.fails('select public.friend_answer(''bob'', true)', 'gone');
-- Asking someone who already asked you is a yes.
select t.as_user('00000000-0000-0000-0000-00000000000c');
select public.friend_ask('bob');
select t.as_user('00000000-0000-0000-0000-00000000000b');
select t.ok((select count(*) from jsonb_array_elements(public.friend_ask('cat')) e where e ->> 'state' = 'friend') = 2,
            'asking back is a yes');

\echo '· sharing'
reset role;
set role anon;
select t.as_user(null);
select t.ok(jsonb_array_length(public.collection_of('ann') -> 'creatures') >= 5, 'anyone can see a shared collection');
set role authenticated;
select t.as_user('00000000-0000-0000-0000-00000000000a');
select public.set_public(false);
set role anon;
select t.as_user(null);
select t.fails('select public.collection_of(''ann'')', 'private');
set role authenticated;
select t.as_user('00000000-0000-0000-0000-00000000000b');
select t.ok(public.collection_of('ann') ->> 'handle' = 'ann', 'friends still see it');
select t.as_user('00000000-0000-0000-0000-00000000000c');
select t.fails('select public.collection_of(''ann'')', 'private');
select t.as_user('00000000-0000-0000-0000-00000000000a');
select public.set_public(true);

\echo '· blocking'
select t.as_user('00000000-0000-0000-0000-00000000000c');
select public.friend_ask('ann');
select t.as_user('00000000-0000-0000-0000-00000000000a');
select t.ok(public.block('cat') = '["cat"]'::jsonb, 'ann blocks cat');
select t.ok(jsonb_array_length(public.friends()) = 1, 'the ask from cat is gone');
select t.as_user('00000000-0000-0000-0000-00000000000c');
select t.fails('select public.friend_ask(''ann'')', 'not_found');
select t.fails('select public.collection_of(''ann'')', 'not_found');
select public.report('ann', 'rude name');
select t.as_user('00000000-0000-0000-0000-00000000000a');
select t.ok(public.unblock('cat') = '[]'::jsonb, 'ann unblocks cat');
reset role;
select t.ok((select count(*) from private.reports) = 1, 'report saved');

\echo '· trades'
-- Give ann and bob one fresh creature of each tier to trade with.
create temp table kit as
  with x as (select p.handle, s.tier, s.kind, row_number() over (partition by p.handle, s.tier order by s.kind) as n
             from private.profiles p cross join private.species s where p.handle in ('ann', 'bob'))
  select handle, tier, kind from x where n = case when handle = 'ann' then 1 else 2 end;
insert into private.creatures (owner, kind, serial, finder, got_at)
  select p.id, k.kind, 1000 + k.tier, p.id, now() - interval '30 days'
  from kit k join private.profiles p using (handle);
create temp table tc as
  select p.handle, s.tier, max(c.id) as id from private.creatures c join private.species s using (kind)
  join private.profiles p on p.id = c.owner where c.serial >= 1000 group by p.handle, s.tier;
grant select on tc to authenticated;
create function t.c(h text, tier int) returns bigint language sql as $$ select id from tc where handle = h and tc.tier = c.tier $$;
grant execute on function t.c(text, int) to authenticated;

set role authenticated;
select t.as_user('00000000-0000-0000-0000-00000000000a');
select t.fails('select public.trade_offer(t.c(''bob'', 0), t.c(''ann'', 0))', 'not_yours');
select t.fails('select public.trade_offer(t.c(''ann'', 0), t.c(''bob'', 1))', 'tier');
select t.fails('select public.trade_offer(t.c(''ann'', 2), t.c(''bob'', 2))', 'too_new');
select t.ok(public.trade_offer(t.c('ann', 0), t.c('bob', 0)) ->> 'status' = 'open', 'ann offers a common');
select t.fails('select public.trade_offer(t.c(''ann'', 0), t.c(''bob'', 0))', 'offered');
select t.ok((public.my_creatures() @> jsonb_build_array(jsonb_build_object('id', t.c('ann', 0), 'offered', true))), 'shown as offered');
select t.as_user('00000000-0000-0000-0000-00000000000c');
select public.open_box();
select t.fails('select public.trade_offer((select (public.my_creatures() -> 0 ->> ''id'')::bigint), t.c(''ann'', 1))', 'not_friends');
select t.as_user('00000000-0000-0000-0000-00000000000b');
select t.ok((public.me() ->> 'offers')::int = 1, 'bob sees the offer');
select t.fails('select public.trade_cancel((select (public.my_trades() -> 0 ->> ''id'')::bigint))', 'gone');
select t.ok(public.trade_answer((public.my_trades() -> 0 ->> 'id')::bigint, true) ->> 'status' = 'done', 'bob says yes');
reset role;
select t.ok((select p.handle from private.creatures c join private.profiles p on p.id = c.owner
             where c.id = (select id from tc where handle = 'ann' and tier = 0)) = 'bob', 'ann''s creature went to bob');
select t.ok((select p.handle from private.creatures c join private.profiles p on p.id = c.owner
             where c.id = (select id from tc where handle = 'bob' and tier = 0)) = 'ann', 'bob''s creature went to ann');
set role authenticated;
select t.as_user('00000000-0000-0000-0000-00000000000a');
select t.fails('select public.trade_offer(t.c(''bob'', 0), t.c(''ann'', 0))', 'resting');
-- Traded creatures rest for a week.
reset role;
create temp table rest as select (select id from tc where handle = 'bob' and tier = 0) as mine;  -- now ann's
grant select on rest to authenticated;
insert into private.creatures (owner, kind, serial, finder, got_at)
  select p.id, 'wild.toffee', 2000, p.id, now() - interval '30 days' from private.profiles p where p.handle = 'bob';
set role authenticated;
reset role;
create temp table fresh_bob as select max(c.id) as id from private.creatures c where c.serial = 2000;
grant select on fresh_bob to authenticated;
set role authenticated;
select t.fails('select public.trade_offer((select mine from rest), (select id from fresh_bob))', 'resting');

-- Declining, cancelling and running out of time.
select t.ok(public.trade_offer(t.c('ann', 1), t.c('bob', 1)) ->> 'status' = 'open', 'ann offers a rare');
select t.as_user('00000000-0000-0000-0000-00000000000b');
select t.ok(public.trade_answer((public.my_trades() -> 0 ->> 'id')::bigint, false) ->> 'status' = 'declined', 'bob says no');
select t.as_user('00000000-0000-0000-0000-00000000000a');
select t.ok(public.trade_offer(t.c('ann', 1), t.c('bob', 1)) ->> 'status' = 'open', 'ann asks again');
select t.ok(public.trade_cancel((public.my_trades() -> 0 ->> 'id')::bigint) ->> 'status' = 'cancelled', 'ann takes it back');
select t.ok(public.trade_offer(t.c('ann', 1), t.c('bob', 1)) ->> 'status' = 'open', 'and asks once more');
reset role;
update private.trades set created_at = now() - interval '4 days' where status = 'open';
set role authenticated;
select t.ok(public.my_trades() -> 0 ->> 'status' = 'expired', 'offers wait three days');
select t.as_user('00000000-0000-0000-0000-00000000000b');
select t.fails('select public.trade_answer((public.my_trades() -> 0 ->> ''id'')::bigint, true)', 'gone');

-- Epic and secret trades: a day of friendship, one a day, and a secret moves once.
reset role;
update private.friends set accepted_at = now() - interval '2 days';
set role authenticated;
select t.as_user('00000000-0000-0000-0000-00000000000a');
select public.trade_offer(t.c('ann', 2), t.c('bob', 2));
select public.trade_offer(t.c('ann', 3), t.c('bob', 3));
select t.as_user('00000000-0000-0000-0000-00000000000b');
select t.ok(public.trade_answer((select (e ->> 'id')::bigint from jsonb_array_elements(public.my_trades()) e
                                 where (e -> 'give' ->> 'tier')::int = 3 and e ->> 'status' = 'open'), true) ->> 'status' = 'done',
            'secret swapped');
select t.fails('select public.trade_answer((select (e ->> ''id'')::bigint from jsonb_array_elements(public.my_trades()) e
                where (e -> ''give'' ->> ''tier'')::int = 2 and e ->> ''status'' = ''open''), true)', 'limit');
reset role;
update private.creatures set got_at = now() - interval '8 days' where id in (select id from tc where tier = 3);
update private.trades set decided_at = now() - interval '2 days' where status = 'done';
set role authenticated;
-- Still bob: his secret came from ann and has moved once already.
select t.fails('select public.trade_offer(t.c(''ann'', 3), t.c(''bob'', 3))', 'once');
select t.as_user('00000000-0000-0000-0000-00000000000a');
select public.trade_cancel((select (e ->> 'id')::bigint from jsonb_array_elements(public.my_trades()) e where e ->> 'status' = 'open'));

-- Five open offers at most.
reset role;
insert into private.creatures (owner, kind, serial, finder, got_at)
  select p.id, 'wild.clem', 3000 + g, p.id, now() - interval '30 days'
  from private.profiles p, generate_series(1, 7) g where p.handle in ('ann', 'bob');
create temp table many as
  select p.handle, array_agg(c.id order by c.id) as ids from private.creatures c join private.profiles p on p.id = c.owner
  where c.serial > 3000 group by p.handle;
grant select on many to authenticated;
set role authenticated;
select t.as_user('00000000-0000-0000-0000-00000000000a');
select public.trade_offer((select ids[i] from many where handle = 'ann'), (select ids[i] from many where handle = 'bob'))
from generate_series(1, 4) i;
-- A second offer for bob's first creature.
select public.trade_offer((select ids[5] from many where handle = 'ann'), (select ids[1] from many where handle = 'bob'));
select t.fails('select public.trade_offer((select ids[6] from many where handle = ''ann''), (select ids[6] from many where handle = ''bob''))', 'limit');
-- Once that creature is traded, the other offer for it goes away.
select t.as_user('00000000-0000-0000-0000-00000000000b');
select public.trade_answer((select (e ->> 'id')::bigint from jsonb_array_elements(public.my_trades()) e
                            where e ->> 'status' = 'open' order by (e ->> 'id')::bigint limit 1), true);
select t.ok((select count(*) from jsonb_array_elements(public.my_trades()) e where e ->> 'status' = 'open') = 3, 'three still open');
select t.ok((select count(*) from jsonb_array_elements(public.my_trades()) e where e ->> 'status' = 'gone') = 1, 'the other offer is gone');

\echo '· leaving'
select t.as_user('00000000-0000-0000-0000-00000000000c');
select public.delete_me();
reset role;
select t.ok(not exists (select 1 from auth.users where id = '00000000-0000-0000-0000-00000000000c'), 'account gone');
select t.ok(not exists (select 1 from private.profiles where handle = 'cat'), 'profile gone');
select t.ok(not exists (select 1 from private.creatures where owner = '00000000-0000-0000-0000-00000000000c'), 'creatures gone');
select t.ok(not exists (select 1 from private.friends where a = '00000000-0000-0000-0000-00000000000c' or b = '00000000-0000-0000-0000-00000000000c'), 'friendships gone');
select t.ok((select who from private.reports limit 1) is null, 'reports stay without a name');
