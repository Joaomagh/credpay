package br.com.credpay.transacoes.domain;

import java.time.Instant;
import java.util.UUID;

/** Cancelamento manual de uma cobrança em aberto: a cobrança continua guardada, com quem cancelou e quando. */
public record Cancelamento(UUID autorContaId, Instant canceladaEm) {
    public Cancelamento {
        if (autorContaId == null || canceladaEm == null) {
            throw new IllegalArgumentException("autor e instante do cancelamento devem ser informados");
        }
    }
}
