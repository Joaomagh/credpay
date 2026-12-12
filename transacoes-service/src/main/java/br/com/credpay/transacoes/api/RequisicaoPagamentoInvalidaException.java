package br.com.credpay.transacoes.api;

/** Corpo ou cabeçalho fora do contrato da API /v1: responde 400 sem chegar ao serviço. */
final class RequisicaoPagamentoInvalidaException extends RuntimeException {
    RequisicaoPagamentoInvalidaException(String mensagem) { super(mensagem); }
}
