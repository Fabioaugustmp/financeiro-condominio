-- Auditoria (FIN-011): campos de BaseEntity em usuario, revisões do Envers e tabela _aud.

ALTER TABLE usuario ADD COLUMN criado_por VARCHAR(254);
ALTER TABLE usuario ADD COLUMN atualizado_em TIMESTAMP WITH TIME ZONE;

CREATE SEQUENCE revinfo_seq INCREMENT BY 50 START WITH 1;

CREATE TABLE revinfo (
    id       BIGINT PRIMARY KEY,
    revtstmp BIGINT      NOT NULL,
    email    VARCHAR(254)
);

CREATE TABLE usuario_aud (
    id           BIGINT   NOT NULL,
    rev          BIGINT   NOT NULL REFERENCES revinfo (id),
    revtype      SMALLINT,
    email        VARCHAR(254),
    nome         VARCHAR(120),
    perfil       VARCHAR(20),
    ativo        BOOLEAN,
    criado_em    TIMESTAMP WITH TIME ZONE,
    criado_por   VARCHAR(254),
    atualizado_em TIMESTAMP WITH TIME ZONE,
    PRIMARY KEY (id, rev)
);
