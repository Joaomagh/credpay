package br.com.credpay.transacoes.application;

import java.util.Optional;
import java.util.UUID;

import br.com.credpay.transacoes.domain.ChaveApi;

public interface ChavesApi {
    ChaveApi gerar(UUID contaId);
    Optional<UUID> autenticar(String textoChave);

    /** Para a tela: identifica a chave ativa sem expor o texto. */
    Optional<Resumo> consultar(UUID contaId);

    record Resumo(String prefixo, java.time.Instant criadaEm) { }
}
