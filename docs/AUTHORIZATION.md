# Store authorization

A staff identity is independent of customer data. Each enabled (user_id, store_id) grant has one role. Disabled accounts and inactive stores are ineligible. The selected store ID is a request parameter, never proof of membership. Spring reloads grants and scopes every query. The public age cookie grants no staff authority.

| Capability in an assigned store | OWNER | MANAGER | EMPLOYEE |
| --- | --- | --- | --- |
| View dashboard, product details and verified prices and balances | Yes | Yes | Yes |
| Change own password, sign out | Yes | Yes | Yes |
| Read operational history for that location | Yes | Yes | No |
| Read staff and security audit events for that location | Yes | No | No |
| Create staff and assign roles, including OWNER | Yes | No | No |
| Disable, activate, reset another user’s credentials or revoke sessions | Yes, subject to scope | No | No |
| Edit store configuration | Reserved for owners | No | No |
| Change style, description, title and meta description | All listed locations required | No | No |
| Hide this store’s listing | Yes | Yes | No |
| Publish an eligible listing here | Yes | No | No |
| Edit identity, pricing, inventory or orders | No | No | No |

## Enforcement and account changes

1. Only a valid server-side staff session reaches protected endpoints. The admin chain denies unknown routes. Endpoints under /admin/api include GET csrf and me, and POST login, logout, overview, products, detail, users, audit, edit and change. All except csrf and login require a staff identity.
2. Admin queries begin from a listing for the requested store. Unlisted shared products and other stores’ balances, prices and identities are excluded. Filters are parameterized. Sorting uses a server-defined allowlist. Category and brand filters derive from the same store’s data.
3. Account management requires OWNER permission at the selected store, a relationship between subject and store, and ownership at all the target’s enabled locations. A new grant also requires ownership at the destination. This conservative rule prevents an owner of just one location from taking over a shared account. Coordinate multi-location changes through an owner covering every affected location. Self-service password change is allowed independently.
4. Submit the acting user’s current password on every change in the authenticated MFA session. New staff and password resets use temporary credentials requiring replacement during verification. Only another authorized owner can reset a verification method. No deletion endpoint exists. Revocation disables a grant and keeps its history. Account deactivation is global.
5. A transaction-level PostgreSQL advisory lock serializes staff mutations across processes. The service checks the current session again after taking the lock. Before losing an owner grant, disabling an owner or resetting an owner’s credentials, every affected location must retain another active, enrolled owner with a permanent password. A conflict returns HTTP 409. Changes and session revocations commit together. Direct SQL and privileged database operators are outside this application guarantee. Restrict database access.

## Future changes requiring approval

See [catalog editing](CATALOG-EDITING.md) for the approved fields and publication checks. Reserve additional shared fields for an owner authorized for every affected location. Define separate permissions before enabling changes to identity, pricing, media, inventory, imports, store settings or orders.
