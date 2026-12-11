package br.com.credpay.transacoes.application;

import java.util.UUID;

import br.com.credpay.transacoes.domain.ChaveIdempotencia;
import br.com.credpay.transacoes.domain.Pagamento;
import br.com.credpay.transacoes.domain.PedidoPagamento;

public interface Pagamentos {
    Pagamento criar(UUID contaId, ChaveIdempotencia chave, PedidoPagamento pedido);
    Pagamento buscar(UUID contaId, UUID pagamentoId);

    /** Estorno total; repetir devolve o mesmo resultado. */
    Pagamento estornar(UUID contaId, UUID pagamentoId);
}
