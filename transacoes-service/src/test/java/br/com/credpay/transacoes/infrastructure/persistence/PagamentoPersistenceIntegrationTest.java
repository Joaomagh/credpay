package br.com.credpay.transacoes.infrastructure.persistence;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.time.Clock;
import java.time.Instant;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.UUID;
import java.util.concurrent.Callable;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.TimeUnit;

import br.com.credpay.transacoes.application.ChaveApiRepository;
import br.com.credpay.transacoes.application.ConflitoIdempotenciaException;
import br.com.credpay.transacoes.application.PagamentoNaoEncontradoException;
import br.com.credpay.transacoes.application.Pagamentos;
import br.com.credpay.transacoes.domain.ChaveIdempotencia;
import br.com.credpay.transacoes.domain.Pagamento;
import br.com.credpay.transacoes.domain.PedidoPagamento;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.data.jpa.test.autoconfigure.DataJpaTest;
import org.springframework.boot.jdbc.test.autoconfigure.AutoConfigureTestDatabase;
import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.ComponentScan;
import org.springframework.context.annotation.FilterType;
import org.springframework.context.annotation.Import;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.annotation.DirtiesContext;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;
import org.testcontainers.junit.jupiter.Container;
import org.testcontainers.junit.jupiter.Testcontainers;
import org.testcontainers.postgresql.PostgreSQLContainer;

@DataJpaTest(showSql = false)
@AutoConfigureTestDatabase(replace = AutoConfigureTestDatabase.Replace.NONE)
@Import({PagamentoJdbcRepository.class, ChaveApiJdbcRepository.class, LedgerJdbcRepository.class, EventosWebhookJdbc.class,
        PagamentoPersistenceIntegrationTest.Relogio.class})
@Transactional(propagation = Propagation.NOT_SUPPORTED)
@DirtiesContext(classMode = DirtiesContext.ClassMode.AFTER_CLASS)
@Testcontainers
class PagamentoPersistenceIntegrationTest {

    /** O serviço real (pacote-privado) roda com transação por chamada; só o relógio vem do teste. */
    @TestConfiguration(proxyBeanMethods = false)
    @ComponentScan(basePackages = "br.com.credpay.transacoes.application", useDefaultFilters = false,
            includeFilters = @ComponentScan.Filter(type = FilterType.REGEX,
                    pattern = "br\\.com\\.credpay\\.transacoes\\.application\\.PagamentosService"))
    static class Relogio {
        @Bean
        Clock clock() { return Clock.systemUTC(); }

        /** Cota sem limite aqui; a contagem real é coberta em ContagemContaJdbcIntegrationTest. */
        @Bean
        br.com.credpay.transacoes.application.LimitesConta limites() { return (conta, recurso) -> { }; }

        @Bean
        tools.jackson.databind.ObjectMapper json() { return tools.jackson.databind.json.JsonMapper.builder().build(); }
    }

    @Container
    static final PostgreSQLContainer POSTGRES = new PostgreSQLContainer(
            "postgres@sha256:665dc7b37ac52a17e298511414c21d23ffa4e6a6ef6225b3e5d59c7afb35e994")
            .withDatabaseName("credpay_pagamentos").withUsername("test").withPassword("test");

    @DynamicPropertySource
    static void banco(DynamicPropertyRegistry registry) {
        registry.add("spring.datasource.url", POSTGRES::getJdbcUrl);
        registry.add("spring.datasource.username", POSTGRES::getUsername);
        registry.add("spring.datasource.password", POSTGRES::getPassword);
        registry.add("spring.datasource.hikari.maximum-pool-size", () -> "12");
    }

    @Autowired
    private Pagamentos pagamentos;

    @Autowired
    private ChaveApiRepository chaves;

    @Autowired
    private JdbcTemplate jdbc;

    @Test
    void dezRequisicoesSimultaneasComAMesmaChaveCriamUmPagamento() throws Exception {
        var conta = conta();
        var chave = new ChaveIdempotencia("pedido-concorrente");
        var pedido = new PedidoPagamento(5000, "pedido-concorrente");
        var largada = new CountDownLatch(1);
        var executor = Executors.newFixedThreadPool(10);
        try {
            var resultados = new ArrayList<Future<Pagamento>>();
            for (int i = 0; i < 10; i++) {
                resultados.add(executor.submit((Callable<Pagamento>) () -> {
                    largada.await();
                    return pagamentos.criar(conta, chave, pedido);
                }));
            }
            largada.countDown();
            var ids = new HashSet<UUID>();
            for (var resultado : resultados) {
                ids.add(resultado.get(30, TimeUnit.SECONDS).id());
            }

            assertThat(ids).hasSize(1);
            assertThat(jdbc.queryForObject("SELECT count(*) FROM pagamentos WHERE conta_id = ?", Integer.class, conta))
                    .isEqualTo(1);
        } finally {
            executor.shutdownNow();
        }
    }

