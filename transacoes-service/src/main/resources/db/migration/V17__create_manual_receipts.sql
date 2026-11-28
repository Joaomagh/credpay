ALTER TABLE cobrancas
    ADD CONSTRAINT uk_cobrancas_conta_id UNIQUE (conta_id, id);

CREATE TABLE recebimentos (
    cobranca_id uuid PRIMARY KEY,
    conta_id uuid NOT NULL,
    autor_conta_id uuid NOT NULL,
    data_recebimento date NOT NULL,
    registrado_em timestamptz NOT NULL,
    CONSTRAINT fk_recebimentos_cobranca_conta FOREIGN KEY (conta_id, cobranca_id)
        REFERENCES cobrancas (conta_id, id),
    CONSTRAINT ck_recebimentos_autor CHECK (autor_conta_id = conta_id),
    CONSTRAINT ck_recebimentos_data CHECK (
        data_recebimento BETWEEN DATE '0001-01-01' AND DATE '9999-12-31'
    ),
    CONSTRAINT ck_recebimentos_instante CHECK (isfinite(registrado_em)),
    CONSTRAINT ck_recebimentos_sem_futuro CHECK (
        data_recebimento <= (registrado_em AT TIME ZONE 'America/Sao_Paulo')::date
    )
);
