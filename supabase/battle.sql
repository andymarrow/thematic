-- Floofs: battles. Run this after collect.sql (paste it into Supabase > SQL Editor and press Run).
-- It is safe to run again after an update: nothing is deleted.
--
-- Three on three, played out by the server from its own dice; the phone only shows what happened.
-- The rules are Battle.kt in the app, step for step: same dice in the same order, same sums, same
-- rounding (floor(x + 0.5), never round()). BattleParityTest in the app writes test/battles.sql, and
-- test/battle_test.sql checks this file gives exactly the same battles.

-- ───────────────────────────── tables ─────────────────────────────

-- What each power does in a battle. Made from Battle.kt (WildsSqlTest checks it).
create table if not exists private.moves (
  id      text primary key,
  hits    smallint not null,
  mult    double precision not null,
  sure    boolean not null,
  status  text,
  guard   double precision not null, guard_n smallint not null,
  evade   double precision not null, evade_n smallint not null,
  heal    double precision not null,
  buff    double precision not null, buff_n smallint not null,
  lucky   boolean not null,
  shift   smallint not null
);

-- The team each player last battled with. Others meet it while that player is away.
create table if not exists private.teams (
  owner    uuid primary key references private.profiles (id) on delete cascade,
  picks    jsonb not null,               -- [{"kind","form","gold"}] as it was then
  score    integer not null,
  wins     integer not null default 0,   -- while away
  losses   integer not null default 0,
  saved_at timestamptz not null default now()
);
create index if not exists teams_score on private.teams (score);

-- A match found but not fought yet. It keeps for ten minutes.
create table if not exists private.battle_offers (
  token      uuid primary key default gen_random_uuid(),
  owner      uuid not null references private.profiles (id) on delete cascade,
  lineup     bigint[] not null,
  foe        uuid references private.profiles (id) on delete cascade,   -- null: a wild team
  foe_picks  jsonb not null,
  created_at timestamptz not null default now()
);
create index if not exists battle_offers_owner on private.battle_offers (owner);

create table if not exists private.battles (
  id         bigint generated always as identity primary key,
  a          uuid not null references private.profiles (id) on delete cascade,   -- who started it
  b          uuid references private.profiles (id) on delete set null,           -- whose team they met
  wild       boolean not null default false,
  friendly   boolean not null default false,
  a_picks    jsonb not null,
  b_picks    jsonb not null,
  seed       bigint not null,
  log        jsonb not null,
  winner     smallint not null,            -- 0: a, 1: b
  rounds     smallint not null,
  reward     text,                         -- 'box' for the first win in a while
  created_at timestamptz not null default now()
);
create index if not exists battles_a on private.battles (a, created_at desc);
create index if not exists battles_b on private.battles (b, created_at desc);

alter table private.profiles add column if not exists win_box_at timestamptz;

alter table private.moves         enable row level security;
alter table private.teams         enable row level security;
alter table private.battle_offers enable row level security;
alter table private.battles       enable row level security;
revoke all on private.moves, private.teams, private.battle_offers, private.battles from public, anon, authenticated;

-- ───────────────────────────── powers ─────────────────────────────

