-- Cancelamento manual: a cobrança não é apagada; o registro guarda quem cancelou e quando.
-- Tabela nova, sem alterar colunas existentes: a versão anterior da API continua compatível (rollback).
CREATE TABLE cancelamentos (
    cobranca_id uuid PRIMARY KEY,
    conta_id uuid NOT NULL,
    autor_conta_id uuid NOT NULL,
    cancelada_em timestamptz NOT NULL,
    CONSTRAINT fk_cancelamentos_cobranca_conta FOREIGN KEY (conta_id, cobranca_id)
        REFERENCES cobrancas (conta_id, id),
    CONSTRAINT ck_cancelamentos_autor CHECK (autor_conta_id = conta_id),
    CONSTRAINT ck_cancelamentos_instante CHECK (isfinite(cancelada_em))
);
