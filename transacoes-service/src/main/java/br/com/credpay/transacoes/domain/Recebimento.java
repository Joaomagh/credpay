package br.com.credpay.transacoes.domain;

import java.time.Instant;
import java.time.LocalDate;
import java.util.UUID;

public record Recebimento(UUID autorContaId, LocalDate dataRecebimento, Instant registradoEm) {
}