-- moves:begin
insert into private.moves (id, hits, mult, sure, status, guard, guard_n, evade, evade_n, heal, buff, buff_n, lucky, shift) values
  ('pounce', 1, 1.6, false, null, 0.0, 0, 0.0, 0, 0.0, 0.0, 0, false, 0),
  ('romp', 2, 0.8, false, null, 0.0, 0, 0.0, 0, 0.0, 0.0, 0, false, 0),
  ('thump', 1, 1.0, true, 'dizzy', 0.0, 0, 0.0, 0, 0.0, 0.0, 0, false, 0),
  ('puff', 1, 1.0, false, null, 0.5, 1, 0.0, 0, 0.0, 0.0, 0, false, 0),
  ('splash', 1, 1.0, false, 'soggy', 0.0, 0, 0.0, 0, 0.0, 0.0, 0, false, 0),
  ('chill', 1, 1.0, false, null, 0.0, 0, 0.0, 0, 0.15, 0.0, 0, false, 0),
  ('stand', 1, 1.0, false, null, 0.0, 0, 0.0, 0, 0.0, 1.4, 2, false, 0),
  ('glow', 1, 1.1, false, 'dizzy', 0.0, 0, 0.0, 0, 0.0, 0.0, 0, false, 0),
  ('bubbles', 1, 1.0, false, null, 0.5, 1, 0.0, 0, 0.0, 0.0, 0, false, 0),
  ('bloom', 1, 1.0, false, null, 0.0, 0, 0.0, 0, 0.15, 0.0, 0, false, 0),
  ('frost', 1, 1.2, false, 'chilly', 0.0, 0, 0.0, 0, 0.0, 0.0, 0, false, 0),
  ('sparks', 1, 1.3, false, 'toasty', 0.0, 0, 0.0, 0, 0.0, 0.0, 0, false, 0),
  ('breeze', 1, 1.4, false, 'hushed', 0.0, 0, 0.0, 0, 0.0, 0.0, 0, false, 0),
  ('rain', 1, 1.3, false, 'soggy', 0.0, 0, 0.0, 0, 0.0, 0.0, 0, false, 0),
  ('fly', 1, 1.0, false, null, 0.0, 0, 0.6, 1, 0.0, 0.0, 0, false, 0),
  ('blink', 1, 1.4, true, null, 0.0, 0, 0.0, 0, 0.0, 0.0, 0, false, 0),
  ('thunder', 1, 1.5, false, 'hushed', 0.0, 0, 0.0, 0, 0.0, 0.0, 0, false, 0),
  ('vanish', 1, 0.8, false, null, 0.0, 0, 0.45, 2, 0.0, 0.0, 0, false, 0),
  ('teleport', 1, 1.2, false, null, 0.0, 0, 0.5, 1, 0.0, 0.0, 0, false, 0),
  ('giant', 1, 1.0, false, null, 0.0, 0, 0.0, 0, 0.0, 1.3, 2, false, 0),
  ('tiny', 1, 1.0, false, null, 0.0, 0, 0.3, 2, 0.0, 0.0, 0, false, 0),
  ('shield', 1, 1.0, false, null, 0.5, 1, 0.0, 0, 0.0, 0.0, 0, false, 0),
  ('zoom', 2, 0.8, false, null, 0.0, 0, 0.0, 0, 0.0, 0.0, 0, false, 0),
  ('copies', 3, 0.5, false, null, 0.0, 0, 0.0, 0, 0.0, 0.0, 0, false, 0),
  ('quake', 1, 1.0, true, 'dizzy', 0.0, 0, 0.0, 0, 0.0, 0.0, 0, false, 0),
  ('heal', 1, 1.0, false, null, 0.0, 0, 0.0, 0, 0.15, 0.0, 0, false, 0),
  ('lift', 1, 1.4, true, null, 0.0, 0, 0.0, 0, 0.0, 0.0, 0, false, 0),
  ('echo', 1, 1.4, false, 'hushed', 0.0, 0, 0.0, 0, 0.0, 0.0, 0, false, 0),
  ('still', 1, 0.6, false, 'still', 0.0, 0, 0.0, 0, 0.0, 0.0, 0, false, 0),
  ('clover', 1, 1.1, false, null, 0.0, 0, 0.0, 0, 0.0, 0.0, 0, true, 0),
  ('fireflies', 3, 0.5, false, null, 0.0, 0, 0.0, 0, 0.0, 0.0, 0, false, 0),
  ('charm', 1, 1.1, false, 'sleepy', 0.0, 0, 0.0, 0, 0.0, 0.0, 0, false, 0),
  ('stretch', 1, 1.4, true, null, 0.0, 0, 0.0, 0, 0.0, 0.0, 0, false, 0),
  ('float', 1, 1.0, false, null, 0.0, 0, 0.6, 1, 0.0, 0.0, 0, false, 0),
  ('stone', 0, 1.0, false, null, 0.8, 2, 0.0, 0, 0.0, 0.0, 0, false, 0),
  ('starfall', 1, 1.4, false, null, 0.0, 0, 0.0, 0, 0.0, 0.0, 0, true, 0),
  ('shapeshift', 1, 1.4, false, null, 0.0, 0, 0.0, 0, 0.0, 0.0, 0, false, 3)
on conflict (id) do update set hits = excluded.hits, mult = excluded.mult, sure = excluded.sure, status = excluded.status,
  guard = excluded.guard, guard_n = excluded.guard_n, evade = excluded.evade, evade_n = excluded.evade_n, heal = excluded.heal,
  buff = excluded.buff, buff_n = excluded.buff_n, lucky = excluded.lucky, shift = excluded.shift;
-- moves:end

-- ───────────────────────────── the rules ─────────────────────────────

create or replace function private.beats(e text) returns text
language sql immutable set search_path = '' as $$
  select case e when 'splash' then 'ember' when 'ember' then 'frost' when 'frost' then 'bloom'
                when 'bloom' then 'breeze' when 'breeze' then 'zap' when 'zap' then 'splash' end
$$;

