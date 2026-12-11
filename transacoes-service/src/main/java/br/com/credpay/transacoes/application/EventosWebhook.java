package br.com.credpay.transacoes.application;

import br.com.credpay.transacoes.domain.Pagamento;

public interface EventosWebhook {
    /** Grava a entrega na mesma transação da decisão (outbox); só se a conta tiver webhook configurado. */
    void pagamentoDecidido(Pagamento decidido);

    /** Mesma outbox, evento pagamento.estornado, na transação do estorno. */
    void pagamentoEstornado(Pagamento estornado);
}
