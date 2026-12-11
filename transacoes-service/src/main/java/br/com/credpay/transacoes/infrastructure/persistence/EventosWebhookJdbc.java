package br.com.credpay.transacoes.infrastructure.persistence;

import java.time.Instant;
import java.time.OffsetDateTime;
import java.time.ZoneOffset;
import java.util.LinkedHashMap;
import java.util.UUID;

import br.com.credpay.transacoes.application.EntregaWebhookAgendada;
import br.com.credpay.transacoes.application.EventosWebhook;
import br.com.credpay.transacoes.domain.Pagamento;
import br.com.credpay.transacoes.domain.SituacaoPagamento;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Repository;
import tools.jackson.databind.ObjectMapper;

@Repository
class EventosWebhookJdbc implements EventosWebhook {
    private final JdbcTemplate jdbc;
    private final ObjectMapper json;
    private final ApplicationEventPublisher eventos;

    EventosWebhookJdbc(JdbcTemplate jdbc, ObjectMapper json, ApplicationEventPublisher eventos) {
        this.jdbc = jdbc;
        this.json = json;
        this.eventos = eventos;
    }

    @Override
    public void pagamentoDecidido(Pagamento decidido) {
        agendar(decidido, decidido.situacao() == SituacaoPagamento.APROVADO ? "pagamento.aprovado" : "pagamento.recusado",
                decidido.decididoEm());
    }

    @Override
    public void pagamentoEstornado(Pagamento estornado) {
        agendar(estornado, "pagamento.estornado", estornado.estornadoEm());
    }

    private void agendar(Pagamento decidido, String evento, Instant quando) {
        var configurado = !jdbc.queryForList("SELECT 1 FROM webhooks_conta WHERE conta_id = ?", Integer.class,
                decidido.contaId()).isEmpty();
        if (!configurado) {
            return;
        }
        var id = UUID.randomUUID();
        // Corpo congelado no momento do evento: reenvios mandam exatamente os mesmos bytes assinados.
        var dados = new LinkedHashMap<String, Object>();
        dados.put("id", decidido.id().toString());
        dados.put("status", decidido.situacao().name());
        dados.put("valor", decidido.pedido().valorCentavos());
        dados.put("moeda", "BRL");
        dados.put("referenciaExterna", decidido.pedido().referenciaExterna());
        dados.put("criadoEm", decidido.criadoEm().toString());
        dados.put("decididoEm", decidido.decididoEm().toString());
        if (decidido.estornadoEm() != null) {
            dados.put("estornadoEm", decidido.estornadoEm().toString());
        }
        var envelope = new LinkedHashMap<String, Object>();
        envelope.put("id", id.toString());
        envelope.put("evento", evento);
        envelope.put("criadoEm", quando.toString());
        envelope.put("dados", dados);
        var instante = OffsetDateTime.ofInstant(quando, ZoneOffset.UTC);
        jdbc.update("""
                INSERT INTO entregas_webhook (id, conta_id, pagamento_id, evento, corpo, situacao, tentativas,
                                              proxima_tentativa_em, criada_em, atualizada_em)
                VALUES (?, ?, ?, ?, ?, 'PENDENTE', 0, ?, ?, ?)
                """, id, decidido.contaId(), decidido.id(), evento, json.writeValueAsString(envelope), instante, instante,
                instante);
        eventos.publishEvent(new EntregaWebhookAgendada(id));
    }
}
