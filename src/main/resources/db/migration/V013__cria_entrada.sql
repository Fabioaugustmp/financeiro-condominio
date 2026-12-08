-- Entradas financeiras do condomínio (FIN-046).
-- Adiantamentos da garantidora (GARANTIDORA_ADIANTAMENTO) são destacados como dívida, não receita.

CREATE SEQUENCE entrada_seq INCREMENT BY 50 START WITH 1;
CREATE SEQUENCE entrada_codigo_seq INCREMENT BY 1 START WITH 1;

CREATE TABLE entrada (
    id                 BIGINT PRIMARY KEY,
    codigo             VARCHAR(20)   NOT NULL,
    data               DATE          NOT NULL,
    conta_id           BIGINT        NOT NULL REFERENCES conta (id),
    pagante            VARCHAR(200)  NOT NULL,
    forma_recebimento  VARCHAR(20)   NOT NULL,
    origem             VARCHAR(40)   NOT NULL,
    descricao          VARCHAR(500)  NOT NULL,
    valor              NUMERIC(14,2) NOT NULL,
    competencia        DATE          NOT NULL,
    status             VARCHAR(20)   NOT NULL,
    lancado_por_id     BIGINT REFERENCES usuario (id),
    criado_em          TIMESTAMP WITH TIME ZONE NOT NULL,
    criado_por         VARCHAR(254),
    atualizado_em      TIMESTAMP WITH TIME ZONE,
    CONSTRAINT entrada_codigo_uk UNIQUE (codigo),
    CONSTRAINT entrada_competencia_dia1_ck CHECK (EXTRACT(DAY FROM competencia) = 1),
    CONSTRAINT entrada_valor_ck CHECK (valor > 0),
    CONSTRAINT entrada_forma_recebimento_ck CHECK (forma_recebimento IN ('PIX', 'TED')),
    CONSTRAINT entrada_origem_ck CHECK (
        origem IN (
            'GARANTIDORA_REPASSE',
            'GARANTIDORA_ADIANTAMENTO',
            'RESERVA_AREA_COMUM',
            'PATROCINIO',
            'ENERGIA_MINIMERCADO',
            'JUDICIAL',
            'REEMBOLSO_COMPRA',
            'TRANSFERENCIA_INTERNA',
            'OUTROS'
        )
    ),
    CONSTRAINT entrada_status_ck CHECK (status IN ('LANCADA', 'CONCILIADA'))
);

CREATE INDEX entrada_competencia_idx ON entrada (competencia);
CREATE INDEX entrada_conta_data_idx ON entrada (conta_id, data);

CREATE TABLE entrada_aud (
    id                 BIGINT  NOT NULL,
    rev                BIGINT  NOT NULL REFERENCES revinfo (id),
    revtype            SMALLINT,
    codigo             VARCHAR(20),
    data               DATE,
    conta_id           BIGINT,
    pagante            VARCHAR(200),
    forma_recebimento  VARCHAR(20),
    origem             VARCHAR(40),
    descricao          VARCHAR(500),
    valor              NUMERIC(14,2),
    competencia        DATE,
    status             VARCHAR(20),
    lancado_por_id     BIGINT,
    criado_em          TIMESTAMP WITH TIME ZONE,
    criado_por         VARCHAR(254),
    atualizado_em      TIMESTAMP WITH TIME ZONE,
    PRIMARY KEY (id, rev)
);

-- Comprovantes também podem pertencer a uma entrada (ESPECIFICACAO, seção 2).
ALTER TABLE comprovante ADD COLUMN entrada_id BIGINT REFERENCES entrada (id);
ALTER TABLE comprovante_aud ADD COLUMN entrada_id BIGINT;

CREATE INDEX comprovante_entrada_idx ON comprovante (entrada_id) WHERE entrada_id IS NOT NULL;
