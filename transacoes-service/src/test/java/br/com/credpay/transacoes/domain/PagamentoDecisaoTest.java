package br.com.credpay.transacoes.domain;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.UUID;

import org.junit.jupiter.api.Test;

class PagamentoDecisaoTest {

    private static final Instant CRIADO = Instant.parse("2026-12-11T12:00:00Z");
    private static final Instant DECIDIDO = Instant.parse("2026-12-11T12:00:05Z");

    private static Pagamento pendente(long centavos) {
        return new Pagamento(UUID.randomUUID(), UUID.randomUUID(), new PedidoPagamento(centavos, null),
                SituacaoPagamento.PENDENTE, CRIADO);
    }

    @Test
    void ateMilReaisEAprovadoComInstanteDaDecisao() {
        var pagamento = pendente(100_000);

        var decidido = pagamento.decidir(DECIDIDO);

        assertThat(decidido.situacao()).isEqualTo(SituacaoPagamento.APROVADO);
        assertThat(decidido.decididoEm()).isEqualTo(DECIDIDO);
        assertThat(decidido.id()).isEqualTo(pagamento.id());
        assertThat(decidido.pedido()).isEqualTo(pagamento.pedido());
        assertThat(pagamento.decididoEm()).isNull();
    }

    @Test
    void acimaDeMilReaisERecusado() {
        assertThat(pendente(100_001).decidir(DECIDIDO).situacao()).isEqualTo(SituacaoPagamento.RECUSADO);
    }

    @Test
    void decisaoNaoVoltaAtrasNemSeRepete() {
        var aprovado = pendente(5000).decidir(DECIDIDO);

        assertThatThrownBy(() -> aprovado.decidir(DECIDIDO.plusSeconds(1)))
                .isInstanceOf(IllegalStateException.class).hasMessage("pagamento já decidido");
    }

    @Test
    void aprovacaoGeraLancamentosQueSomamZero() {
        var aprovado = pendente(5000).decidir(DECIDIDO);

        var lancamentos = aprovado.lancamentosDaAprovacao();

        assertThat(lancamentos).containsExactly(
                LancamentoLedger.debito(ContaLedger.PAGADORES_EXTERNOS, new BigDecimal("50.00")),
                LancamentoLedger.credito(ContaLedger.LOJISTA_A_RECEBER, new BigDecimal("50.00")));
        assertThat(lancamentos.stream().map(LancamentoLedger::debito).reduce(BigDecimal.ZERO, BigDecimal::add))
                .isEqualByComparingTo(lancamentos.stream().map(LancamentoLedger::credito)
                        .reduce(BigDecimal.ZERO, BigDecimal::add));
    }

    @Test
    void soPagamentoAprovadoTemLancamentos() {
        assertThatThrownBy(() -> pendente(5000).lancamentosDaAprovacao()).isInstanceOf(IllegalStateException.class);
        assertThatThrownBy(() -> pendente(200_000).decidir(DECIDIDO).lancamentosDaAprovacao())
                .isInstanceOf(IllegalStateException.class);
    }

    @Test
    void lancamentoTemExatamenteUmLadoPositivo() {
        assertThatThrownBy(() -> LancamentoLedger.debito(ContaLedger.PAGADORES_EXTERNOS, BigDecimal.ZERO))
                .isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> new LancamentoLedger(ContaLedger.PAGADORES_EXTERNOS, BigDecimal.ONE, BigDecimal.ONE))
                .isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> LancamentoLedger.credito(ContaLedger.LOJISTA_A_RECEBER, new BigDecimal("-1.00")))
                .isInstanceOf(IllegalArgumentException.class);
    }
}
