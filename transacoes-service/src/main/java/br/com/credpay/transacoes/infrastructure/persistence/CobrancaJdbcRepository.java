package br.com.credpay.transacoes.infrastructure.persistence;

import java.util.Optional;
import java.util.UUID;
import java.util.List;
import java.time.LocalDate;
import java.time.OffsetDateTime;
import java.time.ZoneOffset;

import br.com.credpay.transacoes.application.CobrancaRepository;
import br.com.credpay.transacoes.application.CobrancaLeitura;
import br.com.credpay.transacoes.application.Cobrancas;
import br.com.credpay.transacoes.domain.Cancelamento;
import br.com.credpay.transacoes.domain.Cobranca;
import br.com.credpay.transacoes.domain.PedidoCobranca;
import br.com.credpay.transacoes.domain.Recebimento;
import br.com.credpay.transacoes.domain.SituacaoCobranca;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.core.RowMapper;
import org.springframework.stereotype.Repository;

@Repository
class CobrancaJdbcRepository implements CobrancaRepository {
    private static final RowMapper<Cobranca> COBRANCA = (rs, linha) -> new Cobranca(
            rs.getObject("id", UUID.class), rs.getObject("conta_id", UUID.class),
            new PedidoCobranca(rs.getObject("cliente_id", UUID.class), rs.getString("descricao"),
                    rs.getBigDecimal("valor"), rs.getString("moeda"), rs.getObject("vencimento", LocalDate.class)),
            rs.getObject("criada_em", OffsetDateTime.class).toInstant());
    private static final String LEITURA_SELECT = """
            SELECT b.id, b.conta_id, b.cliente_id, b.descricao, b.valor, b.moeda, b.vencimento, b.criada_em, b.alterada_em,
                   c.nome AS cliente_nome, r.autor_conta_id AS recebimento_autor,
                   r.data_recebimento AS recebimento_data, r.registrado_em AS recebimento_registrado_em,
                   x.autor_conta_id AS cancelamento_autor, x.cancelada_em AS cancelamento_instante
            FROM cobrancas b
            JOIN clientes c ON c.conta_id = b.conta_id AND c.id = b.cliente_id
            LEFT JOIN recebimentos r ON r.conta_id = b.conta_id AND r.cobranca_id = b.id
            LEFT JOIN cancelamentos x ON x.conta_id = b.conta_id AND x.cobranca_id = b.id
            """;
    private static final RowMapper<CobrancaLeitura> LEITURA = (rs, linha) -> {
        var data = rs.getObject("recebimento_data", LocalDate.class);
        var recebimento = data == null ? null : new Recebimento(rs.getObject("recebimento_autor", UUID.class), data,
                rs.getObject("recebimento_registrado_em", OffsetDateTime.class).toInstant());
        var canceladaEm = rs.getObject("cancelamento_instante", OffsetDateTime.class);
        var alterada = rs.getObject("alterada_em", OffsetDateTime.class);
        var cancelamento = canceladaEm == null ? null
                : new Cancelamento(rs.getObject("cancelamento_autor", UUID.class), canceladaEm.toInstant());
        return new CobrancaLeitura(COBRANCA.mapRow(rs, linha), rs.getString("cliente_nome"), recebimento, cancelamento,
                alterada == null ? null : alterada.toInstant());
    };
    private final JdbcTemplate jdbc;

    CobrancaJdbcRepository(JdbcTemplate jdbc) { this.jdbc = jdbc; }

    @Override
    public void bloquearChave(UUID contaId, UUID chave) {
        jdbc.queryForObject("SELECT 1 FROM pg_advisory_xact_lock(hashtextextended(CAST(? AS text), 0))",
                Long.class, "cobranca:" + contaId + ":" + chave);
    }
    @Override
    public Optional<Cobranca> buscarPorChave(UUID contaId, UUID chave) {
        return jdbc.query("""
                SELECT id, conta_id, cliente_id, descricao, valor, moeda, vencimento, criada_em
                FROM cobrancas WHERE conta_id = ? AND chave = ?
                """, COBRANCA, contaId, chave).stream().findFirst();
    }
    @Override
    public void inserir(UUID chave, Cobranca cobranca) {
        var pedido = cobranca.pedido();
        jdbc.update("""
                INSERT INTO cobrancas (id, conta_id, chave, cliente_id, descricao, valor, moeda, vencimento, criada_em)
                VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?)
                """, cobranca.id(), cobranca.contaId(), chave, pedido.clienteId(), pedido.descricao(), pedido.valor(),
                pedido.moeda(), pedido.vencimento(), OffsetDateTime.ofInstant(cobranca.criadaEm(), ZoneOffset.UTC));
    }

    @Override
    public Optional<CobrancaLeitura> buscarPorId(UUID contaId, UUID cobrancaId) {
        return jdbc.query(LEITURA_SELECT + "WHERE b.conta_id = ? AND b.id = ?", LEITURA, contaId, cobrancaId)
                .stream().findFirst();
    }

    @Override
    public void inserirRecebimento(UUID contaId, UUID cobrancaId, Recebimento recebimento) {
        jdbc.update("""
                INSERT INTO recebimentos (cobranca_id, conta_id, autor_conta_id, data_recebimento, registrado_em)
                VALUES (?, ?, ?, ?, ?)
                ON CONFLICT (cobranca_id) DO NOTHING
                """, cobrancaId, contaId, recebimento.autorContaId(), recebimento.dataRecebimento(),
                OffsetDateTime.ofInstant(recebimento.registradoEm(), ZoneOffset.UTC));
    }

