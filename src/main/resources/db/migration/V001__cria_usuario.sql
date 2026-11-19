-- Usuários do sistema (FIN-008). Login por Google só na fase 7; até lá o usuário é escolhido no seletor.

CREATE SEQUENCE usuario_seq INCREMENT BY 50 START WITH 1;

CREATE TABLE usuario (
    id        BIGINT PRIMARY KEY,
    email     VARCHAR(254) NOT NULL,
    nome      VARCHAR(120) NOT NULL,
    perfil    VARCHAR(20)  NOT NULL,
    ativo     BOOLEAN      NOT NULL DEFAULT TRUE,
    criado_em TIMESTAMP WITH TIME ZONE NOT NULL DEFAULT now(),
    CONSTRAINT usuario_email_uk UNIQUE (email),
    CONSTRAINT usuario_email_minusculo CHECK (email = lower(email)),
    CONSTRAINT usuario_perfil_ck CHECK (perfil IN ('LANCADOR', 'FINANCEIRO', 'SINDICO', 'REVISOR'))
);
