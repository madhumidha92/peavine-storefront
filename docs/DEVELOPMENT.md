# Local development and verification

## Current startup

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

Use JDK 21, Maven 3.9 and Node 24. Work in a disposable copy for web builds because node_modules, .next and the generated npm lockfile are currently outside the root ignore rules. Never point tests at a production database. Unset JDBC_URL for the original Spring suite.

```sh
mvn -B -ntp package
node --test catalog-test.mjs
node web/check.mjs
(cd web && npm install && npm run build)
```

To run without Compose, start the JAR and web process in separate terminals after the builds. Set JDBC_URL and DB_PASSWORD on the Java process for a disposable PostgreSQL 17 instance with the peavine role and database. Without JDBC_URL the JAR uses the bundled catalog. The standalone JAR cannot render the Next product and department URLs.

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

Spring does not load .env on its own. Compose injects it into the API. Keep provider keys out of browser bundles. MinIO, R2, NRS, admin auth, production profiles and feed credentials have no current runtime configuration. Define their contracts with each future feature.
