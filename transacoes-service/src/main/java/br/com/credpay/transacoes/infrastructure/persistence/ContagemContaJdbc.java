package br.com.credpay.transacoes.infrastructure.persistence;

import java.util.UUID;

import br.com.credpay.transacoes.application.ContagemConta;
import br.com.credpay.transacoes.application.LimitesConta;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Repository;

@Repository
class ContagemContaJdbc implements ContagemConta {

    private final JdbcTemplate jdbc;

    ContagemContaJdbc(JdbcTemplate jdbc) {
        this.jdbc = jdbc;
    }

    /**
     * Precisa rodar dentro da transação de escrita: o FOR UPDATE na linha da conta segura outras escritas da
     * mesma conta até o commit, então duas inserções simultâneas não passam juntas pelo limite.
     */
    @Override
    public long bloquearEContar(UUID contaId, LimitesConta.Recurso recurso) {
        if (jdbc.queryForList("SELECT id FROM contas WHERE id = ? FOR UPDATE", UUID.class, contaId).isEmpty()) {
            throw new IllegalStateException("conta inexistente para verificar cota");
        }
        var sql = switch (recurso) {
            case CLIENTES -> "SELECT count(*) FROM clientes WHERE conta_id = ?";
            case COBRANCAS -> "SELECT count(*) FROM cobrancas WHERE conta_id = ?";
            case PAGAMENTOS -> "SELECT count(*) FROM pagamentos WHERE conta_id = ?";
        };
        return jdbc.queryForObject(sql, Long.class, contaId);
    }
}
