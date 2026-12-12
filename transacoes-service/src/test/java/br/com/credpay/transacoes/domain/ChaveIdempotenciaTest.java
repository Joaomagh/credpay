package br.com.credpay.transacoes.domain;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.NullSource;
import org.junit.jupiter.params.provider.ValueSource;

class ChaveIdempotenciaTest {

    @ParameterizedTest
    @ValueSource(strings = {"pedido-1042", "55555555-5555-4555-8555-555555555555", "loja:pedido.7_a"})
    void aceitaIdentificadoresDeMaquinaComoOIdDoPedido(String valor) {
        assertThat(new ChaveIdempotencia(valor).valor()).isEqualTo(valor);
    }

    @ParameterizedTest
    @NullSource
    @ValueSource(strings = {"", " pedido", "pedido 1", "pedido\t1", "pedido/1"})
    void recusaChaveVaziaOuComCaracteresForaDoFormato(String valor) {
        assertThatThrownBy(() -> new ChaveIdempotencia(valor))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessage("Idempotency-Key deve ter de 1 a 100 caracteres entre letras, números, '.', '_', ':' e '-'");
    }

    @Test
    void chaveTemNoMaximoCemCaracteres() {
        assertThat(new ChaveIdempotencia("k".repeat(100)).valor()).hasSize(100);
        assertThatThrownBy(() -> new ChaveIdempotencia("k".repeat(101))).isInstanceOf(IllegalArgumentException.class);
    }
}
