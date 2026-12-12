package br.com.credpay.transacoes.domain;

import java.math.BigDecimal;
import java.util.regex.Pattern;

/**
 * Pedido de pagamento fictício recebido pela API. O contrato usa centavos inteiros, como gateways reais;
 * dentro do domínio o valor vira {@link BigDecimal} em reais.
 */
public record PedidoPagamento(long valorCentavos, String referenciaExterna) {

    static final long MAXIMO_CENTAVOS = 100_000_000L;
    static final Pattern IDENTIFICADOR = Pattern.compile("[A-Za-z0-9._:-]{1,100}");

    public PedidoPagamento {
        if (valorCentavos < 1 || valorCentavos > MAXIMO_CENTAVOS) {
            throw new IllegalArgumentException("valor deve ser de 1 a " + MAXIMO_CENTAVOS + " centavos");
        }
        if (referenciaExterna != null && !IDENTIFICADOR.matcher(referenciaExterna).matches()) {
            throw new IllegalArgumentException(
                    "referenciaExterna deve ter de 1 a 100 caracteres entre letras, números, '.', '_', ':' e '-'");
        }
    }

    public BigDecimal valor() { return BigDecimal.valueOf(valorCentavos, 2); }
}
