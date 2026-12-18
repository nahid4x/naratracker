# Security risk register

**Nothing here has been compiled or run by the author.** Items marked Open must be verified on your machine/CI before release.

| # | Risk | Status | Mitigation / what to verify |
|---|------|--------|-----------------------------|
| 1 | SQL, RLS and pgTAP tests never executed against a live DB | **Open** | `supabase db reset && supabase test db` (3 files, 31 checks). Fix any failure before anything else |
| 2 | Kotlin and Gradle never compiled | **Open** | Expect compile errors on first build |
| 3 | `postgres`-role policies assume migrations run as `postgres` | Open | Confirm in `supabase db reset` output; adjust role if your owner differs |
| 4 | Per-device "Remove" deletes the device row only; the refresh token stays valid | Open | Use "Sign out of all devices" (`scope=global`). True per-session revoke needs a custom auth hook |
| 5 | Facebook posts need `user_posts` permission and Meta app review | Accepted | Until approved, verified events cannot arrive; the app works via User Shared |
| 6 | Instagram / WhatsApp have no official activity API | Accepted | Shown as Limited / User Shared only |
| 7 | No certificate pinning | Open | Consider pinning the Supabase host before release |
| 8 | `nara.example.app` is a placeholder; assetlinks.json not published | Open | Replace host in manifest, `MainActivity`, `LiveRepositories`, `config.toml`, `.env` |
| 9 | FCM works only with your `google-services.json` and `FCM_SERVICE_ACCOUNT` | Open | Without them push is silently disabled |
| 10 | OAuth callback relies on the provider honouring `code_challenge` | Open | State is single-use, expiring and user-bound regardless (tested) |
| 11 | Android unit tests cover pure logic only; no instrumented/UI tests | Open | Add Compose UI tests |
| 12 | Email enumeration via sign-up / sign-in responses | Open | Verify GoTrue config; invite flow is enumeration-safe (tested) |
| 13 | Verified-event webhook assumes you configure the provider to send `x-signature-256` / `x-timestamp` | Open | Meta signs differently; add an adapter before using Meta webhooks directly |
| 14 | Demo flavor ships mock data | By design | No release variant exists for `demo` |

## Security test coverage (spec section 6)
| Test | Where |
|---|---|
| Unauthorized access, cross-user leakage, permission bypass | `rls_security_test.sql` |
| Revoked consent, block overrides permission, paused sharing | `rls_security_test.sql` |
| Forged events / forged friend requests / forged viewer consent | `rls_security_test.sql`, `rls_phase2_test.sql` |
| Token leakage | `rls_phase2_test.sql` (no token columns, tables denied), `security_test.ts` (ciphertext) |
| Webhook invalid signature, tampering, replay | `security_test.ts`, `webhook_receipts` unique key |
| OAuth CSRF (state), PKCE vector | `security_test.ts` |
| Rate limiting | `rls_phase2_test.sql` (limiter, event flood, invite cap) |
| Account deletion cleanup | `account_deletion_test.sql` |
