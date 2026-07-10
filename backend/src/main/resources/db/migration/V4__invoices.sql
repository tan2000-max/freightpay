create schema if not exists invoice_schema;

alter table vendor_schema.vendor
    add constraint uq_vendor_tenant_id unique (tenant_id, id);

create table invoice_schema.invoice (
    id bigint primary key,
    tenant_id bigint not null references identity_schema.tenant(id),
    vendor_id bigint not null,
    invoice_number varchar(100) not null,
    invoice_number_normalized varchar(100) not null,
    invoice_date date not null,
    due_date date not null,
    invoice_currency varchar(3) not null check (invoice_currency in ('USD', 'CAD')),
    settlement_currency varchar(3) not null check (settlement_currency in ('USD', 'CAD')),
    state varchar(16) not null check (state in ('DRAFT', 'SENT', 'PAID')),
    notes varchar(1000),
    invoice_total_minor bigint not null check (invoice_total_minor > 0),
    settlement_total_minor bigint,
    base_total_minor bigint,
    rate_version_id bigint,
    rate_value numeric(19, 12),
    rate_effective_date date,
    vendor_name_snapshot varchar(160),
    vendor_reference_snapshot varchar(100),
    vendor_email_snapshot varchar(320),
    ap_account_id bigint,
    journal_id bigint,
    sent_at timestamptz,
    sent_by bigint,
    created_at timestamptz not null,
    updated_at timestamptz not null,
    version bigint not null default 0,
    unique (tenant_id, id),
    unique (tenant_id, vendor_id, invoice_number_normalized),
    constraint fk_invoice_vendor_tenant
        foreign key (tenant_id, vendor_id) references vendor_schema.vendor(tenant_id, id),
    constraint fk_invoice_rate_tenant
        foreign key (tenant_id, rate_version_id) references fx_schema.exchange_rate(tenant_id, id),
    constraint fk_invoice_ap_account_tenant
        foreign key (tenant_id, ap_account_id) references account_schema.account(tenant_id, id),
    constraint fk_invoice_journal_tenant
        foreign key (tenant_id, journal_id) references ledger_schema.journal(tenant_id, id),
    check (due_date >= invoice_date),
    check (
        state = 'DRAFT'
        or (
            settlement_total_minor > 0 and base_total_minor > 0 and rate_version_id is not null
            and rate_value > 0 and rate_effective_date is not null
            and vendor_name_snapshot is not null and ap_account_id is not null
            and journal_id is not null and sent_at is not null
        )
    )
);

create index idx_invoice_tenant_state_due
    on invoice_schema.invoice(tenant_id, state, due_date, id);
create index idx_invoice_tenant_vendor
    on invoice_schema.invoice(tenant_id, vendor_id, invoice_date desc, id desc);

create table invoice_schema.invoice_line (
    id bigint primary key,
    tenant_id bigint not null references identity_schema.tenant(id),
    invoice_id bigint not null,
    sequence integer not null check (sequence > 0),
    description varchar(500) not null,
    quantity numeric(19, 4) not null check (quantity > 0),
    unit_price_minor bigint not null check (unit_price_minor > 0),
    line_total_minor bigint not null check (line_total_minor > 0),
    base_amount_minor bigint,
    expense_account_id bigint not null,
    created_at timestamptz not null,
    updated_at timestamptz not null,
    constraint fk_invoice_line_invoice_tenant
        foreign key (tenant_id, invoice_id) references invoice_schema.invoice(tenant_id, id),
    constraint fk_invoice_line_account_tenant
        foreign key (tenant_id, expense_account_id) references account_schema.account(tenant_id, id),
    unique (tenant_id, invoice_id, sequence)
);

create index idx_invoice_line_tenant_invoice
    on invoice_schema.invoice_line(tenant_id, invoice_id, sequence);
