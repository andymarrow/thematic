-- Tests for battle.sql. Run through run.sh, after test.sql (it uses the t schema from there).
\set ON_ERROR_STOP 1
\set QUIET 1
set client_min_messages = warning;

\echo '· the same battles as the phone'
create table t.battles (no integer primary key, seed bigint, a jsonb, b jsonb, winner integer, rounds integer, md5 text, log text);
\ir battles.sql
select clock_timestamp() as t0 \gset
do $$
declare x record; got text;
begin
  for x in select * from t.battles order by no loop
    got := private.battle_sim(x.seed, x.a, x.b);
    if md5(got) <> x.md5 then
      raise exception 'FAILED: battle % (seed %) plays differently on the server%', x.no, x.seed,
        case when x.log is not null then E'\n  phone:  ' || x.log else '' end || E'\n  server: ' || got;
    end if;
    if (got::jsonb -> -1 ->> 'w')::int <> x.winner or (got::jsonb -> -1 ->> 'r')::int <> x.rounds then
      raise exception 'FAILED: battle % ends differently', x.no;
    end if;
  end loop;
end $$;
select round(extract(epoch from clock_timestamp() - :'t0'::timestamptz) * 1000 / 300, 1) as ms \gset
\echo '  300 battles match,' :ms 'ms each'
select t.fails('select private.battle_sim(1, ''[]'', ''[{"kind":"wild.toffee"}]'')', 'bad_team');
select t.fails('select private.battle_sim(1, ''[{"kind":"nobody"}]'', ''[{"kind":"wild.toffee"}]'')', 'bad_team');
select t.ok((select count(*) from private.species s left join private.moves m on m.id = s.move where m.id is null) = 0,
            'every creature has a power');
select t.ok(private.team_score('[{"kind":"wild.toffee","form":0,"gold":false},{"kind":"wild.nimbus","form":2,"gold":true},{"kind":"wild.skye","form":1,"gold":false}]')
            = 100 + 122 + 112, 'team score');

insert into auth.users (id) values
  ('00000000-0000-0000-0000-00000000000e'), ('00000000-0000-0000-0000-00000000000f'),
  ('00000000-0000-0000-0000-000000000010');
insert into private.profiles (id, handle, boxes) values
  ('00000000-0000-0000-0000-00000000000e', 'eve', 0),
  ('00000000-0000-0000-0000-00000000000f', 'fay', 0),
  ('00000000-0000-0000-0000-000000000010', null, 0);
insert into private.creatures (owner, kind, serial) values
  ('00000000-0000-0000-0000-00000000000e', 'wild.toffee', 9001), ('00000000-0000-0000-0000-00000000000e', 'wild.smudge', 9001),
  ('00000000-0000-0000-0000-00000000000e', 'wild.pretzel', 9001), ('00000000-0000-0000-0000-00000000000e', 'wild.inky', 9001),
  ('00000000-0000-0000-0000-00000000000f', 'wild.hazel', 9001), ('00000000-0000-0000-0000-00000000000f', 'wild.domino', 9001),
  ('00000000-0000-0000-0000-00000000000f', 'wild.button', 9001),
  ('00000000-0000-0000-0000-000000000010', 'wild.otis', 9001), ('00000000-0000-0000-0000-000000000010', 'wild.acorn', 9001),
  ('00000000-0000-0000-0000-000000000010', 'wild.clem', 9001);
select array_agg(id order by id)::text as eve3 from (select id from private.creatures
  where owner = '00000000-0000-0000-0000-00000000000e' order by id limit 3) x \gset
select array_agg(id order by id)::text as fay3 from private.creatures where owner = '00000000-0000-0000-0000-00000000000f' \gset
select array_agg(id order by id)::text as gus3 from private.creatures where owner = '00000000-0000-0000-0000-000000000010' \gset

