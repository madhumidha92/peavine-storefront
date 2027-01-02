create table admin_users (
    id uuid primary key default gen_random_uuid(),
    email text not null unique check(email=lower(btrim(email)) and length(email) between 3 and 254),
    display_name text not null check(length(btrim(display_name)) between 1 and 100),
    password_hash text not null,
    must_change boolean not null default true,
    active boolean not null default true,
    last_login timestamptz,
    password_changed_at timestamptz not null default now(),
    sealed_seed bytea,
    enrollment_started timestamptz,
    enrolled_at timestamptz,
    last_step bigint,
    check(enrolled_at is null or sealed_seed is not null),
    created_at timestamptz not null default now(),
    updated_at timestamptz not null default now(),
    version bigint not null default 0
);
create trigger stamp before update on admin_users for each row execute function stamp_update();

-- One effective role per store. Retain revoked memberships for scoped reactivation.
create table admin_store_roles (
    user_id uuid references admin_users on delete restrict,
    store_id uuid references stores on delete restrict,
    role text not null check(role in ('OWNER','MANAGER','EMPLOYEE')),
    enabled boolean not null default true,
    primary key(user_id,store_id),
    created_at timestamptz not null default now(),
    updated_at timestamptz not null default now(),
    version bigint not null default 0
);
create index staff_by_store on admin_store_roles(store_id,role) where enabled;
create trigger stamp before update on admin_store_roles for each row execute function stamp_update();

create table admin_sessions (
    digest bytea primary key,
    user_id uuid not null references admin_users on delete restrict,
    started_at timestamptz not null default now(),
    touched_at timestamptz not null default now(),
    expires_at timestamptz not null check(expires_at>started_at)
);
create index sessions_by_user on admin_sessions(user_id);
create index session_expiry on admin_sessions(expires_at);
create table admin_recovery_codes (
    user_id uuid references admin_users on delete restrict,
    digest bytea,
    primary key(user_id,digest)
);
create table admin_attempts (
    bucket bytea primary key,
    since timestamptz not null,
    hits integer not null check(hits>0)
);
create index attempts_expiry on admin_attempts(since);

create table audit_logs (
    id uuid primary key default gen_random_uuid(),
    actor_id uuid references admin_users on delete restrict,
    store_id uuid references stores on delete restrict,
    action text not null,
    entity_type text not null,
    entity_id uuid,
    occurred_at timestamptz not null default clock_timestamp(),
    correlation_id text not null,
    previous_value text,
    updated_value text,
    success boolean not null
);
create index audit_chronology on audit_logs(store_id,occurred_at desc);
create index audit_subject on audit_logs(entity_type,entity_id,occurred_at desc);
create function prevent_audit_mutation() returns trigger language plpgsql as $$
begin
    raise exception 'Audit records are append only';
end $$;
create trigger immutable_audit before update or delete or truncate on audit_logs
    for each statement execute function prevent_audit_mutation();
revoke update,delete,truncate on audit_logs from public;
