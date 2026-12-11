-- Gateway fictício (G02): decisão assíncrona dos pagamentos e ledger em partidas dobradas.

-- Pendentes são a fila do agendador; decididos guardam o instante e nunca voltam a PENDENTE.
ALTER TABLE pagamentos ADD COLUMN decidido_em timestamptz;
ALTER TABLE pagamentos DROP CONSTRAINT ck_pagamentos_situacao;
ALTER TABLE pagamentos ADD CONSTRAINT ck_pagamentos_situacao CHECK (situacao IN ('PENDENTE', 'APROVADO', 'RECUSADO'));
ALTER TABLE pagamentos ADD CONSTRAINT ck_pagamentos_decisao CHECK ((situacao = 'PENDENTE') = (decidido_em IS NULL));
CREATE INDEX ix_pagamentos_pendentes ON pagamentos (criado_em) WHERE situacao = 'PENDENTE';

-- Uma transação do ledger por pagamento e tipo: reprocessar a mesma aprovação é recusado aqui.
CREATE TABLE transacoes_ledger (
    id uuid PRIMARY KEY,
    conta_id uuid NOT NULL REFERENCES contas (id),
    pagamento_id uuid NOT NULL REFERENCES pagamentos (id),
    tipo text NOT NULL,
    criada_em timestamptz NOT NULL,
    CONSTRAINT uk_transacoes_ledger_pagamento_tipo UNIQUE (pagamento_id, tipo),
    CONSTRAINT ck_transacoes_ledger_tipo CHECK (tipo IN ('APROVACAO'))
);

CREATE TABLE lancamentos (
    id bigint GENERATED ALWAYS AS IDENTITY PRIMARY KEY,
    transacao_id uuid NOT NULL REFERENCES transacoes_ledger (id),
    conta_id uuid NOT NULL REFERENCES contas (id),
    conta_ledger text NOT NULL,
    debito numeric NOT NULL,
    credito numeric NOT NULL,
    CONSTRAINT ck_lancamentos_conta CHECK (conta_ledger IN ('PAGADORES_EXTERNOS', 'LOJISTA_A_RECEBER')),
    CONSTRAINT ck_lancamentos_valores CHECK (
        debito >= 0 AND credito >= 0 AND (debito > 0) <> (credito > 0) AND scale(debito) = 2 AND scale(credito) = 2)
);
CREATE INDEX ix_lancamentos_transacao ON lancamentos (transacao_id);
CREATE INDEX ix_lancamentos_conta ON lancamentos (conta_id, conta_ledger);

-- As linhas de uma transação entram num único INSERT; ao fim dele, débitos e créditos precisam fechar.
CREATE FUNCTION conferir_partidas_dobradas() RETURNS trigger LANGUAGE plpgsql AS $$
BEGIN
    IF EXISTS (
        SELECT 1 FROM lancamentos l
        WHERE l.transacao_id IN (SELECT DISTINCT transacao_id FROM novos)
        GROUP BY l.transacao_id
        HAVING sum(l.debito) <> sum(l.credito)) THEN
        RAISE EXCEPTION 'lançamentos do ledger não fecham' USING ERRCODE = 'check_violation';
    END IF;
    RETURN NULL;
END;
$$;
CREATE TRIGGER tg_lancamentos_partidas_dobradas AFTER INSERT ON lancamentos
    REFERENCING NEW TABLE AS novos FOR EACH STATEMENT EXECUTE FUNCTION conferir_partidas_dobradas();

-- Ledger é só de inclusão: correção é lançamento novo. Exclusão fica para o expurgo da conta inteira.
CREATE FUNCTION recusar_edicao_ledger() RETURNS trigger LANGUAGE plpgsql AS $$
BEGIN
    RAISE EXCEPTION 'ledger não aceita edição' USING ERRCODE = 'restrict_violation';
END;
$$;
CREATE TRIGGER tg_lancamentos_sem_edicao BEFORE UPDATE ON lancamentos
    FOR EACH ROW EXECUTE FUNCTION recusar_edicao_ledger();
CREATE TRIGGER tg_transacoes_ledger_sem_edicao BEFORE UPDATE ON transacoes_ledger
    FOR EACH ROW EXECUTE FUNCTION recusar_edicao_ledger();
