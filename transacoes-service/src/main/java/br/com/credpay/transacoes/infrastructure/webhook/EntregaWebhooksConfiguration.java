package br.com.credpay.transacoes.infrastructure.webhook;

import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.util.concurrent.atomic.AtomicBoolean;

import br.com.credpay.transacoes.application.EntregaWebhookAgendada;
import br.com.credpay.transacoes.application.EntregasWebhook;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.context.annotation.Profile;
import org.springframework.scheduling.annotation.EnableScheduling;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.transaction.event.TransactionalEventListener;

/**
 * Envio dos webhooks. Como o processamento de pagamentos, não consulta o banco ocioso (o Neon gratuito pode
 * suspender): acorda com o aviso de entrega agendada, na partida e na varredura; com pendentes para depois
 * (reenvio ou reserva vencida), volta a olhar a cada 30 segundos até a fila zerar.
 */
@Configuration(proxyBeanMethods = false)
@Profile("sessao-demo")
@EnableScheduling
class EntregaWebhooksConfiguration {

    @Bean(destroyMethod = "close")
    ClienteWebhookHttp clienteWebhook(@Value("${credpay.webhooks.permitir-rede-local:false}") boolean permitirRedeLocal,
            @Value("${credpay.webhooks.tempo-limite:PT5S}") Duration tempoLimite) {
        return new ClienteWebhookHttp(permitirRedeLocal, tempoLimite);
    }

    @Bean
    @ConditionalOnProperty(prefix = "credpay.webhooks.envio", name = "habilitado", havingValue = "true",
            matchIfMissing = true)
    AgendaWebhooks agendaWebhooks(EntregasWebhook entregas, @Qualifier("clock") Clock relogio,
            @Value("${credpay.webhooks.envio.lote:20}") int lote) {
        return new AgendaWebhooks(entregas, relogio, lote);
    }

    static class AgendaWebhooks {
        private static final Logger LOG = LoggerFactory.getLogger(AgendaWebhooks.class);
        private static final Duration REVISAO = Duration.ofSeconds(30);

        private final EntregasWebhook entregas;
        private final Clock relogio;
        private final int lote;
        private final AtomicBoolean avisado = new AtomicBoolean(true);
        private volatile Instant revisarEm;

        AgendaWebhooks(EntregasWebhook entregas, Clock relogio, int lote) {
            if (lote < 1) { throw new IllegalArgumentException("lote deve ser positivo"); }
            this.entregas = entregas;
            this.relogio = relogio;
            this.lote = lote;
        }

        @TransactionalEventListener
        void aoAgendar(EntregaWebhookAgendada evento) {
            avisado.set(true);
        }

        @Scheduled(initialDelayString = "${credpay.webhooks.envio.atraso-inicial:PT15S}",
                fixedDelayString = "${credpay.webhooks.envio.intervalo:PT2S}")
        int executarSeDevido() {
            var revisao = revisarEm;
            var devido = revisao != null && !relogio.instant().isBefore(revisao);
            return avisado.getAndSet(false) || devido ? executar() : 0;
        }

        @Scheduled(initialDelayString = "${credpay.webhooks.envio.varredura:PT1H}",
                fixedDelayString = "${credpay.webhooks.envio.varredura:PT1H}")
        int varrer() {
            return executar();
        }

        private int executar() {
            int tentadas = 0;
            try {
                while (tentadas < lote && entregas.entregarProxima()) {
                    tentadas++;
                }
            } catch (RuntimeException falha) {
                // Banco ou envio indisponível: tenta de novo em 30 s, sem laço apertado; o agendador registra o erro.
                revisarEm = relogio.instant().plus(REVISAO);
                throw falha;
            }
            if (tentadas == lote) {
                avisado.set(true);
            } else {
                revisarEm = entregas.existePendente() ? relogio.instant().plus(REVISAO) : null;
            }
            if (tentadas > 0) {
                LOG.info("Envio de webhooks tentou {} entregas", tentadas);
            }
            return tentadas;
        }
    }
}
