package br.com.credpay.transacoes.application;

public final class CobrancaNaoEncontradaException extends RuntimeException {
    public CobrancaNaoEncontradaException() { super("cobrança não encontrada"); }
}
