package br.com.credpay.transacoes.infrastructure.persistence;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.math.BigDecimal;
import java.time.Clock;
import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import java.util.concurrent.Callable;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.TimeUnit;

import br.com.credpay.transacoes.application.FilaPagamentos;
import br.com.credpay.transacoes.application.LedgerRepository;
import br.com.credpay.transacoes.application.Pagamentos;
import br.com.credpay.transacoes.application.ProcessamentoPagamentos;
import br.com.credpay.transacoes.domain.ChaveIdempotencia;
import br.com.credpay.transacoes.domain.ContaLedger;
import br.com.credpay.transacoes.domain.LancamentoLedger;
import br.com.credpay.transacoes.domain.Pagamento;
import br.com.credpay.transacoes.domain.PedidoPagamento;
import br.com.credpay.transacoes.domain.SituacaoPagamento;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.data.jpa.test.autoconfigure.DataJpaTest;
import org.springframework.boot.jdbc.test.autoconfigure.AutoConfigureTestDatabase;
import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.ComponentScan;
import org.springframework.context.annotation.FilterType;
import org.springframework.context.annotation.Import;
import org.springframework.dao.DataAccessException;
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

@DataJpaTest(showSql = false)
@AutoConfigureTestDatabase(replace = AutoConfigureTestDatabase.Replace.NONE)
@Import({PagamentoJdbcRepository.class, LedgerJdbcRepository.class, EventosWebhookJdbc.class,
        ProcessamentoPagamentosIntegrationTest.Servicos.class})
@Transactional(propagation = Propagation.NOT_SUPPORTED)
@DirtiesContext(classMode = DirtiesContext.ClassMode.AFTER_CLASS)
@Testcontainers
class ProcessamentoPagamentosIntegrationTest {

    /** Serviços reais da aplicação, cada chamada na própria transação; só o relógio vem do teste. */
    @TestConfiguration(proxyBeanMethods = false)
    @ComponentScan(basePackages = "br.com.credpay.transacoes.application", useDefaultFilters = false,
            includeFilters = @ComponentScan.Filter(type = FilterType.REGEX, pattern =
                    "br\\.com\\.credpay\\.transacoes\\.application\\.(PagamentosService|ProcessamentoPagamentos)"))
    static class Servicos {
        @Bean
        Clock clock() { return Clock.systemUTC(); }

        @Bean
        tools.jackson.databind.ObjectMapper json() { return tools.jackson.databind.json.JsonMapper.builder().build(); }

        /** Cota sem limite aqui; a contagem real é coberta em ContagemContaJdbcIntegrationTest. */
        @Bean
        br.com.credpay.transacoes.application.LimitesConta limites() { return (conta, recurso) -> { }; }
    }

    @Container
    static final PostgreSQLContainer POSTGRES = new PostgreSQLContainer(
            "postgres@sha256:665dc7b37ac52a17e298511414c21d23ffa4e6a6ef6225b3e5d59c7afb35e994")
            .withDatabaseName("credpay_ledger").withUsername("test").withPassword("test");

    @DynamicPropertySource
    static void banco(DynamicPropertyRegistry registry) {
        registry.add("spring.datasource.url", POSTGRES::getJdbcUrl);
        registry.add("spring.datasource.username", POSTGRES::getUsername);
        registry.add("spring.datasource.password", POSTGRES::getPassword);
        registry.add("spring.datasource.hikari.maximum-pool-size", () -> "10");
    }

    @Autowired
    private Pagamentos pagamentos;

    @Autowired
    private ProcessamentoPagamentos processamento;

    @Autowired
    private FilaPagamentos fila;

    @Autowired
    private LedgerRepository ledger;

    @Autowired
    private JdbcTemplate jdbc;

    @Autowired
    private PlatformTransactionManager transacoes;

