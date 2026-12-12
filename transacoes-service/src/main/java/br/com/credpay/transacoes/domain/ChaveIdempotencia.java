package br.com.credpay.transacoes.domain;

/** Valor do cabeçalho Idempotency-Key enviado pelo integrador, normalmente o id do pedido dele. */
public record ChaveIdempotencia(String valor) {
    public ChaveIdempotencia {
        if (valor == null || !PedidoPagamento.IDENTIFICADOR.matcher(valor).matches()) {
            throw new IllegalArgumentException(
                    "Idempotency-Key deve ter de 1 a 100 caracteres entre letras, números, '.', '_', ':' e '-'");
        }
    }
}
