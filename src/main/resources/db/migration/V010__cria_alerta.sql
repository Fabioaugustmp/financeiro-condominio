-- Alertas gerados pelas regras A01-A10 (FIN-034). Nunca editados à mão; apenas respondidos.

CREATE SEQUENCE alerta_seq INCREMENT BY 50 START WITH 1;

CREATE TABLE alerta (
    id                 BIGINT PRIMARY KEY,
    despesa_id         BIGINT       NOT NULL REFERENCES despesa (id),
    regra              VARCHAR(20)  NOT NULL,
    mensagem           TEXT         NOT NULL,
    resposta           TEXT,
    respondido_por_id  BIGINT REFERENCES usuario (id),
    respondido_em      TIMESTAMP WITH TIME ZONE,
    criado_em          TIMESTAMP WITH TIME ZONE NOT NULL,
    criado_por         VARCHAR(254),
    atualizado_em      TIMESTAMP WITH TIME ZONE
);

CREATE INDEX alerta_despesa_idx ON alerta (despesa_id);
CREATE INDEX alerta_pendente_idx ON alerta (id) WHERE respondido_em IS NULL;

CREATE TABLE alerta_aud (
    id                 BIGINT  NOT NULL,
    rev                BIGINT  NOT NULL REFERENCES revinfo (id),
    revtype            SMALLINT,
    despesa_id         BIGINT,
    regra              VARCHAR(20),
    mensagem           TEXT,
    resposta           TEXT,
    respondido_por_id  BIGINT,
    respondido_em      TIMESTAMP WITH TIME ZONE,
    criado_em          TIMESTAMP WITH TIME ZONE,
    criado_por         VARCHAR(254),
    atualizado_em      TIMESTAMP WITH TIME ZONE,
    PRIMARY KEY (id, rev)
);