    @Test
    void mesmaChaveComOutroValorEConflitoSemSegundaLinha() {
        var conta = conta();
        var chave = new ChaveIdempotencia("pedido-1042");
        pagamentos.criar(conta, chave, new PedidoPagamento(5000, null));

        assertThatThrownBy(() -> pagamentos.criar(conta, chave, new PedidoPagamento(5001, null)))
                .isInstanceOf(ConflitoIdempotenciaException.class);
        assertThat(jdbc.queryForObject("SELECT count(*) FROM pagamentos WHERE conta_id = ?", Integer.class, conta))
                .isEqualTo(1);
    }

    @Test
    void pagamentoGravadoVoltaIgualESoParaAPropriaConta() {
        var conta = conta();
        var criado = pagamentos.criar(conta, new ChaveIdempotencia("pedido-7"), new PedidoPagamento(123456, "pedido-7"));
        var semReferencia = pagamentos.criar(conta, new ChaveIdempotencia("pedido-8"), new PedidoPagamento(1, null));

        assertThat(pagamentos.buscar(conta, criado.id())).isEqualTo(criado);
        assertThat(pagamentos.buscar(conta, semReferencia.id())).isEqualTo(semReferencia);
        assertThat(jdbc.queryForObject("SELECT valor::text FROM pagamentos WHERE id = ?", String.class, criado.id()))
                .isEqualTo("1234.56");
        assertThatThrownBy(() -> pagamentos.buscar(conta(), criado.id()))
                .isInstanceOf(PagamentoNaoEncontradoException.class);
    }

    @Test
    void bancoRecusaValorSituacaoEChaveForaDoContrato() {
        var conta = conta();
        assertThatThrownBy(() -> inserir(conta, "k1", "0.00", "PENDENTE")).isInstanceOf(DataIntegrityViolationException.class);
        assertThatThrownBy(() -> inserir(conta, "k2", "1000000.01", "PENDENTE"))
                .isInstanceOf(DataIntegrityViolationException.class);
        assertThatThrownBy(() -> inserir(conta, "k3", "10.001", "PENDENTE"))
                .isInstanceOf(DataIntegrityViolationException.class);
        assertThatThrownBy(() -> inserir(conta, "k4", "10.00", "APROVADO"))
                .isInstanceOf(DataIntegrityViolationException.class);
        assertThatThrownBy(() -> inserir(conta, "chave com espaço", "10.00", "PENDENTE"))
                .isInstanceOf(DataIntegrityViolationException.class);
        inserir(conta, "k5", "10.00", "PENDENTE");
        assertThatThrownBy(() -> inserir(conta, "k5", "10.00", "PENDENTE"))
                .isInstanceOf(DataIntegrityViolationException.class);
    }

    @Test
    void chaveDeApiTemUmaLinhaPorContaEAAnteriorDeixaDeValer() {
        var conta = conta();
        var hashAntigo = "a".repeat(64);
        var hashNovo = "b".repeat(64);
        chaves.substituir(conta, "cp_test_AAAA", hashAntigo, Instant.parse("2026-12-11T12:00:00Z"));
        chaves.substituir(conta, "cp_test_BBBB", hashNovo, Instant.parse("2026-12-11T13:00:00Z"));

        assertThat(chaves.contaDoHash(hashAntigo)).isEmpty();
        assertThat(chaves.contaDoHash(hashNovo)).contains(conta);
        assertThat(jdbc.queryForObject("SELECT count(*) FROM chaves_api WHERE conta_id = ?", Integer.class, conta))
                .isEqualTo(1);
        assertThatThrownBy(() -> chaves.substituir(conta(), "cp_test_CCCC", hashNovo,
                Instant.parse("2026-12-11T14:00:00Z"))).isInstanceOf(DataIntegrityViolationException.class);
        assertThatThrownBy(() -> chaves.substituir(conta(), "cp_test_DDDD", "texto-da-chave",
                Instant.parse("2026-12-11T14:00:00Z"))).isInstanceOf(DataIntegrityViolationException.class);
    }

    private void inserir(UUID conta, String chave, String valor, String situacao) {
        jdbc.update("""
                INSERT INTO pagamentos (id, conta_id, chave_idempotencia, valor, moeda, situacao, criado_em)
                VALUES (?, ?, ?, CAST(? AS numeric), 'BRL', ?, now())
                """, UUID.randomUUID(), conta, chave, valor, situacao);
    }

    private UUID conta() {
        var id = UUID.randomUUID();
        jdbc.update("INSERT INTO contas (id, usuario, senha_hash) VALUES (?, ?, ?)", id, "gateway-" + id, "0".repeat(96));
        return id;
    }
}
