package br.com.credpay.transacoes.application;

public final class CobrancaJaRecebidaException extends RuntimeException {
    public CobrancaJaRecebidaException() {
        this("cancelada");
    }

    /** @param acao particípio da ação recusada, por exemplo "cancelada" ou "alterada" */
    public CobrancaJaRecebidaException(String acao) {
        super("Esta cobrança já foi recebida e não pode ser " + acao + ".");
    }
}
