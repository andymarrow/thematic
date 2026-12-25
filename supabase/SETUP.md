# Setting up Supabase for Floofs

This is what you do once so people can sign in, open boxes, collect, swap and battle.
It takes about 30 minutes on a computer. Nothing here costs money.

Keep a notes file open while you go. You'll save five things in it:

1. the database password (Part 1)
2. the Callback URL (Part 3)
3. the Google Client ID (Part 4)
4. the Google Client secret (Part 4)
5. the publishable key (Part 7)

## Part 1. Create the Supabase project

1. Go to [supabase.com/dashboard](https://supabase.com/dashboard) and sign in.
2. The first time, Supabase asks you to create an **organization**: name `Floofs`, type **Personal**, plan **Free**, then **Create organization**.
3. Press **New project** and fill in:
   - **Project name**: `floofs`
   - **Database password**: press **Generate a password**, copy it and save it in your notes (1).
   - **Region**: the one closest to where most of your players live.
   - If you see choices about **Data API** or security, leave them as they are. The Data API has to stay on
     (it's how the app talks to Supabase) with the `public` schema.
4. Press **Create new project** and wait a minute or two until the project page has finished setting up.

## Part 2. Load the database

1. In the left sidebar open **SQL Editor** and start a **New query**.
2. Open [`collect.sql`](collect.sql), copy all of it, paste it into the editor and press **Run** (or Ctrl+Enter).
   - You should see **Success. No rows returned**.
   - If Supabase warns that the query has destructive operations, press **Run this query**. The warning is about
     the delete-account function inside the file; nothing already in the database is removed.
3. Start another **New query**, paste all of [`battle.sql`](battle.sql) and press **Run**. Same message.
   Always `collect.sql` first, then `battle.sql`.
4. To check: open **Table Editor**, change the schema menu at the top left from `public` to `private`.
   You should see 11 tables: `battle_offers`, `battles`, `blocks`, `creatures`, `friends`, `moves`,
   `profiles`, `reports`, `species`, `teams`, `trades`.

You can run both files again whenever they change in an update. They never delete anything.

## Part 3. Copy Supabase's Callback URL

1. Left sidebar: **Authentication**, then **Sign In / Providers**.
2. In the list of providers click **Google**. A panel opens.
3. Find **Callback URL (for OAuth)** and press its copy button. Save it in your notes (2). It looks like
   `https://abcdefghijklmnop.supabase.co/auth/v1/callback`.
   The `abcdefghijklmnop` part is your project's ID; you'll need it again in Part 4.
4. Leave this tab open. Don't save anything here yet.

## Part 4. Google Cloud: make the sign-in client

Open a new tab.

### 4a. Create a Google Cloud project

1. Go to [console.cloud.google.com](https://console.cloud.google.com) and sign in with the Google account that should own Floofs.
2. Click the project picker at the top left (next to the Google Cloud logo), then **New project**.
3. **Project name**: `Floofs`. Leave **Location** as it is. Press **Create**.
4. When it's ready, choose **Select project**. The top bar must say `Floofs` before you go on.

### 4b. Set up the sign-in screen

1. Go to [console.cloud.google.com/auth/overview](https://console.cloud.google.com/auth/overview) (**Google Auth Platform**) and press **Get started**.
   - **App information**: App name `Floofs`, User support email: your email. **Next**.
   - **Audience**: **External**. **Next**.
   - **Contact information**: your email. **Next**.
   - **Finish**: tick that you agree to the Google API Services: User Data Policy. **Continue**, then **Create**.
2. Left menu **Branding**. Under **Authorized domains** press **Add domain** and type your project's domain,
   for example `abcdefghijklmnop.supabase.co` (no `https://`, no slash at the end). Press **Save** at the bottom.
   A logo makes Google check the brand first, so add it later (4e).
3. Left menu **Data Access**. Press **Add or remove scopes**, tick `.../auth/userinfo.email`,
   `.../auth/userinfo.profile` and `openid`, press **Update**, then **Save**.

### 4c. Create the client

1. Left menu **Clients**, then **Create client**.
2. **Application type**: **Web application**. (Web, even though Floofs is an Android app: the sign-in page is Supabase's, opened in the phone's browser.)
3. **Name**: `Floofs Supabase`.
4. Leave **Authorized JavaScript origins** empty.
5. Under **Authorized redirect URIs** press **Add URI** and paste the Callback URL from Part 3, exactly.
6. Press **Create**.
7. A box shows the **Client ID** and the **Client secret**. Copy both into your notes now (3 and 4), and also press
   **Download JSON** as a backup. **Google shows the secret only this once.** If you lose it, open the client
   and add a new secret.

### 4d. Let everyone sign in

1. Left menu **Audience**, press **Publish app** and confirm. The status changes from Testing to In production.
   Floofs only asks for a name and an email, so Google doesn't need to review it.
2. Google's sign-in page will say "to continue to abcdefghijklmnop.supabase.co". That's normal, and sign-in works.

### 4e. Show "Floofs" and the logo on Google's page (optional)

Google only shows the name and logo after it checks the brand, which takes a few days. Sign-in keeps working meanwhile.

1. Make sure the website is online with `/privacy` and `/terms`.
2. In [Google Search Console](https://search.google.com/search-console), signed in with a Google account that is
   an **Owner** of the Cloud project, add the domain `miheretab.space` (choose **Domain**, not URL prefix) and copy
   the TXT record it gives you. The domain's DNS is on Vercel: in Vercel open **Domains**, then `miheretab.space`,
   and add a record with name `@` (or empty), type `TXT` and that value. It doesn't matter which email the Vercel
   account uses. Back in Search Console press **Verify**, and leave the record there for good.
   Then wait 24 hours before asking Google to look again.
3. **Branding** in Google Auth Platform:
   - **App logo**: the app icon as a 120×120 PNG (`assets/img/icon.svg` in the website, without the rounded corners).
   - **Application home page**: `https://floofs-world.miheretab.space/`
   - **Application privacy policy link**: `https://floofs-world.miheretab.space/privacy`
   - **Application terms of service link**: `https://floofs-world.miheretab.space/terms`
   - **Authorized domains**: `miheretab.space` and your `abcdefghijklmnop.supabase.co`
   - **Developer contact information**: your email.
   Press **Save**.
4. **Verification Center** in the left menu: press **Verify branding** (or **Prepare for verification**) and submit.

## Part 5. Switch Google on in Supabase

1. Go back to the Supabase tab with the Google panel from Part 3.
2. Turn on **Enable Sign in with Google**.
3. **Client IDs**: paste the Client ID (it ends in `.apps.googleusercontent.com`).
4. **Client Secret (for OAuth)**: paste the secret (it starts with `GOCSPX-`).
5. Leave the other switches off.
6. Press **Save**.

## Part 6. Let the app come back after signing in

1. Left sidebar: **Authentication**, then **URL Configuration**.
2. **Site URL**: replace `http://localhost:3000` with `https://floofs-world.miheretab.space` and press **Save changes**.
   It's only the fallback; the app always asks for `floofs://auth` by name.
3. **Redirect URLs**: press **Add URL** and add both, then press **Save URLs**:
   - `floofs://auth` (the app)
   - `https://floofs-world.miheretab.space/**` (any page on the website, for signing in there later)

## Part 7. Copy the two values the app needs

1. **Project URL**: your Callback URL without the end, for example `https://abcdefghijklmnop.supabase.co`.
2. **Publishable key**: **Project Settings** (the gear at the bottom of the sidebar), then **API Keys**.
   Copy the **Publishable key**; it starts with `sb_publishable_`. Save it in your notes (5).

Never put the **secret** key (`sb_secret_…`), the legacy **service_role** key, the database password or the
Google Client secret into the app, the website or a chat. The publishable key is made to be public:
everything it can reach goes through the functions in `collect.sql`, which check who is asking.
(The legacy **anon** key also works, but Supabase retires it in 2027.)

## Part 8. Put them into the app

In the app's folder, open `local.properties` (next to `settings.gradle.kts`; Android Studio created it) and add:

```
supabase.url=https://abcdefghijklmnop.supabase.co
supabase.anonKey=sb_publishable_xxxxxxxxxxxxxxxx
```

Then build the app as usual. `local.properties` is never committed, so the key stays out of the repository.
Without these two lines the app still builds and works; collecting, swapping and battles just stay hidden.

## Part 9. Try it on a phone

1. Install the new build over the old one and open Floofs. A **Collect** tab (🎁) appears at the bottom.
2. Tap **Sign in with Google**, choose your account. The browser closes and you're back in Floofs.
3. **Pick a name** (at least 3 letters) and press **Save**. Your collection opens with a box waiting.
4. In Supabase, **Authentication** → **Users** now lists you, and **Table Editor** → `private` → `profiles` has your name.

### If something goes wrong

| What you see | What to fix |
| --- | --- |
| Google: **Error 400: redirect_uri_mismatch** | The redirect URI in 4c doesn't match the Callback URL exactly. Fix it, then wait 5 minutes (Google can take longer). |
| Google: **Access blocked** or "this app is being tested" | Part 4d: press **Publish app**. |
| After choosing your account, the browser stays open on an empty or "localhost" page | Part 6: `floofs://auth` is missing or misspelled. |
| "Unsupported provider" or "provider is not enabled" | Part 5: the Google switch wasn't saved. |
| No **Collect** tab | The app was built without the two lines from Part 8. |
| Floofs says **Can't reach Floofs right now** for everyone | The free project paused after a week with nobody using it. Open the dashboard and press **Restore project**. |

## The website's shared collections (later)

The website can show anyone's shared collection at `/u?h=<name>`. Once the site is online, put the same
Project URL and publishable key in `assets/js/config.js` in the website repository:

```js
export const SUPABASE_URL = 'https://abcdefghijklmnop.supabase.co'
export const SUPABASE_KEY = 'sb_publishable_xxxxxxxxxxxxxxxx'
```

## Wishes, your inbox and the $4.99 pass

One more file, [`extras.sql`](extras.sql). Run it after `collect.sql` and `battle.sql`, the same way as in Part 2.
It adds the "Tell us" form, your inbox, and the record of who has unlocked everything.

**Make yourself the admin.** In the SQL Editor run this once, with the email you signed in to Floofs with:

```sql
insert into private.admins select id from auth.users where email = 'you@example.com' on conflict do nothing;
```

Open Floofs, then **Settings**: an **Inbox** row appears. Every wish and message lands there. As the admin you
always have everything, and you can give someone the pass for free: in the Inbox type their Floofs name or email,
or open them in **Insights** and tap **Give the pass**. Someone who hasn't signed up yet gets it when they sign in
with that email. A pass someone paid for can't be taken back there.

**Pictures with a note.** People can add up to three pictures in **Tell us** (a hat they like, something that looks
wrong). Run [`notes_pics.sql`](notes_pics.sql) after `extras.sql`, the same way (and again whenever you run
`extras.sql` again). The pictures stay in your database, only you can see them: in the app's Inbox each note says how
many it has, and on `https://floofs-world.miheretab.space/admin` under **Inbox** you see them, and click one to see it
big. Deleting a note deletes its pictures. Until this file is run, notes still arrive, without their pictures.

**Taking payments with Polar.**

1. At [polar.sh](https://polar.sh) create an organization, then **Catalog → New Product**: name `Floofs`,
   **One-time purchase**, fixed price **$4.99**.
2. **Catalog → Checkout Links → New**: pick the product. Success URL:
   `https://floofs-world.miheretab.space/thanks?checkout_id={CHECKOUT_ID}`. Copy the link it gives you.
3. Make up a long random text (40 letters or more). This is the **hook key**. In the SQL Editor run:

   ```sql
   select private.set_hook_key('the long random text');
   ```

4. The website is served by your portfolio project on Vercel (`andy-works`): `floofs-world.miheretab.space`
   points there, the pages live in its `public/floofs-world/` folder, and `app/floofs-world/api/polar/route.ts`
   is the small program Polar calls. After a change in the `floofs-world` repository, copy it across with
   `scripts/sync-floofs-world.sh` in the portfolio and deploy.
   To check: open `https://floofs-world.miheretab.space/api/polar` in a browser. It should say **POST only**.
5. In Polar: **Settings → Webhooks → Add Endpoint**: URL `https://floofs-world.miheretab.space/api/polar`,
   format **Raw**, events **order.paid** and **order.refunded**. Copy its **secret**.
6. In Vercel, on the portfolio project, **Settings → Environment Variables**:
   - `POLAR_WEBHOOK_SECRET`: the secret from step 5
   - `FLOOFS_HOOK_KEY`: the same long random text as step 3
   - `POLAR_PRODUCT_ID` (optional): the product's ID, so only this product unlocks Floofs

   Then **Redeploy**.
7. In the website repository open `app.json`, paste the checkout link from step 2 into `"checkout"` and set
   `"selling": true`. Until then nothing in the app is locked.

Never put the webhook secret or the hook key in a file in either repository.

Try it first on [sandbox.polar.sh](https://sandbox.polar.sh) (a separate account) with the card `4242 4242 4242 4242`.

## Insights: who uses Floofs

One more file, [`insights.sql`](insights.sql). Run it after `extras.sql`, the same way as in Part 2.
Then, as the admin, **Settings → Insights** shows how many people visit the website, download, use the app,
sign up and unlock everything; which squads, characters and looks are out on phones; who comes back; and a
page for each person: their days, phones, characters, collection, battles, trades and friends.

Phones check in when the app opens and once a day while characters are out (a made-up number, the app
version, the phone's make and Android version, the squad and the look). Macs and Windows PCs do the same.
The website counts visits and presses of each download button without cookies, and not at all for browsers
that ask not to be tracked.

**On the website:** open `https://floofs-world.miheretab.space/admin` and sign in with the admin's Google
account. It shows visits, new visitors, download presses for phone, Mac and Windows, how many opened Floofs
for the first time and how many use it, passes sold, the pages people look at and where they came from.
After an update of `insights.sql`, run the whole file again: it keeps everything already counted.

## The blog

One more file, [`blog.sql`](blog.sql). Run it after `insights.sql`, the same way. It makes the blog, a place for its
pictures, and six starter posts as drafts.

Then open `https://floofs-world.miheretab.space/admin`, sign in as the admin and choose **Blog**. Read a draft, change
what you like and press **Publish**: it is on `https://floofs-world.miheretab.space/blog` within a minute, in the
sitemap and in the feed, and Bing is told about it straight away. **SEO** on the same page checks what search
engines see, lists what each post still needs, and has ideas for what to write next.

After an update of `blog.sql`, run the whole file again: posts already written stay as they are.

## Everyone, and talking with the floofs

One more file, [`people.sql`](people.sql). Run it after `blog.sql`, the same way.

**People** on `https://floofs-world.miheretab.space/admin` then lists everyone who uses Floofs: each account (with
every phone and computer it signed in on) and each phone or computer where nobody signed in, since most people
never do. For each: what they use Floofs on, on how many days (and how many lately), and when they were first and
last seen. Find someone by name, email or device; show only accounts, only those without one, or one kind of device.

**Talking** (an experiment): people you pick can talk with a floof by voice, its mouth moving as it speaks.
1. Make a Gemini key at [aistudio.google.com](https://aistudio.google.com/apikey).
2. On the admin page choose **Talking**, paste the key and press **Save**. It stays in the database: nobody can
   read it back, and it never goes into the apps. Only its last four characters are shown.
3. In **People**, switch **Talking** on for the people who may try it. They get a microphone button on their
   floofs' page in the app (signed in, with the newest app).

A conversation lasts up to five minutes, and each person can have 30 a day (600 for everyone), so a key can't run
up a big bill. Gemini Live costs about $0.02 a minute of talking on a paid key. The file switches on Supabase's
`http` extension, which the database uses to ask Google for a pass for each conversation.

After an update of `people.sql`, run the whole file again: the key and who may talk stay as they are.

## Giving Floofs as a gift

Run `supabase/gifts.sql` in the SQL Editor (after `extras.sql`). Running it again is harmless. Don't run `extras.sql`
again on its own afterwards: run `notes_pics.sql` and `gifts.sql` after it, in that order.

Nothing to change in Polar or Vercel: a gift is paid at the same checkout as the pass, with the gift as the payment's
reference, and the payment hook tells the database, which marks the gift paid instead of giving the buyer the pass.

- Giving: floofs-world.miheretab.space/gift. Sign in, write who it's for and a short note (both optional), pay $4.99.
  The giver gets a link to send any way they like; their gifts and links stay on that page.
- Opening: the friend opens the link, signs in, and has everything on every device they sign in to. Someone who has
  the pass already is told to pass the link on (the gift stays unopened).
- A refund on Polar ends the gift, and the pass it gave if it was opened.
- In the admin's numbers, an opened gift counts as a paid pass.
- The admin's **Gifts** section lists every gift: who gave it, who it's for and the note, whether it's been opened
  and by whom, and its payment, with a copy of the link for a giver who lost it. (It needs `gifts.sql` from after
  Christmas 2026: run it again if Gifts asks for it.)

## Instagram and Facebook

- **Instagram sign-in isn't possible.** Meta shut down the Instagram login for apps
  ([Instagram Basic Display API, ended December 4, 2024](https://developers.facebook.com/blog/post/2024/09/04/update-on-instagram-basic-display-api/))
  and Supabase has no Instagram provider. People can still share their Floofs to Instagram as pictures.
- **Facebook works** if you want it later: create an app at [developers.facebook.com](https://developers.facebook.com),
  add **Facebook Login**, paste Supabase's callback URL there, and switch on **Facebook** in Supabase the same way as Google.
  The app already knows how to sign in with any provider Supabase has; it only needs a second button.

## Good to know

- **Free plan pause:** Supabase pauses free projects after a week with no activity. Players would see "can't reach Floofs"
  until you press **Restore** in the dashboard. Once real people use it every day this won't happen; the Pro plan never pauses.
- **Reports:** if someone reports a name, it lands in the `private.reports` table (Table Editor → `private` schema).
  To rename a bad name: edit that row in `private.profiles` and change `handle`.
- **Deleting an account:** players can do it themselves in the app (Settings → Account → Delete account).
  Google Play also asks for a web page where people can ask for deletion; the website has one at `/delete`.
- **Odds** live in `collect.sql` (`open_box`). If you change them, change the numbers the app shows too
  (`app/src/main/java/app/thematic/character/Wilds.kt`, `Odds`).
- **Creatures and powers** are made in the app (`Wilds.kt`, `battle/Battle.kt`). The lists in `collect.sql` and
  `battle.sql` are copies; the app's tests say when they're out of step and write the new lines for you.
- **Battles** are played by the server from its own dice; the phone only shows them. A player can battle 40 times
  a day, and the first win after 20 hours gives a free box. Friendly battles between friends give nothing.