    /**
     * Mais urgente primeiro: vencimento mais antigo, depois o identificador para desempatar. O cursor continua sendo o
     * id do último item; o vencimento dele vem do banco, então o contrato da API não muda.
     */
    @Override
    public List<CobrancaLeitura> listar(UUID contaId, int limite, UUID apos, SituacaoCobranca situacao, LocalDate hoje) {
        return jdbc.query(LEITURA_SELECT + """
                WHERE b.conta_id = ? AND (
                    (? = 'ABERTA' AND r.cobranca_id IS NULL AND x.cobranca_id IS NULL)
                    OR (? = 'VENCIDA' AND r.cobranca_id IS NULL AND x.cobranca_id IS NULL AND b.vencimento < ?)
                    OR (? = 'PAGA' AND r.cobranca_id IS NOT NULL)
                    OR (? = 'CANCELADA' AND x.cobranca_id IS NOT NULL)
                ) AND (CAST(? AS uuid) IS NULL OR (b.vencimento, b.id) > (
                    (SELECT ref.vencimento FROM cobrancas ref WHERE ref.conta_id = ? AND ref.id = CAST(? AS uuid)),
                    CAST(? AS uuid)))
                ORDER BY b.vencimento, b.id LIMIT ?
                """, LEITURA, contaId, situacao.name(), situacao.name(), java.sql.Date.valueOf(hoje),
                situacao.name(), situacao.name(), apos, contaId, apos, apos, limite);
    }

    /** NO KEY UPDATE trava contra outro cancelamento/recebimento, mas não bloqueia as checagens de FK de outras tabelas. */
    @Override
    public void bloquearCobranca(UUID contaId, UUID cobrancaId) {
        jdbc.query("SELECT id FROM cobrancas WHERE conta_id = ? AND id = ? FOR NO KEY UPDATE",
                (rs, linha) -> rs.getObject("id", UUID.class), contaId, cobrancaId);
    }

    @Override
    public void atualizar(UUID contaId, UUID cobrancaId, PedidoCobranca pedido, java.time.Instant alteradaEm) {
        var linhas = jdbc.update("""
                UPDATE cobrancas SET descricao = ?, valor = ?, vencimento = ?, alterada_em = ?
                WHERE conta_id = ? AND id = ? AND cliente_id = ?
                """, pedido.descricao(), pedido.valor(), pedido.vencimento(),
                OffsetDateTime.ofInstant(alteradaEm, ZoneOffset.UTC), contaId, cobrancaId, pedido.clienteId());
        if (linhas != 1) { throw new IllegalStateException("cobrança travada não foi alterada"); }
    }

    @Override
    public void inserirCancelamento(UUID contaId, UUID cobrancaId, Cancelamento cancelamento) {
        jdbc.update("""
                INSERT INTO cancelamentos (cobranca_id, conta_id, autor_conta_id, cancelada_em)
                VALUES (?, ?, ?, ?)
                ON CONFLICT (cobranca_id) DO NOTHING
                """, cobrancaId, contaId, cancelamento.autorContaId(),
                OffsetDateTime.ofInstant(cancelamento.canceladaEm(), ZoneOffset.UTC));
    }

    @Override
    public Cobrancas.Resumo resumo(UUID contaId, LocalDate hoje, LocalDate inicioMes, LocalDate fimMes) {
        return jdbc.queryForObject("""
                SELECT count(*) FILTER (WHERE pendente) AS abertas_qtd,
                       COALESCE(sum(valor) FILTER (WHERE pendente), 0) AS abertas_valor,
                       count(*) FILTER (WHERE pendente AND vencimento < ?) AS vencidas_qtd,
                       COALESCE(sum(valor) FILTER (WHERE pendente AND vencimento < ?), 0) AS vencidas_valor,
                       count(*) FILTER (WHERE data_recebimento BETWEEN ? AND ?) AS recebidas_qtd,
                       COALESCE(sum(valor) FILTER (WHERE data_recebimento BETWEEN ? AND ?), 0) AS recebidas_valor
                FROM (
                    SELECT b.valor, b.vencimento, r.data_recebimento,
                           r.cobranca_id IS NULL AND x.cobranca_id IS NULL AS pendente
                    FROM cobrancas b
                    LEFT JOIN recebimentos r ON r.conta_id = b.conta_id AND r.cobranca_id = b.id
                    LEFT JOIN cancelamentos x ON x.conta_id = b.conta_id AND x.cobranca_id = b.id
                    WHERE b.conta_id = ?
                ) daConta
                """, (rs, linha) -> new Cobrancas.Resumo(
                        total(rs.getLong("abertas_qtd"), rs.getBigDecimal("abertas_valor")),
                        total(rs.getLong("vencidas_qtd"), rs.getBigDecimal("vencidas_valor")),
                        total(rs.getLong("recebidas_qtd"), rs.getBigDecimal("recebidas_valor"))),
                java.sql.Date.valueOf(hoje), java.sql.Date.valueOf(hoje), java.sql.Date.valueOf(inicioMes),
                java.sql.Date.valueOf(fimMes), java.sql.Date.valueOf(inicioMes), java.sql.Date.valueOf(fimMes), contaId);
    }

    /** A coluna valor já guarda no máximo 2 casas; setScale só iguala a escala (0 vira 0.00), sem arredondar. */
    private static Cobrancas.Total total(long quantidade, java.math.BigDecimal valor) {
        return new Cobrancas.Total(quantidade, valor.setScale(2));
    }
}
