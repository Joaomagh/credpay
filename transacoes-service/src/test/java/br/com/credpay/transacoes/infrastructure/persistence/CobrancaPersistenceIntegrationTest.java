package br.com.credpay.transacoes.infrastructure.persistence;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatCode;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.Mockito.when;

import java.math.BigDecimal;
import java.sql.SQLException;
import java.time.Clock;
import java.time.Instant;
import java.time.LocalDate;
import java.util.UUID;
import java.util.List;
import java.util.Comparator;
import java.util.concurrent.Callable;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.Executors;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.Future;
import java.util.concurrent.locks.LockSupport;

import br.com.credpay.transacoes.application.Cobrancas;
import br.com.credpay.transacoes.application.ClienteNaoEncontradoException;
import br.com.credpay.transacoes.application.ConflitoIdempotenciaException;
import br.com.credpay.transacoes.application.CobrancaNaoEncontradaException;
import br.com.credpay.transacoes.application.ConflitoRecebimentoException;
import br.com.credpay.transacoes.application.CobrancaCanceladaException;
import br.com.credpay.transacoes.application.CobrancaJaRecebidaException;
import br.com.credpay.transacoes.domain.Cobranca;
import br.com.credpay.transacoes.domain.PedidoCobranca;
import br.com.credpay.transacoes.domain.SituacaoCobranca;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.dao.DataAccessException;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.annotation.DirtiesContext;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.TransactionDefinition;
import org.springframework.transaction.support.TransactionTemplate;
import org.testcontainers.junit.jupiter.Container;
import org.testcontainers.junit.jupiter.Testcontainers;
import org.testcontainers.postgresql.PostgreSQLContainer;

@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.NONE,
        properties = "spring.jdbc.template.query-timeout=5s")
@DirtiesContext(classMode = DirtiesContext.ClassMode.AFTER_CLASS)
@Testcontainers
class CobrancaPersistenceIntegrationTest {
    @Container
    static final PostgreSQLContainer POSTGRES = new PostgreSQLContainer(
            "postgres@sha256:665dc7b37ac52a17e298511414c21d23ffa4e6a6ef6225b3e5d59c7afb35e994")
            .withDatabaseName("credpay_cobrancas").withUsername("test").withPassword("test");

    @DynamicPropertySource
    static void banco(DynamicPropertyRegistry registry) {
        registry.add("spring.datasource.url", POSTGRES::getJdbcUrl);
        registry.add("spring.datasource.username", POSTGRES::getUsername);
        registry.add("spring.datasource.password", POSTGRES::getPassword);
    }

    @Autowired
    private Cobrancas service;
    @Autowired
    private JdbcTemplate jdbc;
    @Autowired
    private PlatformTransactionManager transacoes;
    @MockitoBean(name = "clock")
    private Clock relogio;
    private UUID conta;
    private UUID outra;
    private UUID cliente;
    private UUID alheio;

    @BeforeEach
    void preparar() {
        when(relogio.instant()).thenReturn(Instant.parse("2026-11-27T18:00:00.123456789Z"));
        conta = conta();
        outra = conta();
        cliente = cliente(conta);
        alheio = cliente(outra);
    }

    @Test
    void criar_deveComitarValorExatoEVinculoSemGerarTransacaoFicticia() {
        assertThatCode(() -> {
            var chave = UUID.randomUUID();
            var cobranca = service.criar(conta, chave, pedido(cliente));
            assertThat(jdbc.queryForObject("SELECT id FROM cobrancas WHERE conta_id = ? AND chave = ?",
                    UUID.class, conta, chave)).isEqualTo(cobranca.id());
            assertThat(jdbc.queryForObject("SELECT valor FROM cobrancas WHERE id = ?", BigDecimal.class, cobranca.id()))
                    .isEqualByComparingTo("250.00");
            assertThat(jdbc.queryForObject("SELECT count(*) FROM transacoes", Integer.class)).isZero();
            assertThat(jdbc.queryForObject("SELECT count(*) FROM outbox_eventos", Integer.class)).isZero();
        }).doesNotThrowAnyException();
    }

    @Test
    void repetir_deveRetornarRegistroPersistidoInclusiveInstanteOriginal() {
        var chave = UUID.randomUUID();
        var original = service.criar(conta, chave, pedido(cliente));
        assertThat(service.criar(conta, chave, pedido(cliente))).isEqualTo(original);
        assertThatCode(() -> assertThat(contagem()).isEqualTo(1)).doesNotThrowAnyException();
    }

