-- Importações de extrato OFX e lançamentos bancários (FIN-050).
-- Restrição de unicidade por conta + FITID garante importação idempotente (ARQUITETURA, seção 3).

CREATE SEQUENCE importacao_extrato_seq INCREMENT BY 50 START WITH 1;
CREATE SEQUENCE lancamento_extrato_seq INCREMENT BY 50 START WITH 1;

CREATE TABLE importacao_extrato (
    id                 BIGINT PRIMARY KEY,
    conta_id           BIGINT       NOT NULL REFERENCES conta (id),
    arquivo_nome       VARCHAR(255) NOT NULL,
    arquivo_chave      VARCHAR(120) NOT NULL,
    sha256             VARCHAR(64)  NOT NULL,
    acct_id            VARCHAR(80),
    data_inicio        DATE,
    data_fim           DATE,
    saldo_final        NUMERIC(14,2),
    data_saldo_final   DATE,
    total_lancamentos  INTEGER      NOT NULL,
    novos_lancamentos  INTEGER      NOT NULL,
    importado_em       TIMESTAMP WITH TIME ZONE NOT NULL,
    importado_por_id   BIGINT REFERENCES usuario (id),
    CONSTRAINT importacao_extrato_contagens_ck CHECK (total_lancamentos >= 0 AND novos_lancamentos >= 0)
);

CREATE INDEX importacao_extrato_conta_idx ON importacao_extrato (conta_id, importado_em DESC);

CREATE TABLE lancamento_extrato (
    id                  BIGINT PRIMARY KEY,
    conta_id            BIGINT        NOT NULL REFERENCES conta (id),
    importacao_id       BIGINT        NOT NULL REFERENCES importacao_extrato (id),
    fitid               VARCHAR(120)  NOT NULL,
    data                DATE          NOT NULL,
    valor               NUMERIC(14,2) NOT NULL,
    memo                VARCHAR(500)  NOT NULL,
    arquivo_origem      VARCHAR(255)  NOT NULL,
    importado_em        TIMESTAMP WITH TIME ZONE NOT NULL,
    status_conciliacao  VARCHAR(30)   NOT NULL,
    despesa_id          BIGINT REFERENCES despesa (id),
    entrada_id          BIGINT REFERENCES entrada (id),
    transferencia_id    BIGINT REFERENCES transferencia_interna (id),
    conciliado_por_id   BIGINT REFERENCES usuario (id),
    metodo              VARCHAR(20),
    motivo_manual       TEXT,
    criado_em           TIMESTAMP WITH TIME ZONE NOT NULL,
    criado_por          VARCHAR(254),
    atualizado_em       TIMESTAMP WITH TIME ZONE,
    CONSTRAINT lancamento_extrato_conta_fitid_uk UNIQUE (conta_id, fitid),
    CONSTRAINT lancamento_extrato_status_ck CHECK (
        status_conciliacao IN ('PENDENTE', 'CONCILIADO', 'AMBIGUO', 'SEM_CORRESPONDENTE', 'IGNORADO')
    ),
    CONSTRAINT lancamento_extrato_metodo_ck CHECK (
        metodo IS NULL OR metodo IN ('AUTOMATICO', 'MANUAL')
    )
);

CREATE INDEX lancamento_extrato_conta_data_idx ON lancamento_extrato (conta_id, data);
CREATE INDEX lancamento_extrato_status_idx ON lancamento_extrato (status_conciliacao);

CREATE TABLE lancamento_extrato_aud (
    id                  BIGINT  NOT NULL,
    rev                 BIGINT  NOT NULL REFERENCES revinfo (id),
    revtype             SMALLINT,
    conta_id            BIGINT,
    importacao_id       BIGINT,
    fitid               VARCHAR(120),
    data                DATE,
    valor               NUMERIC(14,2),
    memo                VARCHAR(500),
    arquivo_origem      VARCHAR(255),
    importado_em        TIMESTAMP WITH TIME ZONE,
    status_conciliacao  VARCHAR(30),
    despesa_id          BIGINT,
    entrada_id          BIGINT,
    transferencia_id    BIGINT,
    conciliado_por_id   BIGINT,
    metodo              VARCHAR(20),
    motivo_manual       TEXT,
    criado_em           TIMESTAMP WITH TIME ZONE,
    criado_por          VARCHAR(254),
    atualizado_em       TIMESTAMP WITH TIME ZONE,
    PRIMARY KEY (id, rev)
);
