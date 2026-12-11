package br.com.credpay.transacoes.application;

import java.time.Clock;
import java.time.Duration;

import br.com.credpay.transacoes.domain.SegredoWebhook;
import br.com.credpay.transacoes.domain.SituacaoEntrega;

import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.stereotype.Service;

/**
 * Entrega pelo menos uma vez: só 2xx conta como entregue. Até 3 tentativas com intervalo fixo de 1 minuto; depois
 * fica FALHOU. Quem recebe deve tratar a entrega como idempotente pelo cabeçalho CredPay-Entrega.
 */
@Service
public class EntregasWebhook {
    static final int MAXIMO_TENTATIVAS = 3;
    static final Duration INTERVALO = Duration.ofMinutes(1);

    private final FilaEntregasWebhook fila;
    private final ClienteWebhook cliente;
    private final Clock relogio;

    EntregasWebhook(FilaEntregasWebhook fila, ClienteWebhook cliente, @Qualifier("clock") Clock relogio) {
        this.fila = fila;
        this.cliente = cliente;
        this.relogio = relogio;
    }

    /** @return verdadeiro se havia uma entrega vencida e ela foi tentada. */
    public boolean entregarProxima() {
        var reservada = fila.reservarProxima(relogio.instant());
        if (reservada.isEmpty()) {
            return false;
        }
        var entrega = reservada.get();
        int status = 0;
        if (entrega.url() != null) {
            var agora = relogio.instant();
            var assinatura = new SegredoWebhook(entrega.segredo()).cabecalhoAssinatura(agora.getEpochSecond(), entrega.corpo());
            status = cliente.enviar(new EnvioWebhook(entrega.url(), entrega.evento(), entrega.id(), assinatura,
                    entrega.corpo()));
        }
        var agora = relogio.instant();
        if (status >= 200 && status < 300) {
            fila.registrar(entrega.id(), status, SituacaoEntrega.ENTREGUE, null, agora);
        } else if (entrega.url() == null || entrega.tentativa() >= MAXIMO_TENTATIVAS) {
            fila.registrar(entrega.id(), status, SituacaoEntrega.FALHOU, null, agora);
        } else {
            fila.registrar(entrega.id(), status, SituacaoEntrega.PENDENTE, agora.plus(INTERVALO), agora);
        }
        return true;
    }

    public boolean existePendente() { return fila.existePendente(); }
}
