package br.com.credpay.transacoes.infrastructure.persistence;

import static org.assertj.core.api.Assertions.assertThat;

import java.time.Instant;
import java.time.OffsetDateTime;
import java.time.ZoneOffset;
import java.util.UUID;

import br.com.credpay.transacoes.application.AtividadeContas;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.data.jpa.test.autoconfigure.DataJpaTest;
import org.springframework.boot.jdbc.test.autoconfigure.AutoConfigureTestDatabase;
import org.springframework.context.annotation.Import;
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
@Import(AtividadeContasJdbc.class)
@Transactional(propagation = Propagation.NOT_SUPPORTED)
@DirtiesContext(classMode = DirtiesContext.ClassMode.AFTER_CLASS)
@Testcontainers
class AtividadeContasJdbcIntegrationTest {

    private static final Instant LIMITE = Instant.parse("2026-11-27T12:00:00Z");

    @Container
    static final PostgreSQLContainer POSTGRES = new PostgreSQLContainer(
            "postgres@sha256:665dc7b37ac52a17e298511414c21d23ffa4e6a6ef6225b3e5d59c7afb35e994")
            .withDatabaseName("credpay_expurgo").withUsername("test").withPassword("test");

    @DynamicPropertySource
    static void banco(DynamicPropertyRegistry registry) {
        registry.add("spring.datasource.url", POSTGRES::getJdbcUrl);
        registry.add("spring.datasource.username", POSTGRES::getUsername);
        registry.add("spring.datasource.password", POSTGRES::getPassword);
    }

    @Autowired
    private AtividadeContas atividade;

    @Autowired
    private JdbcTemplate jdbc;

    @Test
    void migrar_deveIniciarContasComUltimoAcessoPreenchido() {
        var conta = UUID.randomUUID();
        jdbc.update("INSERT INTO contas (id, usuario, senha_hash) VALUES (?, ?, ?)", conta, "nova-" + conta, "0".repeat(96));

        assertThat(ultimoAcesso(conta)).isNotNull();
    }

    @Test
    void registrarAcesso_deveSomenteAvancarNoTempo() {
        var conta = conta(Instant.parse("2026-12-01T10:00:00Z"));

        atividade.registrarAcesso(conta, Instant.parse("2026-12-04T10:00:00Z"));
        atividade.registrarAcesso(conta, Instant.parse("2026-12-02T10:00:00Z"));

        assertThat(ultimoAcesso(conta)).isEqualTo(Instant.parse("2026-12-04T10:00:00Z"));
    }

    @Test
    void expurgar_deveRemoverFisicamenteContaInativaComTudoQueLhePertence_ePreservarAsDemais() {
        var inativa = conta(LIMITE.minusSeconds(1));
        var cliente = cliente(inativa);
        var cobranca = cobranca(inativa, cliente);
        jdbc.update("""
                INSERT INTO recebimentos (cobranca_id, conta_id, autor_conta_id, data_recebimento, registrado_em)
                VALUES (?, ?, ?, DATE '2026-11-20', TIMESTAMPTZ '2026-11-20 12:00:00+00')
                """, cobranca, inativa, inativa);
        jdbc.update("""
                INSERT INTO cancelamentos (cobranca_id, conta_id, autor_conta_id, cancelada_em)
                VALUES (?, ?, ?, TIMESTAMPTZ '2026-11-21 12:00:00+00')
                """, cobranca(inativa, cliente), inativa, inativa);
        jdbc.update("INSERT INTO identidades_externas (emissor, sujeito, conta_id) VALUES (?, ?, ?)",
                "https://accounts.google.com", "sujeito-" + inativa, inativa);
        jdbc.update("INSERT INTO chaves_api (conta_id, prefixo, hash, criada_em) VALUES (?, 'cp_test_AAAA', ?, now())",
                inativa, "c".repeat(64));
        var pagamento = UUID.randomUUID();
        var transacaoLedger = UUID.randomUUID();
        jdbc.update("""
                INSERT INTO pagamentos (id, conta_id, chave_idempotencia, valor, moeda, situacao, criado_em, decidido_em)
                VALUES (?, ?, 'pedido-1', 50.00, 'BRL', 'APROVADO', now(), now())
                """, pagamento, inativa);
        jdbc.update("INSERT INTO transacoes_ledger (id, conta_id, pagamento_id, tipo, criada_em) VALUES (?, ?, ?, 'APROVACAO', now())",
                transacaoLedger, inativa, pagamento);
        jdbc.update("""
                INSERT INTO lancamentos (transacao_id, conta_id, conta_ledger, debito, credito)
                VALUES (?, ?, 'PAGADORES_EXTERNOS', 50.00, 0.00), (?, ?, 'LOJISTA_A_RECEBER', 0.00, 50.00)
                """, transacaoLedger, inativa, transacaoLedger, inativa);
        jdbc.update("INSERT INTO webhooks_conta (conta_id, url, segredo, atualizado_em) VALUES (?, 'https://e.com/w', ?, now())",
                inativa, "whsec_" + "s".repeat(43));
        jdbc.update("""
                INSERT INTO entregas_webhook (id, conta_id, pagamento_id, evento, corpo, situacao, tentativas,
                                              proxima_tentativa_em, criada_em, atualizada_em)
                VALUES (?, ?, ?, 'pagamento.aprovado', '{}', 'PENDENTE', 0, now(), now(), now())
                """, UUID.randomUUID(), inativa, pagamento);
        var ativa = conta(LIMITE.plusSeconds(1));
        var clienteAtivo = cliente(ativa);
        cobranca(ativa, clienteAtivo);
        var legada = conta(LIMITE.minusSeconds(3600));
        jdbc.update("INSERT INTO transacoes (id, valor, moeda, status, conta_id) VALUES (?, 10.00, 'BRL', 'PENDENTE', ?)",
                UUID.randomUUID(), legada);

        assertThat(atividade.expurgarInativasAntesDe(LIMITE, 50)).isEqualTo(1);

        assertThat(contar("contas", "id", inativa)).isZero();
        assertThat(contar("clientes", "conta_id", inativa)).isZero();
        assertThat(contar("cobrancas", "conta_id", inativa)).isZero();
        assertThat(contar("recebimentos", "conta_id", inativa)).isZero();
        assertThat(contar("cancelamentos", "conta_id", inativa)).isZero();
        assertThat(contar("identidades_externas", "conta_id", inativa)).isZero();
        assertThat(contar("chaves_api", "conta_id", inativa)).isZero();
        assertThat(contar("pagamentos", "conta_id", inativa)).isZero();
        assertThat(contar("transacoes_ledger", "conta_id", inativa)).isZero();
        assertThat(contar("lancamentos", "conta_id", inativa)).isZero();
        assertThat(contar("webhooks_conta", "conta_id", inativa)).isZero();
        assertThat(contar("entregas_webhook", "conta_id", inativa)).isZero();
        assertThat(contar("contas", "id", ativa)).isEqualTo(1);
        assertThat(contar("clientes", "conta_id", ativa)).isEqualTo(1);
        assertThat(contar("cobrancas", "conta_id", ativa)).isEqualTo(1);
        assertThat(contar("contas", "id", legada)).isEqualTo(1);
    }