create or replace function private.beaten_by(e text) returns text
language sql immutable set search_path = '' as $$
  select case e when 'splash' then 'zap' when 'ember' then 'splash' when 'frost' then 'ember'
                when 'bloom' then 'frost' when 'breeze' then 'bloom' when 'zap' then 'breeze' end
$$;

-- How much stronger a creature is for its tier, growth and coat (Battle.mult).
create or replace function private.mult(t integer, f integer, g boolean) returns double precision
language plpgsql immutable set search_path = '' as $$
declare m double precision;
begin
  m := ('{1.0,1.045,1.085,1.14}'::double precision[])[t + 1] * ('{1.0,1.03,1.06}'::double precision[])[f + 1];
  m := m * (case when g then 1.01::double precision else 1.0::double precision end);
  return m;
end $$;

-- How strong a team looks, for matching (Battle.score).
create or replace function private.team_score(picks jsonb) returns integer
language sql stable set search_path = '' as $$
  select coalesce(sum(floor(100.0::double precision
           * private.mult(s.tier, greatest(0, least(2, coalesce((p ->> 'form')::int, 0))), coalesce((p ->> 'gold')::boolean, false))
           + 0.5::double precision)::int), 0)::int
  from jsonb_array_elements(picks) p join private.species s on s.kind = p ->> 'kind'
$$;

-- The battle itself (Battle.run). Returns the log as JSON text, exactly as the app writes it.
create or replace function private.battle_sim(seed bigint, a jsonb, b jsonb) returns text
language plpgsql stable set search_path = '' as $$
declare
  ds bigint := 1 + ((seed % 2147483646) + 2147483646) % 2147483646;   -- Park and Miller's dice
  r double precision;
  n integer[] := array[jsonb_array_length(a), jsonb_array_length(b)];
  -- one place per creature: team s, place i → s*3 + i + 1
  pep integer[] := array_fill(0, array[6]);
  maxpep integer[] := array_fill(0, array[6]);
  pow double precision[] := array_fill(0.0::double precision, array[6]);
  pace integer[] := array_fill(0, array[6]);
  elem text[] := array_fill(null::text, array[6]);
  tier integer[] := array_fill(0, array[6]);
  form integer[] := array_fill(0, array[6]);
  gold boolean[] := array_fill(false, array[6]);
  cd integer[] := array_fill(1, array[6]);
  st text[] := array_fill(null::text, array[6]);
  stleft integer[] := array_fill(0, array[6]);
  dizzyn integer[] := array_fill(0, array[6]);
  guard double precision[] := array_fill(0.0::double precision, array[6]);
  guardn integer[] := array_fill(0, array[6]);
  evade double precision[] := array_fill(0.0::double precision, array[6]);
  evaden integer[] := array_fill(0, array[6]);
  buff double precision[] := array_fill(0.0::double precision, array[6]);
  buffn integer[] := array_fill(0, array[6]);
  luckynext boolean[] := array_fill(false, array[6]);
  shiftleft integer[] := array_fill(0, array[6]);
  sparkleft integer[] := array_fill(0, array[6]);
  fluff integer[] := array_fill(0, array[6]);
  -- each creature's power
  mv private.moves[] := array_fill(null::private.moves, array[6]);
  pos integer[] := array[0, 0];
  star integer[] := array[0, 0];
  used boolean[] := array[false, false];
  outs boolean[];
  sc double precision[];
  lg text[] := '{}';
  hits text[];
  team jsonb; pk jsonb; m private.moves;
  s integer; i integer; j integer; k integer; x integer; me integer; foe integer; c0 integer; c1 integer;
  t integer; f integer; g boolean; sp_elem text; sp_pep integer; sp_pow10 integer; sp_pace integer; sp_move text;
  mul double precision; p double precision; roll double precision; em double precision;
  e text; p0 integer; p1 integer; fst integer; rnd integer := 0; winner integer := -1;
  skipped text; gift boolean; heal integer; nh integer; hm double precision; sure boolean;
  miss boolean; lucky boolean; landed boolean; d integer; blocked integer; kk integer; stx text;
