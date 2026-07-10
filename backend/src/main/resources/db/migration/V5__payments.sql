create schema if not exists payment_schema;

create table payment_schema.payment (
    id bigint primary key,
    tenant_id bigint not null references identity_schema.tenant(id),
    provider varchar(80) not null,
    provider_payment_id varchar(160) not null,
    payload_fingerprint varchar(64) not null,
    outcome varchar(16) not null check (outcome in ('APPLIED', 'REJECTED')),
    rejection_code varchar(64),
    rejection_detail varchar(500),
    invoice_id bigint not null,
    source_account_id bigint not null,
    source_amount_minor bigint not null check (source_amount_minor > 0),
    source_currency varchar(3) not null check (source_currency in ('USD', 'CAD')),
    applied_invoice_amount_minor bigint,
    invoice_currency varchar(3) not null check (invoice_currency in ('USD', 'CAD')),
    base_amount_minor bigint,
    base_currency varchar(3) not null check (base_currency in ('USD', 'CAD')),
    rate_version_id bigint,
    rate_value numeric(19, 12),
    journal_id bigint,
    invoice_outstanding_minor bigint not null check (invoice_outstanding_minor >= 0),
    available_settlement_minor bigint not null check (available_settlement_minor >= 0),
    correlation_id bigint not null,
    occurred_at timestamptz not null,
    created_at timestamptz not null,
    unique (tenant_id, id),
    unique (tenant_id, provider, provider_payment_id),
    constraint fk_payment_invoice_tenant
        foreign key (tenant_id, invoice_id) references invoice_schema.invoice(tenant_id, id),
    constraint fk_payment_rate_tenant
        foreign key (tenant_id, rate_version_id) references fx_schema.exchange_rate(tenant_id, id),
    constraint fk_payment_journal_tenant
        foreign key (tenant_id, journal_id) references ledger_schema.journal(tenant_id, id),
    check (
        (outcome = 'APPLIED' and rejection_code is null and rejection_detail is null
            and applied_invoice_amount_minor > 0 and base_amount_minor > 0
            and rate_version_id is not null and rate_value > 0 and journal_id is not null)
        or
        (outcome = 'REJECTED' and rejection_code is not null
            and applied_invoice_amount_minor is null and base_amount_minor is null
            and rate_version_id is null and rate_value is null and journal_id is null)
    )
);

create index idx_payment_tenant_invoice
    on payment_schema.payment(tenant_id, invoice_id, created_at, id);
create index idx_payment_tenant_created
    on payment_schema.payment(tenant_id, created_at desc, id desc);

create table payment_schema.payment_application (
    id bigint primary key,
    tenant_id bigint not null references identity_schema.tenant(id),
    payment_id bigint not null,
    invoice_id bigint not null,
    source_account_id bigint not null,
    settlement_amount_minor bigint not null check (settlement_amount_minor > 0),
    settlement_currency varchar(3) not null check (settlement_currency in ('USD', 'CAD')),
    invoice_amount_minor bigint not null check (invoice_amount_minor > 0),
    invoice_currency varchar(3) not null check (invoice_currency in ('USD', 'CAD')),
    base_amount_minor bigint not null check (base_amount_minor > 0),
    base_currency varchar(3) not null check (base_currency in ('USD', 'CAD')),
    rate_version_id bigint not null,
    rate_value numeric(19, 12) not null check (rate_value > 0),
    created_at timestamptz not null,
    unique (tenant_id, id),
    unique (tenant_id, payment_id),
    constraint fk_application_payment_tenant
        foreign key (tenant_id, payment_id) references payment_schema.payment(tenant_id, id),
    constraint fk_application_invoice_tenant
        foreign key (tenant_id, invoice_id) references invoice_schema.invoice(tenant_id, id),
    constraint fk_application_source_account_tenant
        foreign key (tenant_id, source_account_id) references account_schema.account(tenant_id, id),
    constraint fk_application_rate_tenant
        foreign key (tenant_id, rate_version_id) references fx_schema.exchange_rate(tenant_id, id)
);

create index idx_application_tenant_invoice
    on payment_schema.payment_application(tenant_id, invoice_id, created_at, id);

create trigger payment_reject_update
before update on payment_schema.payment
for each row execute function ledger_schema.reject_ledger_mutation();

create trigger payment_reject_delete
before delete on payment_schema.payment
for each row execute function ledger_schema.reject_ledger_mutation();

create trigger payment_application_reject_update
before update on payment_schema.payment_application
for each row execute function ledger_schema.reject_ledger_mutation();

create trigger payment_application_reject_delete
before delete on payment_schema.payment_application
for each row execute function ledger_schema.reject_ledger_mutation();

create schema if not exists webhook_schema;

create table webhook_schema.webhook_configuration (
    id bigint primary key,
    tenant_id bigint not null references identity_schema.tenant(id),
    public_key varchar(100) not null unique,
    current_secret_ciphertext text not null,
    previous_secret_ciphertext text,
    previous_valid_until timestamptz,
    active boolean not null default true,
    created_at timestamptz not null,
    updated_at timestamptz not null,
    unique (tenant_id, id),
    unique (tenant_id, public_key),
    check ((previous_secret_ciphertext is null) = (previous_valid_until is null))
);

create table webhook_schema.webhook_event (
    id bigint primary key,
    tenant_id bigint not null references identity_schema.tenant(id),
    provider varchar(80) not null,
    event_id varchar(160) not null,
    payload_fingerprint varchar(64) not null,
    outcome_code varchar(64) not null,
    payment_id bigint not null,
    http_status integer not null check (http_status in (200, 422)),
    correlation_id bigint not null,
    received_at timestamptz not null,
    completed_at timestamptz not null,
    unique (tenant_id, id),
    unique (tenant_id, provider, event_id),
    constraint fk_webhook_event_payment_tenant
        foreign key (tenant_id, payment_id) references payment_schema.payment(tenant_id, id)
);

create index idx_webhook_event_tenant_received
    on webhook_schema.webhook_event(tenant_id, received_at desc, id desc);

create trigger webhook_event_reject_update
before update on webhook_schema.webhook_event
for each row execute function ledger_schema.reject_ledger_mutation();

create trigger webhook_event_reject_delete
before delete on webhook_schema.webhook_event
for each row execute function ledger_schema.reject_ledger_mutation();