\echo '· locked doors'
set role anon;
select t.fails('select public.battle_find(''{1,2,3}'')', 'permission denied');
select t.fails('select public.battle_start(gen_random_uuid())', 'permission denied');
select t.fails('select public.my_battles()', 'permission denied');
reset role;
set role authenticated;
select t.as_user('00000000-0000-0000-0000-00000000000e');
select t.fails('select private.battle_sim(1, ''[]'', ''[]'')', 'permission denied');
select t.fails('select private.fight(null, null, null, null, false, false)', 'permission denied');
select t.fails('select private.wild_team(300)', 'permission denied');
select t.fails('select * from private.battles', 'permission denied');
select t.fails('select * from private.teams', 'permission denied');
select t.fails('update private.moves set mult = 9', 'permission denied');

\echo '· picking three'
select t.fails('select public.battle_find(''{}'')', 'need_three');
select t.fails(format('select public.battle_find(%L)', (:'eve3'::bigint[])[1:2]), 'need_three');
select t.fails(format('select public.battle_find(%L)', array[(:'eve3'::bigint[])[1], (:'eve3'::bigint[])[1], (:'eve3'::bigint[])[2]]), 'need_three');
select t.fails(format('select public.battle_find(%L)', :'fay3'), 'not_yours');
select t.as_user('00000000-0000-0000-0000-000000000010');
select t.fails(format('select public.battle_find(%L)', :'gus3'), 'need_name');

\echo '· a wild team when nobody fits'
select t.as_user('00000000-0000-0000-0000-00000000000e');
select public.battle_find(:'eve3') as found \gset
select t.ok((:'found'::jsonb -> 'foe' ->> 'wild')::boolean, 'nobody else has a team yet');
select t.ok(jsonb_array_length(:'found'::jsonb -> 'foe' -> 'team') = 3, 'three wild ones');
select t.ok((:'found'::jsonb ->> 'chance')::float between 0.4 and 0.7, 'a fair match');
select public.battle_start((:'found'::jsonb ->> 'token')::uuid) as fought \gset
select t.ok(:'fought'::jsonb -> 'log' -> -1 ->> 'k' = 'end', 'the battle ends');
select t.ok((:'fought'::jsonb -> 'log' -> 0 ->> 'k') = 'in', 'and starts with the first two');
select t.ok((:'fought'::jsonb ->> 'won')::boolean = ((:'fought'::jsonb -> 'log' -> -1 ->> 'w') = '0'), 'won matches the log');
select t.fails(format('select public.battle_start(%L)', :'found'::jsonb ->> 'token'), 'gone');
select t.fails('select public.battle_start(gen_random_uuid())', 'gone');

\echo '· one box for the first win in a while'
select count(public.battle_start((public.battle_find(:'eve3') ->> 'token')::uuid)) from generate_series(1, 12);
reset role;
select t.ok((select count(*) from private.battles where a = '00000000-0000-0000-0000-00000000000e') = 13, 'thirteen battles');
select t.ok((select count(*) from private.battles where a = '00000000-0000-0000-0000-00000000000e' and reward = 'box') = 1, 'one box');
select t.ok((select boxes from private.profiles where handle = 'eve') = 1, 'and it is there to open');
select t.ok((select count(*) from private.battles where a = '00000000-0000-0000-0000-00000000000e' and winner = 0) between 3 and 12,
            'wins some, loses some');
select t.ok((select count(*) from private.battle_offers) = 0, 'no offers left behind');
select t.ok((select score from private.teams where owner = '00000000-0000-0000-0000-00000000000e') = 300, 'team kept');

\echo '· meeting a player''s team'
set role authenticated;
select t.as_user('00000000-0000-0000-0000-00000000000f');
select public.battle_find(:'fay3') as found \gset
select t.ok(:'found'::jsonb -> 'foe' ->> 'handle' = 'eve', 'meets eve''s team');
select t.ok(not (:'found'::jsonb -> 'foe' ->> 'wild')::boolean, 'not a wild one');
select public.battle_start((:'found'::jsonb ->> 'token')::uuid) as fought \gset
reset role;
select t.ok((select wins + losses from private.teams where owner = '00000000-0000-0000-0000-00000000000e') = 1, 'eve hears how it went');
set role authenticated;
select t.as_user('00000000-0000-0000-0000-00000000000e');
select t.ok((select count(*) from jsonb_array_elements(public.my_battles() -> 'battles') x where (x ->> 'away')::boolean) = 1,
            'in eve''s list as a battle while away');
