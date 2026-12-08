-- Fila de eventos do espelho na planilha FinRPP (padrão outbox, FIN-083).
-- Gravada na mesma transação da mudança de negócio; processada em ordem pelo EnviadorEspelho.

CREATE SEQUENCE espelho_evento_seq INCREMENT BY 50 START WITH 1;

CREATE TABLE espelho_evento (
    id                  BIGINT PRIMARY KEY,
    aba                 VARCHAR(30)  NOT NULL CHECK (aba IN ('DESPESAS', 'ENTRADAS', 'FUNDO_RESERVA')),
    tipo_registro       VARCHAR(30)  NOT NULL,
    registro_id         BIGINT       NOT NULL,
    fin_id              VARCHAR(40)  NOT NULL,
    operacao            VARCHAR(20)  NOT NULL CHECK (operacao IN ('CRIAR', 'ATUALIZAR')),
    conteudo_json       TEXT         NOT NULL,
    status              VARCHAR(20)  NOT NULL CHECK (status IN ('PENDENTE', 'ENVIADO', 'ERRO', 'DIVERGENTE', 'BLOQUEADO')),
    tentativas          INTEGER      NOT NULL DEFAULT 0 CHECK (tentativas >= 0),
    proxima_tentativa_em TIMESTAMP WITH TIME ZONE,
    ultimo_erro         TEXT,
    linha_planilha      INTEGER CHECK (linha_planilha IS NULL OR linha_planilha >= 2),
    criado_em           TIMESTAMP WITH TIME ZONE NOT NULL,
    enviado_em          TIMESTAMP WITH TIME ZONE
);

CREATE INDEX espelho_evento_pendente_idx
    ON espelho_evento (criado_em, id)
    WHERE status = 'PENDENTE';

CREATE INDEX espelho_evento_fin_id_idx
    ON espelho_evento (fin_id);
