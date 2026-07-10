create schema if not exists identity_schema;
create schema if not exists audit_schema;

create table identity_schema.tenant (
    id bigint primary key,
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
    id bigint primary key,
    email_normalized varchar(320) not null unique,
    email_display varchar(320) not null,
    password_hash varchar(512) not null,
    display_name varchar(160) not null,
    active boolean not null default true,
    created_at timestamptz not null,
    updated_at timestamptz not null
);

create table identity_schema.tenant_membership (
    id bigint primary key,
    tenant_id bigint not null references identity_schema.tenant(id),
    user_id bigint not null references identity_schema.app_user(id),
    role varchar(32) not null check (role in ('AP_ADMIN', 'AP_OPERATOR', 'AUDITOR')),
    active boolean not null default true,
    created_at timestamptz not null,
    updated_at timestamptz not null,
    unique (tenant_id, user_id)
);

create index idx_membership_tenant_role
    on identity_schema.tenant_membership(tenant_id, role, id);

create table identity_schema.refresh_session (
    id bigint primary key,
    tenant_id bigint not null references identity_schema.tenant(id),
    membership_id bigint not null references identity_schema.tenant_membership(id),
    family_id bigint not null,
    token_hash varchar(64) not null,
    issued_at timestamptz not null,
    last_used_at timestamptz not null,
    idle_expires_at timestamptz not null,
    absolute_expires_at timestamptz not null,
    revoked_at timestamptz,
    replaced_by_id bigint references identity_schema.refresh_session(id),
    created_ip_hash varchar(64),
    user_agent_hash varchar(64),
    unique (tenant_id, token_hash)
);

create index idx_refresh_tenant_membership
    on identity_schema.refresh_session(tenant_id, membership_id, revoked_at);
create index idx_refresh_tenant_family
    on identity_schema.refresh_session(tenant_id, family_id, revoked_at);

create table audit_schema.audit_event (
    id bigint primary key,
    tenant_id bigint not null references identity_schema.tenant(id),
    actor_user_id bigint,
    actor_membership_id bigint,
    action varchar(100) not null,
    target_type varchar(100) not null,
    target_id varchar(100) not null,
    correlation_id bigint not null,
    metadata_json text not null,
    occurred_at timestamptz not null
);

create index idx_audit_tenant_occurred
    on audit_schema.audit_event(tenant_id, occurred_at desc, id desc);
create index idx_audit_tenant_target
    on audit_schema.audit_event(tenant_id, target_type, target_id, occurred_at desc);

create function audit_schema.reject_audit_mutation()
returns trigger
language plpgsql
as $$
begin
    raise exception 'audit history is append-only';
end;
$$;

create trigger audit_event_reject_update
before update on audit_schema.audit_event
for each row execute function audit_schema.reject_audit_mutation();

create trigger audit_event_reject_delete
before delete on audit_schema.audit_event
for each row execute function audit_schema.reject_audit_mutation();
