-- Aprovações e recusas de despesas (FIN-039). Tabela somente inserção: nunca editada nem apagada.

CREATE SEQUENCE aprovacao_seq INCREMENT BY 50 START WITH 1;

CREATE TABLE aprovacao (
    id                BIGINT PRIMARY KEY,
    despesa_id        BIGINT       NOT NULL REFERENCES despesa (id),
    usuario_id        BIGINT       NOT NULL REFERENCES usuario (id),
    perfil_no_momento VARCHAR(20)  NOT NULL CHECK (perfil_no_momento IN ('FINANCEIRO', 'SINDICO')),
    decisao           VARCHAR(20)  NOT NULL CHECK (decisao IN ('APROVADA', 'RECUSADA')),
    motivo            TEXT,
    data_hora         TIMESTAMP WITH TIME ZONE NOT NULL,
    criado_em         TIMESTAMP WITH TIME ZONE NOT NULL,
    criado_por        VARCHAR(254),
    CONSTRAINT aprovacao_motivo_recusa_ck
        CHECK (decisao <> 'RECUSADA' OR (motivo IS NOT NULL AND length(trim(motivo)) > 0))
);

CREATE INDEX aprovacao_despesa_idx ON aprovacao (despesa_id, data_hora, id);

CREATE UNIQUE INDEX aprovacao_unica_usuario_aprovada_uk
    ON aprovacao (despesa_id, usuario_id)
    WHERE decisao = 'APROVADA';

-- Revoga UPDATE e DELETE para o usuário da aplicação e garante imutabilidade também contra o dono da tabela.
REVOKE UPDATE, DELETE ON aprovacao FROM PUBLIC;

DO $$
BEGIN
    EXECUTE format('REVOKE UPDATE, DELETE ON aprovacao FROM %I', current_user);
END $$;

CREATE OR REPLACE FUNCTION impedir_alteracao_aprovacao()
RETURNS trigger AS $$
BEGIN
    RAISE EXCEPTION 'Registros da tabela aprovacao são imutáveis (somente inserção).'
        USING ERRCODE = '42501';
END;
$$ LANGUAGE plpgsql;

CREATE TRIGGER trg_aprovacao_imutavel
    BEFORE UPDATE OR DELETE ON aprovacao
    FOR EACH ROW
    EXECUTE FUNCTION impedir_alteracao_aprovacao();