    @Test
    void conflito_devePreservarRegistroOriginal() {
        var chave = UUID.randomUUID();
        var original = service.criar(conta, chave, pedido(cliente));
        var diferente = new PedidoCobranca(cliente, "Outro serviço", BigDecimal.TEN, "BRL", LocalDate.of(2026, 12, 10));
        assertThatThrownBy(() -> service.criar(conta, chave, diferente)).isInstanceOf(ConflitoIdempotenciaException.class);
        assertThat(service.criar(conta, chave, pedido(cliente))).isEqualTo(original);
    }

    @Test
    void mesmaChave_deveSerIndependentePorConta() {
        var chave = UUID.randomUUID();
        var a = service.criar(conta, chave, pedido(cliente));
        var b = service.criar(outra, chave, pedido(alheio));
        assertThat(a.id()).isNotEqualTo(b.id());
        assertThatCode(() -> assertThat(contagem()).isEqualTo(1)).doesNotThrowAnyException();
    }

    @Test
    void clienteAlheioOuInexistente_deveSerRecusadoAntesDeGravar() {
        assertThatThrownBy(() -> service.criar(conta, UUID.randomUUID(), pedido(alheio)))
                .isInstanceOf(ClienteNaoEncontradoException.class);
        assertThatThrownBy(() -> service.criar(conta, UUID.randomUUID(), pedido(UUID.randomUUID())))
                .isInstanceOf(ClienteNaoEncontradoException.class);
    }

    @Test
    void chamadasConcorrentes_deveCriarUmaCobrancaParaChaveCompartilhada() throws Exception {
        var chave = UUID.randomUUID();
        var prontos = new CountDownLatch(2);
        var iniciar = new CountDownLatch(1);
        Callable<Cobranca> criar = () -> {
            prontos.countDown();
            if (!iniciar.await(10, TimeUnit.SECONDS)) { throw new IllegalStateException("barreira não liberada"); }
            return service.criar(conta, chave, pedido(cliente));
        };
        try (var executor = Executors.newFixedThreadPool(2)) {
            var a = executor.submit(criar);
            var b = executor.submit(criar);
            try { assertThat(prontos.await(10, TimeUnit.SECONDS)).isTrue(); }
            finally { iniciar.countDown(); }
            assertThat(a.get(15, TimeUnit.SECONDS)).isEqualTo(b.get(15, TimeUnit.SECONDS));
            assertThatCode(() -> assertThat(contagem()).isEqualTo(1)).doesNotThrowAnyException();
        }
    }

    @Test
    void rollback_deveDesfazerCobrancaEChaveNoMesmoCommit() {
        new TransactionTemplate(transacoes).executeWithoutResult(status -> {
            service.criar(conta, UUID.randomUUID(), pedido(cliente));
            status.setRollbackOnly();
        });
        assertThatCode(() -> assertThat(contagem()).isZero()).doesNotThrowAnyException();
    }

    @Test
    void banco_deveRecusarClienteDeOutraContaEChaveDuplicada() {
        estadoSql("23503", () -> inserirDireto(conta, UUID.randomUUID(), alheio, "12.00", "BRL", "Serviço", "2026-12-10"));
        var chave = UUID.randomUUID();
        assertThatCode(() -> inserirDireto(conta, chave, cliente, "12.00", "BRL", "Serviço", "2026-12-10"))
                .doesNotThrowAnyException();
        estadoSql("23505", () -> inserirDireto(conta, chave, cliente, "12.00", "BRL", "Serviço", "2026-12-10"));
    }

    @Test
    void banco_deveRecusarPrecisaoInvalidaSemCoercaoEOutrosCamposInvalidos() {
        for (var valor : new String[] {"0", "-1", "1.001", "100000000000000000", "NaN", "Infinity", "-Infinity"}) {
            estadoSql("23514", () -> inserirDireto(conta, UUID.randomUUID(), cliente, valor, "BRL", "Serviço", "2026-12-10"));
        }
        estadoSql("23514", () -> inserirDireto(conta, UUID.randomUUID(), cliente, "12", "USD", "Serviço", "2026-12-10"));
        estadoSql("23514", () -> inserirDireto(conta, UUID.randomUUID(), cliente, "12", "BRL", " ", "2026-12-10"));
        estadoSql("23514", () -> inserirDireto(conta, UUID.randomUUID(), cliente, "12", "BRL", "Serviço", "infinity"));
        assertThatCode(() -> inserirDireto(conta, UUID.randomUUID(), cliente, "10.000", "BRL", "Serviço", "2026-12-10"))
                .doesNotThrowAnyException();
    }

