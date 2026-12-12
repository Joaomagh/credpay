-- Gateway de pagamento fictício (G01): chave de API por conta e pagamentos criados pela API /v1.
-- O texto da chave nunca é gravado: só o hash SHA-256 (hex) e um prefixo de 12 caracteres para identificação.
CREATE TABLE chaves_api (
    conta_id uuid PRIMARY KEY REFERENCES contas (id),
    prefixo text NOT NULL,
    hash text NOT NULL,
    criada_em timestamptz NOT NULL,
    CONSTRAINT uk_chaves_api_hash UNIQUE (hash),
    CONSTRAINT ck_chaves_api_prefixo CHECK (prefixo ~ '^cp_test_[A-Za-z0-9_-]{4}$'),
    CONSTRAINT ck_chaves_api_hash CHECK (hash ~ '^[0-9a-f]{64}$')
);

-- A chave de idempotência vale por conta: duas requisições iguais só criam uma linha.
-- Situação começa só com PENDENTE; a decisão assíncrona (G02) amplia a lista.
CREATE TABLE pagamentos (
    id uuid PRIMARY KEY,
    conta_id uuid NOT NULL REFERENCES contas (id),
    chave_idempotencia text NOT NULL,
    valor numeric NOT NULL,
    moeda text NOT NULL,
    referencia_externa text,
    situacao text NOT NULL,
    criado_em timestamptz NOT NULL,
    CONSTRAINT uk_pagamentos_conta_chave UNIQUE (conta_id, chave_idempotencia),
    CONSTRAINT ck_pagamentos_chave CHECK (chave_idempotencia ~ '^[A-Za-z0-9._:-]{1,100}$'),
    CONSTRAINT ck_pagamentos_referencia CHECK (
        referencia_externa IS NULL OR referencia_externa ~ '^[A-Za-z0-9._:-]{1,100}$'),
    CONSTRAINT ck_pagamentos_valor CHECK (valor >= 0.01 AND valor <= 1000000.00 AND scale(valor) = 2),
    CONSTRAINT ck_pagamentos_moeda CHECK (moeda = 'BRL'),
    CONSTRAINT ck_pagamentos_situacao CHECK (situacao = 'PENDENTE')
);
