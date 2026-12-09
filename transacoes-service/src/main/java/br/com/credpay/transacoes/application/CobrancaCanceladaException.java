package br.com.credpay.transacoes.application;

public final class CobrancaCanceladaException extends RuntimeException {
    public CobrancaCanceladaException() {
        super("Esta cobrança foi cancelada.");
    }
}