    @Test
    void consulta_deveLerNomeValorExatoEContaCorretaSemRecebimento() {
        var criada = service.criar(conta, UUID.randomUUID(), new PedidoCobranca(cliente, "Serviço exato",
                new BigDecimal("12345678901234567.89"), "BRL", LocalDate.of(2026, 11, 27)));
        var resultado = service.buscar(conta, criada.id());
        assertThat(resultado.clienteNome()).isEqualTo("Cliente Exemplo");
        assertThat(resultado.valor()).isEqualByComparingTo("12345678901234567.89");
        assertThat(resultado.situacao()).isEqualTo(SituacaoCobranca.ABERTA);
        assertThat(resultado.recebimento()).isNull();
    }

    @Test
    void consulta_deveIsolarDetalheEListaDeDuasContas() {
        var criada = service.criar(conta, UUID.randomUUID(), pedido(cliente));
        service.criar(outra, UUID.randomUUID(), pedido(alheio));
        assertThatThrownBy(() -> service.buscar(outra, criada.id()))
                .isInstanceOf(CobrancaNaoEncontradaException.class).hasMessage("cobrança não encontrada");
        assertThatThrownBy(() -> service.buscar(outra, UUID.randomUUID()))
                .isInstanceOf(CobrancaNaoEncontradaException.class).hasMessage("cobrança não encontrada");
        assertThat(service.listar(conta, 20, null, SituacaoCobranca.ABERTA).itens())
                .extracting(Cobrancas.Resultado::id).containsExactly(criada.id());
    }

    @Test
    void consulta_devePaginarSemDuplicarOuPularRegistroPorUuid() {
        var a = service.criar(conta, UUID.randomUUID(), pedido(cliente));
        var b = service.criar(conta, UUID.randomUUID(), pedido(cliente));
        var ordenados = List.of(a.id(), b.id()).stream().sorted(Comparator.comparing(UUID::toString)).toList();
        var primeira = service.listar(conta, 1, null, SituacaoCobranca.ABERTA);
        assertThat(primeira.itens()).extracting(Cobrancas.Resultado::id).containsExactly(ordenados.getFirst());
        assertThat(primeira.proximo()).isEqualTo(ordenados.getFirst());
        var segunda = service.listar(conta, 1, primeira.proximo(), SituacaoCobranca.ABERTA);
        assertThat(segunda.itens()).extracting(Cobrancas.Resultado::id).containsExactly(ordenados.getLast());
        assertThat(segunda.proximo()).isNull();
    }

    @Test
    void consulta_deveListarPorVencimentoComAtrasadasPrimeiroEPaginarSemDuplicarOuPular() {
        // Criadas fora de ordem: a lista mostra primeiro o que está atrasado há mais tempo, depois o que vence antes.
        var depois = criarCom(conta, cliente, "10.00", "2026-12-20");
        var atrasada = criarCom(conta, cliente, "20.00", "2026-11-10");
        var amanha = criarCom(conta, cliente, "30.00", "2026-11-28");
        var mesmoDiaA = criarCom(conta, cliente, "40.00", "2026-12-01");
        var mesmoDiaB = criarCom(conta, cliente, "50.00", "2026-12-01");
        var mesmoDia = List.of(mesmoDiaA, mesmoDiaB).stream().sorted(Comparator.comparing(UUID::toString)).toList();
        var esperado = List.of(atrasada, amanha, mesmoDia.getFirst(), mesmoDia.getLast(), depois);

        var lidos = new java.util.ArrayList<UUID>();
        UUID cursor = null;
        do {
            var pagina = service.listar(conta, 2, cursor, SituacaoCobranca.ABERTA);
            pagina.itens().forEach(item -> lidos.add(item.id()));
            cursor = pagina.proximo();
        } while (cursor != null);

        assertThat(lidos).containsExactlyElementsOf(esperado);
        assertThat(service.listar(conta, 20, null, SituacaoCobranca.VENCIDA).itens())
                .extracting(Cobrancas.Resultado::id).containsExactly(atrasada);
    }

    @Test
    void consulta_deveMudarVencimentoNaViradaCivilDeSaoPaulo() {
        var criada = service.criar(conta, UUID.randomUUID(), new PedidoCobranca(cliente, "Virada do dia",
                new BigDecimal("25.00"), "BRL", LocalDate.of(2026, 11, 27)));
        when(relogio.instant()).thenReturn(Instant.parse("2026-11-28T02:59:59Z"));
        assertThat(service.listar(conta, 20, null, SituacaoCobranca.VENCIDA).itens()).isEmpty();
        when(relogio.instant()).thenReturn(Instant.parse("2026-11-28T03:00:00Z"));
        assertThat(service.listar(conta, 20, null, SituacaoCobranca.VENCIDA).itens())
                .extracting(Cobrancas.Resultado::id).containsExactly(criada.id());
        assertThat(service.buscar(conta, criada.id()).situacao()).isEqualTo(SituacaoCobranca.VENCIDA);
    }

