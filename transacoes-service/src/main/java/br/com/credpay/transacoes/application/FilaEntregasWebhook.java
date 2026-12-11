package br.com.credpay.transacoes.application;

import java.time.Instant;
import java.util.Optional;
import java.util.UUID;

import br.com.credpay.transacoes.domain.SituacaoEntrega;

public interface FilaEntregasWebhook {
    /**
     * Reserva a entrega vencida mais antiga, conta a tentativa e a empurra para depois do prazo de reserva,
     * tudo numa transação curta: o envio HTTP acontece fora dela, sem segurar trava durante a rede.
     */
    Optional<EntregaReservada> reservarProxima(Instant agora);

    void registrar(UUID entregaId, int status, SituacaoEntrega situacao, Instant proximaTentativa, Instant agora);

    boolean existePendente();
}
