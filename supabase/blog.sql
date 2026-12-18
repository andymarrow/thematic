-- Floofs: the blog on floofs-world.miheretab.space/blog.
--
-- Posts are written on the website's /admin page by an admin (private.admins, see extras.sql) and read by
-- everyone once published. Pictures go in the public "blog" storage bucket; only an admin can add them.
-- Run collect.sql, extras.sql and insights.sql first, then paste this whole file into Supabase > SQL Editor
-- and press Run. It is safe to run again after an update: nothing is deleted.

-- ───────────────────────────── posts ─────────────────────────────

create table if not exists private.posts (
  id           uuid primary key default gen_random_uuid(),
  slug         text not null unique,                    -- the address: /blog/<slug>
  old_slugs    text[] not null default '{}',            -- earlier addresses, which move to the new one
  kind         text not null default 'article',         -- article, list, compare, alternatives, guide
  title        text not null default '',
  summary      text not null default '',                -- the short answer at the top of the post
  description  text not null default '',                -- what search results show under the title
  cover        jsonb,                                   -- {"src", "alt", "w", "h"}
  body         jsonb not null default '[]',             -- blocks, see private.blog_blocks_ok
  faq          jsonb not null default '[]',             -- [{"q", "a"}]
  tags         text[] not null default '{}',
  author       text not null default 'The Floofs team',
  words        integer not null default 0,
  status       text not null default 'draft',           -- draft, published
  published_at timestamptz,
  created_at   timestamptz not null default now(),
  updated_at   timestamptz not null default now(),
  constraint posts_slug check (slug ~ '^[a-z0-9]+(-[a-z0-9]+)*$' and char_length(slug) <= 80),
  constraint posts_kind check (kind in ('article', 'list', 'compare', 'alternatives', 'guide')),
  constraint posts_status check (status in ('draft', 'published'))
);
create index if not exists posts_published on private.posts (status, published_at desc);
alter table private.posts enable row level security;
revoke all on private.posts from public, anon, authenticated;

-- Blocks: {"t": "h2"|"p"|"img"|"list"|"item"|"table"|"quote"|"cta", …}. The website escapes every word when it
-- draws them; this only keeps the shape sane and the size bounded.
create or replace function private.blog_blocks_ok(b jsonb) returns boolean
language sql immutable set search_path = '' as $$
  select jsonb_typeof(b) = 'array'
     and jsonb_array_length(b) <= 400
     and pg_column_size(b) < 600000
     and not exists (
       select 1 from jsonb_array_elements(b) e
       where jsonb_typeof(e) <> 'object'
          or coalesce(e ->> 't', '') not in ('h2', 'p', 'img', 'list', 'item', 'table', 'quote', 'cta'))
$$;

create or replace function private.blog_faq_ok(f jsonb) returns boolean
language sql immutable set search_path = '' as $$
  select jsonb_typeof(f) = 'array'
     and jsonb_array_length(f) <= 40
     and pg_column_size(f) < 100000
     and not exists (
       select 1 from jsonb_array_elements(f) e
       where jsonb_typeof(e) <> 'object' or coalesce(jsonb_typeof(e -> 'q'), '') <> 'string'
          or coalesce(jsonb_typeof(e -> 'a'), '') <> 'string')
$$;