    @Test
    void consulta_deveExcluirRecebidaDasAbertasEVencidasEPreservarReciboDeCriacao() {
        var chave = UUID.randomUUID();
        var pedido = new PedidoCobranca(cliente, "Recebimento informado", new BigDecimal("250.00"),
                "BRL", LocalDate.of(2026, 11, 26));
        var criada = service.criar(conta, chave, pedido);
        inserirRecebimento(criada.id(), conta, conta, "2026-11-27", "2026-11-27T18:00:00.123456Z");
        assertThat(service.listar(conta, 20, null, SituacaoCobranca.ABERTA).itens()).isEmpty();
        assertThat(service.listar(conta, 20, null, SituacaoCobranca.VENCIDA).itens()).isEmpty();
        var pagas = service.listar(conta, 20, null, SituacaoCobranca.PAGA).itens();
        assertThat(pagas).hasSize(1);
        var resultado = pagas.getFirst();
        assertThat(resultado.id()).isEqualTo(criada.id());
        assertThat(resultado.situacao()).isEqualTo(SituacaoCobranca.PAGA);
        assertThat(resultado.recebimento()).isEqualTo(new Cobrancas.RecebimentoResultado(
                LocalDate.of(2026, 11, 27), Instant.parse("2026-11-27T18:00:00.123456Z"), "MANUAL"));
        assertThat(service.buscar(conta, criada.id())).isEqualTo(resultado);
        assertThat(service.criar(conta, chave, pedido)).isEqualTo(criada);
    }

    @Test
    void resumo_deveSomarNoBancoSomenteDaContaComMesCivilDeSaoPaulo() {
        assertThat(service.resumo(conta)).isEqualTo(new Cobrancas.Resumo(
                new Cobrancas.Total(0, new BigDecimal("0.00")), new Cobrancas.Total(0, new BigDecimal("0.00")),
                new Cobrancas.Total(0, new BigDecimal("0.00"))));
        criarCom(conta, cliente, "100.00", "2026-11-26");
        criarCom(conta, cliente, "50.5", "2026-11-27");
        var recebidaNoMes = criarCom(conta, cliente, "250.00", "2026-11-20");
        inserirRecebimento(recebidaNoMes, conta, conta, "2026-11-01", "2026-11-01T12:00:00Z");
        var recebidaAntes = criarCom(conta, cliente, "999.00", "2026-10-01");
        inserirRecebimento(recebidaAntes, conta, conta, "2026-10-31", "2026-10-31T12:00:00Z");
        criarCom(outra, alheio, "7.00", "2026-11-01");

        assertThat(service.resumo(conta)).isEqualTo(new Cobrancas.Resumo(
                new Cobrancas.Total(2, new BigDecimal("150.50")),
                new Cobrancas.Total(1, new BigDecimal("100.00")),
                new Cobrancas.Total(1, new BigDecimal("250.00"))));
        when(relogio.instant()).thenReturn(Instant.parse("2026-12-01T03:00:00Z"));
        assertThat(service.resumo(conta).recebidoNoMes()).isEqualTo(new Cobrancas.Total(0, new BigDecimal("0.00")));
        assertThat(service.resumo(conta).vencidas()).isEqualTo(new Cobrancas.Total(2, new BigDecimal("150.50")));
    }

    private UUID criarCom(UUID proprietaria, UUID clienteId, String valor, String vencimento) {
        return service.criar(proprietaria, UUID.randomUUID(), new PedidoCobranca(clienteId, "Resumo",
                new BigDecimal(valor), "BRL", LocalDate.parse(vencimento))).id();
    }

    @Test
    void consulta_bancoDeveRecusarRecebimentoAlheioAutorDivergenteEFuturo() {
        var criada = service.criar(conta, UUID.randomUUID(), pedido(cliente));
        estadoSql("23503", () -> inserirRecebimento(criada.id(), outra, outra, "2026-11-27", "2026-11-27T18:00:00Z"));
        estadoSql("23514", () -> inserirRecebimento(criada.id(), conta, outra, "2026-11-27", "2026-11-27T18:00:00Z"));
        estadoSql("23514", () -> inserirRecebimento(criada.id(), conta, conta, "2026-11-28", "2026-11-27T18:00:00Z"));
        estadoSql("23514", () -> inserirRecebimento(criada.id(), conta, conta, "2026-11-27", "infinity"));
        inserirRecebimento(criada.id(), conta, conta, "2026-11-27", "2026-11-27T18:00:00Z");
        estadoSql("23505", () -> inserirRecebimento(criada.id(), conta, conta, "2026-11-27", "2026-11-27T18:00:00Z"));
    }

