-- Contratos com fornecedores (FIN-016). O PDF fica no armazenamento privado; aqui guardamos a chave.

CREATE SEQUENCE contrato_seq INCREMENT BY 50 START WITH 1;

CREATE TABLE contrato (
    id                       BIGINT PRIMARY KEY,
    fornecedor_id            BIGINT NOT NULL REFERENCES fornecedor (id),
    categoria_id             BIGINT NOT NULL REFERENCES categoria (id),
    objeto                   VARCHAR(200) NOT NULL,
    valor_mensal_referencia  NUMERIC(14,2) NOT NULL,
    parcelas_totais          INTEGER,
    inicio                   DATE NOT NULL,
    fim                      DATE,
    indice_reajuste          VARCHAR(60),
    data_base_reajuste       DATE,
    pagamento_em_partes      BOOLEAN NOT NULL DEFAULT FALSE,
    arquivo_chave            VARCHAR(100),
    arquivo_nome             VARCHAR(255),
    situacao                 VARCHAR(20) NOT NULL,
    criado_em                TIMESTAMP WITH TIME ZONE NOT NULL,
    criado_por               VARCHAR(254),
    atualizado_em            TIMESTAMP WITH TIME ZONE,
    CONSTRAINT contrato_valor_ck CHECK (valor_mensal_referencia >= 0),
    CONSTRAINT contrato_parcelas_ck CHECK (parcelas_totais IS NULL OR parcelas_totais >= 1),
    CONSTRAINT contrato_fim_ck CHECK (fim IS NULL OR fim >= inicio),
    CONSTRAINT contrato_situacao_ck CHECK (situacao IN ('VIGENTE', 'ENCERRADO'))
);

CREATE TABLE contrato_aud (
    id                       BIGINT NOT NULL,
    rev                      BIGINT NOT NULL REFERENCES revinfo (id),
    revtype                  SMALLINT,
    fornecedor_id            BIGINT,
    categoria_id             BIGINT,
    objeto                   VARCHAR(200),
    valor_mensal_referencia  NUMERIC(14,2),
    parcelas_totais          INTEGER,
    inicio                   DATE,
    fim                      DATE,
    indice_reajuste          VARCHAR(60),
    data_base_reajuste       DATE,
    pagamento_em_partes      BOOLEAN,
    arquivo_chave            VARCHAR(100),
    arquivo_nome             VARCHAR(255),
    situacao                 VARCHAR(20),
    criado_em                TIMESTAMP WITH TIME ZONE,
    criado_por               VARCHAR(254),
    atualizado_em            TIMESTAMP WITH TIME ZONE,
    PRIMARY KEY (id, rev)
);
