# Editing the reference catalog

[Staff setup](ADMINISTRATION.md) · [Permissions](AUTHORIZATION.md) · [Audit history](AUDIT-LOGGING.md)

## Edit an existing product

1. Sign in at [/admin/products](http://localhost:3000/admin/products) and check the selected store. Search by name and open a product. Confirm its UUID, permanent slug and package status.
2. Choose **Edit details** to change shared copy. Review the displayed stores and visibility. The same text applies at all listed stores, including currently hidden listings. Use verified facts only. Do not enter credentials, customer information, unverified package details, offers or availability claims.
3. Use plain text without markup, angle brackets, control characters or line breaks. Limits are 100 characters for style, 1,200 for description, 100 for page title and 240 for meta description, measured in UTF-16 code units. Blank fields clear the corresponding text. Blank SEO fields restore generated defaults. Existing indexing preferences remain unchanged.
4. Confirm with your current password and choose **Save changes**. The storefront reads committed changes on its next catalog refresh, normally within 30 seconds of the previous refresh. Reload an already-open customer page to see them. Search engines control their own refresh schedule.
5. A conflict keeps the unsaved form visible. Copy any text you want to keep, then choose **Discard and reload** and reconcile changes. After a network failure, reopen the product and check the audit log before trying again. The client never retries a save automatically.

## Hide or publish at one store

Open the product and choose **Hide at this store** or **Publish at this store**. Check the store code and direction, confirm the content and category are approved for public display, enter your password and confirm. An owner or manager can hide a listing. Only an owner may publish it. Employees can inspect details only. Changing visibility leaves the product, images, other stores, indexing settings, price and inventory records intact. The dashboard counts hidden listings separately from inactive products.

Publication requires an existing listing at the selected active store, an active product and primary category in the established beverage departments, no restriction or allocation flags, no explicit carried=false, no age requirement above 21 and no conflicting visible name at that store. Unknown carried status remains eligible for reference inquiries only. The editor does not verify legal eligibility, availability or a sale. New department slugs need policy review before publication. Keep tobacco and private drafts out of this catalog.

A hidden product leaves the store’s public catalog, page and sitemap after refresh. Cached pages and previously downloaded photos can remain accessible. Hiding is unsuitable for protecting confidential content or emergency removal. Pickup validation immediately rejects a newly hidden item. A customer may need to remove it from a saved list. Names stay fixed while the pickup client still identifies products by name. Permanent slugs, categories, aliases, brands, photos, activation, variants, identifiers, pricing, balances and imports are outside this editor. There is no create or delete operation.

## Server contract and consistency

POST /admin/api/detail returns an editor snapshot from a repeatable-read transaction. The shared store list is empty unless the actor has active OWNER access at **every** listing, including hidden listings. An inactive location blocks shared edits. The current store is still required for all operations. The service recalculates all grants and capabilities on save.

POST /admin/api/edit accepts JSON with store and product UUIDs, revision, confirmation and exactly one change. A shared edit supplies all four content fields and the sharedStores snapshot. A listing edit supplies only the target visible boolean alongside the common fields. The revision contains product, listing and SEO versions. A missing SEO row has version −1. Unknown properties, missing versions, duplicate keys, invalid text and unchanged submissions are rejected. Both routes require a live staff session, configured Origin and masked CSRF header. The proxy rejects query strings and caps request bodies at 12 KB.

Writes share the account transaction lock and recheck the session, store scope and current password with the same attempt limits as account changes. Product and selected listing rows are locked. A shared edit also compares the complete store list and listing revisions. Conditional updates use the V2 version trigger. Metadata edits advance the master revision too. A stale request returns HTTP 409. Invalid input returns 400, insufficient permissions or wrong confirmation return 403, missing authentication returns 401 and throttling returns 429. The editor never accepts an actor ID from the client.

Successful events commit with the change. An audit failure rolls back the entire edit. Owners receive store-scoped history and managers see operational events for their own locations. History records changed field names and versions, never the submitted copy or password. This history cannot reconstruct old copy.

## Verification and recovery

Run the [development checks](DEVELOPMENT.md) and [isolated staff browser test](ADMINISTRATION.md#verification). The browser test uses two tabs and temporarily changes the disposable catalog. Java integration tests exercise multi-store ownership, concurrent saves, account revocation, CSRF, publication eligibility, audit visibility and audit failure rollback.

No new migration or secret is needed on a Phase 3A database. Preserve the existing credentials and key. Back up the database before enabling writes. To revert a content mistake, use the editor and a verified source for the previous text. For an application rollback freeze edits, preserve the new database and audit history, switch the web and API pair back to Phase 3A and verify the catalog. The prior application reads the same tables and retains committed changes. Follow [database recovery](DATABASE-RECOVERY.md) for a full restore. Never reseed or erase audit records to undo an edit.