    @Test
    void recebimento_devePersistirIntegralAutorInstanteEReplaySemAlterarCriacao() {
        var chave = UUID.randomUUID();
        var criada = service.criar(conta, chave, pedido(cliente));
        var data = LocalDate.of(2026, 11, 26);
        var original = service.registrarRecebimento(conta, criada.id(), data);
        assertThat(original.situacao()).isEqualTo(SituacaoCobranca.PAGA);
        assertThat(original.valor()).isEqualByComparingTo(criada.pedido().valor());
        assertThat(original.recebimento()).isEqualTo(new Cobrancas.RecebimentoResultado(
                data, Instant.parse("2026-11-27T18:00:00.123456Z"), "MANUAL"));
        assertThat(jdbc.queryForObject("SELECT autor_conta_id FROM recebimentos WHERE cobranca_id = ?",
                UUID.class, criada.id())).isEqualTo(conta);
        assertThat(service.listar(conta, 20, null, SituacaoCobranca.PAGA).itens()).containsExactly(original);
        assertThat(service.listar(conta, 20, null, SituacaoCobranca.ABERTA).itens()).isEmpty();
        assertThat(service.listar(conta, 20, null, SituacaoCobranca.VENCIDA).itens()).isEmpty();
        assertThat(service.listar(outra, 20, null, SituacaoCobranca.PAGA).itens()).isEmpty();
        assertThatThrownBy(() -> service.registrarRecebimento(outra, criada.id(), data))
                .isInstanceOf(CobrancaNaoEncontradaException.class);
        assertThatThrownBy(() -> service.registrarRecebimento(conta, criada.id(), data.minusDays(1)))
                .isInstanceOf(ConflitoRecebimentoException.class);
        when(relogio.instant()).thenReturn(Instant.parse("2026-11-25T18:00:00Z"));
        assertThat(service.registrarRecebimento(conta, criada.id(), data)).isEqualTo(original);
        assertThat(service.criar(conta, chave, pedido(cliente))).isEqualTo(criada);
        assertThat(contagemRecebimentos(criada.id())).isEqualTo(1);
    }

    @Test
    void recebimento_rollbackPermiteRegistrarDepoisSemHistoricoParcial() {
        var criada = service.criar(conta, UUID.randomUUID(), pedido(cliente));
        var data = LocalDate.of(2026, 11, 26);
        new TransactionTemplate(transacoes).executeWithoutResult(status -> {
            service.registrarRecebimento(conta, criada.id(), data);
            status.setRollbackOnly();
        });
        assertThat(contagemRecebimentos(criada.id())).isZero();
        assertThat(service.buscar(conta, criada.id()).recebimento()).isNull();
        assertThat(service.registrarRecebimento(conta, criada.id(), data).situacao()).isEqualTo(SituacaoCobranca.PAGA);
        assertThat(contagemRecebimentos(criada.id())).isEqualTo(1);
    }

    @Test
    void recebimento_duasChamadasConcorrentesRetornamMesmoRegistro() throws Exception {
        var criada = service.criar(conta, UUID.randomUUID(), pedido(cliente));
        var prontos = new CountDownLatch(2);
        var iniciar = new CountDownLatch(1);
        Callable<Cobrancas.Resultado> registrar = () -> {
            prontos.countDown();
            aguardarBarreira(iniciar);
            return service.registrarRecebimento(conta, criada.id(), LocalDate.of(2026, 11, 26));
        };
        try (var executor = Executors.newFixedThreadPool(2)) {
            var a = executor.submit(registrar);
            var b = executor.submit(registrar);
            try { assertThat(prontos.await(5, TimeUnit.SECONDS)).isTrue(); }
            finally { iniciar.countDown(); }
            assertThat(a.get(10, TimeUnit.SECONDS)).isEqualTo(b.get(10, TimeUnit.SECONDS));
            assertThat(contagemRecebimentos(criada.id())).isEqualTo(1);
        }
    }

