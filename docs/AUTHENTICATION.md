# Administrative authentication and recovery

[Local setup and first owner](ADMINISTRATION.md) · [Store permissions](AUTHORIZATION.md)

## Secrets and deployment

| Setting | Behavior |
| --- | --- |
| ADMIN_MFA_KEY | Unique standard Base64 encoding of 32 random bytes. Inject only into Spring and the initialization process from a managed secret store. Local mode with no key keeps staff login and bootstrap unavailable. Production requires a valid key. |
| ADMIN_EMAIL_FROM | Resend sender for staff verification. Set RESEND_API_KEY on Spring as well. [Setup instructions](STAFF-EMAIL.md). |
| ADMIN_IDLE_MINUTES | Default 20. At least one minute. Requests with an active session refresh the idle deadline. |
| ADMIN_LIFETIME_MINUTES | Default 480. At least the idle limit and at most 1440. Activity cannot extend this deadline. |
| PEAVINE_PUBLIC_ORIGIN | Exact external origin, no trailing slash. Compose passes the same value to Next as PUBLIC_ORIGIN. HTTPS is required with production profiles. |
| SPRING_PROFILES_ACTIVE, APP_ENV | Use production on both services for a production environment. The independent AGE_COOKIE_SECRET is for customer attestation only. |

Restrict secret access to the service and reviewed operators. Never log the environment, requests, credentials, cookies, TOTP keys or recovery values. The local .env is only a development convenience. Escrow each environment’s key independently from database backups. There is one active encryption key per environment. Preserve it across restarts. There is no automatic key rotation. Plan a controlled re-encryption or supervised re-enrollment and an isolated restore test before changing it. Losing the key makes existing authenticator seeds unreadable.

## Login and sessions

Spring Security uses Argon2id with a random 16-byte salt, a 32-byte result, 19 MiB memory, two iterations and parallelism one. Passwords must contain 15–256 characters and cannot be blank. Unknown identities also run a password comparison. Invalid credentials, disabled accounts and invalid factors have a generic failure response. Login is limited to eight requests per normalized identity per ten-minute window and 120 total requests per ten minutes across replicas. The global count includes reauthentication checks. Both login steps count. Successful authentication clears that identity’s bucket. A distinct account-bound bucket limits current-password confirmation. Add trusted ingress rate limits before public exposure. Client IP headers are never trusted.

All staff require a password and a separate verification step. With ADMIN_EMAIL_FROM set, an unenrolled user receives a six-digit code at the account’s stored email after a valid password and an active store grant. A pending unconfirmed authenticator seed is cleared. Existing confirmed authenticators retain their method. Email enrollment persists even if sending is disabled later. In that case use a saved recovery code or restore delivery. No provider failure grants a session.

A 256-bit random secret in a host-only, HttpOnly, SameSite=Strict PV_EMAIL cookie binds the code to the initiating browser. Secure is set on HTTPS. Only a SHA-256 digest of the user ID, secret and digits is stored in PostgreSQL. Codes expire in five minutes. A locked account allows one outstanding code, one accepted delivery per minute and five failed numeric guesses per challenge, subject to the overall login limits. A successful resend replaces the old challenge. Failed delivery cannot issue a new challenge. Successful sign-in consumes any pending challenge and clears the cookie. Account changes that revoke sessions also clear the challenge. Delivery uses a bounded synchronous call under the user lock. The provider handles message content, so restrict provider access and retention. Avoid shared mailboxes. Email depends on inbox security and is weaker than a phishing-resistant factor.

With no sender configured, new enrollments use the original authenticator flow. The initial password step returns a pending setup key only to the dedicated enrollment flow. Starting again replaces an unconfirmed key. The Java OTP library validates TOTP at the current 30-second step and one step on either side for clock skew. A locked user row records the greatest accepted step and rejects reuse. An enrollment expires after ten minutes. The stored seed is encrypted with JCA AES-256-GCM, a random 12-byte nonce, 128-bit tag and account UUID as authenticated data.

After confirmation the application issues eight random 128-bit recovery codes once. Only SHA-256 digests persist. Using a recovery code requires the password and removes its digest transactionally. This does not remove the enrolled authenticator. Do not send setup material to a QR service or include it in a URL.

Only the final successful step creates a new 256-bit opaque session token, replacing any presented session. Spring reconstructs the security context from a matching digest and an active, enrolled account on every admin request. The PV_STAFF cookie is host-only, HttpOnly, SameSite=Strict and scoped to /admin. Secure is set on HTTPS. Logout is a protected POST that deletes the database row and expires the cookie. Disabling an account, changing credentials, changing a grant, resetting MFA or explicitly revoking sessions invalidates all sessions for that account. Expired sessions cannot be used and absolute-expiry cleanup runs on new sign-ins.

The separate Spring Security chain uses a masked CSRF header and a host-only HttpOnly PV_CSRF cookie, rotated on sign-in and logout. GET /admin/api/csrf issues a token for the page. Every POST, including login, requires the exact configured Origin and X-XSRF-TOKEN. Next accepts only allowlisted operations, disallows queries, limits JSON to 12 KB, forwards only PV_STAFF, PV_CSRF and PV_EMAIL and never retries a submission. Responses are private, no-store and noindex. Staff pages have a nonce-based script policy, disabled framing and no referrer. Only the selected store ID is kept in sessionStorage. Neither age confirmation nor a store ID authenticates staff. Keep Spring and PostgreSQL private.

## Account recovery

1. If the inbox or device is unavailable, enter your email and password and choose **Use a recovery code**. Enter a saved single-use code. Contact another authorized owner to reset the authenticator. Verify identity using a separate trusted channel.
2. The owner checks the account and its store scope, revokes active sessions if needed and selects **Reset verification** with current-password confirmation. This clears the old factor, pending email challenge and recovery codes. Sign in again, verify using the configured method and save new codes. Resetting a password alone preserves MFA. When compromise is suspected, disable the account during investigation and rotate credentials before reactivation.
3. If the last owner loses both factors or cannot sign in, there is no public bypass or repeat bootstrap. Escalate to authorized database and security operators. Preserve the audit history and backup, verify ownership independently and require a reviewed recovery plan. Test any restore in isolation, invalidate restored sessions and reconcile subsequent changes before cutover. Do not overwrite account rows or delete history to unlock initialization.
