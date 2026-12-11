package br.com.credpay.transacoes.infrastructure.persistence;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.time.Duration;
import java.util.UUID;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.TimeUnit;

import br.com.credpay.transacoes.application.ContagemConta;
import br.com.credpay.transacoes.application.LimitesConta.Recurso;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.data.jpa.test.autoconfigure.DataJpaTest;
import org.springframework.boot.jdbc.test.autoconfigure.AutoConfigureTestDatabase;
import org.springframework.context.annotation.Import;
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
@Import(ContagemContaJdbc.class)
@Transactional(propagation = Propagation.NOT_SUPPORTED)
@DirtiesContext(classMode = DirtiesContext.ClassMode.AFTER_CLASS)
@Testcontainers
class ContagemContaJdbcIntegrationTest {

    @Container
    static final PostgreSQLContainer POSTGRES = new PostgreSQLContainer(
            "postgres@sha256:665dc7b37ac52a17e298511414c21d23ffa4e6a6ef6225b3e5d59c7afb35e994")
            .withDatabaseName("credpay_cotas").withUsername("test").withPassword("test");

    @DynamicPropertySource
    static void banco(DynamicPropertyRegistry registry) {
        registry.add("spring.datasource.url", POSTGRES::getJdbcUrl);
        registry.add("spring.datasource.username", POSTGRES::getUsername);
        registry.add("spring.datasource.password", POSTGRES::getPassword);
    }

    @Autowired
    private ContagemConta contagem;

    @Autowired
    private JdbcTemplate jdbc;

    @Autowired
    private PlatformTransactionManager transacoes;

    @Test
    void bloquearEContar_deveContarSomenteRecursoDaPropriaConta() {
        var conta = conta();
        var outra = conta();
        var cliente = cliente(conta);
        cliente(conta);
        var alheio = cliente(outra);
        cobranca(conta, cliente);
        cobranca(outra, alheio);
        pagamento(conta);
        pagamento(conta);
        pagamento(conta);
        pagamento(outra);
        var tx = new TransactionTemplate(transacoes);

        assertThat(tx.<Long>execute(status -> contagem.bloquearEContar(conta, Recurso.CLIENTES))).isEqualTo(2L);
        assertThat(tx.<Long>execute(status -> contagem.bloquearEContar(conta, Recurso.COBRANCAS))).isEqualTo(1L);
        assertThat(tx.<Long>execute(status -> contagem.bloquearEContar(conta, Recurso.PAGAMENTOS))).isEqualTo(3L);
        assertThat(tx.<Long>execute(status -> contagem.bloquearEContar(conta(), Recurso.CLIENTES))).isEqualTo(0L);
    }

    @Test
    void bloquearEContar_deveRecusarContaInexistente() {
        var tx = new TransactionTemplate(transacoes);

        assertThatThrownBy(() -> tx.executeWithoutResult(
                status -> contagem.bloquearEContar(UUID.randomUUID(), Recurso.CLIENTES)))
                .isInstanceOf(IllegalStateException.class);
    }

    @Test
    void bloquearEContar_deveEsperarEscritaConcorrenteDaMesmaContaEContarOResultado() throws Exception {
        var conta = conta();
        var travada = new CountDownLatch(1);
        var liberar = new CountDownLatch(1);
        var primeira = CompletableFuture.runAsync(() -> new TransactionTemplate(transacoes).executeWithoutResult(status -> {
            contagem.bloquearEContar(conta, Recurso.CLIENTES);
            travada.countDown();
            aguardar(liberar);
            cliente(conta);
        }));
        assertThat(travada.await(10, TimeUnit.SECONDS)).isTrue();

        var segunda = CompletableFuture.supplyAsync(() -> new TransactionTemplate(transacoes)
                .<Long>execute(status -> contagem.bloquearEContar(conta, Recurso.CLIENTES)));

        Thread.sleep(Duration.ofMillis(500));
        assertThat(segunda).isNotDone();
        liberar.countDown();
        primeira.get(10, TimeUnit.SECONDS);
        assertThat(segunda.get(10, TimeUnit.SECONDS)).isEqualTo(1L);
    }

    private static void aguardar(CountDownLatch latch) {
        try {
            if (!latch.await(10, TimeUnit.SECONDS)) {
                throw new IllegalStateException("teste não liberou a primeira transação");
            }
        } catch (InterruptedException exception) {
            Thread.currentThread().interrupt();
            throw new IllegalStateException(exception);
        }
    }

    private void pagamento(UUID conta) {
        var id = UUID.randomUUID();
        jdbc.update("""
                INSERT INTO pagamentos (id, conta_id, chave_idempotencia, valor, moeda, situacao, criado_em)
                VALUES (?, ?, ?, 50.00, 'BRL', 'PENDENTE', now())
                """, id, conta, "k-" + id);
    }

    private UUID conta() {
        var id = UUID.randomUUID();
        jdbc.update("INSERT INTO contas (id, usuario, senha_hash) VALUES (?, ?, ?)", id, "cota-" + id, "0".repeat(96));
        return id;
    }

    private UUID cliente(UUID conta) {
        var id = UUID.randomUUID();
        jdbc.update("INSERT INTO clientes (id, conta_id, nome) VALUES (?, ?, ?)", id, conta, "Cliente Exemplo");
        return id;
    }

    private void cobranca(UUID conta, UUID cliente) {
        jdbc.update("""
                INSERT INTO cobrancas (id, conta_id, chave, cliente_id, descricao, valor, moeda, vencimento, criada_em)
                VALUES (?, ?, ?, ?, 'Serviço mensal', 250, 'BRL', DATE '2026-12-10', now())
                """, UUID.randomUUID(), conta, UUID.randomUUID(), cliente);
    }
}
