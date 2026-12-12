package br.com.credpay.transacoes.application;

import java.time.Instant;
import java.util.Optional;
import java.util.UUID;

public interface ChaveApiRepository {
    /** Uma chave ativa por conta: grava a nova e invalida a anterior. */
    void substituir(UUID contaId, String prefixo, String hash, Instant criadaEm);
    Optional<UUID> contaDoHash(String hash);
    Optional<ChavesApi.Resumo> resumo(UUID contaId);
}
