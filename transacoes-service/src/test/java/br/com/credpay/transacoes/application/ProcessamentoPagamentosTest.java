package br.com.credpay.transacoes.application;

import static org.assertj.core.api.Assertions.assertThat;

import java.math.BigDecimal;
import java.time.Clock;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;

import br.com.credpay.transacoes.domain.ContaLedger;
import br.com.credpay.transacoes.domain.LancamentoLedger;
import br.com.credpay.transacoes.domain.Pagamento;
import br.com.credpay.transacoes.domain.PedidoPagamento;
import br.com.credpay.transacoes.domain.SituacaoPagamento;
import org.junit.jupiter.api.Test;

class ProcessamentoPagamentosTest {

    private static final Instant AGORA = Instant.parse("2026-12-11T14:00:00.123456Z");
    private final FilaEmMemoria fila = new FilaEmMemoria();
    private final LedgerEmMemoria ledger = new LedgerEmMemoria();
    private final List<Pagamento> avisados = new ArrayList<>();
    private final ProcessamentoPagamentos processamento =
            new ProcessamentoPagamentos(fila, ledger, new EventosWebhook() {
                @Override
                public void pagamentoDecidido(Pagamento decidido) { avisados.add(decidido); }

                @Override
                public void pagamentoEstornado(Pagamento estornado) { throw new UnsupportedOperationException(); }
            }, Clock.fixed(AGORA, ZoneOffset.UTC));

    @Test
    void aprovaOPendenteELancaPartidasDobradasUmaVez() {
        var pagamento = fila.adicionar(5000);

        assertThat(processamento.processarProximo()).isTrue();

        assertThat(fila.situacao(pagamento.id())).isEqualTo(SituacaoPagamento.APROVADO);
        assertThat(fila.decisoes.get(pagamento.id()).decididoEm()).isEqualTo(AGORA);
        assertThat(ledger.transacoes).containsExactly(new Lancada(pagamento.contaId(), pagamento.id(), List.of(
                LancamentoLedger.debito(ContaLedger.PAGADORES_EXTERNOS, new BigDecimal("50.00")),
                LancamentoLedger.credito(ContaLedger.LOJISTA_A_RECEBER, new BigDecimal("50.00"))), AGORA));
        assertThat(processamento.processarProximo()).isFalse();
        assertThat(ledger.transacoes).hasSize(1);
        assertThat(avisados).containsExactly(fila.decisoes.get(pagamento.id()));
    }

    @Test
    void recusaAcimaDoLimiteSemLancarNoLedger() {
        var pagamento = fila.adicionar(100_001);

        assertThat(processamento.processarProximo()).isTrue();

        assertThat(fila.situacao(pagamento.id())).isEqualTo(SituacaoPagamento.RECUSADO);
        assertThat(ledger.transacoes).isEmpty();
        assertThat(avisados).extracting(Pagamento::situacao).containsExactly(SituacaoPagamento.RECUSADO);
    }

    @Test
    void filaVaziaNaoFazNada() {
        assertThat(processamento.processarProximo()).isFalse();
        assertThat(ledger.transacoes).isEmpty();
    }

    private record Lancada(UUID contaId, UUID pagamentoId, List<LancamentoLedger> lancamentos, Instant instante) { }

    private static final class FilaEmMemoria implements FilaPagamentos {
        private final Map<UUID, Pagamento> pendentes = new LinkedHashMap<>();
        private final Map<UUID, Pagamento> decisoes = new LinkedHashMap<>();

        Pagamento adicionar(long centavos) {
            var pagamento = new Pagamento(UUID.randomUUID(), UUID.randomUUID(), new PedidoPagamento(centavos, null),
                    SituacaoPagamento.PENDENTE, AGORA.minusSeconds(5));
            pendentes.put(pagamento.id(), pagamento);
            return pagamento;
        }

        SituacaoPagamento situacao(UUID id) { return decisoes.get(id).situacao(); }

        @Override
        public Optional<Pagamento> reservarProximoPendente() {
            return pendentes.values().stream().findFirst();
        }

        @Override
        public void registrarDecisao(Pagamento decidido) {
            if (pendentes.remove(decidido.id()) == null) { throw new IllegalStateException("não pendente"); }
            decisoes.put(decidido.id(), decidido);
        }
    }

    private static final class LedgerEmMemoria implements LedgerRepository {
        private final List<Lancada> transacoes = new ArrayList<>();

        @Override
        public void lancarAprovacao(UUID contaId, UUID pagamentoId, List<LancamentoLedger> lancamentos, Instant instante) {
            transacoes.add(new Lancada(contaId, pagamentoId, lancamentos, instante));
        }

        @Override
        public void lancarEstorno(UUID contaId, UUID pagamentoId, List<LancamentoLedger> lancamentos, Instant instante) {
            throw new UnsupportedOperationException();
        }
    }
}
