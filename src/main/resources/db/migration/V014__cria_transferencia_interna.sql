-- Transferências internas entre contas do condomínio (FIN-047).
-- Aplicação e resgate do fundo de reserva e envios ao Mercado Pago usam esta tabela, nunca despesa.

CREATE SEQUENCE transferencia_interna_seq INCREMENT BY 50 START WITH 1;
CREATE SEQUENCE transferencia_codigo_seq INCREMENT BY 1 START WITH 1;

CREATE TABLE transferencia_interna (
    id                      BIGINT PRIMARY KEY,
    codigo                  VARCHAR(20)   NOT NULL,
    data                    DATE          NOT NULL,
    competencia             DATE          NOT NULL,
    conta_origem_id         BIGINT        NOT NULL REFERENCES conta (id),
    conta_destino_id        BIGINT        NOT NULL REFERENCES conta (id),
    valor                   NUMERIC(14,2) NOT NULL,
    tarifa                  NUMERIC(14,2) NOT NULL DEFAULT 0,
    motivo                  VARCHAR(500)  NOT NULL,
    status                  VARCHAR(20)   NOT NULL,
    origem_migracao_codigo  VARCHAR(20),
    lancado_por_id          BIGINT REFERENCES usuario (id),
    criado_em               TIMESTAMP WITH TIME ZONE NOT NULL,
    criado_por              VARCHAR(254),
    atualizado_em           TIMESTAMP WITH TIME ZONE,
    CONSTRAINT transferencia_codigo_uk UNIQUE (codigo),
    CONSTRAINT transferencia_origem_migracao_uk UNIQUE (origem_migracao_codigo),
    CONSTRAINT transferencia_competencia_dia1_ck CHECK (EXTRACT(DAY FROM competencia) = 1),
    CONSTRAINT transferencia_contas_diferentes_ck CHECK (conta_origem_id <> conta_destino_id),
    CONSTRAINT transferencia_valor_ck CHECK (valor > 0),
    CONSTRAINT transferencia_tarifa_ck CHECK (tarifa >= 0),
    CONSTRAINT transferencia_status_ck CHECK (status IN ('LANCADA', 'CONCILIADA'))
);

CREATE INDEX transferencia_competencia_idx ON transferencia_interna (competencia);
CREATE INDEX transferencia_origem_data_idx ON transferencia_interna (conta_origem_id, data);
CREATE INDEX transferencia_destino_data_idx ON transferencia_interna (conta_destino_id, data);

CREATE TABLE transferencia_interna_aud (
    id                      BIGINT  NOT NULL,
    rev                     BIGINT  NOT NULL REFERENCES revinfo (id),
    revtype                 SMALLINT,
    codigo                  VARCHAR(20),
    data                    DATE,
    competencia             DATE,
    conta_origem_id         BIGINT,
    conta_destino_id        BIGINT,
    valor                   NUMERIC(14,2),
    tarifa                  NUMERIC(14,2),
    motivo                  VARCHAR(500),
    status                  VARCHAR(20),
    origem_migracao_codigo  VARCHAR(20),
    lancado_por_id          BIGINT,
    criado_em               TIMESTAMP WITH TIME ZONE,
    criado_por              VARCHAR(254),
    atualizado_em           TIMESTAMP WITH TIME ZONE,
    PRIMARY KEY (id, rev)
);

ALTER TABLE comprovante ADD COLUMN transferencia_id BIGINT REFERENCES transferencia_interna (id);
ALTER TABLE comprovante_aud ADD COLUMN transferencia_id BIGINT;

CREATE INDEX comprovante_transferencia_idx
    ON comprovante (transferencia_id)
    WHERE transferencia_id IS NOT NULL;
