package br.com.credpay.transacoes.infrastructure.pagamentos;

import java.util.concurrent.atomic.AtomicBoolean;

import br.com.credpay.transacoes.application.PagamentoCriado;
import br.com.credpay.transacoes.application.ProcessamentoPagamentos;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.context.annotation.Profile;
import org.springframework.scheduling.annotation.EnableScheduling;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.transaction.event.TransactionalEventListener;

/**
 * Decide os pagamentos pendentes da API /v1 dentro do próprio serviço (fila no PostgreSQL), o que cabe no deploy
 * gratuito. Várias instâncias podem rodar juntas porque cada pendente é reservado com SKIP LOCKED.
 *
 * <p>Ocioso, o agendador não consulta o banco: assim o Neon gratuito pode suspender. Ele acorda com o aviso de
 * pagamento criado, na partida e numa varredura de segurança espaçada.
 */
@Configuration(proxyBeanMethods = false)
@Profile("sessao-demo")
@EnableScheduling
@ConditionalOnProperty(prefix = "credpay.pagamentos.processamento", name = "habilitado", havingValue = "true",
        matchIfMissing = true)
class ProcessamentoPagamentosConfiguration {

    @Bean
    AgendaPagamentos agendaPagamentos(ProcessamentoPagamentos processamento,
            @Value("${credpay.pagamentos.processamento.lote:20}") int lote) {
        return new AgendaPagamentos(processamento, lote);
    }

    static class AgendaPagamentos {
        private static final Logger LOG = LoggerFactory.getLogger(AgendaPagamentos.class);

        private final ProcessamentoPagamentos processamento;
        private final int lote;
        /** Começa ligado: o que ficou pendente antes de um reinício é decidido na partida. */
        private final AtomicBoolean avisado = new AtomicBoolean(true);

        AgendaPagamentos(ProcessamentoPagamentos processamento, int lote) {
            if (lote < 1) { throw new IllegalArgumentException("lote deve ser positivo"); }
            this.processamento = processamento;
            this.lote = lote;
        }

        /** Só depois do commit: antes disso o pendente ainda não é visível para a transação do processamento. */
        @TransactionalEventListener
        void aoCriar(PagamentoCriado evento) {
            avisado.set(true);
        }

        @Scheduled(initialDelayString = "${credpay.pagamentos.processamento.atraso-inicial:PT10S}",
                fixedDelayString = "${credpay.pagamentos.processamento.intervalo:PT2S}")
        int executarSeAvisado() {
            return avisado.getAndSet(false) ? executar() : 0;
        }

        @Scheduled(initialDelayString = "${credpay.pagamentos.processamento.varredura:PT1H}",
                fixedDelayString = "${credpay.pagamentos.processamento.varredura:PT1H}")
        int varrer() {
            return executar();
        }

        /**
         * Cada pagamento é decidido na própria transação. Lote cheio religa o aviso para continuar na próxima
         * rodada; uma falha sobe para o log do agendador e espera novo aviso ou a varredura, sem repetir em laço.
         */
        private int executar() {
            int decididos = 0;
            while (decididos < lote && processamento.processarProximo()) {
                decididos++;
            }
            if (decididos == lote) {
                avisado.set(true);
            }
            if (decididos > 0) {
                LOG.info("Processamento de pagamentos decidiu {} pendentes", decididos);
            }
            return decididos;
        }
    }
}
