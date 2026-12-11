package br.com.credpay.transacoes.application;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.time.Clock;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.HashMap;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;

import org.junit.jupiter.api.Test;

class WebhooksContaServiceTest {

    private static final UUID CONTA = UUID.fromString("0774a5ae-25d6-4b23-9980-70bdd6b44ab0");
    private static final Instant AGORA = Instant.parse("2026-12-11T16:00:00.123456789Z");
    private final Map<UUID, String[]> gravados = new HashMap<>();
    private final WebhookContaRepository repository = new WebhookContaRepository() {
        @Override
        public void salvar(UUID contaId, String url, String segredo, Instant atualizadoEm) {
            gravados.put(contaId, new String[] {url, segredo, atualizadoEm.toString()});
        }

        @Override
        public Optional<WebhooksConta.Resumo> buscar(UUID contaId) {
            return Optional.ofNullable(gravados.get(contaId))
                    .map(g -> new WebhooksConta.Resumo(g[0], Instant.parse(g[2])));
        }
    };
    private final Clock relogio = Clock.fixed(AGORA, ZoneOffset.UTC);

    @Test
    void configurarGravaUrlESegredoNovoMostradoUmaVez() {
        var service = new WebhooksContaService(repository, relogio, false);

        var primeiro = service.configurar(CONTA, "https://pedidos.exemplo.com/webhooks");
        var segundo = service.configurar(CONTA, "https://pedidos.exemplo.com/webhooks");

        assertThat(primeiro.segredo()).matches("whsec_[A-Za-z0-9_-]{43}");
        assertThat(segundo.segredo()).isNotEqualTo(primeiro.segredo());
        assertThat(gravados.get(CONTA)[1]).isEqualTo(segundo.segredo());
        assertThat(primeiro.atualizadoEm()).isEqualTo(Instant.parse("2026-12-11T16:00:00.123456Z"));
        assertThat(service.consultar(CONTA)).contains(
                new WebhooksConta.Resumo("https://pedidos.exemplo.com/webhooks", primeiro.atualizadoEm()));
    }

    @Test
    void urlInternaERecusadaSemGravar() {
        var service = new WebhooksContaService(repository, relogio, false);

        assertThatThrownBy(() -> service.configurar(CONTA, "https://169.254.169.254/latest/meta-data"))
                .isInstanceOf(IllegalArgumentException.class);
        assertThat(gravados).isEmpty();
    }

    @Test
    void redeLocalSoQuandoConfigurada() {
        assertThat(new WebhooksContaService(repository, relogio, true).configurar(CONTA, "http://pedidos:8081/w").url())
                .isEqualTo("http://pedidos:8081/w");
    }

    @Test
    void contaSemConfiguracaoNaoTemResumo() {
        assertThat(new WebhooksContaService(repository, relogio, false).consultar(CONTA)).isEmpty();
    }
}