    @Test
    void processadoresConcorrentesDecidemCadaPagamentoUmaVezEOLedgerFecha() throws Exception {
        var conta = conta();
        for (int i = 0; i < 30; i++) {
            pagamentos.criar(conta, new ChaveIdempotencia("pedido-" + i),
                    new PedidoPagamento(i < 20 ? 10_000 + i : 100_001 + i, null));
        }
        var largada = new CountDownLatch(1);
        var executor = Executors.newFixedThreadPool(6);
        try {
            var tarefas = new ArrayList<Future<Integer>>();
            for (int t = 0; t < 6; t++) {
                tarefas.add(executor.submit((Callable<Integer>) () -> {
                    largada.await();
                    int feitos = 0;
                    while (processamento.processarProximo()) { feitos++; }
                    return feitos;
                }));
            }
            largada.countDown();
            int total = 0;
            for (var tarefa : tarefas) { total += tarefa.get(60, TimeUnit.SECONDS); }
            assertThat(total).isGreaterThanOrEqualTo(30);
        } finally {
            executor.shutdownNow();
        }

        assertThat(contarPorSituacao(conta, "APROVADO")).isEqualTo(20);
        assertThat(contarPorSituacao(conta, "RECUSADO")).isEqualTo(10);
        assertThat(contarPorSituacao(conta, "PENDENTE")).isZero();
        assertThat(jdbc.queryForObject("SELECT count(*) FROM transacoes_ledger WHERE conta_id = ?", Integer.class, conta))
                .isEqualTo(20);
        assertThat(jdbc.queryForObject("""
                SELECT count(*) FROM pagamentos p
                WHERE p.conta_id = ? AND p.situacao = 'RECUSADO'
                  AND EXISTS (SELECT 1 FROM transacoes_ledger t WHERE t.pagamento_id = p.id)
                """, Integer.class, conta)).isZero();
        assertThat(jdbc.queryForObject("""
                SELECT count(*) FROM (
                    SELECT transacao_id FROM lancamentos WHERE conta_id = ?
                    GROUP BY transacao_id HAVING sum(debito) <> sum(credito)) desbalanceadas
                """, Integer.class, conta)).isZero();
        assertThat(jdbc.queryForObject("""
                SELECT sum(credito) - sum(debito) FROM lancamentos WHERE conta_id = ? AND conta_ledger = 'LOJISTA_A_RECEBER'
                """, BigDecimal.class, conta)).isEqualByComparingTo(jdbc.queryForObject(
                "SELECT sum(valor) FROM pagamentos WHERE conta_id = ? AND situacao = 'APROVADO'", BigDecimal.class, conta));
    }

    @Test
    void decisaoVoltaNaConsultaComInstante() {
        var conta = conta();
        var criado = pagamentos.criar(conta, new ChaveIdempotencia("consulta"), new PedidoPagamento(5000, "consulta"));
        while (processamento.processarProximo()) { /* esvazia a fila */ }

        var consultado = pagamentos.buscar(conta, criado.id());

        assertThat(consultado.situacao()).isEqualTo(SituacaoPagamento.APROVADO);
        assertThat(consultado.decididoEm()).isNotNull().isAfterOrEqualTo(criado.criadoEm());
        assertThat(pagamentos.criar(conta, new ChaveIdempotencia("consulta"), new PedidoPagamento(5000, "consulta")))
                .isEqualTo(consultado);
    }

    @Test
    void segundaAprovacaoDoMesmoPagamentoERecusadaPeloBanco() {
        var conta = conta();
        var criado = pagamentos.criar(conta, new ChaveIdempotencia("repetida"), new PedidoPagamento(5000, null));
        while (processamento.processarProximo()) { /* esvazia a fila */ }
        var linhas = List.of(LancamentoLedger.debito(ContaLedger.PAGADORES_EXTERNOS, new BigDecimal("50.00")),
                LancamentoLedger.credito(ContaLedger.LOJISTA_A_RECEBER, new BigDecimal("50.00")));

        assertThatThrownBy(() -> new TransactionTemplate(transacoes).executeWithoutResult(status ->
                ledger.lancarAprovacao(conta, criado.id(), linhas, Instant.now())))
                .isInstanceOf(DataIntegrityViolationException.class);
        assertThat(jdbc.queryForObject("SELECT count(*) FROM lancamentos WHERE conta_id = ?", Integer.class, conta))
                .isEqualTo(2);
    }

    @Test
    void decisaoSoGravaPagamentoPendente() {
        var conta = conta();
        var criado = pagamentos.criar(conta, new ChaveIdempotencia("decidido"), new PedidoPagamento(5000, null));
        while (processamento.processarProximo()) { /* esvazia a fila */ }

        assertThatThrownBy(() -> new TransactionTemplate(transacoes).executeWithoutResult(status ->
                fila.registrarDecisao(criado.decidir(Instant.now()))))
                .isInstanceOf(IllegalStateException.class);
    }

    @Test
    void bancoRecusaLancamentosQueNaoFechamEEdicaoDoLedger() {
        var conta = conta();
        var criado = pagamentos.criar(conta, new ChaveIdempotencia("desbalanceado"), new PedidoPagamento(5000, null));
        jdbc.update("UPDATE pagamentos SET situacao = 'APROVADO', decidido_em = now() WHERE id = ?", criado.id());

        assertThatThrownBy(() -> new TransactionTemplate(transacoes).executeWithoutResult(status ->
                ledger.lancarAprovacao(conta, criado.id(), List.of(
                        LancamentoLedger.debito(ContaLedger.PAGADORES_EXTERNOS, new BigDecimal("50.00")),
                        LancamentoLedger.credito(ContaLedger.LOJISTA_A_RECEBER, new BigDecimal("49.99"))),
                        Instant.now()))).isInstanceOf(DataAccessException.class);
        assertThat(jdbc.queryForObject("SELECT count(*) FROM transacoes_ledger WHERE conta_id = ?", Integer.class, conta))
                .isZero();

        new TransactionTemplate(transacoes).executeWithoutResult(status -> ledger.lancarAprovacao(conta, criado.id(),
                List.of(LancamentoLedger.debito(ContaLedger.PAGADORES_EXTERNOS, new BigDecimal("50.00")),
                        LancamentoLedger.credito(ContaLedger.LOJISTA_A_RECEBER, new BigDecimal("50.00"))),
                Instant.now()));
        assertThatThrownBy(() -> jdbc.update("UPDATE lancamentos SET credito = 0.01 WHERE conta_id = ? AND credito > 0",
                conta)).isInstanceOf(DataAccessException.class);
        assertThatThrownBy(() -> jdbc.update("UPDATE transacoes_ledger SET criada_em = now() WHERE conta_id = ?", conta))
                .isInstanceOf(DataAccessException.class);
        assertThatThrownBy(() -> jdbc.update(
                "UPDATE pagamentos SET situacao = 'PENDENTE', decidido_em = now() WHERE id = ?", criado.id()))
                .isInstanceOf(DataIntegrityViolationException.class);
    }

