# Administrative audit history

V5 creates storefront.audit_logs. Each record has an independent UUID, optional actor and store references, an action, entity type and UUID, timestamp, correlation ID, success flag and optional redacted before and after labels. Subjects are ADMIN_USER or PRODUCT records. Successful mutations and their audit records share a transaction. The application records denials separately so a rollback cannot erase them. Account-wide events are recorded per enabled store when available. A single action may therefore have several rows.

| Event | Meaning |
| --- | --- |
| BOOTSTRAP | First owner initialized by the non-web command. Actor is absent. |
| LOGIN, LOGIN_LIMIT | Successful authentication or generic failure, including throttling. A failed identity is a possible subject, never the authenticated actor. |
| EMAIL_CODE_SENT, EMAIL_VERIFIED | Provider acceptance or failure, then first successful email verification. Acceptance does not prove inbox delivery. No email, cookie or digits are recorded. |
| MFA_ENROLL, MFA_RESET, RECOVERY_USED | Enrollment confirmed, owner-supervised reset or single-use recovery. |
| LOGOUT, SESSION_REVOKED | Current session ended or account sessions invalidated. |
| CREATED, ACTIVATED, DISABLED | Staff lifecycle change. |
| ROLE_ASSIGNED, ROLE_REVOKED | Store access added, changed or removed. Prior and new role labels describe the grant. |
| PASSWORD_CHANGED, PASSWORD_RESET | Permanent password replaced or temporary password issued. |
| REAUTH_FAILED, ACCESS_DENIED | Failed password confirmation or denied request at Spring. Requests rejected at the edge may never reach Spring. |
| PRODUCT_EDITED | Shared product copy or metadata changed. Each affected store receives the same product UUID and correlation ID, previous and next master version and changed field names. Text is excluded. |
| LISTING_HIDDEN, LISTING_PUBLISHED | A product was hidden or published for this store. The previous and new visibility labels describe the transition. |
| CONFIG_CHANGED | Reserved for approved administrative configuration changes. No settings editor exists yet. |

## Access and confidentiality

The console shows the newest 100 events by selected store. Only owners can read that store’s staff and security events. Managers may read operational PRODUCT, INVENTORY or PICKUP history for implemented workflows. Validation errors and optimistic conflicts are returned to the editor without a successful mutation event. Employees cannot read audit history. Unattributed events without a store remain restricted to authorized security operators. Restrict any exports to a documented purpose.

The audit service accepts fixed events, IDs, flags and limited labels. Never pass request bodies, credentials, tokens, MFA keys, codes, email addresses, customer data or arbitrary object snapshots. Use a new correlation ID for each incoming request. CLI events receive an independent ID. Record future catalog changes, price or stock adjustments, imports, publication transitions and pickup state changes with scoped IDs and an explicit allowlist of nonsensitive fields.

## Retention and operations

There are no staff-facing mutation endpoints. PostgreSQL triggers reject UPDATE, DELETE and TRUNCATE. Before launch, grant the runtime identity only SELECT and INSERT on this table and reserve ownership and DDL for a separate migration identity. Compose uses one database identity locally. Database owners can alter enforcement, so append-only triggers alone do not establish tamper-proof archival.

There is no automated purge. Retain records until a documented retention schedule, legal hold process and responsible owner are approved. Review volume and failed logins regularly. Before production, configure restricted encrypted copies, test restores, alert on repeated denials and credential resets, and authorize any archival or removal outside the application with independent review.
