-- Tests for insights.sql. Run through run.sh, after the other tests (players a–d, admin e1, e3 "later_gator").
\set ON_ERROR_STOP 1
\set QUIET 1
set client_min_messages = warning;

\echo '· checking in'
set role anon;
select t.as_user(null);
select t.fails('select public.app_ping(null)', 'bad_phone');
select public.app_ping('11111111-1111-1111-1111-111111111111', 'open', '0.8.5',
  '[{"m":"midnight.luna","p":"midnight"},{"m":"wild.nimbus","p":"tier.rare"},{"m":"bad one","p":"x"},"junk",{"p":"no-member"}]',
  'sweet', 'samsung', 'SM-A515F', 34, true);
select public.app_ping('11111111-1111-1111-1111-111111111111', 'open', '0.8.5', '[]', null, null, null, null, false);
select public.app_ping('11111111-1111-1111-1111-111111111111', 'out');
-- odd input is cut down, not refused
select public.app_ping('22222222-2222-2222-2222-222222222222', 'open', repeat('v', 99), '"not a list"', repeat('l', 99),
  repeat('m', 99), repeat('n', 99), 5000, null);
select t.fails('select * from private.phones', 'permission denied');
select t.fails('select * from private.app_days', 'permission denied');
select t.fails('select public.insights_overview()', 'permission denied');
select t.fails('select public.insights_people()', 'permission denied');
select t.fails('select public.insights_person(''00000000-0000-0000-0000-00000000000a'')', 'permission denied');
reset role;

select t.ok((select opens from private.app_days where device = '11111111-1111-1111-1111-111111111111') = 2, 'two opens counted');
select t.ok((select live from private.app_days where device = '11111111-1111-1111-1111-111111111111'), 'out on the phone');
select t.ok((select squad from private.phones where device = '11111111-1111-1111-1111-111111111111')
            = '[{"m":"midnight.luna","p":"midnight"},{"m":"wild.nimbus","p":"tier.rare"}]'::jsonb, 'only clean squad entries kept, and an empty squad keeps the last');
select t.ok((select ver = '0.8.5' and look = 'sweet' and maker = 'samsung' and sdk = 34
             from private.phones where device = '11111111-1111-1111-1111-111111111111'), 'phone details kept');
select t.ok((select char_length(ver) = 24 and char_length(look) = 24 and char_length(maker) = 40 and char_length(model) = 60
                    and sdk is null and squad = '[]'::jsonb
             from private.phones where device = '22222222-2222-2222-2222-222222222222'), 'long values cut, nonsense dropped');

-- signed in: the phone and the day carry the account
set role authenticated;
select t.as_user('00000000-0000-0000-0000-00000000000a');
select public.app_ping('33333333-3333-3333-3333-333333333333', 'open', '0.8.5',
  '[{"m":"midnight.luna","p":"midnight"},{"m":"catcafe.mocha","p":"catcafe"}]', 'arcade', 'Google', 'Pixel 8', 35, true);
select t.as_user('00000000-0000-0000-0000-00000000000b');
select public.app_ping('44444444-4444-4444-4444-444444444444', 'open', '0.8.4',
  '[{"m":"catcafe.mocha","p":"catcafe"}]', 'sweet', 'Google', 'Pixel 7', 34, false);
-- someone who isn't an admin can't read
select t.fails('select public.insights_overview()', 'not_allowed');
select t.fails('select public.insights_people()', 'not_allowed');
select t.fails('select public.insights_person(''00000000-0000-0000-0000-00000000000a'')', 'not_allowed');
reset role;
select t.ok((select who = '00000000-0000-0000-0000-00000000000a' from private.phones where device = '33333333-3333-3333-3333-333333333333'), 'phone kept with the account');
-- an earlier day, so there is something to compare
insert into private.app_days (day, device, who, opens, live, squad, look, ver)
values (private.utc_today() - 3, '33333333-3333-3333-3333-333333333333', '00000000-0000-0000-0000-00000000000a', 4, true,
        '[{"m":"midnight.luna","p":"midnight"}]', 'arcade', '0.8.4');

\echo '· website visits'
set role anon;
select public.site_hit('index', 'https://nope', true);       -- not a host: counted as "other"
select public.site_hit('index', 'www.google.com', true);
select public.site_hit('index', 'google.com', false);
select public.site_hit('download', '', false);
select public.site_hit('get', '', false);
select public.site_hit('../etc/passwd', '', true);            -- not a page: ignored
reset role;
select t.ok((select views from private.site_days where page = 'index' and src = 'google.com') = 2, 'visits counted per page and source');
select t.ok((select fresh from private.site_days where page = 'index' and src = 'google.com') = 1, 'first visits counted');
select t.ok((select count(*) from private.site_days where src = 'other') = 1, 'odd sources lumped together');
select t.ok((select count(*) from private.site_days where page like '%/%' or page like '%.%') = 0, 'odd pages ignored');

