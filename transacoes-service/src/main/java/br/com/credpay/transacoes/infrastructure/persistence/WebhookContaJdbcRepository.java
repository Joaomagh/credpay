package br.com.credpay.transacoes.infrastructure.persistence;

import java.time.Instant;
import java.time.OffsetDateTime;
import java.time.ZoneOffset;
import java.util.Optional;
import java.util.UUID;

import br.com.credpay.transacoes.application.WebhookContaRepository;
import br.com.credpay.transacoes.application.WebhooksConta;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Repository;

@Repository
class WebhookContaJdbcRepository implements WebhookContaRepository {
    private final JdbcTemplate jdbc;

    WebhookContaJdbcRepository(JdbcTemplate jdbc) { this.jdbc = jdbc; }

    @Override
    public void salvar(UUID contaId, String url, String segredo, Instant atualizadoEm) {
        jdbc.update("""
                INSERT INTO webhooks_conta (conta_id, url, segredo, atualizado_em) VALUES (?, ?, ?, ?)
                ON CONFLICT (conta_id) DO UPDATE
                SET url = EXCLUDED.url, segredo = EXCLUDED.segredo, atualizado_em = EXCLUDED.atualizado_em
                """, contaId, url, segredo, OffsetDateTime.ofInstant(atualizadoEm, ZoneOffset.UTC));
    }

    @Override
    public Optional<WebhooksConta.Resumo> buscar(UUID contaId) {
        return jdbc.query("SELECT url, atualizado_em FROM webhooks_conta WHERE conta_id = ?",
                (rs, linha) -> new WebhooksConta.Resumo(rs.getString("url"),
                        rs.getObject("atualizado_em", OffsetDateTime.class).toInstant()), contaId).stream().findFirst();
    }
}
