package br.com.credpay.transacoes.domain;

import java.time.Clock;
import java.time.LocalDate;
import java.time.ZoneId;

public enum SituacaoCobranca {
    ABERTA, VENCIDA, PAGA, CANCELADA;

    private static final ZoneId FUSO_NEGOCIO = ZoneId.of("America/Sao_Paulo");

    public static SituacaoCobranca classificar(LocalDate vencimento, boolean recebida, boolean cancelada, Clock relogio) {
        if (recebida && cancelada) {
            throw new IllegalStateException("cobrança não pode estar recebida e cancelada ao mesmo tempo");
        }
        var situacao = classificar(vencimento, recebida, relogio);
        return cancelada ? CANCELADA : situacao;
    }

    public static SituacaoCobranca classificar(LocalDate vencimento, boolean recebida, Clock relogio) {
        if (vencimento == null || relogio == null) {
            throw new IllegalArgumentException("vencimento e relógio devem ser informados");
        }
        if (recebida) { return PAGA; }
        var hoje = LocalDate.ofInstant(relogio.instant(), FUSO_NEGOCIO);
        return vencimento.isBefore(hoje) ? VENCIDA : ABERTA;
    }
}
