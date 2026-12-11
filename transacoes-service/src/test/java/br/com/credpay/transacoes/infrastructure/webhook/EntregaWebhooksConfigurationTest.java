package br.com.credpay.transacoes.infrastructure.webhook;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.mock;

import java.time.Clock;

import br.com.credpay.transacoes.application.ClienteWebhook;
import br.com.credpay.transacoes.application.EntregasWebhook;
import br.com.credpay.transacoes.application.FilaEntregasWebhook;
import org.junit.jupiter.api.Test;
import org.springframework.boot.test.context.runner.ApplicationContextRunner;

class EntregaWebhooksConfigurationTest {

    private final ApplicationContextRunner contexto = new ApplicationContextRunner()
            .withBean("clock", Clock.class, Clock::systemUTC)
            .withBean(FilaEntregasWebhook.class, () -> mock(FilaEntregasWebhook.class))
            .withBean(EntregasWebhook.class)
            .withUserConfiguration(EntregaWebhooksConfiguration.class);

    @Test
    void foraDaDemonstracaoOServicoDeEntregasSobeSemAgendador() {
        contexto.run(app -> {
            assertThat(app).hasNotFailed();
            assertThat(app).hasSingleBean(ClienteWebhook.class);
            assertThat(app).doesNotHaveBean(EntregaWebhooksConfiguration.AgendaWebhooks.class);
        });
    }

    @Test
    void naDemonstracaoOAgendadorSobe() {
        contexto.withPropertyValues("spring.profiles.active=sessao-demo").run(app -> {
            assertThat(app).hasNotFailed();
            assertThat(app).hasSingleBean(EntregaWebhooksConfiguration.AgendaWebhooks.class);
        });
    }

    @Test
    void agendadorPodeSerDesligado() {
        contexto.withPropertyValues("spring.profiles.active=sessao-demo", "credpay.webhooks.envio.habilitado=false")
                .run(app -> assertThat(app).doesNotHaveBean(EntregaWebhooksConfiguration.AgendaWebhooks.class));
    }
}
