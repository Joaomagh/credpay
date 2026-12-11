package br.com.credpay.transacoes.infrastructure.persistence;

import java.time.Instant;
import java.time.OffsetDateTime;
import java.time.ZoneOffset;
import java.util.Optional;
import java.util.UUID;

import br.com.credpay.transacoes.application.FilaPagamentos;
import br.com.credpay.transacoes.application.PagamentoRepository;
import br.com.credpay.transacoes.domain.ChaveIdempotencia;
import br.com.credpay.transacoes.domain.Pagamento;
import br.com.credpay.transacoes.domain.PedidoPagamento;
import br.com.credpay.transacoes.domain.SituacaoPagamento;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.core.RowMapper;
import org.springframework.stereotype.Repository;

@Repository
class PagamentoJdbcRepository implements PagamentoRepository, FilaPagamentos {
    private static final String SELECT = """
            SELECT id, conta_id, valor, referencia_externa, situacao, criado_em, decidido_em, estornado_em FROM pagamentos
            """;
    /** O banco guarda reais com duas casas; o contrato volta a centavos sem arredondar. */
    private static final RowMapper<Pagamento> PAGAMENTO = (rs, linha) -> new Pagamento(
            rs.getObject("id", UUID.class), rs.getObject("conta_id", UUID.class),
            new PedidoPagamento(rs.getBigDecimal("valor").movePointRight(2).longValueExact(),
                    rs.getString("referencia_externa")),
            SituacaoPagamento.valueOf(rs.getString("situacao")),
            rs.getObject("criado_em", OffsetDateTime.class).toInstant(), instante(rs.getObject("decidido_em", OffsetDateTime.class)),
            instante(rs.getObject("estornado_em", OffsetDateTime.class)));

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

    @Override
    public Optional<Pagamento> bloquearPorId(UUID contaId, UUID pagamentoId) {
        return jdbc.query(SELECT + "WHERE conta_id = ? AND id = ? FOR UPDATE", PAGAMENTO, contaId, pagamentoId)
                .stream().findFirst();
    }

    @Override
    public void registrarEstorno(Pagamento estornado) {
        int alteradas = jdbc.update("""
                UPDATE pagamentos SET situacao = 'ESTORNADO', estornado_em = ? WHERE id = ? AND situacao = 'APROVADO'
                """, OffsetDateTime.ofInstant(estornado.estornadoEm(), ZoneOffset.UTC), estornado.id());
        if (alteradas != 1) {
            throw new IllegalStateException("pagamento não está mais aprovado");
        }
    }

    /** SKIP LOCKED: processadores simultâneos pegam pendentes diferentes em vez de esperar um pelo outro. */
    @Override
    public Optional<Pagamento> reservarProximoPendente() {
        return jdbc.query(SELECT + """
                WHERE situacao = 'PENDENTE' ORDER BY criado_em, id LIMIT 1 FOR UPDATE SKIP LOCKED
                """, PAGAMENTO).stream().findFirst();
    }

    @Override
    public void registrarDecisao(Pagamento decidido) {
        int alteradas = jdbc.update("""
                UPDATE pagamentos SET situacao = ?, decidido_em = ? WHERE id = ? AND situacao = 'PENDENTE'
                """, decidido.situacao().name(), OffsetDateTime.ofInstant(decidido.decididoEm(), ZoneOffset.UTC),
                decidido.id());
        if (alteradas != 1) {
            throw new IllegalStateException("pagamento não está mais pendente");
        }
    }

    private static Instant instante(OffsetDateTime valor) {
        return valor == null ? null : valor.toInstant();
    }
}
