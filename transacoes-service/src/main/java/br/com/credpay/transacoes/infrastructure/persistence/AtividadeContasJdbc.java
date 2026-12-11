package br.com.credpay.transacoes.infrastructure.persistence;

import java.time.Instant;
import java.time.OffsetDateTime;
import java.time.ZoneOffset;
import java.util.List;
import java.util.UUID;

import br.com.credpay.transacoes.application.AtividadeContas;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Repository;
import org.springframework.transaction.annotation.Transactional;

@Repository
class AtividadeContasJdbc implements AtividadeContas {

    /** Ordem das chaves estrangeiras: dependentes antes da conta. */
    private static final List<String> DEPENDENTES = List.of(
            "DELETE FROM recebimentos WHERE conta_id = ANY (?)",
            "DELETE FROM cancelamentos WHERE conta_id = ANY (?)",
            "DELETE FROM cobrancas WHERE conta_id = ANY (?)",
            "DELETE FROM clientes WHERE conta_id = ANY (?)",
            "DELETE FROM identidades_externas WHERE conta_id = ANY (?)",
            "DELETE FROM entregas_webhook WHERE conta_id = ANY (?)",
            "DELETE FROM webhooks_conta WHERE conta_id = ANY (?)",
            "DELETE FROM lancamentos WHERE conta_id = ANY (?)",
            "DELETE FROM transacoes_ledger WHERE conta_id = ANY (?)",
            "DELETE FROM pagamentos WHERE conta_id = ANY (?)",
            "DELETE FROM chaves_api WHERE conta_id = ANY (?)",
            "DELETE FROM contas WHERE id = ANY (?)");

    private final JdbcTemplate jdbc;

    AtividadeContasJdbc(JdbcTemplate jdbc) {
        this.jdbc = jdbc;
    }

    /** Só avança: um login antigo processado depois não faz a conta parecer mais inativa. */
    @Override
    public void registrarAcesso(UUID contaId, Instant instante) {
        var quando = OffsetDateTime.ofInstant(instante, ZoneOffset.UTC);
        jdbc.update("UPDATE contas SET ultimo_acesso = ? WHERE id = ? AND ultimo_acesso < ?", quando, contaId, quando);
    }

    /**
     * Uma transação por lote. FOR UPDATE SKIP LOCKED evita remover uma conta que outra transação está usando
     * (por exemplo, a trava da cota) e deixa execuções concorrentes pegarem contas diferentes.
     */
    @Override
    @Transactional
    public int expurgarInativasAntesDe(Instant limite, int lote) {
        var ids = jdbc.queryForList("""
                SELECT c.id FROM contas c
                WHERE c.ultimo_acesso < ?
                  AND NOT EXISTS (SELECT 1 FROM transacoes t WHERE t.conta_id = c.id)
                ORDER BY c.ultimo_acesso
                LIMIT ?
                FOR UPDATE SKIP LOCKED
                """, UUID.class, OffsetDateTime.ofInstant(limite, ZoneOffset.UTC), lote);
        if (ids.isEmpty()) {
            return 0;
        }
        var contas = ids.toArray(UUID[]::new);
        for (var sql : DEPENDENTES) {
            jdbc.update(conexao -> {
                var comando = conexao.prepareStatement(sql);
                comando.setArray(1, conexao.createArrayOf("uuid", contas));
                return comando;
            });
        }
        return ids.size();
    }
}
