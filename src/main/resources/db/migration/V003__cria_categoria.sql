-- Categorias de despesa (FIN-012). Nome único sem diferenciar maiúsculas.

CREATE SEQUENCE categoria_seq INCREMENT BY 50 START WITH 1;

CREATE TABLE categoria (
    id                    BIGINT PRIMARY KEY,
    nome                  VARCHAR(120) NOT NULL,
    grupo                 VARCHAR(20)  NOT NULL,
    permite_fundo_reserva BOOLEAN      NOT NULL DEFAULT FALSE,
    ativa                 BOOLEAN      NOT NULL DEFAULT TRUE,
    criado_em             TIMESTAMP WITH TIME ZONE NOT NULL,
    criado_por            VARCHAR(254),
    atualizado_em         TIMESTAMP WITH TIME ZONE,
    CONSTRAINT categoria_grupo_ck CHECK (grupo IN ('ORDINARIA', 'MANUTENCAO', 'OBRA', 'TRANSFERENCIA'))
);

CREATE UNIQUE INDEX categoria_nome_uk ON categoria (lower(nome));

CREATE TABLE categoria_aud (
    id                    BIGINT   NOT NULL,
    rev                   BIGINT   NOT NULL REFERENCES revinfo (id),
    revtype               SMALLINT,
    nome                  VARCHAR(120),
    grupo                 VARCHAR(20),
    permite_fundo_reserva BOOLEAN,
    ativa                 BOOLEAN,
    criado_em             TIMESTAMP WITH TIME ZONE,
    criado_por            VARCHAR(254),
    atualizado_em         TIMESTAMP WITH TIME ZONE,
    PRIMARY KEY (id, rev)
);