begin
  if n[1] is null or n[2] is null or n[1] < 1 or n[2] < 1 or n[1] > 3 or n[2] > 3 then raise exception 'bad_team'; end if;
  for s in 0..1 loop
    team := case when s = 0 then a else b end;
    for i in 0..n[s + 1] - 1 loop
      x := s * 3 + i + 1;
      pk := team -> i;
      select sp.tier, sp.element, sp.pep, sp.pow10, sp.pace, sp.move
        into t, sp_elem, sp_pep, sp_pow10, sp_pace, sp_move
        from private.species sp where sp.kind = pk ->> 'kind';
      if not found then raise exception 'bad_team'; end if;
      select * into m from private.moves where id = sp_move;
      if not found then raise exception 'bad_team'; end if;
      f := greatest(0, least(2, coalesce((pk ->> 'form')::int, 0)));
      g := coalesce((pk ->> 'gold')::boolean, false);
      mul := private.mult(t, f, g);
      tier[x] := t; form[x] := f; gold[x] := g; elem[x] := sp_elem; pace[x] := sp_pace; mv[x] := m;
      maxpep[x] := floor(sp_pep::double precision * mul + 0.5::double precision)::int;
      pow[x] := sp_pow10::double precision / 10.0::double precision * mul;
      pep[x] := maxpep[x];
    end loop;
    -- the team's star: its rarest, most grown creature (the first of equals) sparkles up once
    for i in 0..n[s + 1] - 1 loop
      x := s * 3 + i + 1; k := s * 3 + star[s + 1] + 1;
      if tier[x] * 10 + form[x] * 2 + (case when gold[x] then 1 else 0 end)
         > tier[k] * 10 + form[k] * 2 + (case when gold[k] then 1 else 0 end) then star[s + 1] := i; end if;
    end loop;
  end loop;
  lg := array_append(lg, '{"k":"in","s":0,"i":0}');
  lg := array_append(lg, '{"k":"in","s":1,"i":0}');

  while rnd < 24 loop
    rnd := rnd + 1;
    for s in 0..1 loop
      if not used[s + 1] and rnd >= 6 and pos[s + 1] = star[s + 1] then
        used[s + 1] := true;
        x := s * 3 + pos[s + 1] + 1;
        sparkleft[x] := 2; fluff[x] := 20;
        lg := array_append(lg, format('{"k":"up","s":%s}', s));
      end if;
    end loop;
    c0 := pos[1] + 1; c1 := 3 + pos[2] + 1;
    p0 := pace[c0] - (case when st[c0] = 'chilly' then 15 else 0 end);
    p1 := pace[c1] - (case when st[c1] = 'chilly' then 15 else 0 end);
    if p0 > p1 then fst := 0;
    elsif p1 > p0 then fst := 1;
    else
      ds := (ds * 48271) % 2147483647; r := ds::double precision / 2147483647.0::double precision;
      fst := case when r < 0.5::double precision then 0 else 1 end;
    end if;

    for k in 0..1 loop
      s := case when k = 0 then fst else 1 - fst end;
      me := s * 3 + pos[s + 1] + 1;
      foe := (1 - s) * 3 + pos[2 - s] + 1;
      if pep[me] <= 0 or pep[foe] <= 0 then continue; end if;

      skipped := null;
      if st[me] = 'still' then
        st[me] := null; skipped := 'still';
      elsif st[me] = 'sleepy' then
        st[me] := null;
        ds := (ds * 48271) % 2147483647; r := ds::double precision / 2147483647.0::double precision;
        if r < 0.5::double precision then skipped := 'sleepy'; end if;
      end if;

      if skipped is not null then
        lg := array_append(lg, format('{"k":"skip","s":%s,"why":"%s"}', s, skipped));
      else
        m := mv[me];
        gift := cd[me] <= 0 and (m.heal <= 0.0::double precision
                                 or pep[me]::double precision < maxpep[me]::double precision * 0.6::double precision);
        heal := 0;
        if gift then
          if m.heal > 0.0::double precision then
            heal := least(maxpep[me] - pep[me], floor(maxpep[me]::double precision * m.heal + 0.5::double precision)::int);
            pep[me] := pep[me] + heal;
            st[me] := null; dizzyn[me] := 0;
          end if;
          if m.guard_n > 0 then guard[me] := m.guard; guardn[me] := m.guard_n; end if;
          if m.evade_n > 0 then evade[me] := m.evade; evaden[me] := m.evade_n; end if;
          if m.shift > 0 then shiftleft[me] := m.shift; end if;
          nh := m.hits; hm := m.mult; sure := m.sure;
        else
          nh := 1; hm := 1.0::double precision; sure := false;
        end if;

        hits := '{}'; landed := false;
        for j in 1..nh loop
          exit when pep[foe] <= 0;
          -- one hit (Battle.run's hit)
          miss := false;
          if not sure then
            if evaden[foe] > 0 then
              evaden[foe] := evaden[foe] - 1;
              ds := (ds * 48271) % 2147483647; r := ds::double precision / 2147483647.0::double precision;
              if r < evade[foe] then miss := true; end if;
            end if;
            if not miss and dizzyn[me] > 0 then
              dizzyn[me] := dizzyn[me] - 1;
              ds := (ds * 48271) % 2147483647; r := ds::double precision / 2147483647.0::double precision;
              if r < 0.3::double precision then miss := true; end if;
            end if;
            if not miss then
              ds := (ds * 48271) % 2147483647; r := ds::double precision / 2147483647.0::double precision;
              if r < 0.1::double precision then miss := true; end if;
            end if;
          end if;
          if miss then
            hits := array_append(hits, '{"d":0,"m":1,"l":0,"b":0}');
          else
            ds := (ds * 48271) % 2147483647; r := ds::double precision / 2147483647.0::double precision;
            roll := 0.75::double precision + 0.25::double precision * r;
            if luckynext[me] then
              luckynext[me] := false; lucky := true;
            else
              ds := (ds * 48271) % 2147483647; r := ds::double precision / 2147483647.0::double precision;
              lucky := r < 0.1::double precision;
            end if;
            p := pow[me];
            if sparkleft[me] > 0 then p := p * 1.3::double precision; end if;
            if buffn[me] > 0 then p := p * buff[me]; buffn[me] := buffn[me] - 1; end if;
            if st[me] = 'soggy' then p := p * 0.75::double precision; end if;
            if st[me] = 'chilly' then p := p * 0.9::double precision; end if;
            e := elem[me];
            if shiftleft[me] > 0 and elem[foe] <> 'star' then e := private.beaten_by(elem[foe]); end if;
            em := case when private.beats(e) = elem[foe] then 1.08::double precision
                       when private.beats(elem[foe]) = e then 0.93::double precision
                       else 1.0::double precision end;
            d := floor(p * hm * em * roll * (case when lucky then 1.5::double precision else 1.0::double precision end)
                       + 0.5::double precision)::int;
            if d < 1 then d := 1; end if;
            blocked := 0;
            if guardn[foe] > 0 then
              blocked := floor(d::double precision * guard[foe] + 0.5::double precision)::int;
              d := d - blocked; guardn[foe] := guardn[foe] - 1;
            end if;
            if fluff[foe] > 0 then
              kk := least(fluff[foe], d); fluff[foe] := fluff[foe] - kk; d := d - kk; blocked := blocked + kk;
            end if;
            pep[foe] := greatest(0, pep[foe] - d);
            hits := array_append(hits, format('{"d":%s,"m":0,"l":%s,"b":%s}', d, case when lucky then 1 else 0 end, blocked));
            landed := true;
          end if;
        end loop;

        stx := null;
        if gift then
          if m.status is not null and landed and pep[foe] > 0 then
            st[foe] := m.status;
            stleft[foe] := case when m.status = 'toasty' then 3 else 2 end;
            dizzyn[foe] := case when m.status = 'dizzy' then 2 else 0 end;
            if m.status = 'hushed' then cd[foe] := cd[foe] + 2; end if;
            stx := m.status;
          end if;
          if m.buff_n > 0 then buff[me] := m.buff; buffn[me] := m.buff_n; end if;
          if m.lucky then luckynext[me] := true; end if;
          cd[me] := 2;
        else
          if cd[me] > 0 then cd[me] := cd[me] - 1; end if;
        end if;
        lg := array_append(lg, format('{"k":"act","s":%s,"g":%s,"h":[%s],"heal":%s,"st":%s,"p":[%s,%s]}',
          s, case when gift then 1 else 0 end, array_to_string(hits, ','), heal,
          coalesce('"' || stx || '"', 'null'), pep[c0], pep[c1]));
        if pep[foe] <= 0 then lg := array_append(lg, format('{"k":"nap","s":%s}', 1 - s)); end if;
      end if;

      -- after its go (Battle.run's after)
      if sparkleft[me] > 0 then
        sparkleft[me] := sparkleft[me] - 1;
        if sparkleft[me] = 0 then fluff[me] := 0; end if;
      end if;
      if shiftleft[me] > 0 then shiftleft[me] := shiftleft[me] - 1; end if;
      if st[me] is not null and st[me] not in ('toasty', 'sleepy', 'still') then
        stleft[me] := stleft[me] - 1;
        if stleft[me] <= 0 then st[me] := null; dizzyn[me] := 0; end if;
      end if;
    end loop;

    -- end of the round: toasty ones lose a little
    for s in 0..1 loop
      x := s * 3 + pos[s + 1] + 1;
      if pep[x] > 0 and st[x] = 'toasty' then
        d := floor(maxpep[x]::double precision * 0.05::double precision + 0.5::double precision)::int;
        pep[x] := greatest(0, pep[x] - d);
        lg := array_append(lg, format('{"k":"tick","s":%s,"d":%s,"p":[%s,%s]}', s, d, pep[pos[1] + 1], pep[3 + pos[2] + 1]));
        if pep[x] <= 0 then lg := array_append(lg, format('{"k":"nap","s":%s}', s)); end if;
        stleft[x] := stleft[x] - 1;
        if stleft[x] <= 0 then st[x] := null; end if;
      end if;
    end loop;

    -- whoever is napping makes way for the next one
    outs := array[false, false];
    for s in 0..1 loop
      if pep[s * 3 + pos[s + 1] + 1] <= 0 then
        if pos[s + 1] + 1 >= n[s + 1] then outs[s + 1] := true;
        else
          pos[s + 1] := pos[s + 1] + 1;
          lg := array_append(lg, format('{"k":"in","s":%s,"i":%s}', s, pos[s + 1]));
        end if;
      end if;
    end loop;
    if outs[1] or outs[2] then
      if outs[1] and outs[2] then
        ds := (ds * 48271) % 2147483647; r := ds::double precision / 2147483647.0::double precision;
        winner := case when r < 0.5::double precision then 0 else 1 end;
      elsif outs[1] then winner := 1;
      else winner := 0;
      end if;
      exit;
    end if;
  end loop;

  if winner < 0 then
    -- out of time: the team with more pep left wins
    sc := array[0.0::double precision, 0.0::double precision];
    for s in 0..1 loop
      for i in pos[s + 1]..n[s + 1] - 1 loop
        x := s * 3 + i + 1;
        sc[s + 1] := sc[s + 1] + pep[x]::double precision / maxpep[x]::double precision;
      end loop;
    end loop;
    if sc[1] > sc[2] then winner := 0;
    elsif sc[2] > sc[1] then winner := 1;
    else
      ds := (ds * 48271) % 2147483647; r := ds::double precision / 2147483647.0::double precision;
      winner := case when r < 0.5::double precision then 0 else 1 end;
    end if;
  end if;
  lg := array_append(lg, format('{"k":"end","w":%s,"r":%s}', winner, rnd));
  return '[' || array_to_string(lg, ',') || ']';
end $$;

-- ───────────────────────────── helpers ─────────────────────────────

-- The player's three, in the order they chose, as they are right now.
create or replace function private.lineup_picks(u uuid, ids bigint[]) returns jsonb
language plpgsql stable security definer set search_path = '' as $$
declare picks jsonb;
begin
  if ids is null or cardinality(ids) <> 3 or (select count(distinct v) from unnest(ids) v) <> 3 then
    raise exception 'need_three';
  end if;
  select jsonb_agg(jsonb_build_object('kind', c.kind, 'form', c.form, 'gold', c.gold) order by array_position(ids, c.id))
    into picks
    from private.creatures c where c.owner = u and c.id = any (ids);
  if picks is null or jsonb_array_length(picks) <> 3 then raise exception 'not_yours'; end if;
  return picks;
end $$;

-- Forty battles a day is plenty; the squad needs a rest after that.
create or replace function private.need_rest(u uuid) returns void
language plpgsql stable security definer set search_path = '' as $$
begin
  if (select count(*) from private.battles where a = u and created_at > now() - interval '1 day') >= 40 then
    raise exception 'tired';
  end if;
end $$;

-- A team of wild creatures about as strong as the target score, for when no player's team fits.
-- Every mix of tier and growth is tried; one of the closest is picked at random.
create or replace function private.wild_team(target integer) returns jsonb
language plpgsql volatile security definer set search_path = '' as $$
declare
  tf integer[];
  picks jsonb := '[]';
  kinds text[] := '{}';
  kd text;
begin
  with o as (
    select v.t, v.f, floor(100.0::double precision * private.mult(v.t, v.f, false) + 0.5::double precision)::int as sc
    from (values (0, 0), (0, 1), (1, 0), (1, 1), (1, 2), (2, 0), (2, 1), (2, 2), (3, 0), (3, 1), (3, 2)) v (t, f))
  select array[x.t, x.f, y.t, y.f, z.t, z.f] into tf
  from o x, o y, o z
  order by abs(x.sc + y.sc + z.sc - target) / 3, private.dice(1000000)
  limit 1;
  for i in 0..2 loop
    kd := null;
    select s.kind into kd from private.species s
      where s.enabled and s.tier = tf[i * 2 + 1] and s.kind <> all (kinds)
      order by private.dice(1000000) limit 1;
    if kd is null then
      select s.kind into kd from private.species s where s.enabled and s.tier = 0 order by private.dice(1000000) limit 1;
    end if;
    kinds := kinds || kd;
    picks := picks || jsonb_build_array(jsonb_build_object('kind', kd, 'form', least(tf[i * 2 + 2], 1 + (case when tf[i * 2 + 1] > 0 then 1 else 0 end)), 'gold', false));
  end loop;
  return picks;
end $$;

create or replace function private.foe_json(u uuid, picks jsonb) returns jsonb
language sql stable security definer set search_path = '' as $$
  select jsonb_build_object(
    'handle', (select case when p.is_public then p.handle end from private.profiles p where p.id = u),
    'wild', u is null,
    'team', picks)
$$;

-- Plays a battle, keeps it, and saves the player's team for others to meet.
create or replace function private.fight(p private.profiles, mine jsonb, foe uuid, theirs jsonb, is_wild boolean, is_friendly boolean)
returns jsonb
language plpgsql volatile security definer set search_path = '' as $$
declare
  sd bigint := ('x' || encode(extensions.gen_random_bytes(6), 'hex'))::bit(48)::bigint;
  lg jsonb := private.battle_sim(sd, mine, theirs)::jsonb;
  w smallint := (lg -> -1 ->> 'w')::smallint;
  nr smallint := (lg -> -1 ->> 'r')::smallint;
  prize text;
  bid bigint;
begin
  if w = 0 and not is_friendly and (p.win_box_at is null or p.win_box_at < now() - interval '20 hours') and p.boxes < 9 then
    prize := 'box';
    update private.profiles set boxes = boxes + 1, win_box_at = now() where id = p.id;
  end if;
  insert into private.battles (a, b, wild, friendly, a_picks, b_picks, seed, log, winner, rounds, reward)
  values (p.id, foe, is_wild, is_friendly, mine, theirs, sd, lg, w, nr, prize)
  returning id into bid;
  insert into private.teams (owner, picks, score) values (p.id, mine, private.team_score(mine))
  on conflict (owner) do update set picks = excluded.picks, score = excluded.score, saved_at = now();
  if foe is not null and not is_friendly then
    update private.teams set wins = wins + (case when w = 1 then 1 else 0 end), losses = losses + (case when w = 0 then 1 else 0 end)
    where owner = foe;
  end if;
  return jsonb_build_object(
    'id', bid, 'won', w = 0, 'rounds', nr, 'reward', prize, 'log', lg,
    'mine', mine, 'foe', private.foe_json(foe, theirs), 'me', private.me());
end $$;

-- ───────────────────────────── battles ─────────────────────────────

-- Finds a fair match for the three chosen: a player's team (met while they're away) that this team
-- beats a little over half the time, or else a wild team as strong as it. Nothing is played yet.
create or replace function private.battle_find(ids bigint[]) returns jsonb
language plpgsql volatile security definer set search_path = '' as $$
declare
  p private.profiles := private.me_row();
  mine jsonb;
  my_score integer;
  target integer;
  tm private.teams;
  theirs jsonb;
  o private.battle_offers;
begin
  perform private.need_handle(p);
  perform private.need_rest(p.id);
  mine := private.lineup_picks(p.id, ids);
  my_score := private.team_score(mine);
  -- 55% to win is about four points stronger; anything from 45% to 65% will do
  target := my_score - 4;
  select t.* into tm from private.teams t
  where t.owner <> p.id
    and t.score between my_score - 12 and my_score + 3
    and t.saved_at > now() - interval '30 days'
    and not exists (select 1 from private.friends fr where fr.a = least(p.id, t.owner) and fr.b = greatest(p.id, t.owner))
    and not private.blocked(p.id, t.owner)
  order by
    exists (select 1 from private.battles x where x.a = p.id and x.b = t.owner and x.created_at > now() - interval '1 hour'),
    abs(t.score - target) / 3,
    private.dice(1000000)
  limit 1;
  if found then theirs := tm.picks; else theirs := private.wild_team(target); end if;
  delete from private.battle_offers where owner = p.id;
  insert into private.battle_offers (owner, lineup, foe, foe_picks) values (p.id, ids, tm.owner, theirs)
  returning * into o;
  return jsonb_build_object('token', o.token, 'foe', private.foe_json(o.foe, theirs),
                            'chance', 1.0 / (1.0 + power(10.0, -(my_score - private.team_score(theirs)) / 45.0)));
end $$;

create or replace function private.battle_start(tok uuid) returns jsonb
language plpgsql volatile security definer set search_path = '' as $$
declare
  p private.profiles := private.me_row();
  o private.battle_offers;
begin
  delete from private.battle_offers where token = tok and owner = p.id returning * into o;
  if not found or o.created_at < now() - interval '10 minutes' then raise exception 'gone'; end if;
  perform private.need_rest(p.id);
  return private.fight(p, private.lineup_picks(p.id, o.lineup), o.foe, o.foe_picks, o.foe is null, false);
end $$;

-- A friendly battle against a friend's team. Nothing to win; just for fun.
create or replace function private.battle_friend(h text, ids bigint[]) returns jsonb
language plpgsql volatile security definer set search_path = '' as $$
declare
  p private.profiles := private.me_row();
  o private.profiles := private.profile_by_handle(h);
  tm private.teams;
begin
  perform private.need_handle(p);
  if o.id = p.id or private.blocked(p.id, o.id) or private.friend_since(p.id, o.id) is null then
    raise exception 'not_friends';
  end if;
  perform private.need_rest(p.id);
  select * into tm from private.teams where owner = o.id;
  if not found then raise exception 'no_team'; end if;
  return private.fight(p, private.lineup_picks(p.id, ids), o.id, tm.picks, false, true);
end $$;

-- The last thirty battles: the player's own and the ones their team fought while they were away.
create or replace function private.my_battles() returns jsonb
language plpgsql stable security definer set search_path = '' as $$
declare p private.profiles := private.me_row();
begin
  return jsonb_build_object(
    'team', (select jsonb_build_object('picks', t.picks, 'wins', t.wins, 'losses', t.losses) from private.teams t where t.owner = p.id),
    'battles', coalesce((select jsonb_agg(x.j order by x.id desc) from (
      select bt.id, jsonb_build_object(
        'id', bt.id, 'at', bt.created_at, 'away', bt.a <> p.id, 'friendly', bt.friendly,
        'won', (bt.a = p.id and bt.winner = 0) or (bt.a <> p.id and bt.winner = 1),
        'reward', case when bt.a = p.id then bt.reward end,
        'foe', case when bt.a = p.id then private.foe_json(bt.b, bt.b_picks) else private.foe_json(bt.a, bt.a_picks) end,
        'mine', case when bt.a = p.id then bt.a_picks else bt.b_picks end) as j
      from private.battles bt
      where (bt.a = p.id or bt.b = p.id)
        and not (bt.a <> p.id and private.blocked(p.id, bt.a))
      order by bt.id desc limit 30) x), '[]'::jsonb));
end $$;

-- One battle to watch again. The player is always on the left.
create or replace function private.battle_log(bid bigint) returns jsonb
language plpgsql stable security definer set search_path = '' as $$
declare
  p private.profiles := private.me_row();
  bt private.battles;
begin
  select * into bt from private.battles where id = bid and (a = p.id or b = p.id);
  if not found then raise exception 'not_found'; end if;
  return jsonb_build_object('id', bt.id, 'left', case when bt.a = p.id then 0 else 1 end, 'log', bt.log,
                            'a', bt.a_picks, 'b', bt.b_picks);
end $$;

-- ───────────────────────────── the app's door ─────────────────────────────

create or replace function public.battle_find(lineup bigint[]) returns jsonb
language sql security invoker set search_path = '' as $$ select private.battle_find(lineup) $$;
create or replace function public.battle_start(token uuid) returns jsonb
language sql security invoker set search_path = '' as $$ select private.battle_start(token) $$;
create or replace function public.battle_friend(handle text, lineup bigint[]) returns jsonb
language sql security invoker set search_path = '' as $$ select private.battle_friend(handle, lineup) $$;
create or replace function public.my_battles() returns jsonb
language sql security invoker set search_path = '' as $$ select private.my_battles() $$;
create or replace function public.battle_log(id bigint) returns jsonb
language sql security invoker set search_path = '' as $$ select private.battle_log(id) $$;

revoke all on function
  private.beats(text), private.beaten_by(text), private.mult(integer, integer, boolean), private.team_score(jsonb),
  private.battle_sim(bigint, jsonb, jsonb), private.lineup_picks(uuid, bigint[]), private.need_rest(uuid),
  private.wild_team(integer), private.foe_json(uuid, jsonb),
  private.fight(private.profiles, jsonb, uuid, jsonb, boolean, boolean),
  private.battle_find(bigint[]), private.battle_start(uuid), private.battle_friend(text, bigint[]),
  private.my_battles(), private.battle_log(bigint),
  public.battle_find(bigint[]), public.battle_start(uuid), public.battle_friend(text, bigint[]),
  public.my_battles(), public.battle_log(bigint)
from public, anon, authenticated;

grant execute on function
  public.battle_find(bigint[]), public.battle_start(uuid), public.battle_friend(text, bigint[]),
  public.my_battles(), public.battle_log(bigint),
  private.battle_find(bigint[]), private.battle_start(uuid), private.battle_friend(text, bigint[]),
  private.my_battles(), private.battle_log(bigint)
to authenticated;
