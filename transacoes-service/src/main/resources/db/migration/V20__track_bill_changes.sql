-- Instante da última alteração de descrição, valor ou vencimento; nulo enquanto a cobrança não foi alterada.
-- Coluna opcional e sem default: a versão anterior da API continua inserindo e lendo cobranças (rollback).
ALTER TABLE cobrancas
    ADD COLUMN alterada_em timestamptz,
    ADD CONSTRAINT ck_cobrancas_alterada_em CHECK (
        alterada_em IS NULL OR (isfinite(alterada_em) AND alterada_em >= criada_em)
    );
