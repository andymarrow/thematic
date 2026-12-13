# Setting up Supabase for Floofs

This is what you do once so people can sign in, open boxes, collect, trade and battle.
It takes about 20 minutes. Nothing here costs money on the free plan.

## 1. Create the project

1. Go to [supabase.com/dashboard](https://supabase.com/dashboard) and choose **New project**.
2. Name it `floofs`, pick a strong database password (keep it somewhere safe), and choose the region closest to most of your players.
3. Wait until the project says it's ready.

## 2. Load the database

1. In the project, open **SQL Editor** and choose **New query**.
2. Open [`collect.sql`](collect.sql) from this folder, copy all of it, paste it in, and press **Run**.
   You should see "Success. No rows returned".
3. Do the same with [`battle.sql`](battle.sql) (it needs `collect.sql` first).

You can run both files again whenever they change in an update. They never delete anything.
Always run them in that order: `collect.sql` first, then `battle.sql`.

To check it worked: **Table Editor**, pick the `private` schema in the schema menu, and you'll see
`profiles`, `creatures`, `species`, `friends`, `trades` and the rest.

## 3. Turn on Google sign-in

### In Google Cloud

1. Open [console.cloud.google.com](https://console.cloud.google.com), create a project called `Floofs` (or use one you have).
2. Go to **Google Auth Platform** ([console.cloud.google.com/auth/overview](https://console.cloud.google.com/auth/overview)) and press **Get started**:
   - **Branding**: app name `Floofs`, your support email.
   - **Audience**: **External**. Once it works, press **Publish app** so anyone can sign in (not only test users).
   - **Data Access**: the defaults (`email`, `profile`) plus `openid` are all Floofs needs. Don't add more.
3. **Clients** → **Create client**:
   - Application type: **Web application** (yes, web, even though Floofs is an Android app: the sign-in happens on Supabase's page).
   - Name: `Floofs Supabase`.
   - **Authorized redirect URIs** → **Add URI**: paste the callback URL from Supabase (next section). It looks like
     `https://<your-project>.supabase.co/auth/v1/callback`.
   - Press **Create** and copy the **Client ID** and **Client secret**.

### In Supabase

1. **Authentication** → **Sign In / Providers** → **Google**.
2. Switch it on, paste the **Client ID** and **Client secret**, and copy the **Callback URL** shown there into Google (above).
3. **Save**.

## 4. Let the app come back after signing in

1. **Authentication** → **URL Configuration**.
2. Under **Redirect URLs** press **Add URL** and enter exactly:

   ```
   floofs://auth
   ```

3. **Site URL** can be your website's address (it's only used as a fallback).

## 5. Put the project into the app

1. In Supabase open **Project Settings** → **API Keys** (or the **Connect** button at the top) and copy:
   - the **Project URL** (`https://<your-project>.supabase.co`)
   - the **publishable** key (`sb_publishable_…`), or the legacy **anon** key. Both work.
   Never use the **secret** / **service_role** key in the app or the website.
2. In the app's folder, open `local.properties` (next to `settings.gradle.kts`; Android Studio created it) and add:

   ```
   supabase.url=https://<your-project>.supabase.co
   supabase.anonKey=sb_publishable_xxxxxxxxxxxxxxxx
   ```

3. Build the app as usual. `local.properties` is never committed, so the key stays out of the repository.
   Without these two lines the app still builds and works; collecting, trading and battles just stay hidden.

The publishable key is meant to be public: everything it can reach goes through the functions in
`collect.sql`, which check who is asking.

## 6. The website's shared collections (optional)

The website can show anyone's shared collection at `u.html?h=<name>`.
Put the same Project URL and publishable key in `assets/js/config.js` in the website repository:

```js
export const SUPABASE_URL = 'https://<your-project>.supabase.co'
export const SUPABASE_KEY = 'sb_publishable_xxxxxxxxxxxxxxxx'
```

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
  Google Play also asks for a web page where people can ask for deletion; the website has one at `delete.html`.
- **Odds** live in `collect.sql` (`open_box`). If you change them, change the numbers the app shows too
  (`app/src/main/java/app/thematic/character/Wilds.kt`, `Odds`).
- **Creatures and powers** are made in the app (`Wilds.kt`, `battle/Battle.kt`). The lists in `collect.sql` and
  `battle.sql` are copies; the app's tests say when they're out of step and write the new lines for you.
- **Battles** are played by the server from its own dice; the phone only shows them. A player can battle 40 times
  a day, and the first win after 20 hours gives a free box. Friendly battles between friends give nothing.