-- Words in a post, for the reading time.
create or replace function private.blog_words(summary text, body jsonb, faq jsonb) returns integer
language sql immutable set search_path = '' as $$
  select count(*)::int from (
    select regexp_split_to_table(trim(coalesce(summary, '') || ' ' || coalesce(string_agg(v #>> '{}', ' '), '')), '\s+') w
    from (select jsonb_path_query(coalesce((select jsonb_agg(e - 't' - 'src' - 'link' - 'alt' - 'w' - 'h' - 'ordered')
                                            from jsonb_array_elements(case when jsonb_typeof(body) = 'array' then body else '[]' end) e), '[]')
                                  || coalesce(faq, '[]'), 'strict $.**') v) x
    where jsonb_typeof(v) = 'string' and not (v #>> '{}' ~ '^(https?://|/)\S*$')
  ) y where w <> ''
$$;

-- What everyone may see of a post.
create or replace function private.blog_card(p private.posts) returns jsonb
language sql stable set search_path = '' as $$
  select jsonb_build_object(
    'slug', p.slug, 'kind', p.kind, 'title', p.title, 'summary', p.summary, 'description', p.description,
    'cover', p.cover, 'tags', to_jsonb(p.tags), 'author', p.author, 'words', p.words,
    'published_at', p.published_at, 'updated_at', p.updated_at)
$$;

-- ───────────────────────────── reading (everyone) ─────────────────────────────

-- Published posts, newest first. kind: only that kind.
create or replace function private.blog_posts(lim int, k text) returns jsonb
language sql stable security definer set search_path = '' as $$
  select coalesce(jsonb_agg(private.blog_card(p) order by p.published_at desc), '[]'::jsonb)
  from (select * from private.posts x
        where x.status = 'published' and (k is null or x.kind = k)
        order by x.published_at desc
        limit least(greatest(coalesce(lim, 100), 1), 500)) p
$$;

-- One published post, with up to three others to read next. An old address says where the post moved.
create or replace function private.blog_post(s text) returns jsonb
language plpgsql stable security definer set search_path = '' as $$
declare
  p private.posts;
begin
  select * into p from private.posts x where x.slug = lower(s) and x.status = 'published';
  if not found then
    select * into p from private.posts x where lower(s) = any (x.old_slugs) and x.status = 'published' limit 1;
    if found then return jsonb_build_object('moved', p.slug); end if;
    return null;
  end if;
  return private.blog_card(p) || jsonb_build_object(
    'body', p.body, 'faq', p.faq,
    'related', coalesce((
      select jsonb_agg(private.blog_card(r.post) order by r.same desc, r.at desc)
      from (select x as post, (x.kind = p.kind) as same, x.published_at as at from private.posts x
            where x.status = 'published' and x.id <> p.id
            order by (x.kind = p.kind) desc, x.published_at desc limit 3) r), '[]'::jsonb));
end $$;

-- ───────────────────────────── writing (admins only) ─────────────────────────────

-- Everything, drafts too, with how often each post was read (the website counts "blog-<slug>").
create or replace function private.blog_admin_list() returns jsonb
language plpgsql stable security definer set search_path = '' as $$
declare
  today date := private.utc_today();
  res jsonb;
begin
  perform private.need_admin();
  select coalesce(jsonb_agg(jsonb_build_object(
      'id', p.id, 'slug', p.slug, 'kind', p.kind, 'title', p.title, 'status', p.status, 'words', p.words,
      'description', p.description, 'summary', p.summary, 'cover', p.cover, 'faq', jsonb_array_length(p.faq),
      'published_at', p.published_at, 'updated_at', p.updated_at, 'created_at', p.created_at,
      'views', (select coalesce(sum(s.views), 0) from private.site_days s where s.page = 'blog-' || p.slug),
      'views_30', (select coalesce(sum(s.views), 0) from private.site_days s where s.page = 'blog-' || p.slug and s.day > today - 30)
    ) order by p.updated_at desc), '[]'::jsonb) into res
  from private.posts p;
  return res;
end $$;

create or replace function private.blog_admin_get(pid uuid) returns jsonb
language plpgsql stable security definer set search_path = '' as $$
declare
  p private.posts;
begin
  perform private.need_admin();
  select * into p from private.posts x where x.id = pid;
  if not found then raise exception 'not_found'; end if;
  return to_jsonb(p);
end $$;

-- Saves a post, new (no id) or old. Publishing the first time sets the date it went out; a published post whose
-- address changes keeps its old address, which moves people to the new one.
create or replace function private.blog_save(p jsonb) returns jsonb
language plpgsql security definer set search_path = '' as $$
declare
  pid uuid := nullif(p ->> 'id', '')::uuid;
  sl text := lower(trim(coalesce(p ->> 'slug', '')));
  st text := coalesce(nullif(p ->> 'status', ''), 'draft');
  k text := coalesce(nullif(p ->> 'kind', ''), 'article');
  b jsonb := coalesce(p -> 'body', '[]'::jsonb);
  f jsonb := coalesce(p -> 'faq', '[]'::jsonb);
  c jsonb := case when jsonb_typeof(p -> 'cover') = 'object' then p -> 'cover' end;
  tg text[] := coalesce((select array_agg(left(lower(trim(t)), 40)) from jsonb_array_elements_text(
                 case when jsonb_typeof(p -> 'tags') = 'array' then p -> 'tags' else '[]'::jsonb end) t
               where trim(t) <> ''), '{}');
  ti text := left(trim(coalesce(p ->> 'title', '')), 200);
  old private.posts;
  r private.posts;
begin
  perform private.need_admin();
  if sl !~ '^[a-z0-9]+(-[a-z0-9]+)*$' or char_length(sl) > 80 then raise exception 'bad_slug'; end if;
  if st not in ('draft', 'published') then raise exception 'bad_status'; end if;
  if k not in ('article', 'list', 'compare', 'alternatives', 'guide') then raise exception 'bad_kind'; end if;
  if not private.blog_blocks_ok(b) then raise exception 'bad_body'; end if;
  if not private.blog_faq_ok(f) then raise exception 'bad_faq'; end if;
  if st = 'published' and ti = '' then raise exception 'needs_title'; end if;
  if exists (select 1 from private.posts x where (x.slug = sl or sl = any (x.old_slugs)) and x.id is distinct from pid) then
    raise exception 'slug_taken';
  end if;

  if pid is null then
    insert into private.posts (slug, kind, title, summary, description, cover, body, faq, tags, author, words, status, published_at)
    values (sl, k, ti, left(coalesce(p ->> 'summary', ''), 1200), left(coalesce(p ->> 'description', ''), 400), c, b, f, tg,
            coalesce(nullif(left(trim(p ->> 'author'), 80), ''), 'The Floofs team'),
            private.blog_words(p ->> 'summary', b, f), st, case when st = 'published' then now() end)
    returning * into r;
  else
    select * into old from private.posts x where x.id = pid for update;
    if not found then raise exception 'not_found'; end if;
    update private.posts x set
      slug = sl,
      old_slugs = case when old.slug <> sl and old.published_at is not null
                       then array(select distinct unnest(array_append(array_remove(x.old_slugs, sl), old.slug)))
                       else array_remove(x.old_slugs, sl) end,
      kind = k, title = ti,
      summary = left(coalesce(p ->> 'summary', ''), 1200),
      description = left(coalesce(p ->> 'description', ''), 400),
      cover = c, body = b, faq = f, tags = tg,
      author = coalesce(nullif(left(trim(p ->> 'author'), 80), ''), 'The Floofs team'),
      words = private.blog_words(p ->> 'summary', b, f),
      status = st,
      published_at = case when st = 'published' then coalesce(old.published_at, now()) else old.published_at end,
      updated_at = now()
    where x.id = pid
    returning * into r;
  end if;
  return to_jsonb(r);
end $$;

create or replace function private.blog_delete(pid uuid) returns void
language plpgsql security definer set search_path = '' as $$
begin
  perform private.need_admin();
  delete from private.posts where id = pid;
end $$;

-- ───────────────────────────── pictures ─────────────────────────────

-- For the storage rules below, which run as the person uploading.
create or replace function private.blog_writer() returns boolean
language sql stable security definer set search_path = '' as $$ select private.is_admin() $$;

do $$ begin
  -- only on Supabase, which has storage; plain Postgres (the tests) skips this
  if exists (select 1 from pg_namespace where nspname = 'storage') then
    insert into storage.buckets (id, name, public, file_size_limit, allowed_mime_types)
    values ('blog', 'blog', true, 5242880, array['image/webp', 'image/jpeg', 'image/png', 'image/gif'])
    on conflict (id) do update set public = true, file_size_limit = excluded.file_size_limit,
                                   allowed_mime_types = excluded.allowed_mime_types;
    drop policy if exists "blog pictures: admins add" on storage.objects;
    drop policy if exists "blog pictures: admins change" on storage.objects;
    drop policy if exists "blog pictures: admins remove" on storage.objects;
    drop policy if exists "blog pictures: admins list" on storage.objects;
    create policy "blog pictures: admins add" on storage.objects for insert to authenticated
      with check (bucket_id = 'blog' and private.blog_writer());
    create policy "blog pictures: admins change" on storage.objects for update to authenticated
      using (bucket_id = 'blog' and private.blog_writer()) with check (bucket_id = 'blog' and private.blog_writer());
    create policy "blog pictures: admins remove" on storage.objects for delete to authenticated
      using (bucket_id = 'blog' and private.blog_writer());
    create policy "blog pictures: admins list" on storage.objects for select to authenticated
      using (bucket_id = 'blog' and private.blog_writer());
  end if;
end $$;

-- ───────────────────────────── the doors ─────────────────────────────

create or replace function public.blog_posts(lim int default 100, kind text default null) returns jsonb
language sql stable security invoker set search_path = '' as $$ select private.blog_posts(lim, kind) $$;
create or replace function public.blog_post(slug text) returns jsonb
language sql stable security invoker set search_path = '' as $$ select private.blog_post(slug) $$;
create or replace function public.blog_admin_list() returns jsonb
language sql stable security invoker set search_path = '' as $$ select private.blog_admin_list() $$;
create or replace function public.blog_admin_get(id uuid) returns jsonb
language sql stable security invoker set search_path = '' as $$ select private.blog_admin_get(id) $$;
create or replace function public.blog_save(post jsonb) returns jsonb
language sql security invoker set search_path = '' as $$ select private.blog_save(post) $$;
create or replace function public.blog_delete(id uuid) returns void
language sql security invoker set search_path = '' as $$ select private.blog_delete(id) $$;

revoke all on function
  private.blog_blocks_ok(jsonb), private.blog_faq_ok(jsonb), private.blog_words(text, jsonb, jsonb),
  private.blog_card(private.posts), private.blog_posts(int, text), private.blog_post(text),
  private.blog_admin_list(), private.blog_admin_get(uuid), private.blog_save(jsonb), private.blog_delete(uuid),
  private.blog_writer(),
  public.blog_posts(int, text), public.blog_post(text), public.blog_admin_list(), public.blog_admin_get(uuid),
  public.blog_save(jsonb), public.blog_delete(uuid)
from public, anon, authenticated;

-- Reading published posts is open to everyone.
grant execute on function
  public.blog_posts(int, text), public.blog_post(text), private.blog_posts(int, text), private.blog_post(text)
to anon, authenticated;

-- Writing is for signed-in people, and the functions themselves let only admins through.
grant execute on function
  public.blog_admin_list(), public.blog_admin_get(uuid), public.blog_save(jsonb), public.blog_delete(uuid),
  private.blog_admin_list(), private.blog_admin_get(uuid), private.blog_save(jsonb), private.blog_delete(uuid),
  private.blog_writer()
to authenticated;

-- ───────────────────────────── starter drafts ─────────────────────────────

-- Six drafts to start the blog, added the first time this file runs (while there are no posts at all). They are
-- drafts: nothing goes out until someone reads them on /admin and presses Publish. Facts about other apps were
-- checked on their official pages and store listings in December 2026.
insert into private.posts (slug, kind, title, summary, description, cover, body, faq, tags, words)
select v.slug, v.kind, v.title, v.summary, v.description, v.cover::jsonb, v.body::jsonb, v.faq::jsonb, v.tags,
       private.blog_words(v.summary, v.body::jsonb, v.faq::jsonb)
from (values
  ($s$best-desktop-pets$s$, $s$list$s$, $s$The best desktop pets for Windows and Mac in 2026$s$, $s$The best desktop pet depends on what you want on your screen. Floofs gives you a squad of hand-drawn animals on your taskbar or menu bar, Shimeji-ee and eSheep are the free classics for Windows, Desktop Goose is a prank, and Bongo Cat and Rusty's Retirement turn your desk into a little game.$s$, $s$Nine desktop pets for Windows and Mac, compared honestly: what each one does on your screen, what it costs and who it suits best.$s$, $j${"src": "/assets/img/win/packs.jpg", "alt": "Floofs on a PC: choosing a pack, with floofs sitting on the tabs", "w": 1180, "h": 820}$j$, $j$[{"t": "p", "text": "A desktop pet is a small character that lives on your screen instead of inside a window. It walks along your taskbar, sits on the edges of your windows and reacts when you poke it. Some are calm company, some are pranks and some are tiny games. We tried the ones people ask about most and sorted them by what each is best at."}, {"t": "p", "text": "Prices and platforms come from each official page or store listing, checked in December 2026."}, {"t": "item", "name": "Floofs", "best": "a whole squad of cute animals that fit around your work", "text": "Floofs puts tiny hand-drawn animals around the edges of your screen. On a Mac they sit on the menu bar and the Dock and ride along on your windows; on Windows they sit on the taskbar and hop onto open windows; on an Android phone they nap on the clock and hang off the battery. They have moods, make friends with each other, and you can feed them, give them baths and dress them up.\n\nFull disclosure: we make Floofs. Read on for the others too.", "facts": [{"k": "Price", "v": "Free; $4.99 once for everything"}, {"k": "Works on", "v": "Windows 10 and 11, macOS 11 or newer, Android 8 or newer"}], "link": "/download", "cta": "Get Floofs"}, {"t": "item", "name": "Shimeji-ee", "best": "the classic, with thousands of fan-made characters", "text": "Shimeji are small characters that run around your screen, climb up the sides of windows and get up to mischief. Shimeji-ee is the long-running free version, and fans have drawn characters from almost everything. It runs only on Windows and needs Java (a free program) installed first. Plenty of copycat sites use the name, so download it from the official page. More in our [Shimeji alternatives](/blog/shimeji-alternatives) guide.", "facts": [{"k": "Price", "v": "Free"}, {"k": "Works on", "v": "Windows"}], "link": "https://kilkakon.com/shimeji/", "cta": "Official page"}, {"t": "item", "name": "eSheep", "best": "a free, light classic", "text": "The little sheep from 1995 is back. It walks along your taskbar and over your windows, across more than one screen, and you can pick it up and drop it. The modern remake is free with no ads, and comes with a pet editor, so anyone can make a new animal.", "facts": [{"k": "Price", "v": "Free"}, {"k": "Works on", "v": "Windows 7 to 11; Android 14 or newer"}], "link": "https://github.com/Adrianotiger/desktopPet", "cta": "Official page"}, {"t": "item", "name": "Desktop Goose", "best": "a prank, not a companion", "text": "A goose waddles across your screen, steals your mouse pointer, tracks mud everywhere and drags memes into view. It's funny, chaotic and not at all relaxing. The Mac version is a little behind the Windows one.", "facts": [{"k": "Price", "v": "Pay what you want"}, {"k": "Works on", "v": "Windows, Mac"}], "link": "https://samperson.itch.io/desktop-goose", "cta": "Official page"}, {"t": "item", "name": "Bongo Cat", "best": "people who type all day", "text": "A cat sits on your taskbar and taps along every time you press a key or click. Typing and clicking earn points, and hats drop at random. The game is free on Steam, with paid add-ons and hats that can be sold to other players for real money.", "facts": [{"k": "Price", "v": "Free; paid add-ons"}, {"k": "Works on", "v": "Windows 10 and 11, macOS 11 or newer"}], "link": "https://store.steampowered.com/app/3419430/Bongo_Cat/", "cta": "On Steam"}, {"t": "item", "name": "Rusty's Retirement", "best": "a tiny farm while you work", "text": "Not a pet that walks over your windows but a little farm along the bottom (or side) of your screen, where robot helpers plant, water and harvest while you get on with your day. One purchase, no extras needed.", "facts": [{"k": "Price", "v": "$6.99 once"}, {"k": "Works on", "v": "Windows, Mac"}], "link": "https://store.steampowered.com/app/2666510/Rustys_Retirement/", "cta": "On Steam"}, {"t": "item", "name": "VPet", "best": "a pet you feed and look after, for free", "text": "VPet is a virtual pet with more than 200 animations: you feed it and touch it, and it dances and climbs your walls. It is free, its makers share how it is built, and there is a big library of fan-made extras on the Steam Workshop.", "facts": [{"k": "Price", "v": "Free"}, {"k": "Works on", "v": "Windows"}], "link": "https://store.steampowered.com/app/1920960/VPet/", "cta": "On Steam"}, {"t": "item", "name": "Pets Therapy", "best": "lots of pixel pets on a Mac", "text": "Dozens of pixel-art pets walk across your screen and along window edges, chat in speech bubbles when they meet, and can be fed and given toys. You can also add your own pets.", "facts": [{"k": "Price", "v": "Free on the Mac App Store with paid upgrades; $6.99 on Steam"}, {"k": "Works on", "v": "Mac, Windows"}], "link": "https://pets-therapy.com/", "cta": "Official page"}, {"t": "item", "name": "Desktop Mate", "best": "3D anime-style characters", "text": "Desktop Mate shows 3D characters that sit on your windows, chase your pointer and react to head pats. The app itself is free; most characters are paid add-ons, many of them well-known licensed ones. The Mac version needs an Apple chip.", "facts": [{"k": "Price", "v": "Free app; characters mostly $7.49 or $14.99"}, {"k": "Works on", "v": "Windows 10 and 11, macOS 12 or newer on an Apple chip"}], "link": "https://store.steampowered.com/app/3301060/Desktop_Mate/", "cta": "On Steam"}, {"t": "h2", "text": "At a glance"}, {"t": "table", "caption": "Desktop pets compared (December 2026)", "head": ["", "Price", "Works on", "Feels like"], "rows": [["Floofs", "Free; $4.99 once", "Windows, Mac, Android", "A calm squad of company"], ["Shimeji-ee", "Free", "Windows", "The climbing classic"], ["eSheep", "Free", "Windows, Android", "A sheep on your taskbar"], ["Desktop Goose", "Pay what you want", "Windows, Mac", "A prank"], ["Bongo Cat", "Free; paid add-ons", "Windows, Mac", "A typing game"], ["Rusty's Retirement", "$6.99", "Windows, Mac", "A farm at the edge"], ["VPet", "Free", "Windows", "A pet to look after"], ["Pets Therapy", "Free; paid upgrades", "Mac, Windows", "Many pixel pets"], ["Desktop Mate", "Free; paid characters", "Windows, Mac (Apple chip)", "3D characters"]]}, {"t": "h2", "text": "Which one should you get?"}, {"t": "list", "items": ["Company that fits around your work, on a Mac or a PC: **Floofs**.", "The free classic on Windows: **Shimeji-ee** or **eSheep**.", "A prank for a friend: **Desktop Goose**.", "A small game at the edge of the screen: **Bongo Cat** or **Rusty's Retirement**.", "A pet to feed and look after, free: **VPet** (Windows) or **Pets Therapy** (Mac)."], "ordered": false}, {"t": "h2", "text": "How we picked"}, {"t": "p", "text": "We looked at what each pet actually does on a screen, what it costs, which computers it runs on and whether it is still looked after. We left out downloads that only exist on unofficial sites. Prices change and sales come and go, so check the store before you buy."}, {"t": "cta", "text": "Tiny friends for your Mac, PC and phone"}]$j$, $j$[{"q": "What is a desktop pet?", "a": "A small animated character that lives on your computer screen, outside any window. It walks along the taskbar, climbs or sits on windows and reacts when you click it. [More on what desktop pets are](/blog/what-is-a-desktop-pet)."}, {"q": "Are desktop pets safe to download?", "a": "The ones here are, when you get them from their official page or store. The risk is copycat sites that use popular names like Shimeji, so avoid unofficial downloads."}, {"q": "Which desktop pets work on a Mac?", "a": "Floofs, Desktop Goose, Bongo Cat, Rusty's Retirement, Pets Therapy and Desktop Mate (Apple chip only) all run on a Mac. Shimeji-ee, eSheep and VPet are made for Windows."}, {"q": "Do desktop pets slow your computer down?", "a": "Most are light. A pet that moves all the time uses a little power, so the better ones rest when you're away. Floofs rests whenever your screen is off."}]$j$, array[$s$desktop pet$s$, $s$desktop pets$s$, $s$desktop pets for windows$s$, $s$desktop pets mac$s$, $s$cute desktop pet$s$]),
  ($s$shimeji-alternatives$s$, $s$alternatives$s$, $s$Shimeji alternatives: cute desktop pets for Mac and Windows$s$, $s$The best Shimeji alternatives are Floofs for a squad of cute animals on Mac, Windows and Android, eSheep for a free classic that walks over your windows, Pets Therapy for lots of pixel pets on a Mac, and OpenPets for a free option that also runs on Linux. Shimeji-ee itself runs only on Windows.$s$, $s$Shimeji-ee runs only on Windows and needs Java. Here are six alternatives for Mac and Windows, free and paid, and what each one is like.$s$, $j${"src": "/assets/img/mac/packs.jpg", "alt": "Floofs on a Mac: choosing a pack, with floofs sitting on the tabs", "w": 1180, "h": 820}$j$, $j$[{"t": "p", "text": "Shimeji are the little characters that climb your windows and wander across your screen. The free Shimeji-ee is still loved, but it runs only on Windows, needs Java installed first, and its popularity means plenty of copycat download sites. If you're on a Mac, or you'd rather have something that installs like any other app, these are the alternatives worth trying."}, {"t": "h2", "text": "Why people look for a Shimeji alternative"}, {"t": "list", "items": ["Shimeji-ee runs only on Windows, so there is nothing official for a Mac.", "It needs Java (a free program) installed before it will start.", "Many unofficial sites copy the name. Only download it from its official page.", "Shijima-Qt, a version that also ran on Mac and Linux, was stopped by its maker in April 2026."], "ordered": false}, {"t": "item", "name": "Floofs", "best": "a whole squad of cute animals that fit around your work", "text": "Floofs puts tiny hand-drawn animals around the edges of your screen. On a Mac they sit on the menu bar and the Dock and ride along on your windows; on Windows they sit on the taskbar and hop onto open windows; on an Android phone they nap on the clock and hang off the battery. They have moods, make friends with each other, and you can feed them, give them baths and dress them up.\n\nFull disclosure: we make Floofs. Read on for the others too.", "facts": [{"k": "Price", "v": "Free; $4.99 once for everything"}, {"k": "Works on", "v": "Windows 10 and 11, macOS 11 or newer, Android 8 or newer"}], "link": "/download", "cta": "Get Floofs"}, {"t": "item", "name": "eSheep", "best": "a free walker that feels like Shimeji", "text": "A little sheep walks along your taskbar and over your windows, across more than one screen. You can pick it up and drop it, and a pet editor lets anyone make new animals, much like Shimeji's fan characters. Free, with no ads.", "facts": [{"k": "Price", "v": "Free"}, {"k": "Works on", "v": "Windows 7 to 11; Android 14 or newer"}], "link": "https://github.com/Adrianotiger/desktopPet", "cta": "Official page"}, {"t": "item", "name": "Pets Therapy", "best": "the Mac, with dozens of pixel pets", "text": "Pixel-art pets walk across your screen and along window edges, and chat in speech bubbles when they meet. You can feed them, give them toys and add your own pets.", "facts": [{"k": "Price", "v": "Free on the Mac App Store with paid upgrades; $6.99 on Steam"}, {"k": "Works on", "v": "Mac, Windows"}], "link": "https://pets-therapy.com/", "cta": "Official page"}, {"t": "item", "name": "OpenPets", "best": "Linux, or anyone who wants it free", "text": "Animated pets that react to what happens on your computer with speech bubbles, plus extras like focus timers and mood check-ins. Free, and it runs on Linux as well as Mac and Windows.", "facts": [{"k": "Price", "v": "Free"}, {"k": "Works on", "v": "Mac, Windows, Linux"}], "link": "https://openpets.dev/", "cta": "Official page"}, {"t": "item", "name": "VPet", "best": "a pet to feed and look after on Windows", "text": "More of a virtual pet than a climber: you feed it and touch it, and it has more than 200 animations, including climbing walls. Free, with a big library of fan-made extras on the Steam Workshop.", "facts": [{"k": "Price", "v": "Free"}, {"k": "Works on", "v": "Windows"}], "link": "https://store.steampowered.com/app/1920960/VPet/", "cta": "On Steam"}, {"t": "item", "name": "Desktop Goose", "best": "mischief, turned all the way up", "text": "If you loved Shimeji for the chaos, the goose steals your mouse pointer, tracks mud across the screen and drags memes into view. Pay what you want.", "facts": [{"k": "Price", "v": "Pay what you want"}, {"k": "Works on", "v": "Windows, Mac"}], "link": "https://samperson.itch.io/desktop-goose", "cta": "Official page"}, {"t": "h2", "text": "At a glance"}, {"t": "table", "caption": "Shimeji alternatives (December 2026)", "head": ["", "Price", "Works on", "Best for"], "rows": [["Floofs", "Free; $4.99 once", "Windows, Mac, Android", "A calm squad, phone too"], ["eSheep", "Free", "Windows, Android", "The closest to Shimeji"], ["Pets Therapy", "Free; paid upgrades", "Mac, Windows", "Many pixel pets"], ["OpenPets", "Free", "Mac, Windows, Linux", "Linux"], ["VPet", "Free", "Windows", "Looking after a pet"], ["Desktop Goose", "Pay what you want", "Windows, Mac", "Chaos"]]}, {"t": "h2", "text": "How to choose"}, {"t": "p", "text": "Start with your computer. On a Mac, Shimeji-ee is out, so try Floofs or Pets Therapy. On Windows you can keep Shimeji-ee and still add something new. Then think about the mood you want: calm company, a pet to look after, or a bit of chaos. For a closer look at the difference, read [Floofs vs Shimeji](/blog/floofs-vs-shimeji)."}, {"t": "cta", "text": ""}]$j$, $j$[{"q": "Does Shimeji work on a Mac?", "a": "Shimeji-ee's official page says it runs only on Windows. On a Mac, try Floofs, Pets Therapy or OpenPets instead."}, {"q": "Is Shimeji safe?", "a": "Shimeji-ee from its official page (kilkakon.com/shimeji) is a free download. The risk is copycat sites that use the name, so avoid unofficial downloads."}, {"q": "Is there a Shimeji for Android?", "a": "There is no official Shimeji-ee for Android. Floofs puts its animals on an Android phone's status bar and home screen, and eSheep has a version for Android 14 and newer."}, {"q": "What's the closest thing to Shimeji?", "a": "eSheep feels the most like it: a free walker for your taskbar and windows, with an editor for making new pets."}]$j$, array[$s$shimeji$s$, $s$shimeji alternatives$s$, $s$shimeji for mac$s$, $s$apps like shimeji$s$, $s$desktop pet$s$]),
  ($s$best-virtual-pet-apps-android$s$, $s$list$s$, $s$The best virtual pet apps for Android in 2026$s$, $s$The best virtual pet apps for Android are Floofs if you want pets on your status bar and home screen, Finch for self-care, Neko Atsume for collecting cats, and Pou or My Talking Tom for a classic pet inside an app. Most are free, paid for with ads or in-app purchases.$s$, $s$Seven virtual pet apps for Android, from pets that live on your status bar to classics like Pou: what they do, what they cost and their catches.$s$, $j${"src": "/assets/img/og.png", "alt": "Floofs: tiny roommates for your phone, with cats sitting on the words", "w": 1200, "h": 630}$j$, $j$[{"t": "p", "text": "Virtual pets on Android come in two kinds. Most live inside their app: you open it to feed them, play and watch them grow. A few live on your screen itself, sitting on the status bar or walking over your home screen while you use your phone. Here are the best of both, with what they cost."}, {"t": "p", "text": "Install counts, prices and ads were checked on Google Play in December 2026."}, {"t": "item", "name": "Floofs", "best": "a pet that lives on your screen, not in an app", "text": "Tiny hand-drawn animals nap on your clock, hang off your battery and walk over your app icons. Poke one and it reacts; tilt your phone and they tumble. In the app you can feed them, give them baths, dress them up and visit their little town. No ads.\n\nFloofs isn't on Google Play yet, so it comes from its own website. Full disclosure: we make it.", "facts": [{"k": "Price", "v": "Free; $4.99 once for everything"}, {"k": "Works on", "v": "Android 8 or newer"}], "link": "/download", "cta": "Get Floofs"}, {"t": "item", "name": "Finch", "best": "self-care, with a pet as your reason", "text": "You look after your pet by doing small self-care tasks for yourself, like drinking water or going for a walk. Loved by its users and free of ads, with an optional Finch Plus subscription.", "facts": [{"k": "Price", "v": "Free; optional subscription"}, {"k": "Ads", "v": "None"}], "link": "https://play.google.com/store/apps/details?id=com.finch.finch", "cta": "On Google Play"}, {"t": "item", "name": "Neko Atsume", "best": "collecting cats, slowly", "text": "Put toys and snacks in a yard and wait for cats to visit; there are more than 40 to find. Calm and charming. Neko Atsume 2 came out in 2024 with more of the same.", "facts": [{"k": "Price", "v": "Free; ads and in-app purchases"}, {"k": "Installs", "v": "10 million+"}], "link": "https://play.google.com/store/apps/details?id=jp.co.hit_point.nekoatsume", "cta": "On Google Play"}, {"t": "item", "name": "Pou", "best": "the classic in-app pet", "text": "Feed, clean and play with a little alien, play mini-games for coins and dress it up. One of the most downloaded pet apps ever.", "facts": [{"k": "Price", "v": "Free; ads and in-app purchases"}, {"k": "Installs", "v": "1 billion+"}], "link": "https://play.google.com/store/apps/details?id=me.pou.app", "cta": "On Google Play"}, {"t": "item", "name": "My Talking Tom", "best": "a cat that talks back", "text": "Adopt a cartoon cat, feed and dress him and play mini-games; he repeats what you say in a funny voice. Watch the in-app purchases, which go up to $99.99.", "facts": [{"k": "Price", "v": "Free; ads and in-app purchases"}, {"k": "Installs", "v": "1 billion+"}], "link": "https://play.google.com/store/apps/details?id=com.outfit7.mytalkingtomfree", "cta": "On Google Play"}, {"t": "item", "name": "My Tamagotchi Forever", "best": "Tamagotchi fans", "text": "Raise Tamagotchi characters, feed and wash them, play mini-games and watch them grow into new characters.", "facts": [{"k": "Price", "v": "Free; ads and in-app purchases"}, {"k": "Installs", "v": "10 million+"}], "link": "https://play.google.com/store/apps/details?id=eu.bandainamcoent.mytamagotchiforever", "cta": "On Google Play"}, {"t": "item", "name": "eSheep", "best": "a free sheep on newer phones", "text": "The classic desktop sheep, now on Android 14 and newer. Two pets to choose from, no ads and nothing to buy.", "facts": [{"k": "Price", "v": "Free"}, {"k": "Works on", "v": "Android 14 or newer"}], "link": "https://play.google.com/store/apps/details?id=ch.petrucci.androsheep", "cta": "On Google Play"}, {"t": "h2", "text": "Pets in an app, or pets on your screen?"}, {"t": "p", "text": "A pet inside an app is easy to forget: you only see it when you open the app, and many of these lean on ads and purchases to keep you coming back. A pet on your screen is simply there, keeping you company while you text or scroll. That's why Floofs puts them on your status bar."}, {"t": "p", "text": "A handful of newer apps also put pets on the status bar, among them Yumo, Barpie and Battopia. In December 2026 they mostly mixed pets with emoji battery icons and themes, showed ads, and were rated between 2.8 and 3.8 stars on Google Play."}, {"t": "h2", "text": "At a glance"}, {"t": "table", "caption": "Virtual pet apps for Android (December 2026)", "head": ["", "Where the pet lives", "Price", "Ads"], "rows": [["Floofs", "Status bar and home screen", "Free; $4.99 once", "No"], ["Finch", "In the app", "Free; subscription", "No"], ["Neko Atsume", "In the app", "Free; purchases", "Yes"], ["Pou", "In the app", "Free; purchases", "Yes"], ["My Talking Tom", "In the app", "Free; purchases", "Yes"], ["My Tamagotchi Forever", "In the app", "Free; purchases", "Yes"], ["eSheep", "On the screen", "Free", "No"]]}, {"t": "cta", "text": "A little friend on your status bar"}]$j$, $j$[{"q": "What is the best virtual pet app for Android?", "a": "For a pet that lives on your screen, Floofs. For self-care, Finch. For a classic pet inside an app, Pou or My Talking Tom; for something calm, Neko Atsume."}, {"q": "Is there a virtual pet that walks on your phone screen?", "a": "Yes. Floofs puts small animals on your status bar and home screen, where they nap on the clock, hang off the battery and walk over your icons. [Here is how to set it up](/blog/status-bar-pet-android)."}, {"q": "Are virtual pet apps free?", "a": "Most are free to download and earn money from ads, in-app purchases or subscriptions. Floofs is free with no ads; $4.99 once unlocks everything."}, {"q": "Is there a Dynamic Island pet for Android?", "a": "Pixel Pals, the best-known Dynamic Island pet, is iPhone only. On Android, Floofs and a few status bar apps put pets at the top of your screen instead."}]$j$, array[$s$virtual pet app$s$, $s$virtual pet app android$s$, $s$best virtual pet app$s$, $s$pet on screen android$s$]),
  ($s$floofs-vs-shimeji$s$, $s$compare$s$, $s$Floofs vs Shimeji: which desktop pet is right for you?$s$, $s$Pick Shimeji-ee if you're on Windows and want the free classic, with thousands of fan-made characters. Pick Floofs if you're on a Mac, want the same pets on your phone, or want a calm squad that sits on your taskbar or menu bar and installs like any other app.$s$, $s$Floofs and Shimeji-ee both put little characters on your screen. Here's how they differ: what they do, where they run and what they cost.$s$, $j${"src": "/assets/img/mac/town.jpg", "alt": "Pocketville: floofs out and about by the clock tower", "w": 1180, "h": 820}$j$, $j$[{"t": "p", "text": "Shimeji-ee and Floofs both put little characters on your screen, but they feel quite different. Shimeji are mischief-makers: they climb, run and cause a bit of chaos. Floofs are roommates: they settle onto your taskbar, menu bar and windows, nap, play with each other and wait for you to say hello. Here's how they compare. Full disclosure: we make Floofs, so we've tried to be fair to Shimeji too."}, {"t": "table", "caption": "At a glance (December 2026)", "head": ["", "Floofs", "Shimeji-ee"], "rows": [["Works on", "Windows 10 and 11, macOS 11 or newer, Android 8 or newer", "Windows"], ["Price", "Free; $4.99 once for everything", "Free"], ["Installing", "Like any other app", "Unzip it; needs Java first"], ["Characters", "Original hand-drawn squads", "Thousands of fan-made characters"], ["What they do", "Sit on your taskbar, menu bar and windows; nap, play and make friends", "Run, climb and get up to mischief"], ["Looking after them", "Feed them, give them baths, dress them up", "No"], ["On your phone", "Yes, Android", "No"]]}, {"t": "h2", "text": "Where Floofs is better"}, {"t": "p", "text": "Floofs runs on a Mac and on an Android phone as well as Windows, and one $4.99 purchase covers every device you sign in on. It installs like any other app, with nothing else to set up first. The animals know your screen: they sit on the clock, the Dock or the Start button and step aside when you need the space. And there's more to do than watch: you can feed them, give them baths, dress them up and visit their little town."}, {"t": "h2", "text": "Where Shimeji is better"}, {"t": "p", "text": "Shimeji-ee is free, full stop, and fans have drawn characters from almost every show and game you can think of, which Floofs doesn't do: Floofs only has its own original characters. If you love a specific character and you're on Windows, Shimeji is hard to beat. It's also more chaotic, if that's what you're after."}, {"t": "h2", "text": "Which should you pick?"}, {"t": "list", "items": ["**On a Mac or a phone:** Floofs, since Shimeji-ee is Windows only.", "**Want a favourite fan character on your desktop:** Shimeji-ee.", "**Want calm company while you work:** Floofs.", "**Want something to look after:** Floofs.", "**Want it completely free:** Shimeji-ee, or Floofs' free squads."], "ordered": false}, {"t": "p", "text": "Still deciding? See our list of [the best desktop pets for Windows and Mac](/blog/best-desktop-pets)."}, {"t": "cta", "text": ""}]$j$, $j$[{"q": "Is Floofs like Shimeji?", "a": "Both put little characters on your screen. Shimeji climb and cause mischief; Floofs settle onto your taskbar, menu bar and windows and keep you company, and you can look after them."}, {"q": "Can I use Shimeji characters in Floofs?", "a": "No. Floofs only has its own original characters, and Shimeji characters only run in Shimeji."}, {"q": "Does Shimeji work on a Mac?", "a": "Shimeji-ee's official page says it runs only on Windows. Floofs runs on macOS 11 or newer, on Apple chips and Intel."}, {"q": "Is Floofs free?", "a": "Yes. Seven squads are free; $4.99 once unlocks every squad, outfit, move and look, on every device you sign in on."}]$j$, array[$s$floofs vs shimeji$s$, $s$shimeji$s$, $s$shimeji alternative$s$, $s$desktop pet$s$]),
  ($s$status-bar-pet-android$s$, $s$guide$s$, $s$How to put a little pet on your Android status bar$s$, $s$Download Floofs from its website, allow the install once, open it, pick a squad and turn on Accessibility. Your pets then live on your status bar: napping on the clock, hanging off the battery and walking over your app icons. It's free and works on Android 8 and newer.$s$, $s$A step-by-step guide to getting a tiny animal to nap on your clock and hang off your battery, with Floofs, in about two minutes.$s$, $j${"src": "/assets/img/og.png", "alt": "Floofs: tiny roommates for your phone, with cats sitting on the words", "w": 1200, "h": 630}$j$, $j$[{"t": "p", "text": "Want a tiny friend at the top of your screen? With Floofs, small hand-drawn animals live on your status bar: one naps on the clock, another hangs off the battery, and the rest wander over your app icons. Here's how to set it up."}, {"t": "h2", "text": "What you need"}, {"t": "list", "items": ["An Android phone with Android 8 or newer", "About two minutes", "Floofs, which is free"], "ordered": false}, {"t": "h2", "text": "Step 1: Download Floofs"}, {"t": "p", "text": "Floofs isn't on Google Play yet, so it comes from its own website. On your phone, open [the download page](/download) and tap **Download**. Chrome warns about every app that isn't from Google Play; tap **Download anyway**."}, {"t": "h2", "text": "Step 2: Allow the install"}, {"t": "p", "text": "Tap **Open**, then **Settings**, and turn on **Allow from this source**. You only do this once."}, {"t": "h2", "text": "Step 3: Install it"}, {"t": "p", "text": "Tap **Install**. If Play Protect stops it, [the download page explains why and what to do](/download): it happens to many apps that come from a website instead of Google Play."}, {"t": "h2", "text": "Step 4: Switch them on"}, {"t": "p", "text": "Open Floofs, pick a squad, tap **Agree** and turn on **Accessibility**. When it says **All set**, look at the top of your screen."}, {"t": "img", "src": "/assets/img/all-set.jpg", "alt": "Floofs saying Accessibility: All set", "w": 411, "h": 513, "caption": ""}, {"t": "h2", "text": "Why Floofs asks for Accessibility"}, {"t": "p", "text": "Accessibility is how an app can see where things are on your screen. Floofs uses it only to find your clock, battery and app icons so the pets can sit on them, and to see notifications arrive. Nothing is stored or sent anywhere."}, {"t": "h2", "text": "Things to try"}, {"t": "list", "items": ["Poke one and watch it react.", "Tilt your phone and watch them tumble.", "Feed them, give them a bath and dress them up in the app.", "Try another squad: seven are free."], "ordered": false}, {"t": "cta", "text": "A little friend on your status bar"}]$j$, $j$[{"q": "Is it safe to install an app from a website?", "a": "It is when the website is the official one. Download Floofs only from floofs-world.miheretab.space; the download page also shows the fingerprint of the real file, so you can check it."}, {"q": "Will a status bar pet drain my battery?", "a": "Floofs rests whenever your screen is off, so it is gentle on your battery."}, {"q": "Will the pets get in the way?", "a": "They step aside while you're using an app and come back on your home screen. You can change that any time in Settings."}, {"q": "Is there a Dynamic Island pet for Android?", "a": "Pixel Pals, the best-known Dynamic Island pet, is iPhone only. On Android, Floofs puts pets on the status bar instead. See [the best virtual pet apps for Android](/blog/best-virtual-pet-apps-android)."}]$j$, array[$s$status bar pet$s$, $s$battery pet$s$, $s$pet on screen android$s$, $s$home screen pet android$s$]),
  ($s$what-is-a-desktop-pet$s$, $s$article$s$, $s$What is a desktop pet? From Neko to today$s$, $s$A desktop pet is a small animated character that lives on your computer or phone screen, outside any window. It walks along the taskbar, sits on windows and reacts when you click. The idea goes back to Neko, a cat that chased the mouse pointer on Japanese computers in the 1980s.$s$, $s$A desktop pet is a tiny character that lives on your screen. Here's what they are, where they came from and the kinds you can get today.$s$, $j${"src": "/assets/img/mac/care.jpg", "alt": "Looking after Mochi: snacks, a bath and her story", "w": 1180, "h": 820}$j$, $j$[{"t": "p", "text": "A desktop pet is a small animated character that lives on your screen instead of inside a window. It might walk along your taskbar, climb the side of a window, fall asleep in a corner or chase your mouse pointer. It doesn't need anything from you. It's simply there, which is the whole point."}, {"t": "h2", "text": "What a desktop pet does"}, {"t": "list", "items": ["**Moves on its own.** It wanders, naps and plays without you doing anything.", "**Uses your screen as its home.** The taskbar is a floor, windows are ledges and the edges are walls.", "**Reacts to you.** Click, poke or drag it and it responds.", "**Stays out of the way.** A good one never covers what you are working on."], "ordered": false}, {"t": "h2", "text": "Where desktop pets came from"}, {"t": "p", "text": "The best-known early one is **Neko**, a cat that chases your mouse pointer and curls up to sleep when it catches it. Naoshi Watanabe wrote the original for the NEC PC-9801 in Japan. Kenji Gotoh brought it to the Mac in 1989, a version for X Window followed in 1990, and versions for Windows arrived through the 1990s. You can still find Neko today, even on websites."}, {"t": "p", "text": "In 1995 a little sheep called **eSheep** started walking across Windows desktops. The original no longer runs on today's Windows, but a free remake does, and it now has a pet editor."}, {"t": "p", "text": "From Japan came **Shimeji**: small characters that climb your windows and cause mischief. Fans have since drawn thousands of them, and the free Shimeji-ee is still popular on Windows."}, {"t": "p", "text": "In 2020, **Desktop Goose** turned the desktop pet into a prank: a goose that steals your mouse pointer and tracks mud across your screen. And in 2025 **Bongo Cat**, a cat that taps along as you type, became one of the most-played things on Steam."}, {"t": "h2", "text": "Pets on phones"}, {"t": "p", "text": "Phones caught up too. In 2022 Pixel Pals put pixel pets in the iPhone's Dynamic Island. On Android, apps like Floofs put pets on the status bar: napping on the clock, hanging off the battery and walking over your app icons."}, {"t": "h2", "text": "The kinds you can get today"}, {"t": "list", "items": ["**Companions** that keep you company while you work, like Floofs.", "**Climbers and walkers** like Shimeji-ee and eSheep.", "**Pranks** like Desktop Goose.", "**Tiny games** at the edge of the screen, like Bongo Cat and Rusty's Retirement.", "**Pets to look after**, like VPet, which you feed and care for."], "ordered": false}, {"t": "h2", "text": "Why people love them"}, {"t": "p", "text": "A desktop pet makes a computer feel less like a tool and more like a place. It's a small, quiet bit of company during long work days, something to smile at between tasks, and a way to make your screen feel like yours. Ready to pick one? Here are [the best desktop pets for Windows and Mac](/blog/best-desktop-pets)."}, {"t": "cta", "text": ""}]$j$, $j$[{"q": "Is a desktop pet a virus?", "a": "No. A desktop pet is an ordinary app. Like any app, download it from its official page or store, not from copycat sites."}, {"q": "What was the first desktop pet?", "a": "Neko, a cat that chases the mouse pointer, is one of the first and best known. It began on Japanese NEC PC-9801 computers and reached the Mac in 1989."}, {"q": "Can I have a desktop pet on my phone?", "a": "Yes. On Android, Floofs puts small animals on your status bar and home screen. On iPhone, Pixel Pals puts pets in the Dynamic Island."}, {"q": "Are desktop pets free?", "a": "Many are. Shimeji-ee, eSheep and VPet are free; Floofs is free with a $4.99 one-time unlock; Desktop Goose is pay what you want."}]$j$, array[$s$what is a desktop pet$s$, $s$desktop pet$s$, $s$desktop buddy$s$, $s$neko$s$, $s$virtual pet$s$])
) as v (slug, kind, title, summary, description, cover, body, faq, tags)
where not exists (select 1 from private.posts);
