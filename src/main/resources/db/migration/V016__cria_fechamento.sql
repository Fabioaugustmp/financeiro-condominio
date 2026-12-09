-- Fechamento mensal com checklist, saldos por conta e assinatura do revisor (FIN-055, FIN-056).

CREATE SEQUENCE fechamento_seq INCREMENT BY 50 START WITH 1;

CREATE TABLE fechamento (
    id               BIGINT PRIMARY KEY,
    mes              DATE                     NOT NULL,
    fechado_por_id   BIGINT                   NOT NULL REFERENCES usuario (id),
    fechado_em       TIMESTAMP WITH TIME ZONE NOT NULL,
    assinado_por_id  BIGINT REFERENCES usuario (id),
    assinado_em      TIMESTAMP WITH TIME ZONE,
    saldos           TEXT                     NOT NULL,
    observacoes      TEXT,
    criado_em        TIMESTAMP WITH TIME ZONE NOT NULL,
    criado_por       VARCHAR(254),
    atualizado_em    TIMESTAMP WITH TIME ZONE,
    CONSTRAINT fechamento_mes_uk UNIQUE (mes),
    CONSTRAINT fechamento_mes_dia1_ck CHECK (EXTRACT(DAY FROM mes) = 1)
);

CREATE TABLE fechamento_aud (
    id               BIGINT   NOT NULL,
    rev              BIGINT   NOT NULL REFERENCES revinfo (id),
    revtype          SMALLINT,
    mes              DATE,
    fechado_por_id   BIGINT,
    fechado_em       TIMESTAMP WITH TIME ZONE,
    assinado_por_id  BIGINT,
    assinado_em      TIMESTAMP WITH TIME ZONE,
    saldos           TEXT,
    observacoes      TEXT,
    criado_em        TIMESTAMP WITH TIME ZONE,
    criado_por       VARCHAR(254),
    atualizado_em    TIMESTAMP WITH TIME ZONE,
    PRIMARY KEY (id, rev)
);
