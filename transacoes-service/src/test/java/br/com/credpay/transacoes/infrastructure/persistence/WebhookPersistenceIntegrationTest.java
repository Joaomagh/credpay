package br.com.credpay.transacoes.infrastructure.persistence;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.UUID;
import java.util.concurrent.Callable;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.TimeUnit;

import br.com.credpay.transacoes.application.EventosWebhook;
import br.com.credpay.transacoes.application.FilaEntregasWebhook;
import br.com.credpay.transacoes.application.WebhookContaRepository;
import br.com.credpay.transacoes.domain.Pagamento;
import br.com.credpay.transacoes.domain.PedidoPagamento;
import br.com.credpay.transacoes.domain.SituacaoEntrega;
import br.com.credpay.transacoes.domain.SituacaoPagamento;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.data.jpa.test.autoconfigure.DataJpaTest;
import org.springframework.boot.jdbc.test.autoconfigure.AutoConfigureTestDatabase;
import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Import;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.annotation.DirtiesContext;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.transaction.support.TransactionTemplate;
import org.testcontainers.junit.jupiter.Container;
import org.testcontainers.junit.jupiter.Testcontainers;
import org.testcontainers.postgresql.PostgreSQLContainer;
import tools.jackson.databind.ObjectMapper;
import tools.jackson.databind.json.JsonMapper;

@DataJpaTest(showSql = false)
@AutoConfigureTestDatabase(replace = AutoConfigureTestDatabase.Replace.NONE)
@Import({EventosWebhookJdbc.class, FilaEntregasWebhookJdbc.class, WebhookContaJdbcRepository.class,
        WebhookPersistenceIntegrationTest.Config.class})
@Transactional(propagation = Propagation.NOT_SUPPORTED)
@DirtiesContext(classMode = DirtiesContext.ClassMode.AFTER_CLASS)
@Testcontainers
class WebhookPersistenceIntegrationTest {

    private static final String SEGREDO = "whsec_" + "s".repeat(43);

    @TestConfiguration(proxyBeanMethods = false)
    static class Config {
        @Bean
        Clock clock() { return Clock.systemUTC(); }

        @Bean
        ObjectMapper json() { return JsonMapper.builder().build(); }
    }

    @Container
    static final PostgreSQLContainer POSTGRES = new PostgreSQLContainer(
            "postgres@sha256:665dc7b37ac52a17e298511414c21d23ffa4e6a6ef6225b3e5d59c7afb35e994")
            .withDatabaseName("credpay_webhooks").withUsername("test").withPassword("test");

    @DynamicPropertySource
    static void banco(DynamicPropertyRegistry registry) {
        registry.add("spring.datasource.url", POSTGRES::getJdbcUrl);
        registry.add("spring.datasource.username", POSTGRES::getUsername);
        registry.add("spring.datasource.password", POSTGRES::getPassword);
        registry.add("spring.datasource.hikari.maximum-pool-size", () -> "8");
    }

    @Autowired
    private EventosWebhook eventos;

    @Autowired
    private FilaEntregasWebhook fila;

    @Autowired
    private WebhookContaRepository configuracoes;

    @Autowired
    private JdbcTemplate jdbc;

    @Autowired
    private ObjectMapper json;

    @Autowired
    private PlatformTransactionManager transacoes;

    @Test
    void decisaoComWebhookConfiguradoGravaEntregaComCorpoCongelado() {
        var conta = conta();
        configuracoes.salvar(conta, "https://pedidos.exemplo.com/w", SEGREDO, Instant.now());
        var decidido = pagamentoDecidido(conta, 5000);

        new TransactionTemplate(transacoes).executeWithoutResult(status -> eventos.pagamentoDecidido(decidido));

        var corpo = jdbc.queryForObject("SELECT corpo FROM entregas_webhook WHERE pagamento_id = ?", String.class,
                decidido.id());
        var lido = json.readTree(corpo);
        assertThat(lido.path("evento").asText()).isEqualTo("pagamento.aprovado");
        assertThat(lido.path("dados").path("id").asText()).isEqualTo(decidido.id().toString());
        assertThat(lido.path("dados").path("valor").asLong()).isEqualTo(5000);
        assertThat(lido.path("dados").path("status").asText()).isEqualTo("APROVADO");
        assertThatThrownBy(() -> new TransactionTemplate(transacoes)
                .executeWithoutResult(status -> eventos.pagamentoDecidido(decidido)))
                .isInstanceOf(DataIntegrityViolationException.class);
    }

    @Test
    void contaSemWebhookNaoGeraEntrega() {
        var conta = conta();
        var decidido = pagamentoDecidido(conta, 5000);

        new TransactionTemplate(transacoes).executeWithoutResult(status -> eventos.pagamentoDecidido(decidido));

        assertThat(jdbc.queryForObject("SELECT count(*) FROM entregas_webhook WHERE conta_id = ?", Integer.class, conta))
                .isZero();
    }

