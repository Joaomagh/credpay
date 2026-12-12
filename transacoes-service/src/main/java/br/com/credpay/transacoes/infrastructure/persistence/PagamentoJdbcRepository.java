package br.com.credpay.transacoes.infrastructure.persistence;

import java.time.OffsetDateTime;
import java.time.ZoneOffset;
import java.util.Optional;
import java.util.UUID;

import br.com.credpay.transacoes.application.PagamentoRepository;
import br.com.credpay.transacoes.domain.ChaveIdempotencia;
import br.com.credpay.transacoes.domain.Pagamento;
import br.com.credpay.transacoes.domain.PedidoPagamento;
import br.com.credpay.transacoes.domain.SituacaoPagamento;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.core.RowMapper;
import org.springframework.stereotype.Repository;

@Repository
class PagamentoJdbcRepository implements PagamentoRepository {
    private static final String SELECT = """
            SELECT id, conta_id, valor, referencia_externa, situacao, criado_em FROM pagamentos
            """;
    /** O banco guarda reais com duas casas; o contrato volta a centavos sem arredondar. */
    private static final RowMapper<Pagamento> PAGAMENTO = (rs, linha) -> new Pagamento(
            rs.getObject("id", UUID.class), rs.getObject("conta_id", UUID.class),
            new PedidoPagamento(rs.getBigDecimal("valor").movePointRight(2).longValueExact(),
                    rs.getString("referencia_externa")),
            SituacaoPagamento.valueOf(rs.getString("situacao")),
            rs.getObject("criado_em", OffsetDateTime.class).toInstant());

    private final JdbcTemplate jdbc;

    PagamentoJdbcRepository(JdbcTemplate jdbc) { this.jdbc = jdbc; }

    @Override
    public void bloquearChave(UUID contaId, ChaveIdempotencia chave) {
        jdbc.queryForObject("SELECT 1 FROM pg_advisory_xact_lock(hashtextextended(CAST(? AS text), 0))",
                Long.class, "pagamento:" + contaId + ":" + chave.valor());
    }

    @Override
    public Optional<Pagamento> buscarPorChave(UUID contaId, ChaveIdempotencia chave) {
        return jdbc.query(SELECT + "WHERE conta_id = ? AND chave_idempotencia = ?", PAGAMENTO, contaId, chave.valor())
                .stream().findFirst();
    }

    @Override
    public void inserir(ChaveIdempotencia chave, Pagamento pagamento) {
        var pedido = pagamento.pedido();
        jdbc.update("""
                INSERT INTO pagamentos (id, conta_id, chave_idempotencia, valor, moeda, referencia_externa, situacao,
                                        criado_em)
                VALUES (?, ?, ?, ?, 'BRL', ?, ?, ?)
                """, pagamento.id(), pagamento.contaId(), chave.valor(), pedido.valor(), pedido.referenciaExterna(),
                pagamento.situacao().name(), OffsetDateTime.ofInstant(pagamento.criadoEm(), ZoneOffset.UTC));
    }

    @Override
    public Optional<Pagamento> buscarPorId(UUID contaId, UUID pagamentoId) {
        return jdbc.query(SELECT + "WHERE conta_id = ? AND id = ?", PAGAMENTO, contaId, pagamentoId).stream().findFirst();
    }
}
