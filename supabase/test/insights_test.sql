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

\echo '· the website''s admin page'
set role anon;
select public.site_hit('get-phone', '', false);
select public.site_hit('get-phone', '', false);
select public.site_hit('get-mac', 'google.com', false);   -- a press isn't a visit, wherever it came from
select public.site_hit('get-win', '', false);
select public.site_hit('get-linux', '', false);
-- the Mac, Windows and Linux apps check in like a phone, and say what they are
select public.app_ping('55555555-5555-5555-5555-555555555555', 'open', '1.1.3', '[]', 'sweet', 'Apple', 'Mac', 36, true);
select public.app_ping('66666666-6666-6666-6666-666666666666', 'open', '1.0.0', '[]', 'sweet', 'PC', 'Windows PC', 36, true);
select public.app_ping('68686868-6868-6868-6868-686868686868', 'open', '1.0.0', '[]', 'sweet', 'PC', 'Linux PC', 36, true);
select t.fails('select public.site_report()', 'permission denied');
reset role;
-- the week before: Mac presses and a visit from elsewhere
insert into private.site_days (day, page, src, views, fresh) values
  (private.utc_today() - 9, 'get-mac', '', 5, 0), (private.utc_today() - 9, 'index', 'news.example', 7, 3);
set role authenticated;
select t.as_user('00000000-0000-0000-0000-00000000000a');
select t.fails('select public.site_report()', 'not_allowed');
select t.as_user('00000000-0000-0000-0000-0000000000e1');
create temp table r as select public.site_report(7) as j;
select t.ok((select (j -> 'now' ->> 'downloads')::int = 6 from r), 'every download button counts, the old one too');
select t.ok((select (j -> 'now' ->> 'visits')::int = 4 from r), 'presses are not visits');
select t.ok((select (j -> 'before' ->> 'visits')::int = 7 and (j -> 'before' ->> 'visitors')::int = 3 from r), 'the week before');
select t.ok((select jsonb_path_query_array(j -> 'kinds', '$[*].id') = '["phone","mac","windows","linux"]' from r), 'phone, Mac, Windows, Linux, in that order');
select t.ok((select (j -> 'kinds' -> 0 ->> 'downloads')::int = 2 from r), 'phone presses');
select t.ok((select (j -> 'kinds' -> 1 ->> 'downloads')::int = 1 and (j -> 'kinds' -> 1 ->> 'downloads_before')::int = 5 from r), 'Mac presses, and before');
select t.ok((select (j -> 'kinds' -> 1 ->> 'ever_downloads')::int = 6 from r), 'Mac presses ever');
select t.ok((select (j -> 'kinds' -> 2 ->> 'downloads')::int = 1 from r), 'Windows presses');
select t.ok((select (j -> 'kinds' -> 3 ->> 'downloads')::int = 1 and (j -> 'kinds' -> 3 ->> 'ever_downloads')::int = 1 from r), 'Linux presses');
select t.ok((select (j -> 'unsplit' ->> 'now')::int = 1 and (j -> 'unsplit' ->> 'ever')::int = 1 from r), 'presses from before the split');
select t.ok((select (j -> 'kinds' -> 0 ->> 'installs')::int = 4 and (j -> 'kinds' -> 0 ->> 'active')::int = 4 from r), 'four phones opened Floofs');
select t.ok((select (j -> 'kinds' -> 1 ->> 'installs')::int = 1 and (j -> 'kinds' -> 2 ->> 'installs')::int = 1 and (j -> 'kinds' -> 3 ->> 'installs')::int = 1 from r), 'a Mac, a Windows PC and a Linux PC too');
select t.ok((select (j -> 'now' ->> 'installs')::int = 7 and (j -> 'now' ->> 'active')::int = 7 from r), 'seven in all');
select t.ok((select jsonb_array_length(j -> 'days') = 7 from r), 'one entry a day');
select t.ok((select (j -> 'days' -> 6 ->> 'phone')::int = 2 and (j -> 'days' -> 6 ->> 'windows')::int = 1 and (j -> 'days' -> 6 ->> 'linux')::int = 1
                    and (j -> 'days' -> 6 ->> 'installs')::int = 7 from r), 'today last');
select t.ok((select (j -> 'days' -> 3 ->> 'active')::int = 1 from r), 'the earlier day');
select t.ok((select not (j -> 'pages' @> '[{"id":"get-mac"}]') and j -> 'pages' @> '[{"id":"index","views":3}]' from r), 'pages without the presses');
select t.ok((select j -> 'sources' = '[{"id":"google.com","views":2},{"id":"other","views":1}]' from r), 'where visitors came from, presses left out');
select t.ok((select (j -> 'now' ->> 'sold') is not null from r), 'passes sold');
select t.ok((select (public.site_report(9999) ->> 'span')::int = 365), 'span capped at a year');
select t.ok((select (public.insights_overview(7) -> 'now' ->> 'downloads')::int = 6), 'the app''s Insights count every button too');
select t.ok((select (public.insights_overview(7) -> 'now' ->> 'visits')::int = 4), 'and not as visits');
reset role;

\echo '· build machines are not people'
insert into private.phones (device, first_seen, last_seen, maker, model, who) values
  ('77777777-7777-7777-7777-777777777771', '2026-12-17T13:50:00Z', '2026-12-17T13:56:00Z', 'PC', 'Windows PC', null),     -- a test run
  ('77777777-7777-7777-7777-777777777772', '2026-12-17T13:50:00Z', '2026-12-18T09:00:00Z', 'PC', 'Windows PC', null),     -- came back: a person
  ('77777777-7777-7777-7777-777777777773', '2026-12-15T17:45:00Z', '2026-12-15T17:46:00Z', 'PC', 'Windows PC', null),     -- a PC during a Mac run
  ('77777777-7777-7777-7777-777777777774', '2026-12-17T13:50:00Z', '2026-12-17T13:56:00Z', 'samsung', 'SM-A515F', null), -- a phone
  ('77777777-7777-7777-7777-777777777775', '2026-12-17T14:30:00Z', '2026-12-17T14:31:00Z', 'PC', 'Windows PC', null),     -- after the runs
  ('77777777-7777-7777-7777-777777777776', '2026-12-17T12:10:00Z', '2026-12-17T12:12:00Z', 'Apple', 'Mac', null),        -- a Mac test run
  ('77777777-7777-7777-7777-777777777777', '2026-12-17T12:10:00Z', '2026-12-17T12:12:00Z', 'Apple', 'Mac', '00000000-0000-0000-0000-00000000000a'); -- signed in
\ir ../insights.sql
select t.ok((select array_agg(right(device::text, 1) order by device) = '{2,3,4,5,7}'
             from private.phones where device::text like '77777777-%'), 'only the test runs taken out');
