-- Preserve confirmed authenticator enrollments. Pending app setup is cleared on email challenge.
alter table admin_users add column email_verified_at timestamptz,
    add constraint single_staff_factor check (email_verified_at is null or
        (sealed_seed is null and enrollment_started is null and enrolled_at is null and last_step is null));

create table admin_email_challenges (
    user_id uuid primary key references admin_users on delete cascade,
    digest bytea not null check (octet_length(digest)=32),
    sent_at timestamptz not null default clock_timestamp(),
    expires_at timestamptz not null default (clock_timestamp()+interval '5 minutes'),
    failures smallint not null default 0 check (failures between 0 and 5)
);
create index admin_email_expiry on admin_email_challenges(expires_at);
