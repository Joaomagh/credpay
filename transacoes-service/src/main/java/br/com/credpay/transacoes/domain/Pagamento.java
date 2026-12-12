package br.com.credpay.transacoes.domain;

import java.time.Instant;
import java.util.UUID;

public record Pagamento(UUID id, UUID contaId, PedidoPagamento pedido, SituacaoPagamento situacao, Instant criadoEm) {
}
