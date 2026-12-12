package br.com.credpay.transacoes.infrastructure.persistence;

import java.time.Duration;
import java.time.Instant;
import java.time.OffsetDateTime;
import java.time.ZoneOffset;
import java.util.Optional;
import java.util.UUID;

import br.com.credpay.transacoes.application.EntregaReservada;
import br.com.credpay.transacoes.application.FilaEntregasWebhook;
import br.com.credpay.transacoes.domain.SituacaoEntrega;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Repository;
import org.springframework.transaction.annotation.Transactional;

@Repository
class FilaEntregasWebhookJdbc implements FilaEntregasWebhook {
    /** Maior que o tempo de conexão + resposta do envio: se o processo cair no meio, a entrega volta sozinha. */
    private static final Duration RESERVA = Duration.ofSeconds(30);

    private final JdbcTemplate jdbc;

    FilaEntregasWebhookJdbc(JdbcTemplate jdbc) { this.jdbc = jdbc; }

    @Override
    @Transactional
    public Optional<EntregaReservada> reservarProxima(Instant agora) {
        var reservada = jdbc.query("""
                SELECT e.id, e.evento, e.corpo, e.tentativas, w.url, w.segredo
                FROM entregas_webhook e LEFT JOIN webhooks_conta w ON w.conta_id = e.conta_id
                WHERE e.situacao = 'PENDENTE' AND e.proxima_tentativa_em <= ?
                ORDER BY e.proxima_tentativa_em, e.id LIMIT 1
                FOR UPDATE OF e SKIP LOCKED
                """, (rs, linha) -> new EntregaReservada(rs.getObject("id", UUID.class), rs.getString("url"),
                rs.getString("segredo"), rs.getString("evento"), rs.getString("corpo"), rs.getInt("tentativas") + 1),
                utc(agora)).stream().findFirst();
        reservada.ifPresent(entrega -> jdbc.update("""
                UPDATE entregas_webhook SET tentativas = ?, proxima_tentativa_em = ?, atualizada_em = ? WHERE id = ?
                """, entrega.tentativa(), utc(agora.plus(RESERVA)), utc(agora), entrega.id()));
        return reservada;
    }

    @Override
    @Transactional
    public void registrar(UUID entregaId, int status, SituacaoEntrega situacao, Instant proximaTentativa, Instant agora) {
        jdbc.update("""
                UPDATE entregas_webhook SET situacao = ?, ultimo_status = ?, proxima_tentativa_em = ?, atualizada_em = ?
                WHERE id = ? AND situacao = 'PENDENTE'
                """, situacao.name(), status == 0 ? null : status, proximaTentativa == null ? null : utc(proximaTentativa),
                utc(agora), entregaId);
    }

    @Override
    @Transactional(readOnly = true)
    public boolean existePendente() {
        return Boolean.TRUE.equals(jdbc.queryForObject(
                "SELECT EXISTS (SELECT 1 FROM entregas_webhook WHERE situacao = 'PENDENTE')", Boolean.class));
    }

    private static OffsetDateTime utc(Instant instante) { return OffsetDateTime.ofInstant(instante, ZoneOffset.UTC); }
}
