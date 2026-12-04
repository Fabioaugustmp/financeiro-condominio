-- Contratos migrados podem não ter data de início nem valor mensal fixo (ex.: obra paga em partes).
-- Não inventamos dados ausentes; os dois campos passam a ser opcionais no banco.

ALTER TABLE contrato ALTER COLUMN inicio DROP NOT NULL;
ALTER TABLE contrato ALTER COLUMN valor_mensal_referencia DROP NOT NULL;

ALTER TABLE contrato DROP CONSTRAINT contrato_valor_ck;
ALTER TABLE contrato ADD CONSTRAINT contrato_valor_ck
    CHECK (valor_mensal_referencia IS NULL OR valor_mensal_referencia >= 0);

ALTER TABLE contrato DROP CONSTRAINT contrato_fim_ck;
ALTER TABLE contrato ADD CONSTRAINT contrato_fim_ck
    CHECK (fim IS NULL OR inicio IS NULL OR fim >= inicio);
