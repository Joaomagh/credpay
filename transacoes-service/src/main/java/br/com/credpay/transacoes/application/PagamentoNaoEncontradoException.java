package br.com.credpay.transacoes.application;

/** Inexistente ou de outra conta: as duas situações têm a mesma resposta. */
public final class PagamentoNaoEncontradoException extends RuntimeException {
    public PagamentoNaoEncontradoException() { super("pagamento não encontrado"); }
}
