package br.com.credpay.transacoes.application;

public final class ConflitoRecebimentoException extends RuntimeException {
    public ConflitoRecebimentoException() {
        super("Esta cobrança já tem um recebimento registrado com outra data.");
    }
}
