package br.com.credpay.transacoes.application;

import java.util.Optional;

import br.com.credpay.transacoes.domain.Pagamento;

/** Pagamentos pendentes funcionam como fila: cada um é reservado por uma única transação por vez. */
public interface FilaPagamentos {
    /** Reserva o pendente mais antigo até o fim da transação, pulando os já reservados por outra. */
    Optional<Pagamento> reservarProximoPendente();

    /** Grava a decisão; falha se o pagamento não estiver mais pendente. */
    void registrarDecisao(Pagamento decidido);
}