    @Test
    void expurgar_deveRespeitarOLote_eDeixarORestanteParaAProximaRodada() {
        var limite = Instant.parse("2020-01-01T00:00:00Z");
        conta(limite.minusSeconds(30));
        conta(limite.minusSeconds(20));
        conta(limite.minusSeconds(10));

        assertThat(atividade.expurgarInativasAntesDe(limite, 2)).isEqualTo(2);
        assertThat(atividade.expurgarInativasAntesDe(limite, 2)).isEqualTo(1);
        assertThat(atividade.expurgarInativasAntesDe(limite, 2)).isZero();
    }

    private UUID conta(Instant ultimoAcesso) {
        var id = UUID.randomUUID();
        jdbc.update("INSERT INTO contas (id, usuario, senha_hash, ultimo_acesso) VALUES (?, ?, ?, ?)",
                id, "expurgo-" + id, "0".repeat(96), OffsetDateTime.ofInstant(ultimoAcesso, ZoneOffset.UTC));
        return id;
    }

    private UUID cliente(UUID conta) {
        var id = UUID.randomUUID();
        jdbc.update("INSERT INTO clientes (id, conta_id, nome) VALUES (?, ?, ?)", id, conta, "Cliente Exemplo");
        return id;
    }

    private UUID cobranca(UUID conta, UUID cliente) {
        var id = UUID.randomUUID();
        jdbc.update("""
                INSERT INTO cobrancas (id, conta_id, chave, cliente_id, descricao, valor, moeda, vencimento, criada_em)
                VALUES (?, ?, ?, ?, 'Serviço mensal', 250, 'BRL', DATE '2026-11-10', TIMESTAMPTZ '2026-11-01 12:00:00+00')
                """, id, conta, UUID.randomUUID(), cliente);
        return id;
    }

    private Instant ultimoAcesso(UUID conta) {
        return jdbc.queryForObject("SELECT ultimo_acesso FROM contas WHERE id = ?", OffsetDateTime.class, conta)
                .toInstant();
    }

    private int contar(String tabela, String coluna, UUID conta) {
        var sql = switch (tabela + "." + coluna) {
            case "contas.id" -> "SELECT count(*) FROM contas WHERE id = ?";
            case "clientes.conta_id" -> "SELECT count(*) FROM clientes WHERE conta_id = ?";
            case "cobrancas.conta_id" -> "SELECT count(*) FROM cobrancas WHERE conta_id = ?";
            case "recebimentos.conta_id" -> "SELECT count(*) FROM recebimentos WHERE conta_id = ?";
            case "cancelamentos.conta_id" -> "SELECT count(*) FROM cancelamentos WHERE conta_id = ?";
            case "identidades_externas.conta_id" -> "SELECT count(*) FROM identidades_externas WHERE conta_id = ?";
            case "chaves_api.conta_id" -> "SELECT count(*) FROM chaves_api WHERE conta_id = ?";
            case "pagamentos.conta_id" -> "SELECT count(*) FROM pagamentos WHERE conta_id = ?";
            case "transacoes_ledger.conta_id" -> "SELECT count(*) FROM transacoes_ledger WHERE conta_id = ?";
            case "lancamentos.conta_id" -> "SELECT count(*) FROM lancamentos WHERE conta_id = ?";
            case "webhooks_conta.conta_id" -> "SELECT count(*) FROM webhooks_conta WHERE conta_id = ?";
            case "entregas_webhook.conta_id" -> "SELECT count(*) FROM entregas_webhook WHERE conta_id = ?";
            default -> throw new IllegalArgumentException(tabela);
        };
        return jdbc.queryForObject(sql, Integer.class, conta);
    }
}
