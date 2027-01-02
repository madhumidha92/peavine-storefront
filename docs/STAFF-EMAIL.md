# Peavine staff sign-in by email

Use your account password and a six-digit email code. No authenticator app is required for new accounts or for an owner who has seen the authenticator setup screen but has never confirmed a code. Keep the same database, account and password. Close any old setup tab.

## 1. Set up the sender

1. Create a [Resend account](https://resend.com/signup) and verify your address. For the simplest test, use the **same email address as your Peavine owner account**. Resend’s test sender `onboarding@resend.dev` only sends to the Resend account’s own email address.
2. To send to another address or to employees, add a sending domain you control in [Domains](https://resend.com/domains). Add the DNS records Resend shows at your DNS host and wait for verification. Use a sender on that verified domain. Each staff member should have a separate, private inbox.
3. In [API Keys](https://resend.com/api-keys), create a **Sending access** key authorized for the chosen sender. Store it in a password manager. If the app already uses a Resend key, confirm it permits this sender before reusing it. Replacing the shared key also affects existing contact and pickup email.
4. Never paste the key, verification codes, recovery codes, or the contents of .env into chat. Limit access to the Resend dashboard because messages contain login codes. Protect each mailbox with strong sign-in security.

## 2. Update the existing Mac installation

Run commands in the **same directory** where you ran the owner setup command. In the earlier separate worktree example this was `~/Projects/peavine-3b`. Keep the same Compose project and volume. Check the existing stack with the commands below.

```sh
docker compose ps
git status --short
```

Confirm the expected database is running. Resolve any local edits before switching versions. With no other users editing data, take a private backup. The following stops the web and API services while leaving PostgreSQL running.

```sh
(
  set -eu
  umask 077
  backup_dir=$(mktemp -d "$HOME/peavine-backup.XXXXXX")
  docker compose stop web api
  docker compose exec -T db pg_dump -U peavine -d peavine -Fc > "$backup_dir/peavine.dump"
  docker compose exec -T db pg_restore --list < "$backup_dir/peavine.dump" > /dev/null
  printf 'Backup saved in %s\n' "$backup_dir"
)
```

Stop on any error. Listing the archive checks that it is readable. See [database recovery](DATABASE-RECOVERY.md) for a full restore rehearsal. To test this feature before merge, update the same checkout.

```sh
git fetch origin feature/staff-email-verification &&
git switch --detach FETCH_HEAD
```

Keep the existing .env and its DB_PASSWORD, ADMIN_MFA_KEY and PEAVINE_PUBLIC_ORIGIN values. Do not generate a new key or run owner initialization again. Open the file privately.

```sh
nano .env
```

Set these two entries once. Fill in your actual API key after the equals sign. The test sender works only for your own matching Resend address. Replace it with your verified sender for other recipients.

```dotenv
RESEND_API_KEY=
ADMIN_EMAIL_FROM=onboarding@resend.dev
```

In nano press Control+O, Return and Control+X. Run the following.

```sh
docker compose config -q &&
docker compose up --build -d --wait --wait-timeout 300 &&
curl -fsS http://localhost:3000/api/health/ready
```

The API applies the V6 migration. Check for a healthy response. Avoid printing expanded Compose configuration because it includes secrets.

## 3. Confirm your email

Open a fresh [staff login page](http://localhost:3000/admin/login). Enter the existing email and password and choose **Continue**. Check the displayed destination. Enter the newest code in the same browser within five minutes. If prompted, replace the temporary password. Choose **Verify and sign in**. Save the eight single-use recovery codes privately before proceeding to the dashboard.

Each new login requires a fresh code. Check spam before resending. Resend becomes available after one minute. Only the newest successful send works. Five wrong numeric attempts invalidate a challenge. The shared sign-in limit is eight requests in ten minutes per identity, including both steps and resends.

## Troubleshooting

- **An authenticator setup key still appears.** Check that ADMIN_EMAIL_FROM is set in the same project, rebuild both services and open a fresh login tab. A previously confirmed authenticator stays active. Another authorized owner can reset verification after checking identity. Never reset the last enrolled owner this way.
- **Delivery failed.** Check the key permissions, sender domain and test-recipient restriction. Check Resend’s delivery status privately. Never share message contents. A failed send cannot grant a session. An enrolled staff member can choose **Use a recovery code** after entering email and password.
- **No code arrived.** Confirm the owner address was typed correctly at initialization. The destination is the saved staff address. An owner cannot redirect a sign-in code by changing a browser field. If you have no recovery access, follow [account recovery](AUTHENTICATION.md).
- **No email provider configured.** Leaving ADMIN_EMAIL_FROM blank keeps the original authenticator setup for unenrolled staff. Accounts already verified by email stay on email. Removing the setting does not switch them to another sign-in method.