    @Test
    void reservaContaTentativaEEmpurraParaDepoisDaReserva() {
        var conta = conta();
        configuracoes.salvar(conta, "https://pedidos.exemplo.com/w", SEGREDO, Instant.now());
        var decidido = pagamentoDecidido(conta, 7000);
        new TransactionTemplate(transacoes).executeWithoutResult(status -> eventos.pagamentoDecidido(decidido));
        var agora = Instant.now().truncatedTo(ChronoUnit.MICROS).plusSeconds(1);

        var reservada = drenarAte(agora).stream().filter(e -> e.contains(decidido.id().toString())).toList();

        assertThat(reservada).hasSize(1);
        var linha = jdbc.queryForMap("SELECT tentativas, situacao FROM entregas_webhook WHERE pagamento_id = ?",
                decidido.id());
        assertThat(linha).containsEntry("tentativas", 1).containsEntry("situacao", "PENDENTE");
        assertThat(fila.reservarProxima(agora)).isEmpty();
        var id = jdbc.queryForObject("SELECT id FROM entregas_webhook WHERE pagamento_id = ?", UUID.class, decidido.id());
        fila.registrar(id, 204, SituacaoEntrega.ENTREGUE, null, agora);
        assertThat(jdbc.queryForObject("SELECT situacao FROM entregas_webhook WHERE id = ?", String.class, id))
                .isEqualTo("ENTREGUE");
        // Outras entregas da base (de outros testes) voltam quando a reserva vence; a entregue nunca volta.
        assertThat(drenarAte(agora.plus(Duration.ofMinutes(5)))).noneMatch(corpo -> corpo.contains(decidido.id().toString()));
    }

    @Test
    void reservasSimultaneasPegamEntregasDiferentes() throws Exception {
        var conta = conta();
        configuracoes.salvar(conta, "https://pedidos.exemplo.com/w", SEGREDO, Instant.now());
        for (int i = 0; i < 12; i++) {
            var decidido = pagamentoDecidido(conta, 1000 + i);
            new TransactionTemplate(transacoes).executeWithoutResult(status -> eventos.pagamentoDecidido(decidido));
        }
        var agora = Instant.now().plusSeconds(1);
        var largada = new CountDownLatch(1);
        var executor = Executors.newFixedThreadPool(4);
        try {
            var tarefas = new ArrayList<Future<List<UUID>>>();
            for (int t = 0; t < 4; t++) {
                tarefas.add(executor.submit((Callable<List<UUID>>) () -> {
                    largada.await();
                    var minhas = new ArrayList<UUID>();
                    for (var r = fila.reservarProxima(agora); r.isPresent(); r = fila.reservarProxima(agora)) {
                        minhas.add(r.get().id());
                    }
                    return minhas;
                }));
            }
            largada.countDown();
            var todas = new ArrayList<UUID>();
            for (var tarefa : tarefas) { todas.addAll(tarefa.get(60, TimeUnit.SECONDS)); }
            var daConta = jdbc.queryForList("SELECT id FROM entregas_webhook WHERE conta_id = ?", UUID.class, conta);
            assertThat(new HashSet<>(todas)).containsAll(daConta);
            assertThat(todas).doesNotHaveDuplicates();
        } finally {
            executor.shutdownNow();
        }
    }

    @Test
    void bancoRecusaSegredoEUrlForaDoFormato() {
        var conta = conta();
        assertThatThrownBy(() -> configuracoes.salvar(conta, "https://e.com/w", "segredo-fraco", Instant.now()))
                .isInstanceOf(DataIntegrityViolationException.class);
        assertThatThrownBy(() -> configuracoes.salvar(conta, "ftp://e.com/w", SEGREDO, Instant.now()))
                .isInstanceOf(DataIntegrityViolationException.class);
    }

    private List<String> drenarAte(Instant agora) {
        var corpos = new ArrayList<String>();
        for (var r = fila.reservarProxima(agora); r.isPresent(); r = fila.reservarProxima(agora)) {
            corpos.add(r.get().corpo());
        }
        return corpos;
    }

    private Pagamento pagamentoDecidido(UUID conta, long centavos) {
        var criado = Instant.now().truncatedTo(ChronoUnit.MICROS);
        var pendente = new Pagamento(UUID.randomUUID(), conta, new PedidoPagamento(centavos, null),
                SituacaoPagamento.PENDENTE, criado);
        jdbc.update("""
                INSERT INTO pagamentos (id, conta_id, chave_idempotencia, valor, moeda, situacao, criado_em)
                VALUES (?, ?, ?, ?, 'BRL', 'PENDENTE', now())
                """, pendente.id(), conta, "k-" + pendente.id(), pendente.pedido().valor());
        var decidido = pendente.decidir(criado.plusMillis(5));
        jdbc.update("UPDATE pagamentos SET situacao = ?, decidido_em = now() WHERE id = ?", decidido.situacao().name(),
                decidido.id());
        return decidido;
    }

    private UUID conta() {
        var id = UUID.randomUUID();
        jdbc.update("INSERT INTO contas (id, usuario, senha_hash) VALUES (?, ?, ?)", id, "webhook-" + id, "0".repeat(96));
        return id;
    }
}
