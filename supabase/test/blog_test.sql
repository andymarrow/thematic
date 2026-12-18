-- Tests for blog.sql. Run through run.sh, after the other tests (player a, admin e1).
\set ON_ERROR_STOP 1
\set QUIET 1
set client_min_messages = warning;

\echo '· starter drafts'
select t.ok((select count(*) = 6 and bool_and(status = 'draft') from private.posts), 'six starter drafts');
select t.ok((select bool_and(words > 400) from private.posts), 'with real words in them');
\ir ../blog.sql
select t.ok((select count(*) = 6 from private.posts), 'running the file again adds no more');
select t.ok(public.blog_posts() = '[]'::jsonb, 'and none is out');
delete from private.posts;

\echo '· only an admin writes'
set role anon;
select t.as_user(null);
select t.fails('select public.blog_save(''{"slug":"x"}'')', 'permission denied');
select t.fails('select public.blog_admin_list()', 'permission denied');
select t.ok(public.blog_posts() = '[]'::jsonb, 'nothing published yet');
select t.ok(public.blog_post('nope') is null, 'no such post');
select t.fails('select * from private.posts', 'permission denied');
set role authenticated;
select t.as_user('00000000-0000-0000-0000-00000000000a');
select t.fails('select public.blog_save(''{"slug":"x"}'')', 'not_allowed');
select t.fails('select public.blog_admin_list()', 'not_allowed');
select t.fails('select public.blog_delete(''00000000-0000-0000-0000-000000000000'')', 'not_allowed');

\echo '· writing'
select t.as_user('00000000-0000-0000-0000-0000000000e1');
select t.fails('select public.blog_save(''{"slug":"Not A Slug"}'')', 'bad_slug');
select t.fails('select public.blog_save(''{"slug":"-x"}'')', 'bad_slug');
select t.fails('select public.blog_save(''{"slug":"x","kind":"poem"}'')', 'bad_kind');
select t.fails('select public.blog_save(''{"slug":"x","body":[{"t":"script"}]}'')', 'bad_body');
select t.fails('select public.blog_save(''{"slug":"x","body":"words"}'')', 'bad_body');
select t.fails('select public.blog_save(''{"slug":"x","faq":[{"q":"why?"}]}'')', 'bad_faq');
select t.fails('select public.blog_save(''{"slug":"x","status":"published"}'')', 'needs_title');

create temp table d as select public.blog_save('{
  "slug": "best-desktop-pets", "kind": "list", "title": "  The best desktop pets  ",
  "summary": "Five little friends for your screen.", "description": "Our picks.",
  "tags": ["Desktop", " pets ", ""],
  "body": [{"t":"p","text":"One two three"},{"t":"item","name":"Floofs","text":"four five","link":"https://floofs-world.miheretab.space/"}],
  "faq": [{"q":"Is it free?","a":"Yes it is"}]
}'::jsonb) as j;
select t.ok((select j ->> 'status' = 'draft' and j ->> 'published_at' is null from d), 'a new post is a draft');
select t.ok((select j ->> 'title' = 'The best desktop pets' from d), 'title trimmed');
select t.ok((select j -> 'tags' = '["desktop","pets"]' from d), 'tags tidied');
select t.ok((select (j ->> 'words')::int = 18 from d), 'words counted, links and labels left out');
select t.ok(public.blog_posts() = '[]'::jsonb, 'drafts stay hidden');
select t.ok(public.blog_post('best-desktop-pets') is null, 'a draft has no page');
select t.fails('select public.blog_save(''{"slug":"best-desktop-pets"}'')', 'slug_taken');

-- publish it
create temp table p1 as select public.blog_save((select j || '{"status":"published"}' from d)) as j;
select t.ok((select j ->> 'published_at' is not null from p1), 'publishing dates it');
select pg_sleep(0.01);
create temp table p2 as select public.blog_save((select j || '{"title":"Best desktop pets"}' from p1)) as j;
select t.ok((select (select j ->> 'published_at' from p1) = j ->> 'published_at' from p2), 'saving again keeps the date');
select t.ok((select j ->> 'updated_at' > (select j ->> 'updated_at' from p1) from p2), 'and moves the update time');

-- a second post, and a draft
select public.blog_save('{"slug":"floofs-vs-shimeji","kind":"compare","title":"Floofs vs Shimeji","status":"published",
  "body":[{"t":"table","head":["","Floofs","Shimeji"],"rows":[["Phone","Yes","No"]]}]}'::jsonb);
select public.blog_save('{"slug":"later","title":"Later"}'::jsonb);
select t.ok(jsonb_array_length(public.blog_admin_list()) = 3, 'the admin sees all three');

\echo '· reading'
set role anon;
select t.as_user(null);
select t.ok(jsonb_array_length(public.blog_posts()) = 2, 'two published');
select t.ok(public.blog_posts() -> 0 ->> 'slug' = 'floofs-vs-shimeji', 'newest first');
select t.ok(jsonb_array_length(public.blog_posts(10, 'list')) = 1, 'by kind');
select t.ok(not (public.blog_posts() -> 0 ? 'body'), 'the list leaves out the words');
create temp table one as select public.blog_post('best-desktop-pets') as j;
select t.ok((select j ->> 'title' = 'Best desktop pets' and jsonb_array_length(j -> 'body') = 2 and jsonb_array_length(j -> 'faq') = 1 from one), 'one post, whole');
select t.ok((select jsonb_array_length(j -> 'related') = 1 and j -> 'related' -> 0 ->> 'slug' = 'floofs-vs-shimeji' from one), 'something to read next');
select t.ok(public.blog_post('later') is null, 'still no draft');
select t.ok(public.blog_post('BEST-DESKTOP-PETS') ->> 'slug' = 'best-desktop-pets', 'any case');

\echo '· a new address'
set role authenticated;
select t.as_user('00000000-0000-0000-0000-0000000000e1');
select public.blog_save((select j || '{"slug":"best-desktop-pets-2026"}' from p2));
set role anon;
select t.ok(public.blog_post('best-desktop-pets') = '{"moved":"best-desktop-pets-2026"}'::jsonb, 'the old address says where it went');
select t.ok(public.blog_post('best-desktop-pets-2026') ->> 'title' = 'Best desktop pets', 'the new one works');
set role authenticated;
select t.fails('select public.blog_save(''{"slug":"best-desktop-pets","title":"x"}'')', 'slug_taken');
select public.blog_save((select j || '{"slug":"best-desktop-pets"}' from p2));
reset role;
select t.ok((select old_slugs = '{best-desktop-pets-2026}' from private.posts where slug = 'best-desktop-pets'), 'and remembers the other');

\echo '· views'
set role anon;
select public.site_hit('blog-best-desktop-pets', 'google.com', true);
select public.site_hit('blog-best-desktop-pets', '', false);
set role authenticated;
select t.as_user('00000000-0000-0000-0000-0000000000e1');
select t.ok((select (e ->> 'views')::int = 2 and (e ->> 'views_30')::int = 2
             from jsonb_array_elements(public.blog_admin_list()) e where e ->> 'slug' = 'best-desktop-pets'), 'reads counted per post');
select t.ok(public.site_report(7) -> 'pages' @> '[{"id":"blog-best-desktop-pets","views":2}]', 'and in the pages list');

\echo '· unpublishing and deleting'
select public.blog_save((select j || '{"status":"draft"}' from p2));
select t.ok(public.blog_post('best-desktop-pets') is null, 'back to a draft, off the site');
select public.blog_delete((select (j ->> 'id')::uuid from p2));
select t.ok(jsonb_array_length(public.blog_admin_list()) = 2, 'deleted');
reset role;
