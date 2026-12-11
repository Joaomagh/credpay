package br.com.credpay.transacoes.application;

import java.time.Instant;
import java.util.List;
import java.util.UUID;

import br.com.credpay.transacoes.domain.LancamentoLedger;

public interface LedgerRepository {
    /** Uma transação do ledger por pagamento e tipo; repetir é recusado pelo banco. */
    void lancarAprovacao(UUID contaId, UUID pagamentoId, List<LancamentoLedger> lancamentos, Instant instante);

    void lancarEstorno(UUID contaId, UUID pagamentoId, List<LancamentoLedger> lancamentos, Instant instante);
}