    @Test
    void cancelamento_devePersistirInstanteESairDasAbertasVencidasETotaisSemApagar() {
        var vencida = criarCom(conta, cliente, "80.00", "2026-11-20");
        when(relogio.instant()).thenReturn(Instant.parse("2026-11-27T19:00:00.987654321Z"));
        var cancelada = service.cancelar(conta, vencida);
        assertThat(cancelada.situacao()).isEqualTo(SituacaoCobranca.CANCELADA);
        assertThat(cancelada.cancelamento())
                .isEqualTo(new Cobrancas.CancelamentoResultado(Instant.parse("2026-11-27T19:00:00.987654Z")));
        assertThat(service.buscar(conta, vencida)).isEqualTo(cancelada);
        assertThat(service.listar(conta, 20, null, SituacaoCobranca.ABERTA).itens()).isEmpty();
        assertThat(service.listar(conta, 20, null, SituacaoCobranca.VENCIDA).itens()).isEmpty();
        assertThat(service.listar(conta, 20, null, SituacaoCobranca.CANCELADA).itens()).containsExactly(cancelada);
        assertThat(service.listar(outra, 20, null, SituacaoCobranca.CANCELADA).itens()).isEmpty();
        assertThat(service.resumo(conta).emAberto()).isEqualTo(new Cobrancas.Total(0, new BigDecimal("0.00")));
        when(relogio.instant()).thenReturn(Instant.parse("2026-11-29T12:00:00Z"));
        assertThat(service.cancelar(conta, vencida)).isEqualTo(cancelada);
        assertThat(jdbc.queryForObject("SELECT count(*) FROM cancelamentos WHERE cobranca_id = ?", Integer.class, vencida))
                .isEqualTo(1);
        assertThat(jdbc.queryForObject("SELECT count(*) FROM cobrancas WHERE id = ?", Integer.class, vencida)).isEqualTo(1);
        assertThatThrownBy(() -> service.cancelar(outra, vencida)).isInstanceOf(CobrancaNaoEncontradaException.class);
    }

    @Test
    void alteracao_devePersistirValoresExatosEInstanteSemTrocarClienteNemCriacao() {
        var criada = service.criar(conta, UUID.randomUUID(), pedido(cliente));
        when(relogio.instant()).thenReturn(Instant.parse("2026-11-27T19:00:00.987654321Z"));
        var alterada = service.alterar(conta, criada.id(), new Cobrancas.Alteracao(
                "Serviço trimestral", new BigDecimal("12345678901234567.8"), LocalDate.of(2026, 11, 20)));
        assertThat(alterada.valor()).isEqualTo(new BigDecimal("12345678901234567.80"));
        assertThat(alterada.situacao()).isEqualTo(SituacaoCobranca.VENCIDA);
        assertThat(alterada.alteradaEm()).isEqualTo(Instant.parse("2026-11-27T19:00:00.987654Z"));
        assertThat(alterada.criadaEm()).isEqualTo(criada.criadaEm());
        assertThat(alterada.clienteId()).isEqualTo(cliente);
        assertThat(service.buscar(conta, criada.id())).isEqualTo(alterada);
        assertThat(jdbc.queryForObject("SELECT valor::text FROM cobrancas WHERE id = ?", String.class, criada.id()))
                .isEqualTo("12345678901234567.80");
        assertThatThrownBy(() -> service.alterar(outra, criada.id(), new Cobrancas.Alteracao(
                "Outra", BigDecimal.ONE, LocalDate.of(2026, 12, 1)))).isInstanceOf(CobrancaNaoEncontradaException.class);
        assertThat(service.buscar(conta, criada.id())).isEqualTo(alterada);
    }

    @Test
    void alteracao_bancoRecusaInstanteAnteriorACriacao() {
        var criada = service.criar(conta, UUID.randomUUID(), pedido(cliente));
        estadoSql("23514", () -> jdbc.update(
                "UPDATE cobrancas SET alterada_em = criada_em - interval '1 second' WHERE id = ?", criada.id()));
    }

    @Test
    void cancelamento_bancoRecusaAutorDivergenteEContaQueNaoEhDona() {
        var criada = criarCom(conta, cliente, "10.00", "2026-11-30");
        estadoSql("23514", () -> jdbc.update("""
                INSERT INTO cancelamentos (cobranca_id, conta_id, autor_conta_id, cancelada_em)
                VALUES (?, ?, ?, TIMESTAMPTZ '2026-11-27T18:00:00Z')
                """, criada, conta, outra));
        estadoSql("23503", () -> jdbc.update("""
                INSERT INTO cancelamentos (cobranca_id, conta_id, autor_conta_id, cancelada_em)
                VALUES (?, ?, ?, TIMESTAMPTZ '2026-11-27T18:00:00Z')
                """, criada, outra, outra));
    }

