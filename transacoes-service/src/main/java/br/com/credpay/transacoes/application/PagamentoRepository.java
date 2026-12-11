package br.com.credpay.transacoes.application;

import java.util.Optional;
import java.util.UUID;

import br.com.credpay.transacoes.domain.ChaveIdempotencia;
import br.com.credpay.transacoes.domain.Pagamento;

public interface PagamentoRepository {
    /** Serializa criações com a mesma chave na conta até o fim da transação. */
    void bloquearChave(UUID contaId, ChaveIdempotencia chave);
    Optional<Pagamento> buscarPorChave(UUID contaId, ChaveIdempotencia chave);
    void inserir(ChaveIdempotencia chave, Pagamento pagamento);
    Optional<Pagamento> buscarPorId(UUID contaId, UUID pagamentoId);
}
