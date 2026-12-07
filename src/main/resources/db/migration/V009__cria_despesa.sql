-- Despesas e comprovantes (FIN-023).
-- Inclui restrições no banco (ARQUITETURA, seção 3) e tabelas de auditoria do Envers (_aud).

CREATE SEQUENCE despesa_seq INCREMENT BY 50 START WITH 1;
CREATE SEQUENCE despesa_codigo_seq INCREMENT BY 1 START WITH 1;
CREATE SEQUENCE comprovante_seq INCREMENT BY 50 START WITH 1;

CREATE TABLE despesa (
    id                           BIGINT PRIMARY KEY,
    codigo                       VARCHAR(20)  NOT NULL,
    data_lancamento              DATE         NOT NULL,
    lancado_por_id               BIGINT REFERENCES usuario (id),
    fornecedor_id                BIGINT       NOT NULL REFERENCES fornecedor (id),
    categoria_id                 BIGINT       NOT NULL REFERENCES categoria (id),
    contrato_id                  BIGINT REFERENCES contrato (id),
    descricao                    VARCHAR(500) NOT NULL,
    competencia                  DATE         NOT NULL,
    nf_numero                    VARCHAR(255),
    nf_data                      DATE,
    parcela                      INTEGER      NOT NULL,
    total_parcelas               INTEGER      NOT NULL,
    vencimento                   DATE,
    data_pagamento               DATE,
    data_pagamento_original      VARCHAR(40),
    forma_pagamento              VARCHAR(30)  NOT NULL,
    conta_id                     BIGINT REFERENCES conta (id),
    origem_recurso               VARCHAR(30)  NOT NULL,
    valor_liquido                NUMERIC(14,2) NOT NULL,
    iss_retido                   NUMERIC(14,2) NOT NULL DEFAULT 0,
    federal_retido               NUMERIC(14,2) NOT NULL DEFAULT 0,
    valor_total                  NUMERIC(14,2) NOT NULL,
    tipo_gasto                   VARCHAR(20)  NOT NULL,
    status                       VARCHAR(20)  NOT NULL,
    motivo_cancelamento          TEXT,
    estorno_de_id                BIGINT REFERENCES despesa (id),
    achados_migracao             TEXT,
    valor_total_planilha_antiga  NUMERIC(14,2),
    justificativa_valor          TEXT,
    transferencia_migrada        BOOLEAN      NOT NULL DEFAULT FALSE,
    criado_em                    TIMESTAMP WITH TIME ZONE NOT NULL,
    criado_por                   VARCHAR(254),
    atualizado_em                TIMESTAMP WITH TIME ZONE,
    CONSTRAINT despesa_codigo_uk UNIQUE (codigo),
    CONSTRAINT despesa_competencia_dia1_ck CHECK (EXTRACT(DAY FROM competencia) = 1),
    CONSTRAINT despesa_valor_liquido_ck CHECK (
        (estorno_de_id IS NULL AND valor_liquido > 0)
        OR (estorno_de_id IS NOT NULL AND valor_liquido < 0)
    ),
    CONSTRAINT despesa_retencoes_ck CHECK (iss_retido >= 0 AND federal_retido >= 0),
    CONSTRAINT despesa_parcela_ck CHECK (parcela BETWEEN 1 AND total_parcelas),
    CONSTRAINT despesa_forma_pagamento_ck CHECK (
        forma_pagamento IN ('PIX', 'BOLETO', 'TED', 'DEBITO_AUTOMATICO', 'CAIXA_PEQUENO')
    ),
    CONSTRAINT despesa_origem_recurso_ck CHECK (
        origem_recurso IN ('SALDO_EM_CONTA', 'PREVISAO_ORCAMENTARIA', 'FUNDO_RESERVA')
    ),
    CONSTRAINT despesa_tipo_gasto_ck CHECK (tipo_gasto IN ('FIXO', 'EVENTUAL')),
    CONSTRAINT despesa_status_ck CHECK (
        status IN ('RASCUNHO', 'LANCADA', 'APROVADA', 'PAGA', 'CONCILIADA', 'RECUSADA', 'CANCELADA', 'MIGRADA')
    )
);

