package br.com.credpay.transacoes.domain;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.math.BigDecimal;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

class PedidoPagamentoTest {

    @Test
    void contratoEmCentavosViraValorDecimalEmReais() {
        var pedido = new PedidoPagamento(5000, "pedido-1042");

        assertThat(pedido.valorCentavos()).isEqualTo(5000);
        assertThat(pedido.valor()).isEqualTo(new BigDecimal("50.00"));
        assertThat(new PedidoPagamento(1, null).valor()).isEqualTo(new BigDecimal("0.01"));
    }

    @Test
    void referenciaExternaEOpcional() {
        assertThat(new PedidoPagamento(100, null).referenciaExterna()).isNull();
    }

    @ParameterizedTest
    @ValueSource(longs = {0, -1, 100_000_001, Long.MAX_VALUE})
    void recusaValorForaDeUmCentavoAUmMilhaoDeReais(long centavos) {
        assertThatThrownBy(() -> new PedidoPagamento(centavos, null))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessage("valor deve ser de 1 a 100000000 centavos");
    }

    @Test
    void aceitaOLimiteDeUmMilhaoDeReais() {
        assertThat(new PedidoPagamento(100_000_000, null).valor()).isEqualTo(new BigDecimal("1000000.00"));
    }

    @ParameterizedTest
    @ValueSource(strings = {"", " pedido", "pedido 1", "pedido\n1", "pedido/1", "pedidó"})
    void recusaReferenciaForaDoFormatoDeMaquina(String referencia) {
        assertThatThrownBy(() -> new PedidoPagamento(100, referencia))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessage("referenciaExterna deve ter de 1 a 100 caracteres entre letras, números, '.', '_', ':' e '-'");
    }

    @Test
    void referenciaTemNoMaximoCemCaracteres() {
        assertThat(new PedidoPagamento(100, "a".repeat(100)).referenciaExterna()).hasSize(100);
        assertThatThrownBy(() -> new PedidoPagamento(100, "a".repeat(101)))
                .isInstanceOf(IllegalArgumentException.class);
    }
}
