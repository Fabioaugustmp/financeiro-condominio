-- Fornecedores (FIN-014). Nome único sem diferenciar maiúsculas. Documento só com dígitos, opcional.

CREATE SEQUENCE fornecedor_seq INCREMENT BY 50 START WITH 1;

CREATE TABLE fornecedor (
    id                   BIGINT PRIMARY KEY,
    nome                 VARCHAR(160) NOT NULL,
    documento            VARCHAR(14),
    tipo                 VARCHAR(20)  NOT NULL,
    categoria_padrao_id  BIGINT REFERENCES categoria (id),
    chave_pix            VARCHAR(120),
    situacao             VARCHAR(20)  NOT NULL,
    grafias_antigas      TEXT,
    criado_em            TIMESTAMP WITH TIME ZONE NOT NULL,
    criado_por           VARCHAR(254),
    atualizado_em        TIMESTAMP WITH TIME ZONE,
    CONSTRAINT fornecedor_tipo_ck CHECK (tipo IN ('PJ', 'PF', 'MORADOR', 'INTERNO')),
    CONSTRAINT fornecedor_situacao_ck CHECK (situacao IN ('PENDENTE', 'ATIVO', 'INATIVO'))
);

CREATE UNIQUE INDEX fornecedor_nome_uk ON fornecedor (lower(nome));

CREATE TABLE fornecedor_aud (
    id                   BIGINT NOT NULL,
    rev                  BIGINT NOT NULL REFERENCES revinfo (id),
    revtype              SMALLINT,
    nome                 VARCHAR(160),
    documento            VARCHAR(14),
    tipo                 VARCHAR(20),
    categoria_padrao_id  BIGINT,
    chave_pix            VARCHAR(120),
    situacao             VARCHAR(20),
    grafias_antigas      TEXT,
    criado_em            TIMESTAMP WITH TIME ZONE,
    criado_por           VARCHAR(254),
    atualizado_em        TIMESTAMP WITH TIME ZONE,
    PRIMARY KEY (id, rev)
);