\echo '· the admin reads'
set role authenticated;
select t.as_user('00000000-0000-0000-0000-0000000000e1');
create temp table o as select public.insights_overview(7) as j;
select t.ok((select (j -> 'totals' ->> 'phones')::int = 4 from o), 'four phones');
select t.ok((select (j -> 'totals' ->> 'phones_alone')::int = 2 from o), 'two without an account');
select t.ok((select (j -> 'totals' ->> 'today')::int = 4 from o), 'four used today');
select t.ok((select (j -> 'now' ->> 'opens')::int = 9 from o), 'opens add up');
select t.ok((select (j -> 'now' ->> 'visits')::int = 4 from o), 'visits leave out the button presses');
select t.ok((select (j -> 'now' ->> 'downloads')::int = 1 from o), 'download presses');
select t.ok((select jsonb_array_length(j -> 'days') = 7 from o), 'one entry a day');
select t.ok((select (j -> 'days' -> 6 ->> 'active')::int = 4 from o), 'today last');
select t.ok((select (j -> 'days' -> 3 ->> 'active')::int = 1 from o), 'the earlier day');
select t.ok((select j -> 'packs' -> 0 ->> 'id' in ('midnight', 'catcafe') and (j -> 'packs' -> 0 ->> 'phones')::int = 2 from o), 'squads counted once per phone');
select t.ok((select j -> 'members' @> '[{"id":"midnight.luna","phones":2}]' from o), 'characters counted');
select t.ok((select j -> 'looks' @> '[{"id":"sweet","phones":2}]' from o), 'looks counted');
select t.ok((select j -> 'makers' @> '[{"id":"Google","phones":2}]' from o), 'phone makers');
select t.ok((select j -> 'sources' @> '[{"id":"google.com","views":2}]' from o), 'where visitors came from');
select t.ok((select (public.insights_overview(9999) ->> 'span')::int = 365), 'span capped at a year');

create temp table pp as select public.insights_people() as j;
select t.ok((select jsonb_array_length(j) >= 5 from pp), 'everyone with an account');
select t.ok((select (j -> 0 ->> 'id') in ('00000000-0000-0000-0000-00000000000a', '00000000-0000-0000-0000-00000000000b') from pp), 'last seen first');
select t.ok((select jsonb_array_length(public.insights_people('later')) = 1), 'search by name');
select t.ok((select public.insights_people('later') -> 0 ->> 'handle' = 'later_gator'), 'found by handle');
select t.ok((select jsonb_array_length(public.insights_people('100%_')) = 0), 'search text is taken literally');
select t.ok((select jsonb_array_length(public.insights_people('', 'seen', 2, 0)) = 2), 'pages of people');
select t.ok((select public.insights_people('', 'active') -> 0 ->> 'id' = '00000000-0000-0000-0000-00000000000a'), 'most active first');

create temp table pe as select public.insights_person('00000000-0000-0000-0000-00000000000a') as j;
select t.ok((select jsonb_array_length(j -> 'phones') = 1 and j -> 'phones' -> 0 ->> 'model' = 'Pixel 8' from pe), 'their phone');
select t.ok((select (j -> 'active' ->> 'days')::int = 2 and (j -> 'active' ->> 'opens')::int = 5 from pe), 'their days');
select t.ok((select j -> 'packs' -> 0 ->> 'id' = 'midnight' and (j -> 'packs' -> 0 ->> 'days')::int = 2 from pe), 'their favourite squad');
select t.ok((select j -> 'looks' -> 0 ->> 'id' = 'arcade' from pe), 'their look');
select t.ok((select j ? 'collection' and j ? 'battles' and j ? 'trades' and j ? 'friends' and j ? 'notes' from pe), 'the rest of them');
select t.fails('select public.insights_person(''00000000-0000-0000-0000-0000000000ff'')', 'not_found');
reset role;
select t.ok((select (j -> 'collection' ->> 'total')::int = (select count(*) from private.creatures where owner = '00000000-0000-0000-0000-00000000000a') from pe), 'their collection');

\echo '· leaving keeps the counts, not the name'
delete from auth.users where id = '00000000-0000-0000-0000-00000000000b';
select t.ok((select who is null from private.phones where device = '44444444-4444-4444-4444-444444444444'), 'the phone has no account on it');
select t.ok((select who is null from private.app_days where device = '44444444-4444-4444-4444-444444444444'), 'nor its days');
