-- Gateway fictício (G04): estorno total de pagamento aprovado.

-- APROVADO só muda para ESTORNADO; o instante do estorno existe exatamente nesse caso e nunca antes da decisão.
ALTER TABLE pagamentos ADD COLUMN estornado_em timestamptz;
ALTER TABLE pagamentos DROP CONSTRAINT ck_pagamentos_situacao;
ALTER TABLE pagamentos ADD CONSTRAINT ck_pagamentos_situacao
    CHECK (situacao IN ('PENDENTE', 'APROVADO', 'RECUSADO', 'ESTORNADO'));
ALTER TABLE pagamentos ADD CONSTRAINT ck_pagamentos_estorno
    CHECK ((situacao = 'ESTORNADO') = (estornado_em IS NOT NULL) AND (estornado_em IS NULL OR estornado_em >= decidido_em));

-- Uma transação de estorno por pagamento (UNIQUE pagamento/tipo já existente); as partidas inversas passam pelo mesmo
-- gatilho de partidas dobradas e pela mesma proibição de edição.
ALTER TABLE transacoes_ledger DROP CONSTRAINT ck_transacoes_ledger_tipo;
ALTER TABLE transacoes_ledger ADD CONSTRAINT ck_transacoes_ledger_tipo CHECK (tipo IN ('APROVACAO', 'ESTORNO'));

ALTER TABLE entregas_webhook DROP CONSTRAINT ck_entregas_webhook_evento;
ALTER TABLE entregas_webhook ADD CONSTRAINT ck_entregas_webhook_evento
    CHECK (evento IN ('pagamento.aprovado', 'pagamento.recusado', 'pagamento.estornado'));
