package br.com.credpay.transacoes.application;

import java.util.UUID;

/**
 * Cotas por conta da demonstração pública. Chamado dentro da transação de escrita, antes de inserir;
 * a implementação deve serializar escritas concorrentes da mesma conta.
 */
@FunctionalInterface
public interface LimitesConta {

    enum Recurso { CLIENTES, COBRANCAS, PAGAMENTOS }

    /** Lança {@link CotaContaExcedidaException} se a conta já atingiu o limite do recurso. */
    void exigirVaga(UUID contaId, Recurso recurso);
}
