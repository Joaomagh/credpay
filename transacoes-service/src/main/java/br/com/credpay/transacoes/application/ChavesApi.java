package br.com.credpay.transacoes.application;

import java.util.Optional;
import java.util.UUID;

import br.com.credpay.transacoes.domain.ChaveApi;

public interface ChavesApi {
    ChaveApi gerar(UUID contaId);
    Optional<UUID> autenticar(String textoChave);
}
