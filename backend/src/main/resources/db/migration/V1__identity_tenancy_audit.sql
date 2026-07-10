create schema if not exists identity_schema;
create schema if not exists audit_schema;

create table identity_schema.tenant (
    id uuid primary key,
    public_key varchar(80) not null unique,
    name varchar(160) not null,
    base_currency varchar(3) not null check (base_currency in ('USD', 'CAD')),
    time_zone varchar(80) not null,
    active boolean not null default true,
    first_posted_at timestamptz,
    created_at timestamptz not null,
    updated_at timestamptz not null
);

create table identity_schema.app_user (
    id uuid primary key,
    email_normalized varchar(320) not null unique,
    email_display varchar(320) not null,
    password_hash varchar(512) not null,
    display_name varchar(160) not null,
    active boolean not null default true,
    created_at timestamptz not null,
    updated_at timestamptz not null
);

create table identity_schema.tenant_membership (
    id uuid primary key,
    tenant_id uuid not null references identity_schema.tenant(id),
    user_id uuid not null references identity_schema.app_user(id),
    role varchar(32) not null check (role in ('AP_ADMIN', 'AP_OPERATOR', 'AUDITOR')),
    active boolean not null default true,
    created_at timestamptz not null,
    updated_at timestamptz not null,
    unique (tenant_id, user_id)
);

create index idx_membership_tenant_role
    on identity_schema.tenant_membership(tenant_id, role, id);

create table identity_schema.refresh_session (
    id uuid primary key,
    tenant_id uuid not null references identity_schema.tenant(id),
    membership_id uuid not null references identity_schema.tenant_membership(id),
    family_id uuid not null,
    token_hash varchar(64) not null,
    issued_at timestamptz not null,
    last_used_at timestamptz not null,
    idle_expires_at timestamptz not null,
    absolute_expires_at timestamptz not null,
    revoked_at timestamptz,
    replaced_by_id uuid references identity_schema.refresh_session(id),
    created_ip_hash varchar(64),
    user_agent_hash varchar(64),
    unique (tenant_id, token_hash)
);

create index idx_refresh_tenant_membership
    on identity_schema.refresh_session(tenant_id, membership_id, revoked_at);
create index idx_refresh_tenant_family
    on identity_schema.refresh_session(tenant_id, family_id, revoked_at);

create table audit_schema.audit_event (
    id uuid primary key,
    tenant_id uuid not null references identity_schema.tenant(id),
    actor_user_id uuid,
    actor_membership_id uuid,
    action varchar(100) not null,
    target_type varchar(100) not null,
    target_id varchar(100) not null,
    correlation_id uuid not null,
    metadata_json text not null,
    occurred_at timestamptz not null
);

create index idx_audit_tenant_occurred
    on audit_schema.audit_event(tenant_id, occurred_at desc, id desc);
create index idx_audit_tenant_target
    on audit_schema.audit_event(tenant_id, target_type, target_id, occurred_at desc);
