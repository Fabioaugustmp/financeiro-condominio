-- Contas bancárias e carteiras do condomínio (FIN-015).

CREATE SEQUENCE conta_seq INCREMENT BY 50 START WITH 1;

CREATE TABLE conta (
    id                  BIGINT PRIMARY KEY,
    nome                VARCHAR(120) NOT NULL,
    banco               VARCHAR(80),
    agencia             VARCHAR(20),
    numero              VARCHAR(30),
    tipo                VARCHAR(30)  NOT NULL,
    saldo_inicial       NUMERIC(14,2) NOT NULL DEFAULT 0,
    data_saldo_inicial  DATE         NOT NULL,
    criado_em           TIMESTAMP WITH TIME ZONE NOT NULL,
    criado_por          VARCHAR(254),
    atualizado_em       TIMESTAMP WITH TIME ZONE,
    CONSTRAINT conta_tipo_ck CHECK (tipo IN ('CORRENTE', 'APLICACAO_FUNDO_RESERVA', 'CARTEIRA_DIGITAL'))
);

CREATE UNIQUE INDEX conta_nome_uk ON conta (lower(nome));

CREATE TABLE conta_aud (
    id                 BIGINT NOT NULL,
    rev                BIGINT NOT NULL REFERENCES revinfo (id),
    revtype            SMALLINT,
    nome               VARCHAR(120),
    banco              VARCHAR(80),
    agencia            VARCHAR(20),
    numero             VARCHAR(30),
    tipo               VARCHAR(30),
    saldo_inicial      NUMERIC(14,2),
    data_saldo_inicial DATE,
    criado_em          TIMESTAMP WITH TIME ZONE,
    criado_por         VARCHAR(254),
    atualizado_em      TIMESTAMP WITH TIME ZONE,
    PRIMARY KEY (id, rev)
);
