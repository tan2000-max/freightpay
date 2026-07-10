create schema if not exists refund_schema;

create table refund_schema.refund (
    id bigint primary key,
    tenant_id bigint not null references identity_schema.tenant(id),
    payment_id bigint not null,
    invoice_id bigint not null,
    provider varchar(80) not null,
    provider_refund_id varchar(160) not null,
    payload_fingerprint varchar(64) not null,
    outcome varchar(16) not null check (outcome in ('APPLIED', 'REJECTED')),
    rejection_code varchar(64),
    payment_amount_minor bigint not null check (payment_amount_minor > 0),
    payment_currency varchar(3) not null check (payment_currency in ('USD', 'CAD')),
    invoice_amount_minor bigint,
    invoice_currency varchar(3) not null check (invoice_currency in ('USD', 'CAD')),
    base_amount_minor bigint,
    base_currency varchar(3) not null check (base_currency in ('USD', 'CAD')),
    rate_version_id bigint,
    rate_value numeric(19, 12),
    original_payment_journal_id bigint not null,
    journal_id bigint,
    reason varchar(500) not null,
    invoice_outstanding_minor bigint not null check (invoice_outstanding_minor >= 0),
    refundable_payment_minor bigint not null check (refundable_payment_minor >= 0),
    created_by bigint not null,
    correlation_id bigint not null,
    created_at timestamptz not null,
    unique (tenant_id, id),
    unique (tenant_id, provider, provider_refund_id),
    constraint fk_refund_payment_tenant
        foreign key (tenant_id, payment_id) references payment_schema.payment(tenant_id, id),
    constraint fk_refund_invoice_tenant
        foreign key (tenant_id, invoice_id) references invoice_schema.invoice(tenant_id, id),
    constraint fk_refund_rate_tenant
        foreign key (tenant_id, rate_version_id) references fx_schema.exchange_rate(tenant_id, id),
    constraint fk_refund_original_journal_tenant
        foreign key (tenant_id, original_payment_journal_id) references ledger_schema.journal(tenant_id, id),
    constraint fk_refund_journal_tenant
        foreign key (tenant_id, journal_id) references ledger_schema.journal(tenant_id, id),
    check (
        (outcome = 'APPLIED' and rejection_code is null
            and invoice_amount_minor > 0 and base_amount_minor > 0
            and rate_version_id is not null and rate_value > 0 and journal_id is not null)
        or
        (outcome = 'REJECTED' and rejection_code is not null
            and invoice_amount_minor is null and base_amount_minor is null
            and rate_version_id is null and rate_value is null and journal_id is null)
    )
);

create index idx_refund_tenant_payment
    on refund_schema.refund(tenant_id, payment_id, created_at, id);
create index idx_refund_tenant_invoice
    on refund_schema.refund(tenant_id, invoice_id, created_at, id);

create trigger refund_reject_update
before update on refund_schema.refund
for each row execute function ledger_schema.reject_ledger_mutation();

create trigger refund_reject_delete
before delete on refund_schema.refund
for each row execute function ledger_schema.reject_ledger_mutation();
