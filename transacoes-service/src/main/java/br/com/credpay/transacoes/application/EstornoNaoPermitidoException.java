package br.com.credpay.transacoes.application;

import br.com.credpay.transacoes.domain.SituacaoPagamento;

/** Estorno pedido para pagamento que não está aprovado (pendente ou recusado): 409. */
public class EstornoNaoPermitidoException extends RuntimeException {
    public EstornoNaoPermitidoException(SituacaoPagamento atual) {
        super("Só pagamento aprovado pode ser estornado; este está " + atual + ".");
    }
}
