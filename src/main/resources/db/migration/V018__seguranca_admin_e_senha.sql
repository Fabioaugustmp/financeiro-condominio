-- Fase 7 (FIN-074): adiciona perfil ADMIN (gestão de acessos sem quebrar segregação) e hash BCrypt de senha.

ALTER TABLE usuario DROP CONSTRAINT usuario_perfil_ck;
ALTER TABLE usuario ADD CONSTRAINT usuario_perfil_ck
    CHECK (perfil IN ('LANCADOR', 'FINANCEIRO', 'SINDICO', 'REVISOR', 'ADMIN'));

ALTER TABLE usuario ADD COLUMN senha_hash VARCHAR(100);
