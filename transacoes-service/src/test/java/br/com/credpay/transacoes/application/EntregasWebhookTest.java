package br.com.credpay.transacoes.application;

import static org.assertj.core.api.Assertions.assertThat;

import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.ArrayList;
import java.util.ArrayDeque;
import java.util.Deque;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

import br.com.credpay.transacoes.domain.SegredoWebhook;
import br.com.credpay.transacoes.domain.SituacaoEntrega;
import org.junit.jupiter.api.Test;

class EntregasWebhookTest {

    private static final Instant AGORA = Instant.parse("2026-12-11T15:00:00Z");
    private static final String SEGREDO = "whsec_" + "s".repeat(43);
    private static final String CORPO = "{\"evento\":\"pagamento.aprovado\"}";

    private final FilaFalsa fila = new FilaFalsa();
    private final List<EnvioWebhook> enviados = new ArrayList<>();
    private int status = 204;
    private final EntregasWebhook entregas = new EntregasWebhook(fila, envio -> {
        enviados.add(envio);
        return status;
    }, Clock.fixed(AGORA, ZoneOffset.UTC));

    private EntregaReservada reservada(int tentativa, String url) {
        return new EntregaReservada(UUID.randomUUID(), url, url == null ? null : SEGREDO, "pagamento.aprovado", CORPO,
                tentativa);
    }

    @Test
    void respostaDoisXxMarcaEntregueComAssinaturaDoInstanteAtual() {
        var entrega = reservada(1, "https://pedidos.exemplo.com/webhooks");
        fila.vencidas.add(entrega);

        assertThat(entregas.entregarProxima()).isTrue();

        assertThat(enviados).containsExactly(new EnvioWebhook("https://pedidos.exemplo.com/webhooks",
                "pagamento.aprovado", entrega.id(),
                new SegredoWebhook(SEGREDO).cabecalhoAssinatura(AGORA.getEpochSecond(), CORPO), CORPO));
        assertThat(fila.registros).containsExactly(new Registro(entrega.id(), 204, SituacaoEntrega.ENTREGUE, null));
    }

    @Test
    void falhaAntesDaTerceiraTentativaReagendaEmUmMinuto() {
        status = 500;
        var entrega = reservada(2, "https://pedidos.exemplo.com/webhooks");
        fila.vencidas.add(entrega);

        entregas.entregarProxima();

        assertThat(fila.registros).containsExactly(
                new Registro(entrega.id(), 500, SituacaoEntrega.PENDENTE, AGORA.plus(Duration.ofMinutes(1))));
    }

    @Test
    void terceiraFalhaMarcaFalhou() {
        status = 0;
        var entrega = reservada(3, "https://pedidos.exemplo.com/webhooks");
        fila.vencidas.add(entrega);

        entregas.entregarProxima();

        assertThat(fila.registros).containsExactly(new Registro(entrega.id(), 0, SituacaoEntrega.FALHOU, null));
    }

    @Test
    void redirecionamentoNaoContaComoEntregue() {
        status = 302;
        var entrega = reservada(3, "https://pedidos.exemplo.com/webhooks");
        fila.vencidas.add(entrega);

        entregas.entregarProxima();

        assertThat(fila.registros.getFirst().situacao()).isEqualTo(SituacaoEntrega.FALHOU);
    }

    @Test
    void contaSemConfiguracaoFalhaSemEnviar() {
        var entrega = reservada(1, null);
        fila.vencidas.add(entrega);

        assertThat(entregas.entregarProxima()).isTrue();

        assertThat(enviados).isEmpty();
        assertThat(fila.registros).containsExactly(new Registro(entrega.id(), 0, SituacaoEntrega.FALHOU, null));
    }

    @Test
    void filaVaziaNaoEnvia() {
        assertThat(entregas.entregarProxima()).isFalse();
        assertThat(enviados).isEmpty();
    }

    private record Registro(UUID id, int status, SituacaoEntrega situacao, Instant proxima) { }

    private static final class FilaFalsa implements FilaEntregasWebhook {
        private final Deque<EntregaReservada> vencidas = new ArrayDeque<>();
        private final List<Registro> registros = new ArrayList<>();

        @Override
        public Optional<EntregaReservada> reservarProxima(Instant agora) { return Optional.ofNullable(vencidas.poll()); }

        @Override
        public void registrar(UUID entregaId, int status, SituacaoEntrega situacao, Instant proxima, Instant agora) {
            registros.add(new Registro(entregaId, status, situacao, proxima));
        }

        @Override
        public boolean existePendente() { return !vencidas.isEmpty(); }
    }
}
