package br.com.credpay.transacoes.infrastructure.expurgo;

import java.time.Clock;
import java.time.Duration;

import br.com.credpay.transacoes.application.AtividadeContas;
import br.com.credpay.transacoes.application.ExpurgoContasDemo;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.scheduling.annotation.EnableScheduling;
import org.springframework.scheduling.annotation.Scheduled;

/**
 * Expurgo das contas inativas da demonstração pública. Só existe quando o prazo de inatividade é configurado
 * (perfil public-platform); Compose e testes não apagam contas.
 */
@Configuration(proxyBeanMethods = false)
@EnableScheduling
@ConditionalOnProperty(prefix = "credpay.demo.expurgo", name = "inatividade")
class ExpurgoContasConfiguration {

    @Bean
    ExpurgoContasDemo expurgoContasDemo(AtividadeContas atividade, @Qualifier("clock") Clock relogio,
            @Value("${credpay.demo.expurgo.inatividade}") String inatividade,
            @Value("${credpay.demo.expurgo.lote:50}") int lote) {
        return new ExpurgoContasDemo(atividade, relogio, Duration.parse(inatividade), lote);
    }

    @Bean
    AgendaExpurgo agendaExpurgo(ExpurgoContasDemo expurgo) {
        return new AgendaExpurgo(expurgo);
    }

    static class AgendaExpurgo {

        private static final Logger LOG = LoggerFactory.getLogger(AgendaExpurgo.class);

        private final ExpurgoContasDemo expurgo;

        AgendaExpurgo(ExpurgoContasDemo expurgo) {
            this.expurgo = expurgo;
        }

        @Scheduled(initialDelayString = "${credpay.demo.expurgo.atraso-inicial:PT5M}",
                fixedDelayString = "${credpay.demo.expurgo.intervalo:PT1H}")
        void executar() {
            int removidas = expurgo.executar();
            if (removidas > 0) {
                LOG.info("Expurgo da demonstração removeu {} contas inativas", removidas);
            }
        }
    }
}
