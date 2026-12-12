package br.com.credpay.transacoes.domain;

import java.math.BigDecimal;
import java.util.Objects;

/** Uma linha do ledger: exatamente um lado positivo, o outro zero. Nunca é editada nem apagada. */
public record LancamentoLedger(ContaLedger conta, BigDecimal debito, BigDecimal credito) {
    public LancamentoLedger {
        Objects.requireNonNull(conta, "conta");
        Objects.requireNonNull(debito, "debito");
        Objects.requireNonNull(credito, "credito");
        if (debito.signum() < 0 || credito.signum() < 0 || (debito.signum() > 0) == (credito.signum() > 0)) {
            throw new IllegalArgumentException("lançamento precisa de exatamente um lado positivo");
        }
    }

    public static LancamentoLedger debito(ContaLedger conta, BigDecimal valor) {
        return new LancamentoLedger(conta, valor, BigDecimal.ZERO.setScale(2));
    }

    public static LancamentoLedger credito(ContaLedger conta, BigDecimal valor) {
        return new LancamentoLedger(conta, BigDecimal.ZERO.setScale(2), valor);
    }
}
