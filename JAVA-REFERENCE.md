# Peavine Fine Wine & Spirits (Java edition)

A single Java 21 / Spring Boot app serves the existing HTML/CSS/JavaScript storefront and the Java APIs. No Node build, database, or JavaScript backend required.

## Run and edit

Open pom.xml in IntelliJ IDEA, or run with Java 21 and Maven 3.9+:

    mvn spring-boot:run

Open http://localhost:8080. To build and run the standalone jar:

    mvn clean verify
    java -jar target/peavine-site-1.0.0.jar

- Edit the public UI in src/main/resources/static.
- SiteApi.java owns the REST routes. UpstreamClient.java handles calls to Turnstile, Resend and OpenAI.
- API smoke tests cover static asset delivery, contact verification, provider failures and the chatbot response. External services use mocked calls in tests.
- The preset shopping guide works without credentials. The catalog is browse-only and is not a live inventory or price feed.

## Deploy in your account

Use a host that runs Java or Docker, such as Azure Container Apps. The included Dockerfile packages the whole site, and GET /api/health provides a simple health check. Run a local container with:

    docker build -t peavine-site .
    docker run --rm -p 8080:8080 peavine-site

The Free Cloudflare Workers runtime does not run this JVM app directly. You can still use Cloudflare DNS or register the domain elsewhere. For Azure deployment guidance: https://learn.microsoft.com/en-us/azure/container-apps/java-overview

## Enable the live features

Set the environment variables in .env.example using your IDE run config, your shell, or your hosting platform's secret store; Spring Boot does not automatically load .env files. Do not commit API keys.

1. Set PEAVINE_PUBLIC_ORIGIN to the exact HTTPS origin without a trailing slash (e.g., https://example.com). Set a Turnstile site and secret key for that host.
2. Set RESEND_API_KEY, CONTACT_FROM (a sender on a verified domain), and CONTACT_TO (the approved store inbox). Reply-To is the customer's validated address. Submit a real test and hit Reply before launch.
3. Set OPENAI_API_KEY (restricted project key) to enable live AI. OPENAI_MODEL is optional. The guide does not have live inventory, does not take orders, and requests disable storage. Set provider spend controls and enforce suitable rate limits at your public edge before enabling live integrations.
4. Keep server-side secrets on the hosting platform; the public settings endpoint only returns a Turnstile site key and whether features are enabled.

No provider credentials are included. If a feature isn't configured, the website does not pretend to send messages or use live AI.

## Catalog

Visit /catalog.html. The assortment is stored in src/main/resources/static/catalog.json. Each item has name, category, style, and a short description. The UI searches across those fields, filters by department, and can sort A–Z. This is a recommended assortment, not Peavine's verified stock. Add price and inventory only after you connect a real source or maintain them yourself. The catalog is separate from the chatbot; the AI does not infer inventory from it.

Optional search tests (Node.js 22+): node --test catalog-test.mjs

### Product thumbnail credits

In `src/main/resources/static/catalog-photos.json`, keys are exact names from `catalog.json`. Each photo entry points to a WebP under `src/main/resources/static/photos/` with its source, credit and license link. Keep credits visible if reusing those assets. Items without a verified photo show a generic illustration and “No photo.” Use retailer-authorized or store-shot photos when filling remaining gaps; don't substitute photos of another flavor, producer or vintage.

## Tobacco and nicotine reference

The public version shows a plain 21+ in-store category overview, without brand-level online ads. The local or private owner-review version can display the tentative cigarette and pouch reference by setting `TOBACCO_REFERENCE=true`. This flag does not provide authentication: never enable it on a public host. Before publishing product-level tobacco copy, verify the exact Nevada-listed/FDA-authorized SKU as applicable and get the digital advertising warnings reviewed. No online ordering, prices, vape brands, or unverified pouch name is offered.

## Pickup request workflow

The drinks catalog has an add-to-pickup-list action on each item. The request asks for name, phone, and email, confirms 21+ acknowledgment, and instructs the customer to wait for staff confirmation before coming in. There is no payment, stock promise, or tobacco ordering. No customer SMS is sent automatically. The browser stores only item names and quantities for the current tab, not contact details.

Enable the existing Turnstile and Resend setup first. The pickup request (including customer contact info) goes only to the configured store inbox. Resend receives a stable idempotency key for retries. Staff receive a separate short Twilio text with a reference number, no product names or customer data. A rejected text does not discard a request the email service already accepted. The owner alert is best-effort; check the inbox and provider delivery logs, not only SMS. There is no signed-in order dashboard or durable SMS retry queue.

In your host's server secret settings (not in source or chat), set PICKUP_SMS_TO to the approved owner mobile in E.164 form, TWILIO_ACCOUNT_SID, TWILIO_API_KEY_SID, TWILIO_API_KEY_SECRET and TWILIO_MESSAGING_SERVICE_SID. Obtain provider approval for the internal owner alert use case and complete the necessary U.S. sender registration or verification. Review ID verification and the customer privacy notice. Then set PICKUP_ENABLED=true and verify a real inbox receipt and owner SMS before going public. Keep pickup disabled until the sender and inbox work end-to-end.
