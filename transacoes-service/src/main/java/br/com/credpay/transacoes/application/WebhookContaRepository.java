package br.com.credpay.transacoes.application;

import java.time.Instant;
import java.util.Optional;
import java.util.UUID;

public interface WebhookContaRepository {
    void salvar(UUID contaId, String url, String segredo, Instant atualizadoEm);

    Optional<WebhooksConta.Resumo> buscar(UUID contaId);
}
