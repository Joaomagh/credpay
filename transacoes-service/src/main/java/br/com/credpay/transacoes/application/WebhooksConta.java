package br.com.credpay.transacoes.application;

import java.time.Instant;
import java.util.Optional;
import java.util.UUID;

public interface WebhooksConta {
    /** Grava a URL e gera um segredo novo, mostrado só nesta resposta. Configurar de novo troca o segredo. */
    Configurado configurar(UUID contaId, String url);

    Optional<Resumo> consultar(UUID contaId);

    record Configurado(String url, String segredo, Instant atualizadoEm) {
        @Override
        public String toString() { return "Configurado[url=" + url + ", segredo=whsec_…]"; }
    }

    record Resumo(String url, Instant atualizadoEm) { }
}
