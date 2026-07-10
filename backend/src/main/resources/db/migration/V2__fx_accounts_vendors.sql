create schema if not exists fx_schema;
create schema if not exists account_schema;
create schema if not exists vendor_schema;

create table fx_schema.exchange_rate (
    id bigint primary key,
    tenant_id bigint not null references identity_schema.tenant(id),
    base_currency varchar(3) not null check (base_currency = 'USD'),
    quote_currency varchar(3) not null check (quote_currency = 'CAD'),
    rate numeric(19, 12) not null check (rate > 0),
    effective_date date not null,
    created_at timestamptz not null,
    created_by bigint,
    correlation_id bigint not null,
    unique (tenant_id, id),
    unique (tenant_id, base_currency, quote_currency, effective_date)
);

create index idx_exchange_rate_tenant_effective
    on fx_schema.exchange_rate(tenant_id, effective_date desc, id desc);

create table account_schema.account (
    id bigint primary key,
    tenant_id bigint not null references identity_schema.tenant(id),
    code varchar(40) not null,
    name varchar(160) not null,
    account_type varchar(32) not null check (account_type in ('ASSET', 'LIABILITY', 'EXPENSE', 'REVENUE', 'EQUITY')),
    purpose varchar(32) not null check (purpose in ('GENERAL', 'ACCOUNTS_PAYABLE')),
    currency varchar(3) not null check (currency in ('USD', 'CAD')),
    active boolean not null default true,
    first_entry_at timestamptz,
    created_at timestamptz not null,
    updated_at timestamptz not null,
    unique (tenant_id, code),
    check (purpose <> 'ACCOUNTS_PAYABLE' or account_type = 'LIABILITY')
);

create index idx_account_tenant_active
    on account_schema.account(tenant_id, active, code, id);

create unique index uq_account_active_ap_currency
    on account_schema.account(tenant_id, currency)
    where purpose = 'ACCOUNTS_PAYABLE' and active;

create table vendor_schema.vendor (
    id bigint primary key,
    tenant_id bigint not null references identity_schema.tenant(id),
    name varchar(160) not null,
    external_reference varchar(100),
    external_reference_normalized varchar(100),
    remittance_email varchar(320),
    default_currency varchar(3) not null check (default_currency in ('USD', 'CAD')),
    default_payment_terms_days integer not null check (default_payment_terms_days between 0 and 365),
    active boolean not null default true,
    created_at timestamptz not null,
    updated_at timestamptz not null,
    unique (tenant_id, external_reference_normalized)
);

create index idx_vendor_tenant_active
    on vendor_schema.vendor(tenant_id, active, name, id);
