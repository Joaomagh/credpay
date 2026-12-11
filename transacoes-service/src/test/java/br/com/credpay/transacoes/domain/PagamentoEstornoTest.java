package br.com.credpay.transacoes.domain;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.UUID;

import org.junit.jupiter.api.Test;

class PagamentoEstornoTest {
    private static final Instant CRIADO = Instant.parse("2026-12-11T13:00:00Z");
    private static final Instant DECIDIDO = CRIADO.plusSeconds(2);
    private static final Instant ESTORNO = CRIADO.plusSeconds(60);

    private static Pagamento pendente(long centavos) {
        return new Pagamento(UUID.randomUUID(), UUID.randomUUID(), new PedidoPagamento(centavos, "pedido-7"),
                SituacaoPagamento.PENDENTE, CRIADO);
    }

    @Test
    void aprovadoViraEstornadoGuardandoDecisaoEInstante() {
        var aprovado = pendente(5000).decidir(DECIDIDO);

        var estornado = aprovado.estornar(ESTORNO);

        assertThat(estornado.situacao()).isEqualTo(SituacaoPagamento.ESTORNADO);
        assertThat(estornado.decididoEm()).isEqualTo(DECIDIDO);
        assertThat(estornado.estornadoEm()).isEqualTo(ESTORNO);
        assertThat(estornado.id()).isEqualTo(aprovado.id());
        assertThat(aprovado.estornadoEm()).isNull();
    }

    @Test
    void estornoDevolveOValorInvertendoAsPartidasDaAprovacao() {
        var estornado = pendente(12345).decidir(DECIDIDO).estornar(ESTORNO);

        assertThat(estornado.lancamentosDoEstorno()).containsExactly(
                LancamentoLedger.debito(ContaLedger.LOJISTA_A_RECEBER, new BigDecimal("123.45")),
                LancamentoLedger.credito(ContaLedger.PAGADORES_EXTERNOS, new BigDecimal("123.45")));
    }

    @Test
    void soAprovadoPodeSerEstornado() {
        var recusado = pendente(Pagamento.LIMITE_APROVACAO_CENTAVOS + 1).decidir(DECIDIDO);
        var estornado = pendente(5000).decidir(DECIDIDO).estornar(ESTORNO);

        assertThatThrownBy(() -> pendente(5000).estornar(ESTORNO)).isInstanceOf(IllegalStateException.class);
        assertThatThrownBy(() -> recusado.estornar(ESTORNO)).isInstanceOf(IllegalStateException.class);
        assertThatThrownBy(() -> estornado.estornar(ESTORNO)).isInstanceOf(IllegalStateException.class);
        assertThatThrownBy(() -> pendente(5000).decidir(DECIDIDO).lancamentosDoEstorno())
                .isInstanceOf(IllegalStateException.class);
    }

    @Test
    void estornoNaoPodeVirAntesDaDecisao() {
        var aprovado = pendente(5000).decidir(DECIDIDO);

        assertThatThrownBy(() -> aprovado.estornar(DECIDIDO.minusNanos(1000))).isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> aprovado.estornar(null)).isInstanceOf(IllegalArgumentException.class);
    }
}
