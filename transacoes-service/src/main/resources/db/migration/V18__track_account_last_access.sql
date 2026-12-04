-- Último acesso bem-sucedido da conta: base do expurgo de contas inativas da demonstração pública.
-- Contas existentes começam com o instante da migração e ganham o prazo completo de inatividade.
ALTER TABLE contas ADD COLUMN ultimo_acesso timestamptz NOT NULL DEFAULT now();
CREATE INDEX ix_contas_ultimo_acesso ON contas (ultimo_acesso);