    @Test
    void estornosSimultaneosDoMesmoPagamentoGeramUmEstornoQueZeraOSaldoEAvisaUmaVez() throws Exception {
        var conta = conta();
        jdbc.update("INSERT INTO webhooks_conta (conta_id, url, segredo, atualizado_em) VALUES (?, ?, ?, now())",
                conta, "https://pedidos.exemplo.com/w", "whsec_" + "s".repeat(43));
        var criado = pagamentos.criar(conta, new ChaveIdempotencia("estorno"), new PedidoPagamento(7550, null));
        while (processamento.processarProximo()) { /* esvazia a fila */ }
        var largada = new CountDownLatch(1);
        var executor = Executors.newFixedThreadPool(6);
        var resultados = new ArrayList<Pagamento>();
        try {
            var tarefas = new ArrayList<Future<Pagamento>>();
            for (int t = 0; t < 6; t++) {
                tarefas.add(executor.submit((Callable<Pagamento>) () -> {
                    largada.await();
                    return pagamentos.estornar(conta, criado.id());
                }));
            }
            largada.countDown();
            for (var tarefa : tarefas) { resultados.add(tarefa.get(60, TimeUnit.SECONDS)); }
        } finally {
            executor.shutdownNow();
        }

        assertThat(resultados).allSatisfy(r -> assertThat(r.situacao()).isEqualTo(SituacaoPagamento.ESTORNADO));
        assertThat(resultados).extracting(Pagamento::estornadoEm).containsOnly(resultados.get(0).estornadoEm());
        assertThat(pagamentos.buscar(conta, criado.id()).estornadoEm()).isEqualTo(resultados.get(0).estornadoEm());
        assertThat(jdbc.queryForList("SELECT tipo FROM transacoes_ledger WHERE pagamento_id = ? ORDER BY tipo",
                String.class, criado.id())).containsExactly("APROVACAO", "ESTORNO");
        assertThat(jdbc.queryForObject("""
                SELECT sum(credito) - sum(debito) FROM lancamentos WHERE conta_id = ? AND conta_ledger = 'LOJISTA_A_RECEBER'
                """, BigDecimal.class, conta)).isEqualByComparingTo(BigDecimal.ZERO);
        assertThat(jdbc.queryForList("SELECT evento FROM entregas_webhook WHERE pagamento_id = ? ORDER BY evento",
                String.class, criado.id())).containsExactly("pagamento.aprovado", "pagamento.estornado");
    }

    @Test
    void bancoRecusaEstornoSemInstanteOuAntesDaDecisaoESegundoEstornoNoLedger() {
        var conta = conta();
        var criado = pagamentos.criar(conta, new ChaveIdempotencia("guarda"), new PedidoPagamento(5000, null));
        while (processamento.processarProximo()) { /* esvazia a fila */ }

        assertThatThrownBy(() -> jdbc.update("UPDATE pagamentos SET situacao = 'ESTORNADO' WHERE id = ?", criado.id()))
                .isInstanceOf(DataIntegrityViolationException.class);
        assertThatThrownBy(() -> jdbc.update("""
                UPDATE pagamentos SET situacao = 'ESTORNADO', estornado_em = decidido_em - interval '1 second' WHERE id = ?
                """, criado.id())).isInstanceOf(DataIntegrityViolationException.class);
        pagamentos.estornar(conta, criado.id());
        var linhas = List.of(LancamentoLedger.debito(ContaLedger.LOJISTA_A_RECEBER, new BigDecimal("50.00")),
                LancamentoLedger.credito(ContaLedger.PAGADORES_EXTERNOS, new BigDecimal("50.00")));
        assertThatThrownBy(() -> new TransactionTemplate(transacoes).executeWithoutResult(status ->
                ledger.lancarEstorno(conta, criado.id(), linhas, Instant.now())))
                .isInstanceOf(DataIntegrityViolationException.class);
    }

    private int contarPorSituacao(UUID conta, String situacao) {
        return jdbc.queryForObject("SELECT count(*) FROM pagamentos WHERE conta_id = ? AND situacao = ?",
                Integer.class, conta, situacao);
    }

    private UUID conta() {
        var id = UUID.randomUUID();
        jdbc.update("INSERT INTO contas (id, usuario, senha_hash) VALUES (?, ?, ?)", id, "ledger-" + id, "0".repeat(96));
        return id;
    }
}
