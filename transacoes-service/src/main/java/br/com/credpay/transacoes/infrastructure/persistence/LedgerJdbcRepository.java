package br.com.credpay.transacoes.infrastructure.persistence;

import java.time.Instant;
import java.time.OffsetDateTime;
import java.time.ZoneOffset;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.UUID;

import br.com.credpay.transacoes.application.LedgerRepository;
import br.com.credpay.transacoes.domain.LancamentoLedger;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Repository;

@Repository
class LedgerJdbcRepository implements LedgerRepository {
    private final JdbcTemplate jdbc;

    LedgerJdbcRepository(JdbcTemplate jdbc) { this.jdbc = jdbc; }

    @Override
    public void lancarAprovacao(UUID contaId, UUID pagamentoId, List<LancamentoLedger> lancamentos, Instant instante) {
        lancar("APROVACAO", contaId, pagamentoId, lancamentos, instante);
    }

    @Override
    public void lancarEstorno(UUID contaId, UUID pagamentoId, List<LancamentoLedger> lancamentos, Instant instante) {
        lancar("ESTORNO", contaId, pagamentoId, lancamentos, instante);
    }

    private void lancar(String tipo, UUID contaId, UUID pagamentoId, List<LancamentoLedger> lancamentos,
            Instant instante) {
        if (lancamentos.isEmpty()) {
            throw new IllegalArgumentException("transação do ledger sem lançamentos");
        }
        var transacao = UUID.randomUUID();
        jdbc.update("""
                INSERT INTO transacoes_ledger (id, conta_id, pagamento_id, tipo, criada_em)
                VALUES (?, ?, ?, ?, ?)
                """, transacao, contaId, pagamentoId, tipo, OffsetDateTime.ofInstant(instante, ZoneOffset.UTC));
        // Um único INSERT: o gatilho do banco confere que débitos e créditos fecham ao fim dele.
        var parametros = new ArrayList<Object>();
        for (var lancamento : lancamentos) {
            Collections.addAll(parametros, transacao, contaId, lancamento.conta().name(), lancamento.debito(),
                    lancamento.credito());
        }
        jdbc.update("INSERT INTO lancamentos (transacao_id, conta_id, conta_ledger, debito, credito) VALUES "
                + String.join(", ", Collections.nCopies(lancamentos.size(), "(?, ?, ?, ?, ?)")), parametros.toArray());
    }
}