    @ParameterizedTest
    @ValueSource(strings = {"cancelar-primeiro", "receber-primeiro"})
    void cancelarEReceber_concorrentes_segundaEsperaATravaEVeODesfecho(String caso) throws Exception {
        var criada = criarCom(conta, cliente, "50.00", "2026-11-20");
        var data = LocalDate.of(2026, 11, 26);
        var gravada = new CountDownLatch(1);
        var liberar = new CountDownLatch(1);
        var nomeConexao = "credpay-cancel-" + UUID.randomUUID();
        var cancelarPrimeiro = caso.equals("cancelar-primeiro");
        try (var executor = Executors.newFixedThreadPool(2)) {
            var primeira = executor.submit(() -> readCommitted().execute(status -> {
                var resultado = cancelarPrimeiro ? service.cancelar(conta, criada)
                        : service.registrarRecebimento(conta, criada, data);
                gravada.countDown();
                aguardarBarreira(liberar);
                return resultado;
            }));
            try {
                if (!gravada.await(5, TimeUnit.SECONDS)) {
                    primeira.get(1, TimeUnit.SECONDS);
                    throw new IllegalStateException("primeira transação não chegou à barreira");
                }
                var segunda = executor.submit(() -> readCommitted().execute(status -> {
                    jdbc.queryForObject("SELECT set_config('application_name', ?, true)", String.class, nomeConexao);
                    return cancelarPrimeiro ? service.registrarRecebimento(conta, criada, data)
                            : service.cancelar(conta, criada);
                }));
                aguardarLock(nomeConexao, segunda);
                liberar.countDown();
                assertThat(primeira.get(10, TimeUnit.SECONDS).situacao())
                        .isEqualTo(cancelarPrimeiro ? SituacaoCobranca.CANCELADA : SituacaoCobranca.PAGA);
                assertThatThrownBy(() -> segunda.get(10, TimeUnit.SECONDS)).cause()
                        .isInstanceOf(cancelarPrimeiro ? CobrancaCanceladaException.class : CobrancaJaRecebidaException.class);
            } finally {
                liberar.countDown();
            }
        }
        assertThat(contagemRecebimentos(criada) + jdbc.queryForObject(
                "SELECT count(*) FROM cancelamentos WHERE cobranca_id = ?", Integer.class, criada)).isEqualTo(1);
    }

    @ParameterizedTest
    @ValueSource(strings = {"replay", "conflito", "rollback"})
    void recebimento_esperaTransacaoConcorrenteEReleEstadoAposDesfecho(String caso) throws Exception {
        var criada = service.criar(conta, UUID.randomUUID(), pedido(cliente));
        var data = LocalDate.of(2026, 11, 26);
        var gravada = new CountDownLatch(1);
        var liberar = new CountDownLatch(1);
        var nomeConexao = "credpay-receipt-" + UUID.randomUUID();
        try (var executor = Executors.newFixedThreadPool(2)) {
            var primeira = executor.submit(() -> readCommitted().execute(status -> {
                var resultado = service.registrarRecebimento(conta, criada.id(), data);
                gravada.countDown();
                aguardarBarreira(liberar);
                if (caso.equals("rollback")) { status.setRollbackOnly(); }
                return resultado;
            }));
            try {
                if (!gravada.await(5, TimeUnit.SECONDS)) {
                    primeira.get(1, TimeUnit.SECONDS);
                    throw new IllegalStateException("primeira transação não chegou à barreira");
                }
                when(relogio.instant()).thenReturn(Instant.parse("2026-11-27T19:00:00.987654321Z"));
                var segunda = executor.submit(() -> readCommitted().execute(status -> {
                    jdbc.queryForObject("SELECT set_config('application_name', ?, true)", String.class, nomeConexao);
                    return service.registrarRecebimento(conta, criada.id(), caso.equals("conflito") ? data.minusDays(1) : data);
                }));
                aguardarLock(nomeConexao, segunda);
                liberar.countDown();
                var original = primeira.get(10, TimeUnit.SECONDS);
                if (caso.equals("conflito")) {
                    assertThatThrownBy(() -> segunda.get(10, TimeUnit.SECONDS))
                            .hasCauseInstanceOf(ConflitoRecebimentoException.class);
                    assertThat(service.buscar(conta, criada.id())).isEqualTo(original);
                } else {
                    var finalizado = segunda.get(10, TimeUnit.SECONDS);
                    assertThat(finalizado).isEqualTo(service.buscar(conta, criada.id()));
                    if (caso.equals("rollback")) {
                        assertThat(finalizado.recebimento().registradoEm()).isEqualTo(Instant.parse("2026-11-27T19:00:00.987654Z"));
                    } else { assertThat(finalizado).isEqualTo(original); }
                }
                assertThat(contagemRecebimentos(criada.id())).isEqualTo(1);
            } finally { liberar.countDown(); }
        }
    }

