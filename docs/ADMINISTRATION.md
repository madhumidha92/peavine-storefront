# Peavine staff console

Peavine gives staff a separate sign-in at [/admin/login](http://localhost:3000/admin/login). The customer age gate does not grant access. See [catalog editing](CATALOG-EDITING.md) for product copy and store visibility. Packages, inventory, prices, orders and store settings remain read-only or unavailable.

## Sign in by email

For staff who prefer an inbox code, [set up Resend for staff verification](STAFF-EMAIL.md). This also covers an owner who stopped at the authenticator setup screen. Keep the same Compose project, account, password and secrets. Do not initialize the owner a second time.

## Start an isolated local installation

Use Docker with Compose v2 and BuildKit. Keep only the web service exposed on loopback. For an existing database, first follow [backup and recovery](DATABASE-RECOVERY.md) and [migration](DATABASE-MIGRATION.md). Keep its existing DB_PASSWORD and ADMIN_MFA_KEY. Never replace an existing key with a generated one.

For a **fresh checkout without .env**, run the following from the repository root in a private terminal. The check prevents overwriting an existing configuration. Only run on an empty local Compose volume. Do not enable real email, SMS or other providers.

```sh
(
  set -eu
  set -C
  umask 077
  {
    printf 'PEAVINE_PUBLIC_ORIGIN=http://localhost:3000\n'
    printf 'DB_PASSWORD=%s\n' "$(openssl rand -hex 24)"
    printf 'ADMIN_MFA_KEY=%s\n' "$(openssl rand -base64 32)"
  } > .env
)
docker compose config -q
docker compose up --build -d --wait --wait-timeout 180
curl -fsS http://localhost:3000/api/health/ready
```

If .env already exists for a local Phase 2 installation, use a private editor to supply the missing key once, with 32 random bytes encoded as standard Base64. Store it separately in a password manager. Recreate the API after configuring it. Keep LEGACY_UPGRADE=false on an existing Phase 2 installation. Flyway runs V5 and V6 automatically. These migrations add no staff accounts.

## Create the first owner once

Run this exact command in an interactive terminal after the API is ready. Leave the terminal attached. Do not use shell arguments, command history, CI logs or environment variables for a real account password.

```sh
docker compose exec api java -jar /app/peavine.jar --init-owner
```

1. Enter your own email and display name at the prompts. Enter and confirm a unique password of 15–256 characters. The terminal hides password entry. Wait for the owner creation confirmation.
2. Visit http://localhost:3000/admin using that exact hostname. Enter the same credentials. With ADMIN_EMAIL_FROM configured, enter the six-digit code sent to your account email in the same browser within five minutes. Otherwise add the displayed setup key to your authenticator as a time-based account using SHA-1, six digits and 30-second periods. Enter the current code within ten minutes.
3. Save all eight single-use recovery codes in private storage separate from your email account or authenticator. They appear only on this confirmation screen. Select **I saved my codes** to reach the dashboard.
4. Enroll a second trusted owner before relying on staff sign-in. Confirm that both can sign in independently. Sign out on shared devices.

The command starts a separate non-web JVM. It locks the account table and refuses initialization if an account or bootstrap record already exists. It grants OWNER only for PEAVINE-001. Normal startup cannot trigger it. Noninteractive stdin is supported for the isolated test runner. There is no public registration path. No environment has a default staff password.

## Daily use

- **Dashboard** shows the selected store. Total counts all mapped master products. Active is a master flag. Hidden is a separate listing flag. They can overlap. Reference only means no active package. Brands and departments are distinct linked names. Product photos include active product or variant associations.
- Pricing and inventory each count products with at least one active variant verified at the current instant. Verified inventory includes a real zero balance. Products needing review lack a brand, primary department, photo, or a single active package with both current price and verified balance. This measure describes missing information and does not authorize a sale.
- **Products** searches names and filters by category, brand, lifecycle, photo and inventory. Each page has up to 20 rows. Open a product for its permanent slug, UUID, image credit and package details. Unknown values stay unknown. A store selector appears in the top bar. Only assigned stores are listed.
- **Staff accounts** lets an owner add an account with a role and a temporary password. Deliver that password privately after verifying identity. First sign-in requires a different password and email or authenticator verification. Complete setup promptly, or disable unused accounts. Temporary passwords remain valid until used or replaced.
- Select **Manage** to assign a role or another store you own, revoke the selected location, change status, reset a password or verification method, or revoke all sessions. Confirm with your own current password. User-wide changes require sufficient scope across the target’s stores. Changes invalidate the affected user’s sessions. Reinstating access never revives a previous session.
- **Security** changes your password and signs you out. **Audit log** shows permitted events for the selected store. See [roles](AUTHORIZATION.md), [authentication and recovery](AUTHENTICATION.md) and [audit logging](AUDIT-LOGGING.md).

## Verification

Run `SPRING_PROFILES_ACTIVE=test ./mvnw -B -ntp verify` with Java 21 and Docker available. Spring uses disposable PostgreSQL 17 Testcontainers. Run the commands in [development](DEVELOPMENT.md) for the public storefront.

For the browser test use a **separate new Compose project with no initialized owner**, port 3000 free, a disposable key and all integrations disabled, including an empty ADMIN_EMAIL_FROM. This command deliberately creates synthetic accounts, enrolls MFA and verifies repeat initialization fails. It also temporarily changes a description, checks a stale edit in another tab, waits for a public cache refresh, restores the description, then hides and republishes the test listing. Versions and audit rows remain. Never use it against a real or previously initialized volume.

```sh
python -m pip install playwright==1.62.0 pyotp==2.9.0
python -m playwright install chromium
python docs/baseline/admin.py --bootstrap-compose-fixture
```

Optional `--screenshots /tmp/peavine-staff` captures the empty login form, desktop and mobile dashboard, product list, product editor and visibility confirmation. The test skips credential, enrollment and recovery screens. Stop the local stack with `docker compose down`. Keep any volume containing real work.
