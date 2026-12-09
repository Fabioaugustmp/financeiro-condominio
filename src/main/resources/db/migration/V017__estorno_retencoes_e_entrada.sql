-- Permite retenções negativas em despesas de estorno e adiciona estorno em entradas (FIN-058, FIN-087).

ALTER TABLE despesa DROP CONSTRAINT despesa_retencoes_ck;
ALTER TABLE despesa ADD CONSTRAINT despesa_retencoes_ck CHECK (
    (estorno_de_id IS NULL AND iss_retido >= 0 AND federal_retido >= 0)
    OR (estorno_de_id IS NOT NULL AND iss_retido <= 0 AND federal_retido <= 0)
);

ALTER TABLE entrada ADD COLUMN estorno_de_id BIGINT REFERENCES entrada (id);
ALTER TABLE entrada_aud ADD COLUMN estorno_de_id BIGINT;

ALTER TABLE entrada DROP CONSTRAINT entrada_valor_ck;
ALTER TABLE entrada ADD CONSTRAINT entrada_valor_ck CHECK (
    (estorno_de_id IS NULL AND valor > 0)
    OR (estorno_de_id IS NOT NULL AND valor < 0)
);

CREATE INDEX entrada_estorno_de_idx ON entrada (estorno_de_id) WHERE estorno_de_id IS NOT NULL;
