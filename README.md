# Nara Tracker

Mutual-consent activity sharing between friends. Android (Kotlin, Compose, Material 3, Hilt) + Supabase (Postgres RLS, Edge Functions).

**Status: feature-complete for Phases 0–3 as source code, but never compiled or run by the author.** Read `SECURITY_RISKS.md` first.

## What's inside
- `supabase/migrations/` 0001 schema+RLS, 0002 consent hardening, 0003 invites/OAuth state/rate limits/cleanup
- `supabase/tests/` pgTAP: `rls_security_test.sql`, `rls_phase2_test.sql`, `account_deletion_test.sql`
- `supabase/functions/` `oauth-start`, `oauth-callback`, `webhook-ingest`, `notify-push`, `export-data`, `delete-account`; `_shared/` + Deno tests
- `app/` Android. Flavors: **live** (real Supabase) and **demo** (mock data, debug only, no release variant)
- `.github/workflows/ci.yml` runs all tests

## Run it
1. Prereqs: Android Studio (Ladybug+), JDK 17, Supabase CLI, Docker, Deno.
2. `supabase start && supabase db reset && supabase test db`
3. `deno test supabase/functions/_shared/`
4. Copy `local.properties.example` to `local.properties`; set `sdk.dir`, `SUPABASE_URL`, `SUPABASE_ANON_KEY` (from `supabase status`).
5. Android Studio: select **demoDebug** to see the UI with mock data, or **liveDebug** against local Supabase.
   (Emulator reaches the host at `http://10.0.2.2:54321`; allowed in debug builds only.)
6. Optional functions: `cp .env.example .env`, fill, `supabase secrets set --env-file .env`, `supabase functions serve`.
7. Optional push: add your `app/google-services.json`.
8. Release: `liveRelease` only, with an https `SUPABASE_URL`.

## Environment variable names
Android (`local.properties`): `SUPABASE_URL`, `SUPABASE_ANON_KEY`. The service-role key never goes in the app.
Edge Functions: see `.env.example`.

## Data sources
`user_shared` (Android share sheet, link or fingerprint only) and `verified` (official, user-authorized OAuth/webhook). Instagram and WhatsApp are User Shared only.

## Core flow
Owner enables a category for a friend → friend sees "Approve" in Friends → both approvals recorded → events visible. Pause, revoke, remove or block cut access immediately; grants are wiped so consent can't resurrect.
