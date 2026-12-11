package br.com.credpay.transacoes.infrastructure.persistence;

import java.time.Instant;
import java.time.OffsetDateTime;
import java.time.ZoneOffset;
import java.util.Optional;
import java.util.UUID;

import br.com.credpay.transacoes.application.ChaveApiRepository;
import br.com.credpay.transacoes.application.ChavesApi;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Repository;

@Repository
class ChaveApiJdbcRepository implements ChaveApiRepository {
    private final JdbcTemplate jdbc;

    ChaveApiJdbcRepository(JdbcTemplate jdbc) { this.jdbc = jdbc; }

    /** A linha por conta é a chave ativa: gravar outra troca hash e prefixo, e a anterior deixa de existir. */
    @Override
    public void substituir(UUID contaId, String prefixo, String hash, Instant criadaEm) {
        jdbc.update("""
                INSERT INTO chaves_api (conta_id, prefixo, hash, criada_em) VALUES (?, ?, ?, ?)
                ON CONFLICT (conta_id) DO UPDATE
                SET prefixo = EXCLUDED.prefixo, hash = EXCLUDED.hash, criada_em = EXCLUDED.criada_em
                """, contaId, prefixo, hash, OffsetDateTime.ofInstant(criadaEm, ZoneOffset.UTC));
    }

    @Override
    public Optional<ChavesApi.Resumo> resumo(UUID contaId) {
        return jdbc.query("SELECT prefixo, criada_em FROM chaves_api WHERE conta_id = ?", (rs, linha) ->
                new ChavesApi.Resumo(rs.getString("prefixo"), rs.getObject("criada_em", OffsetDateTime.class).toInstant()),
                contaId).stream().findFirst();
    }

    @Override
    public Optional<UUID> contaDoHash(String hash) {
        return jdbc.queryForList("SELECT conta_id FROM chaves_api WHERE hash = ?", UUID.class, hash).stream().findFirst();
    }
}
