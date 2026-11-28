package br.com.credpay.transacoes.api;

final class RequisicaoCobrancaInvalidaException extends RuntimeException {
    RequisicaoCobrancaInvalidaException() {
        super("Informe uma chave UUID e somente clienteId, descricao, valor, moeda e vencimento em JSON válido.");
    }
}
