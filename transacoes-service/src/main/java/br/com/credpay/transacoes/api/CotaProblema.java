package br.com.credpay.transacoes.api;

import java.util.Locale;

import br.com.credpay.transacoes.application.CotaContaExcedidaException;
import org.springframework.http.HttpStatus;
import org.springframework.http.ProblemDetail;

/** 409 com {@code cota} e {@code limite}: a interface separa cota cheia do conflito de idempotência (também 409). */
final class CotaProblema {

    private CotaProblema() { }

    static ProblemDetail de(CotaContaExcedidaException exception) {
        var problema = ProblemDetail.forStatusAndDetail(HttpStatus.CONFLICT, exception.getMessage());
        problema.setProperty("cota", exception.recurso().name().toLowerCase(Locale.ROOT));
        problema.setProperty("limite", exception.limite());
        return problema;
    }
}
