package br.com.credpay.transacoes.domain;

import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneId;
import java.time.temporal.ChronoUnit;
import java.util.UUID;

public record Recebimento(UUID autorContaId, LocalDate dataRecebimento, Instant registradoEm) {
    private static final ZoneId FUSO_NEGOCIO = ZoneId.of("America/Sao_Paulo");

    public Recebimento {
        if (autorContaId == null || dataRecebimento == null || registradoEm == null) {
            throw new IllegalArgumentException("autor, data e instante de recebimento devem ser informados");
        }
        if (dataRecebimento.getYear() < 1 || dataRecebimento.getYear() > 9999) {
            throw new IllegalArgumentException("data de recebimento deve ser de 0001 a 9999");
        }
        registradoEm = registradoEm.truncatedTo(ChronoUnit.MICROS);
        if (dataRecebimento.isAfter(LocalDate.ofInstant(registradoEm, FUSO_NEGOCIO))) {
            throw new IllegalArgumentException("data de recebimento não pode ser futura");
        }
    }
}
