# Local development and verification

## Local startup

Use Docker with the Compose v2 plugin, free space for three images and build layers, and access to Docker Hub, Maven Central and npm. From a clean checkout, copy .env.example to .env if it does not exist. Set DB_PASSWORD to a unique local alphanumeric value and PEAVINE_PUBLIC_ORIGIN to http://localhost:3000. Leave all integrations disabled. Keep the file untracked.

```sh
docker compose config -q
docker compose up --build
```

In a second terminal check service state, application startup and the catalog.

```sh
docker compose ps
docker compose logs --tail=50 api web
docker compose exec db psql -U peavine -d peavine -c "select count(*) from products"
curl -fsS http://localhost:3000/api/health
curl -fsS http://localhost:3000/products/hoegaarden-belgian-white
```

Expect 343 products on a fresh seed. Check /, /catalog.html, /pickup.html and /sitemap.xml. Allow time for Java to finish starting. Stop using docker compose down and retain the volume. A changed password in .env does not rotate credentials on an existing volume.

## Independent checks

Use JDK 21, the included Maven 3.9.11 wrapper and Node 24. Keep generated builds out of Git. Never point tests at a production database. Unset JDBC_URL for the original Spring suite.

```sh
SPRING_PROFILES_ACTIVE=test ./mvnw -B -ntp verify
node --test catalog-test.mjs web/foundation.test.mjs
node web/check.mjs
npm ci --prefix web
npm audit --prefix web --audit-level=high
npm run build --prefix web
```

To run without Compose, start the JAR and web process in separate terminals after the builds. Set JDBC_URL and DB_PASSWORD on the Java process for a disposable PostgreSQL 17 instance with the peavine role and database. Without JDBC_URL the JAR uses the bundled catalog. The standalone JAR cannot enforce the age gate or render the Next product and department URLs. Keep port 8080 private. Run Next from web and retain the sibling src directory for static assets.

```sh
java -jar target/peavine-site-1.0.0.jar
```

```sh
cd web
API_URL=http://127.0.0.1:8080 PUBLIC_ORIGIN=http://localhost:3000 npm start
```

Run the [browser baseline](baseline/README.md) separately. The Java suite substitutes provider methods and the original web check substitutes fetch. Neither exercises real provider delivery or a database migration.

## Current environment contract

| Variables | Consumer and behavior |
| --- | --- |
| APP_ENV | Next environment, local by default. Use test for CI and production with HTTPS and a shared external signing secret. |
| SPRING_PROFILES_ACTIVE | Spring defaults to local. test reduces logging. production requires database settings and disables the tobacco draft. Set both profile variables explicitly. |
| AGE_COOKIE_SECRET | Next only. Set a random secret of at least 32 characters in production. For example, generate with openssl rand -hex 32. Never commit it. Blank locally generates an ephemeral key and a restart invalidates local decisions. |
| AGE_REMEMBER_DAYS | Whole number 1–30. Default 30. Applies only if selected. |
| DB_PASSWORD | Required by Compose for PostgreSQL and the API. Required for direct JDBC operation. |
| JDBC_URL | Set by Compose to jdbc:postgresql://db:5432/peavine. Java uses the fixed peavine user. Omit entirely for file mode. |
| PORT | Spring default 8080. Compose fixes it to 8080. Next defaults to 3000 when launched independently. |
| PEAVINE_PUBLIC_ORIGIN | External origin with no path or trailing slash. Use the exact HTTPS origin to enable providers. Compose defaults to http://localhost:3000. |
| API_URL, PUBLIC_ORIGIN | Next internal Spring address and external canonical origin. Compose sets these from service DNS and PEAVINE_PUBLIC_ORIGIN. Standalone defaults are http://localhost:8080 and http://localhost:3000. |
| TURNSTILE_SITE_KEY, TURNSTILE_SECRET_KEY | Public widget key and private server verification key. Both required with HTTPS for live forms. |
| OPENAI_API_KEY, OPENAI_MODEL | Optional guide. Model defaults to gpt-4.1-mini. Without configuration the guide runs locally. |
| RESEND_API_KEY, CONTACT_FROM, CONTACT_TO | Optional contact and pickup email. Configure a verified sender and approved inbox. |
| PICKUP_ENABLED, PICKUP_SMS_TO | Default false. Enabling requires contact configuration, a valid US owner phone number and all Twilio settings. |
| TWILIO_ACCOUNT_SID, TWILIO_API_KEY_SID, TWILIO_API_KEY_SECRET, TWILIO_MESSAGING_SERVICE_SID | Server-only owner alert configuration. |
| TOBACCO_REFERENCE | Default false. Never enable on a public system. |

Spring does not load .env on its own. Compose interpolates an explicit list of variables per service. Keep provider keys out of browser bundles. MinIO, R2, NRS, admin auth and feed credentials have no current runtime configuration. Define their contracts with each future feature.


## CI-equivalent verification

Run the independent commands above. For a PostgreSQL integration run supply JDBC_URL and DB_PASSWORD pointing only to a disposable empty PostgreSQL 17 database with the peavine role. The suite initializes schema and seed. Production credentials and live providers are unnecessary. Next performs its normal build checks. There are no TypeScript sources yet.

Use a fresh test volume for the following checks. A modified real catalog will intentionally fail the fixture count. Never run the outage steps against a shared environment.

```sh
docker compose config -q
docker compose build --check
docker compose build
docker compose up -d --wait --wait-timeout 150
node web/live-check.mjs
python -m pip install playwright==1.62.0 Pillow==13.0.0
python -m playwright install chromium
python docs/baseline/check.py --portable
python docs/baseline/flows.py
docker compose stop db
curl -i http://localhost:3000/api/health/live
curl -i http://localhost:3000/api/health/ready
docker compose up -d --wait db
curl -fsS --retry 5 --retry-delay 3 http://localhost:3000/api/health/ready
docker compose stop api
sleep 31
python docs/baseline/flows.py --offline
docker compose up -d --wait
```

Expect 200 for live and 503 for ready while the database is down. Match the hostname and port exactly to PEAVINE_PUBLIC_ORIGIN. For a custom loopback server set PUBLIC_ORIGIN for live-check.mjs, and pass --host 127.0.0.1 and --port as appropriate to the Python scripts. Match the reference browser and fonts and omit --portable to compare pixels. For a local equivalent to the CI security job with Trivy installed run the following on a clean checkout.

```sh
trivy fs --scanners vuln,secret --severity HIGH,CRITICAL --exit-code 1 .
```

The workflow in .github/workflows/verify.yml has independent backend, frontend, security and container jobs. It runs for pull requests and pushes to main and develop. No job deploys the application.
