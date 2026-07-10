create schema if not exists ledger_schema;

alter table account_schema.account
    add constraint uq_account_tenant_id unique (tenant_id, id);

create table ledger_schema.journal (
    id bigint primary key,
    tenant_id bigint not null references identity_schema.tenant(id),
    journal_type varchar(32) not null check (journal_type in ('MANUAL', 'INVOICE', 'PAYMENT', 'REFUND')),
    business_reference varchar(160) not null,
    client_reference varchar(160),
    payload_fingerprint varchar(64),
    effective_date date not null,
    description varchar(500),
    base_currency varchar(3) not null check (base_currency in ('USD', 'CAD')),
    correlation_id bigint not null,
    created_by bigint,
    posted_at timestamptz not null,
    unique (tenant_id, id),
    unique (tenant_id, journal_type, business_reference),
    check ((client_reference is null) = (payload_fingerprint is null))
);

create unique index uq_journal_manual_client_reference
    on ledger_schema.journal(tenant_id, client_reference)
    where client_reference is not null;

create index idx_journal_tenant_posted
    on ledger_schema.journal(tenant_id, posted_at desc, id desc);
create index idx_journal_tenant_effective
    on ledger_schema.journal(tenant_id, effective_date desc, id desc);

create table ledger_schema.journal_entry (
    id bigint primary key,
    tenant_id bigint not null references identity_schema.tenant(id),
    journal_id bigint not null,
    account_id bigint not null,
    sequence integer not null check (sequence > 0),
    side varchar(10) not null check (side in ('DEBIT', 'CREDIT')),
    native_amount_minor bigint not null check (native_amount_minor > 0),
    native_currency varchar(3) not null check (native_currency in ('USD', 'CAD')),
    base_amount_minor bigint not null check (base_amount_minor > 0),
    base_currency varchar(3) not null check (base_currency in ('USD', 'CAD')),
    rate_version_id bigint,
    rate_value numeric(19, 12),
    created_at timestamptz not null,
    constraint fk_entry_journal_tenant
        foreign key (tenant_id, journal_id) references ledger_schema.journal(tenant_id, id),
    constraint fk_entry_account_tenant
        foreign key (tenant_id, account_id) references account_schema.account(tenant_id, id),
    constraint fk_entry_rate_tenant
        foreign key (tenant_id, rate_version_id) references fx_schema.exchange_rate(tenant_id, id),
    unique (tenant_id, journal_id, sequence),
    check ((rate_version_id is null) = (rate_value is null)),
    check (rate_value is null or rate_value > 0)
);

create index idx_entry_tenant_account
    on ledger_schema.journal_entry(tenant_id, account_id, created_at, id);
create index idx_entry_tenant_journal
    on ledger_schema.journal_entry(tenant_id, journal_id, sequence);

create function ledger_schema.reject_ledger_mutation()
returns trigger
language plpgsql
as $$
begin
    raise exception 'posted ledger history is append-only';
end;
$$;

create trigger journal_reject_update
before update on ledger_schema.journal
for each row execute function ledger_schema.reject_ledger_mutation();

create trigger journal_reject_delete
before delete on ledger_schema.journal
for each row execute function ledger_schema.reject_ledger_mutation();

create trigger journal_entry_reject_update
before update on ledger_schema.journal_entry
for each row execute function ledger_schema.reject_ledger_mutation();

create trigger journal_entry_reject_delete
before delete on ledger_schema.journal_entry
for each row execute function ledger_schema.reject_ledger_mutation();
