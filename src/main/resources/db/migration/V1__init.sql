-- Schéma du corpus enrichi.
-- Les tables BATCH_* de Spring Batch sont créées séparément par
-- spring.batch.jdbc.initialize-schema, elles ne sont pas versionnées ici.

create table legal_document (
    id            bigserial primary key,
    reference     varchar(160) not null,
    juridiction   varchar(40)  not null,
    date_decision date,
    titre         varchar(500) not null,
    texte         text         not null,
    theme         varchar(60),
    resume        varchar(1000),
    ingested_at   timestamp    not null default now()
);

-- Clé fonctionnelle. C'est cette contrainte qui rend le job rejouable :
-- une seconde ingestion du même corpus ne peut pas dupliquer le contenu.
create unique index idx_legal_document_reference on legal_document (reference);

create index idx_legal_document_juridiction on legal_document (juridiction);
create index idx_legal_document_theme       on legal_document (theme);

create table legal_document_citation (
    document_id bigint       not null references legal_document (id) on delete cascade,
    citation    varchar(200) not null
);
create index idx_citation_document on legal_document_citation (document_id);

create table legal_document_keyword (
    document_id bigint      not null references legal_document (id) on delete cascade,
    keyword     varchar(80) not null
);
create index idx_keyword_document on legal_document_keyword (document_id);
