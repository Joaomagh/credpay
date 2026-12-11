-- Gateway fictício (G03): webhook por conta e entregas com reenvio limitado.

-- O segredo assina o HMAC, então precisa ser legível pelo serviço (não dá para guardar só hash como na chave de API).
-- A proteção é a mesma do banco inteiro: credencial do Neon fora do repositório. Configurar de novo troca o segredo.
CREATE TABLE webhooks_conta (
    conta_id uuid PRIMARY KEY REFERENCES contas (id),
    url text NOT NULL,
    segredo text NOT NULL,
    atualizado_em timestamptz NOT NULL,
    CONSTRAINT ck_webhooks_conta_url CHECK (url ~ '^https?://' AND length(url) <= 2048),
    CONSTRAINT ck_webhooks_conta_segredo CHECK (segredo ~ '^whsec_[A-Za-z0-9_-]{43}$')
);

-- Outbox das notificações: gravada na transação da decisão; um evento por pagamento.
CREATE TABLE entregas_webhook (
    id uuid PRIMARY KEY,
    conta_id uuid NOT NULL REFERENCES contas (id),
    pagamento_id uuid NOT NULL REFERENCES pagamentos (id),
    evento text NOT NULL,
    corpo text NOT NULL,
    situacao text NOT NULL,
    tentativas integer NOT NULL,
    proxima_tentativa_em timestamptz,
    ultimo_status integer,
    criada_em timestamptz NOT NULL,
    atualizada_em timestamptz NOT NULL,
    CONSTRAINT uk_entregas_webhook_pagamento_evento UNIQUE (pagamento_id, evento),
    CONSTRAINT ck_entregas_webhook_evento CHECK (evento IN ('pagamento.aprovado', 'pagamento.recusado')),
    CONSTRAINT ck_entregas_webhook_situacao CHECK (situacao IN ('PENDENTE', 'ENTREGUE', 'FALHOU')),
    CONSTRAINT ck_entregas_webhook_tentativas CHECK (tentativas BETWEEN 0 AND 3),
    CONSTRAINT ck_entregas_webhook_agenda CHECK ((situacao = 'PENDENTE') = (proxima_tentativa_em IS NOT NULL)),
    CONSTRAINT ck_entregas_webhook_status CHECK (ultimo_status IS NULL OR ultimo_status BETWEEN 100 AND 599)
);
CREATE INDEX ix_entregas_webhook_vencidas ON entregas_webhook (proxima_tentativa_em) WHERE situacao = 'PENDENTE';