    private TransactionTemplate readCommitted() {
        var transacao = new TransactionTemplate(transacoes);
        transacao.setIsolationLevel(TransactionDefinition.ISOLATION_READ_COMMITTED);
        return transacao;
    }

    private void aguardarBarreira(CountDownLatch barreira) {
        try {
            if (!barreira.await(10, TimeUnit.SECONDS)) { throw new IllegalStateException("barreira não liberada"); }
        } catch (InterruptedException exception) {
            Thread.currentThread().interrupt();
            throw new IllegalStateException("ensaio interrompido", exception);
        }
    }

    private void aguardarLock(String nomeConexao, Future<?> chamada) throws Exception {
        var prazo = System.nanoTime() + TimeUnit.SECONDS.toNanos(5);
        while (System.nanoTime() < prazo && !esperandoLock(nomeConexao) && !chamada.isDone()) {
            if (Thread.currentThread().isInterrupted()) { throw new InterruptedException("ensaio interrompido"); }
            LockSupport.parkNanos(TimeUnit.MILLISECONDS.toNanos(20));
        }
        if (chamada.isDone()) { chamada.get(1, TimeUnit.SECONDS); }
        assertThat(esperandoLock(nomeConexao)).isTrue();
    }

    private boolean esperandoLock(String nomeConexao) {
        return jdbc.queryForObject("""
                SELECT EXISTS (SELECT 1 FROM pg_stat_activity WHERE application_name = ? AND wait_event_type = 'Lock')
                """, Boolean.class, nomeConexao);
    }

    private int contagemRecebimentos(UUID cobrancaId) {
        return jdbc.queryForObject("SELECT count(*) FROM recebimentos WHERE conta_id = ? AND cobranca_id = ?",
                Integer.class, conta, cobrancaId);
    }

    private void inserirRecebimento(UUID cobrancaId, UUID proprietaria, UUID autor, String data, String instante) {
        jdbc.update("""
                INSERT INTO recebimentos (cobranca_id, conta_id, autor_conta_id, data_recebimento, registrado_em)
                VALUES (?, ?, ?, CAST(? AS date), CAST(? AS timestamptz))
                """, cobrancaId, proprietaria, autor, data, instante);
    }

    private PedidoCobranca pedido(UUID id) {
        return new PedidoCobranca(id, "Serviço mensal", new BigDecimal("250.00"), "BRL", LocalDate.of(2026, 12, 10));
    }

    private int contagem() {
        return jdbc.queryForObject("SELECT count(*) FROM cobrancas WHERE conta_id = ?", Integer.class, conta);
    }

    private UUID conta() {
        var id = UUID.randomUUID();
        jdbc.update("INSERT INTO contas (id, usuario, senha_hash) VALUES (?, ?, ?)", id, "cobranca-" + id, "0".repeat(96));
        return id;
    }

    private UUID cliente(UUID proprietaria) {
        var id = UUID.randomUUID();
        jdbc.update("INSERT INTO clientes (id, conta_id, nome) VALUES (?, ?, ?)", id, proprietaria, "Cliente Exemplo");
        return id;
    }

    private void inserirDireto(UUID proprietaria, UUID chave, UUID clienteId,
            String valor, String moeda, String descricao, String vencimento) {
        jdbc.update("""
                INSERT INTO cobrancas (id, conta_id, chave, cliente_id, descricao, valor, moeda, vencimento, criada_em)
                VALUES (?, ?, ?, ?, ?, CAST(? AS numeric), ?, CAST(? AS date), TIMESTAMPTZ '2026-11-27T18:00:00Z')
                """, UUID.randomUUID(), proprietaria, chave, clienteId, descricao, valor, moeda, vencimento);
    }

    private void estadoSql(String esperado, Runnable escrita) {
        try { escrita.run(); }
        catch (DataAccessException erro) {
            Throwable raiz = erro;
            while (raiz.getCause() != null) { raiz = raiz.getCause(); }
            assertThat(raiz instanceof SQLException).isTrue();
            assertThat(((SQLException) raiz).getSQLState()).isEqualTo(esperado);
            return;
        }
        throw new AssertionError("escrita inválida foi aceita");
    }
}