select t.ok(public.battle_log((:'fought'::jsonb ->> 'id')::bigint) ->> 'left' = '1', 'eve watches it from her side');

\echo '· friendly battles'
select t.fails('select public.battle_friend(''fay'', ''' || :'eve3' || ''')', 'not_friends');
reset role;
insert into private.friends (a, b, asked_by, accepted_at) values
  ('00000000-0000-0000-0000-00000000000e', '00000000-0000-0000-0000-00000000000f', '00000000-0000-0000-0000-00000000000e', now());
update private.profiles set handle = 'gus' where id = '00000000-0000-0000-0000-000000000010';
insert into private.friends (a, b, asked_by, accepted_at) values
  ('00000000-0000-0000-0000-00000000000e', '00000000-0000-0000-0000-000000000010', '00000000-0000-0000-0000-00000000000e', now());
update private.profiles set boxes = 0 where handle = 'eve';
set role authenticated;
select t.as_user('00000000-0000-0000-0000-00000000000e');
select t.fails('select public.battle_friend(''gus'', ''' || :'eve3' || ''')', 'no_team');
select public.battle_friend('fay', :'eve3') as fought \gset
select t.ok(:'fought'::jsonb -> 'foe' ->> 'handle' = 'fay', 'against fay''s team');
select t.ok(:'fought'::jsonb ->> 'reward' is null, 'nothing to win');
select t.ok((public.me() ->> 'boxes')::int = 0, 'no box');
select t.as_user('00000000-0000-0000-0000-00000000000f');
select t.ok((public.battle_find(:'fay3') -> 'foe' ->> 'wild')::boolean, 'friends never meet in ranked battles');
select t.as_user('00000000-0000-0000-0000-000000000010');
select t.fails('select public.battle_log(' || (:'fought'::jsonb ->> 'id') || ')', 'not_found');

\echo '· rest after forty'
reset role;
insert into private.battles (a, a_picks, b_picks, seed, log, winner, rounds)
  select '00000000-0000-0000-0000-000000000010', '[]', '[]', 1, '[]', 0, 1 from generate_series(1, 40);
set role authenticated;
select t.as_user('00000000-0000-0000-0000-000000000010');
select t.fails(format('select public.battle_find(%L)', :'gus3'), 'tired');

\echo '· offers keep ten minutes'
select t.as_user('00000000-0000-0000-0000-00000000000f');
select public.battle_find(:'fay3') ->> 'token' as tok \gset
reset role;
update private.battle_offers set created_at = now() - interval '11 minutes';
set role authenticated;
select t.as_user('00000000-0000-0000-0000-00000000000f');
select t.fails(format('select public.battle_start(%L)', :'tok'), 'gone');

\echo '· a traded creature can''t fight for its old owner'
select public.battle_find(:'fay3') ->> 'token' as tok \gset
reset role;
update private.creatures set owner = '00000000-0000-0000-0000-00000000000e' where id = (:'fay3'::bigint[])[1];
set role authenticated;
select t.as_user('00000000-0000-0000-0000-00000000000f');
select t.fails(format('select public.battle_start(%L)', :'tok'), 'not_yours');

\echo '· leaving'
select t.as_user('00000000-0000-0000-0000-00000000000e');
select public.delete_me();
reset role;
select t.ok(not exists (select 1 from private.battles where a = '00000000-0000-0000-0000-00000000000e'), 'eve''s battles go');
select t.ok(not exists (select 1 from private.teams where owner = '00000000-0000-0000-0000-00000000000e'), 'and her team');
select t.ok(exists (select 1 from private.battles where a = '00000000-0000-0000-0000-00000000000f' and b is null), 'fay keeps hers');
