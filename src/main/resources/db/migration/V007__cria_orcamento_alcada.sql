-- Orçamento previsto por ano, categoria e mês; ata do orçamento por ano; alçadas de aprovação (FIN-017).

CREATE SEQUENCE orcamento_seq INCREMENT BY 50 START WITH 1;

CREATE TABLE orcamento (
    id              BIGINT PRIMARY KEY,
    ano             INTEGER      NOT NULL,
    categoria_id    BIGINT       NOT NULL REFERENCES categoria (id),
    mes             INTEGER      NOT NULL,
    valor_previsto  NUMERIC(14,2) NOT NULL,
    criado_em       TIMESTAMP WITH TIME ZONE NOT NULL,
    criado_por      VARCHAR(254),
    atualizado_em   TIMESTAMP WITH TIME ZONE,
    CONSTRAINT orcamento_ano_categoria_mes_uk UNIQUE (ano, categoria_id, mes),
    CONSTRAINT orcamento_mes_ck CHECK (mes BETWEEN 1 AND 12),
    CONSTRAINT orcamento_valor_ck CHECK (valor_previsto >= 0)
);

CREATE TABLE orcamento_aud (
    id              BIGINT NOT NULL,
    rev             BIGINT NOT NULL REFERENCES revinfo (id),
    revtype         SMALLINT,
    ano             INTEGER,
    categoria_id    BIGINT,
    mes             INTEGER,
    valor_previsto  NUMERIC(14,2),
    criado_em       TIMESTAMP WITH TIME ZONE,
    criado_por      VARCHAR(254),
    atualizado_em   TIMESTAMP WITH TIME ZONE,
    PRIMARY KEY (id, rev)
);

CREATE TABLE orcamento_ata (
    ano             INTEGER PRIMARY KEY,
    arquivo_chave   VARCHAR(100) NOT NULL,
    arquivo_nome    VARCHAR(255),
    criado_em       TIMESTAMP WITH TIME ZONE NOT NULL,
    criado_por      VARCHAR(254),
    atualizado_em   TIMESTAMP WITH TIME ZONE
);

CREATE TABLE orcamento_ata_aud (
    ano             INTEGER NOT NULL,
    rev             BIGINT  NOT NULL REFERENCES revinfo (id),
    revtype         SMALLINT,
    arquivo_chave   VARCHAR(100),
    arquivo_nome    VARCHAR(255),
    criado_em       TIMESTAMP WITH TIME ZONE,
    criado_por      VARCHAR(254),
    atualizado_em   TIMESTAMP WITH TIME ZONE,
    PRIMARY KEY (ano, rev)
);

CREATE SEQUENCE alcada_seq INCREMENT BY 50 START WITH 1;

CREATE TABLE alcada (
    id                      BIGINT PRIMARY KEY,
    limite_uma_aprovacao    NUMERIC(14,2) NOT NULL,
    limite_assembleia       NUMERIC(14,2) NOT NULL,
    vigente_desde           DATE NOT NULL,
    ata_chave               VARCHAR(100),
    ata_nome                VARCHAR(255),
    criado_em               TIMESTAMP WITH TIME ZONE NOT NULL,
    criado_por              VARCHAR(254),
    atualizado_em           TIMESTAMP WITH TIME ZONE,
    CONSTRAINT alcada_vigente_desde_uk UNIQUE (vigente_desde),
    CONSTRAINT alcada_limites_ck CHECK (limite_assembleia >= limite_uma_aprovacao AND limite_uma_aprovacao >= 0)
);

CREATE TABLE alcada_aud (
    id                      BIGINT NOT NULL,
    rev                     BIGINT NOT NULL REFERENCES revinfo (id),
    revtype                 SMALLINT,
    limite_uma_aprovacao    NUMERIC(14,2),
    limite_assembleia       NUMERIC(14,2),
    vigente_desde           DATE,
    ata_chave               VARCHAR(100),
    ata_nome                VARCHAR(255),
    criado_em               TIMESTAMP WITH TIME ZONE,
    criado_por              VARCHAR(254),
    atualizado_em           TIMESTAMP WITH TIME ZONE,
    PRIMARY KEY (id, rev)
);
