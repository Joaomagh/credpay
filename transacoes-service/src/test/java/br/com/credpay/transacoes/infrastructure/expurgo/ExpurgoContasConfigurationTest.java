package br.com.credpay.transacoes.infrastructure.expurgo;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.mock;

import java.time.Clock;
import java.time.Instant;
import java.time.ZoneOffset;

import br.com.credpay.transacoes.application.AtividadeContas;
import br.com.credpay.transacoes.application.ExpurgoContasDemo;
import org.junit.jupiter.api.Test;
import org.springframework.boot.test.context.runner.ApplicationContextRunner;
import org.springframework.scheduling.config.ScheduledTaskHolder;

class ExpurgoContasConfigurationTest {

    private final ApplicationContextRunner contexto = new ApplicationContextRunner()
            .withUserConfiguration(ExpurgoContasConfiguration.class)
            .withBean("clock", Clock.class, () -> Clock.fixed(Instant.parse("2026-12-04T12:00:00Z"), ZoneOffset.UTC))
            .withBean(AtividadeContas.class, () -> mock(AtividadeContas.class));

    @Test
    void semPrazoDeInatividade_naoDeveAgendarExpurgo() {
        contexto.run(app -> {
            assertThat(app).hasNotFailed();
            assertThat(app).doesNotHaveBean(ExpurgoContasDemo.class);
        });
    }

    @Test
    void comPrazoDeInatividade_deveAgendarExpurgoPeriodico() {
        contexto.withPropertyValues("credpay.demo.expurgo.inatividade=P7D").run(app -> {
            assertThat(app).hasNotFailed();
            assertThat(app).hasSingleBean(ExpurgoContasDemo.class);
            assertThat(app.getBeansOfType(ScheduledTaskHolder.class).values())
                    .flatExtracting(ScheduledTaskHolder::getScheduledTasks).hasSize(1);
        });
    }

    @Test
    void prazoMenorQueUmDia_deveImpedirInicializacao() {
        contexto.withPropertyValues("credpay.demo.expurgo.inatividade=PT1H").run(app -> assertThat(app).hasFailed());
    }
}