-- B04: mesma combinação fornecedor + NF + parcela + competência não pode repetir em despesa ativa.
-- Despesas MIGRADA ficam de fora do índice único porque a planilha anterior contém chaves repetidas
-- (regras de bloqueio não se aplicam na migração, FIN-038); novas despesas continuam checando B04.
CREATE UNIQUE INDEX despesa_b04_uk
    ON despesa (fornecedor_id, nf_numero, parcela, competencia)
    WHERE status NOT IN ('CANCELADA', 'MIGRADA') AND nf_numero IS NOT NULL;

CREATE INDEX despesa_competencia_idx ON despesa (competencia);
CREATE INDEX despesa_status_idx ON despesa (status);
CREATE INDEX despesa_fornecedor_idx ON despesa (fornecedor_id);
CREATE INDEX despesa_contrato_idx ON despesa (contrato_id) WHERE contrato_id IS NOT NULL;

CREATE TABLE despesa_aud (
    id                           BIGINT  NOT NULL,
    rev                          BIGINT  NOT NULL REFERENCES revinfo (id),
    revtype                      SMALLINT,
    codigo                       VARCHAR(20),
    data_lancamento              DATE,
    lancado_por_id               BIGINT,
    fornecedor_id                BIGINT,
    categoria_id                 BIGINT,
    contrato_id                  BIGINT,
    descricao                    VARCHAR(500),
    competencia                  DATE,
    nf_numero                    VARCHAR(255),
    nf_data                      DATE,
    parcela                      INTEGER,
    total_parcelas               INTEGER,
    vencimento                   DATE,
    data_pagamento               DATE,
    data_pagamento_original      VARCHAR(40),
    forma_pagamento              VARCHAR(30),
    conta_id                     BIGINT,
    origem_recurso               VARCHAR(30),
    valor_liquido                NUMERIC(14,2),
    iss_retido                   NUMERIC(14,2),
    federal_retido               NUMERIC(14,2),
    valor_total                  NUMERIC(14,2),
    tipo_gasto                   VARCHAR(20),
    status                       VARCHAR(20),
    motivo_cancelamento          TEXT,
    estorno_de_id                BIGINT,
    achados_migracao             TEXT,
    valor_total_planilha_antiga  NUMERIC(14,2),
    justificativa_valor          TEXT,
    transferencia_migrada        BOOLEAN,
    criado_em                    TIMESTAMP WITH TIME ZONE,
    criado_por                   VARCHAR(254),
    atualizado_em                TIMESTAMP WITH TIME ZONE,
    PRIMARY KEY (id, rev)
);

CREATE TABLE comprovante (
    id                 BIGINT PRIMARY KEY,
    despesa_id         BIGINT REFERENCES despesa (id),
    tipo               VARCHAR(30)  NOT NULL,
    arquivo_chave      VARCHAR(100),
    arquivo_nome       VARCHAR(255),
    arquivo_tipo       VARCHAR(100),
    arquivo_tamanho    BIGINT,
    sha256             VARCHAR(64),
    url_externa        TEXT,
    url_drive_espelho  TEXT,
    criado_em          TIMESTAMP WITH TIME ZONE NOT NULL,
    criado_por         VARCHAR(254),
    atualizado_em      TIMESTAMP WITH TIME ZONE,
    CONSTRAINT comprovante_tipo_ck CHECK (
        tipo IN ('NF', 'BOLETO', 'COMPROVANTE_PAGAMENTO', 'CONTRATO', 'ATA', 'OUTRO')
    ),
    CONSTRAINT comprovante_origem_ck CHECK (
        arquivo_chave IS NOT NULL OR url_externa IS NOT NULL
    )
);

CREATE INDEX comprovante_despesa_idx ON comprovante (despesa_id) WHERE despesa_id IS NOT NULL;
CREATE INDEX comprovante_sha256_idx ON comprovante (sha256) WHERE sha256 IS NOT NULL;

CREATE TABLE comprovante_aud (
    id                 BIGINT  NOT NULL,
    rev                BIGINT  NOT NULL REFERENCES revinfo (id),
    revtype            SMALLINT,
    despesa_id         BIGINT,
    tipo               VARCHAR(30),
    arquivo_chave      VARCHAR(100),
    arquivo_nome       VARCHAR(255),
    arquivo_tipo       VARCHAR(100),
    arquivo_tamanho    BIGINT,
    sha256             VARCHAR(64),
    url_externa        TEXT,
    url_drive_espelho  TEXT,
    criado_em          TIMESTAMP WITH TIME ZONE,
    criado_por         VARCHAR(254),
    atualizado_em      TIMESTAMP WITH TIME ZONE,
    PRIMARY KEY (id, rev)
);
