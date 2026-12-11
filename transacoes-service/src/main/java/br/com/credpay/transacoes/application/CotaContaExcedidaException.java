package br.com.credpay.transacoes.application;

public class CotaContaExcedidaException extends RuntimeException {

    private final LimitesConta.Recurso recurso;
    private final int limite;

    public CotaContaExcedidaException(LimitesConta.Recurso recurso, int limite) {
        super(switch (recurso) {
            case CLIENTES -> "Limite da demonstração: até " + limite + " clientes por conta.";
            case COBRANCAS -> "Limite da demonstração: até " + limite + " cobranças por conta.";
            case PAGAMENTOS -> "Limite da demonstração: até " + limite + " pagamentos por conta.";
        });
        this.recurso = recurso;
        this.limite = limite;
    }

    public LimitesConta.Recurso recurso() { return recurso; }

    public int limite() { return limite; }
}
