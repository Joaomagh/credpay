package br.com.credpay.transacoes.application;

public final class CobrancaJaRecebidaException extends RuntimeException {
    public CobrancaJaRecebidaException() {
        super("Esta cobrança já foi recebida e não pode ser cancelada.");
    }
}
