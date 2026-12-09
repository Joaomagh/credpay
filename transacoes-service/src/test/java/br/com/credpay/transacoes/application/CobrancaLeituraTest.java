package br.com.credpay.transacoes.application;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.math.BigDecimal;
import java.time.Instant;
import java.time.LocalDate;
import java.util.UUID;

import org.junit.jupiter.api.Test;

import br.com.credpay.transacoes.domain.Cancelamento;
import br.com.credpay.transacoes.domain.Cobranca;
import br.com.credpay.transacoes.domain.PedidoCobranca;
import br.com.credpay.transacoes.domain.Recebimento;

class CobrancaLeituraTest {
    private static final UUID CONTA = UUID.fromString("00000000-0000-0000-0000-000000000001");
    private static final Instant AGORA = Instant.parse("2026-11-28T12:00:00Z");
    private static final Cobranca COBRANCA = new Cobranca(UUID.fromString("00000000-0000-0000-0000-000000000002"), CONTA,
            new PedidoCobranca(UUID.fromString("00000000-0000-0000-0000-000000000003"), "Mensalidade",
                    new BigDecimal("10.00"), "BRL", LocalDate.of(2026, 11, 28)), AGORA);
    private static final Recebimento RECEBIMENTO = new Recebimento(CONTA, LocalDate.of(2026, 11, 28), AGORA);
    private static final Cancelamento CANCELAMENTO = new Cancelamento(CONTA, AGORA);

    @Test
    void cobrancaRecebidaECanceladaAoMesmoTempoEhLeituraInconsistente() {
        assertThatThrownBy(() -> new CobrancaLeitura(COBRANCA, "Ana", RECEBIMENTO, CANCELAMENTO, null))
                .isInstanceOf(IllegalStateException.class)
                .hasMessageContaining("recebida e cancelada");
    }

    @Test
    void aceitaCobrancaSomenteRecebidaOuSomenteCancelada() {
        assertThat(new CobrancaLeitura(COBRANCA, "Ana", RECEBIMENTO, null, null).recebimento()).isEqualTo(RECEBIMENTO);
        assertThat(new CobrancaLeitura(COBRANCA, "Ana", null, CANCELAMENTO, null).cancelamento()).isEqualTo(CANCELAMENTO);
    }
}
