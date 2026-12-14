# Releasing Floofs

Every build people install is signed with the Floofs release key. The key is never in this
repository: it lives in the repository's GitHub secrets, and its owner keeps a backup copy.
Lose both and Google Play can't take updates signed with a new one without a support request,
and phones with the website version can't update at all, so keep the backup somewhere safe.

## The four secrets

GitHub → this repository → Settings → Secrets and variables → Actions → New repository secret:

| Name | Value |
|---|---|
| `FLOOFS_KEYSTORE_BASE64` | the key file, base64-encoded (one long line) |
| `FLOOFS_KEYSTORE_PASSWORD` | the key's password |
| `SUPABASE_URL` | the Supabase project URL |
| `SUPABASE_ANON_KEY` | the Supabase publishable key |

## Making a release

1. Raise `versionCode` and `versionName` in `app/build.gradle.kts`.
2. Actions → Release → Run workflow. The `floofs` artifact holds `Floofs-<version>.aab` (upload it to
   Google Play) and `Floofs-<version>.apk` (the website's download). Pushing a tag such as `v0.9.0`
   does the same and also publishes both files as a GitHub release.

## Building on your own machine

Put the key's path and password in `local.properties` (never committed):

```
release.keystore=/path/to/floofs-release.jks
release.password=…
```

or set `FLOOFS_KEYSTORE` and `FLOOFS_KEYSTORE_PASSWORD`. Then `./gradlew :app:bundleRelease :app:assembleRelease`.
Without the key a release build stops with an error rather than sign with the debug key.

## Google Play signing

Google Play signs the copies it delivers with the app signing key. Floofs uploads its own release key
as that key (Play Console → Test and release → App integrity → Play app signing → "Use a key from Java
keystore"), so the Play version and the website version are signed the same way and update each other.
