package br.com.credpay.transacoes.infrastructure.webhook;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.time.ZoneId;
import java.time.ZoneOffset;
import java.util.UUID;

import br.com.credpay.transacoes.application.EntregaWebhookAgendada;
import br.com.credpay.transacoes.application.EntregasWebhook;
import org.junit.jupiter.api.Test;

class AgendaWebhooksTest {

    private final EntregasWebhook entregas = mock(EntregasWebhook.class);
    private final RelogioManual relogio = new RelogioManual();

    private EntregaWebhooksConfiguration.AgendaWebhooks agenda(int lote) {
        return new EntregaWebhooksConfiguration.AgendaWebhooks(entregas, relogio, lote);
    }

    @Test
    void naPartidaTentaEDepoisFicaQuietaSemPendentes() {
        when(entregas.entregarProxima()).thenReturn(false);
        when(entregas.existePendente()).thenReturn(false);
        var agenda = agenda(20);

        agenda.executarSeDevido();
        relogio.avancar(Duration.ofMinutes(5));
        agenda.executarSeDevido();

        verify(entregas, times(1)).entregarProxima();
    }

    @Test
    void avisoDeEntregaAgendadaAcorda() {
        when(entregas.entregarProxima()).thenReturn(false, true, false);
        when(entregas.existePendente()).thenReturn(false);
        var agenda = agenda(20);
        agenda.executarSeDevido();

        agenda.aoAgendar(new EntregaWebhookAgendada(UUID.randomUUID()));

        assertThat(agenda.executarSeDevido()).isEqualTo(1);
    }

    @Test
    void comPendenteParaDepoisVoltaAOlharEmTrintaSegundos() {
        when(entregas.entregarProxima()).thenReturn(true, false, true, false);
        when(entregas.existePendente()).thenReturn(true, false);
        var agenda = agenda(20);

        assertThat(agenda.executarSeDevido()).isEqualTo(1);
        relogio.avancar(Duration.ofSeconds(29));
        assertThat(agenda.executarSeDevido()).isZero();
        relogio.avancar(Duration.ofSeconds(1));
        assertThat(agenda.executarSeDevido()).isEqualTo(1);
        relogio.avancar(Duration.ofMinutes(5));
        assertThat(agenda.executarSeDevido()).isZero();
        verify(entregas, times(4)).entregarProxima();
    }

    @Test
    void loteCheioContinuaNaProximaRodada() {
        when(entregas.entregarProxima()).thenReturn(true, true, false);
        when(entregas.existePendente()).thenReturn(false);
        var agenda = agenda(2);

        assertThat(agenda.executarSeDevido()).isEqualTo(2);
        verify(entregas, never()).existePendente();
        assertThat(agenda.executarSeDevido()).isZero();
    }

    private static final class RelogioManual extends Clock {
        private Instant agora = Instant.parse("2026-12-11T17:00:00Z");

        void avancar(Duration tempo) { agora = agora.plus(tempo); }

        @Override
        public ZoneId getZone() { return ZoneOffset.UTC; }

        @Override
        public Clock withZone(ZoneId zona) { return this; }

        @Override
        public Instant instant() { return agora; }
    }
}
