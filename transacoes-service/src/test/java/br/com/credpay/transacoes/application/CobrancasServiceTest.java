package br.com.credpay.transacoes.application;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.math.BigDecimal;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneOffset;
import java.time.ZoneId;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;
import java.util.Comparator;
import java.util.concurrent.atomic.AtomicInteger;

import br.com.credpay.transacoes.domain.Cancelamento;
import br.com.credpay.transacoes.domain.Cliente;
import br.com.credpay.transacoes.domain.Cobranca;
import br.com.credpay.transacoes.domain.PedidoCobranca;
import br.com.credpay.transacoes.domain.Recebimento;
import br.com.credpay.transacoes.domain.SituacaoCobranca;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

class CobrancasServiceTest {
    private static final LimitesConta SEM_LIMITE = (conta, recurso) -> { };
    private static final UUID CONTA = UUID.fromString("11111111-1111-4111-8111-111111111111");
    private static final UUID OUTRA = UUID.fromString("22222222-2222-4222-8222-222222222222");
    private static final UUID CLIENTE = UUID.fromString("33333333-3333-4333-8333-333333333333");
    private static final UUID CLIENTE_B = UUID.fromString("44444444-4444-4444-8444-444444444444");
    private static final UUID CHAVE = UUID.fromString("55555555-5555-4555-8555-555555555555");
    private static final Clock RELOGIO = Clock.fixed(Instant.parse("2026-11-27T18:00:00Z"), ZoneOffset.UTC);
    private final Map<UUID, Cliente> cadastro = new HashMap<>(Map.of(
            CLIENTE, new Cliente(CLIENTE, CONTA, "Cliente A"),
            CLIENTE_B, new Cliente(CLIENTE_B, OUTRA, "Cliente B")));
    private final Memoria repository = new Memoria();
    private final ClienteRepository clientes = new ClienteRepository() {
        @Override
        public void inserir(Cliente cliente) { cadastro.put(cliente.id(), cliente); }
        @Override
        public Optional<Cliente> buscar(UUID contaId, UUID clienteId) {
            return Optional.ofNullable(cadastro.get(clienteId)).filter(cliente -> cliente.contaId().equals(contaId));
        }
        @Override
        public List<Cliente> listar(UUID contaId, int limite, UUID apos) { return List.of(); }
        @Override
        public boolean atualizar(Cliente cliente) { throw new UnsupportedOperationException(); }
    };
    private final CobrancasService service = new CobrancasService(repository, clientes, RELOGIO, SEM_LIMITE);

    private PedidoCobranca pedido(UUID cliente) {
        return new PedidoCobranca(cliente, "Serviço mensal", new BigDecimal("250"), "BRL", LocalDate.of(2026, 12, 10));
    }

    @Test
    void criar_deveVincularContaClienteEInstanteDoRelogio() {
        var cobranca = service.criar(CONTA, CHAVE, pedido(CLIENTE));
        assertThat(cobranca).isNotNull();
        assertThat(cobranca.id()).isNotNull();
        assertThat(cobranca.contaId()).isEqualTo(CONTA);
        assertThat(cobranca.pedido()).isEqualTo(pedido(CLIENTE));
        assertThat(cobranca.criadaEm()).isEqualTo(RELOGIO.instant());
        assertThat(repository.dados).containsValue(cobranca).hasSize(1);
    }

    @Test
    void criar_deveFixarInstanteEmMicrossegundosParaPersistenciaEReplay() {
        var instante = Instant.parse("2026-11-27T18:00:00.123456789Z");
        var preciso = new CobrancasService(repository, clientes, Clock.fixed(instante, ZoneOffset.UTC), SEM_LIMITE);
        assertThat(preciso.criar(CONTA, CHAVE, pedido(CLIENTE)).criadaEm())
                .isEqualTo(Instant.parse("2026-11-27T18:00:00.123456Z"));
    }

    @Test
    void criar_deveRecusarContaNaCota_semGravar() {
        var consultas = new ArrayList<String>();
        LimitesConta cheia = (conta, recurso) -> {
            consultas.add(conta + "/" + recurso);
            throw new CotaContaExcedidaException(recurso, 30);
        };
        var limitado = new CobrancasService(repository, clientes, RELOGIO, cheia);

        assertThatThrownBy(() -> limitado.criar(CONTA, CHAVE, pedido(CLIENTE)))
                .isInstanceOf(CotaContaExcedidaException.class)
                .hasMessage("Limite da demonstração: até 30 cobranças por conta.");
        assertThat(consultas).containsExactly(CONTA + "/COBRANCAS");
        assertThat(repository.dados).isEmpty();
    }

    @Test
    void repetir_devePreservarPedidoExistenteMesmoComCotaCheia() {
        var original = service.criar(CONTA, CHAVE, pedido(CLIENTE));
        LimitesConta cheia = (conta, recurso) -> { throw new CotaContaExcedidaException(recurso, 1); };
        var limitado = new CobrancasService(repository, clientes, RELOGIO, cheia);

        assertThat(limitado.criar(CONTA, CHAVE, pedido(CLIENTE))).isEqualTo(original);
        assertThat(repository.dados).hasSize(1);
    }

    @Test
    void repetir_devePreservarIdentidadeEInstanteParaPedidoEquivalente() {
        var original = service.criar(CONTA, CHAVE, pedido(CLIENTE));
        var depois = new CobrancasService(repository, clientes, Clock.offset(RELOGIO, Duration.ofHours(1)), SEM_LIMITE);
        var equivalente = new PedidoCobranca(CLIENTE, "  Serviço mensal  ", new BigDecimal("250.000"),
                "BRL", LocalDate.of(2026, 12, 10));
        assertThat(depois.criar(CONTA, CHAVE, equivalente)).isEqualTo(original);
        assertThat(repository.dados).hasSize(1);
    }

    @ParameterizedTest
    @ValueSource(strings = {"cliente", "descricao", "valor", "vencimento"})
    void repetir_deveRecusarPayloadDiferente_semSobrescreverOriginal(String campo) {
        var original = service.criar(CONTA, CHAVE, pedido(CLIENTE));
        cadastro.put(CLIENTE_B, new Cliente(CLIENTE_B, CONTA, "Outro cliente da conta"));
        var diferente = new PedidoCobranca(campo.equals("cliente") ? CLIENTE_B : CLIENTE,
                campo.equals("descricao") ? "Outro serviço" : "Serviço mensal",
                new BigDecimal(campo.equals("valor") ? "251" : "250"), "BRL",
                LocalDate.of(2026, 12, campo.equals("vencimento") ? 11 : 10));
        assertThatThrownBy(() -> service.criar(CONTA, CHAVE, diferente))
                .isInstanceOf(ConflitoIdempotenciaException.class);
        assertThat(repository.dados).containsValue(original).hasSize(1);
    }

    @Test
    void mesmaChave_deveSerIndependenteEmContasDistintas() {
        var a = service.criar(CONTA, CHAVE, pedido(CLIENTE));
        var b = service.criar(OUTRA, CHAVE, pedido(CLIENTE_B));
        assertThat(a).isNotNull();
        assertThat(b).isNotNull();
        assertThat(a.id()).isNotEqualTo(b.id());
        assertThat(repository.dados).hasSize(2);
    }

    @Test
    void clienteAusenteOuAlheio_deveSerRecusadoSemGravar() {
        assertThatThrownBy(() -> service.criar(CONTA, CHAVE, pedido(CLIENTE_B)))
                .isInstanceOf(ClienteNaoEncontradoException.class);
        assertThatThrownBy(() -> service.criar(CONTA, CHAVE, pedido(UUID.randomUUID())))
                .isInstanceOf(ClienteNaoEncontradoException.class);
        assertThat(repository.dados).isEmpty();
    }

    @Test
    void criar_deveExigirContaChaveEPedido() {
        assertThatThrownBy(() -> service.criar(null, CHAVE, pedido(CLIENTE))).isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> service.criar(CONTA, null, pedido(CLIENTE))).isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> service.criar(CONTA, CHAVE, null)).isInstanceOf(IllegalArgumentException.class);
        assertThat(repository.dados).isEmpty();
    }

    private record Chave(UUID conta, UUID chave) { }

    @Test
    void buscar_deveApresentarNomeValorExatoESituacaoSemRecebimento() {
        var criada = service.criar(CONTA, CHAVE, pedido(CLIENTE));
        var resultado = service.buscar(CONTA, criada.id());
        assertThat(resultado.id()).isEqualTo(criada.id());
        assertThat(resultado.clienteId()).isEqualTo(CLIENTE);
        assertThat(resultado.clienteNome()).isEqualTo("Cliente A");
        assertThat(resultado.valor()).isEqualByComparingTo("250.00");
        assertThat(resultado.situacao()).isEqualTo(SituacaoCobranca.ABERTA);
        assertThat(resultado.recebimento()).isNull();
    }

    @Test
    void buscar_deveRecusarIdAusenteOuDaOutraContaComMesmoErro() {
        var criada = service.criar(CONTA, CHAVE, pedido(CLIENTE));
        assertThatThrownBy(() -> service.buscar(OUTRA, criada.id()))
                .isInstanceOf(CobrancaNaoEncontradaException.class).hasMessage("cobrança não encontrada");
        assertThatThrownBy(() -> service.buscar(OUTRA, UUID.randomUUID()))
                .isInstanceOf(CobrancaNaoEncontradaException.class).hasMessage("cobrança não encontrada");
    }

    @Test
    void listarAbertas_deveIncluirVencidasEExcluirRecebidasOuAlheias() {
        var vencida = criarEm(LocalDate.of(2026, 11, 26));
        var hoje = criarEm(LocalDate.of(2026, 11, 27));
        var futura = criarEm(LocalDate.of(2026, 11, 28));
        var paga = criarEm(LocalDate.of(2026, 11, 26));
        receberNaFixture(paga);
        service.criar(OUTRA, UUID.randomUUID(), pedido(CLIENTE_B));
        var pagina = service.listar(CONTA, 20, null, SituacaoCobranca.ABERTA);
        assertThat(pagina.itens()).extracting(Cobrancas.Resultado::id)
                .containsExactlyInAnyOrder(vencida.id(), hoje.id(), futura.id());
        assertThat(pagina.itens()).allSatisfy(item -> assertThat(item.clienteNome()).isEqualTo("Cliente A"));
        assertThat(pagina.proximo()).isNull();
    }

    @Test
    void listarVencidas_deveExcluirHojeEFuturasMesmoRecebimentoAnterior() {
        var vencida = criarEm(LocalDate.of(2026, 11, 26));
        criarEm(LocalDate.of(2026, 11, 27));
        criarEm(LocalDate.of(2026, 11, 28));
        receberNaFixture(criarEm(LocalDate.of(2026, 11, 25)));
        var pagina = service.listar(CONTA, 20, null, SituacaoCobranca.VENCIDA);
        assertThat(pagina.itens()).extracting(Cobrancas.Resultado::id).containsExactly(vencida.id());
        assertThat(pagina.itens().getFirst().situacao()).isEqualTo(SituacaoCobranca.VENCIDA);
    }

    @Test
    void listarPagas_deveUsarRegistroManualEPreservarHistorico() {
        var paga = criarEm(LocalDate.of(2026, 11, 26));
        receberNaFixture(paga);
        criarEm(LocalDate.of(2026, 11, 25));
        var resultado = service.listar(CONTA, 20, null, SituacaoCobranca.PAGA).itens().getFirst();
        assertThat(resultado.id()).isEqualTo(paga.id());
        assertThat(resultado.situacao()).isEqualTo(SituacaoCobranca.PAGA);
        assertThat(resultado.recebimento()).isEqualTo(new Cobrancas.RecebimentoResultado(
                LocalDate.of(2026, 11, 27), RELOGIO.instant(), "MANUAL"));
        assertThat(service.buscar(CONTA, paga.id())).isEqualTo(resultado);
    }

    @Test
    void listar_devePaginarPorIdSemDuplicarEExporListaImutavel() {
        var a = service.criar(CONTA, UUID.randomUUID(), pedido(CLIENTE));
        var b = service.criar(CONTA, UUID.randomUUID(), pedido(CLIENTE));
        var ordenados = List.of(a.id(), b.id()).stream().sorted(Comparator.comparing(UUID::toString)).toList();
        var primeira = service.listar(CONTA, 1, null, SituacaoCobranca.ABERTA);
        assertThat(primeira.itens()).extracting(Cobrancas.Resultado::id).containsExactly(ordenados.getFirst());
        assertThat(primeira.proximo()).isEqualTo(ordenados.getFirst());
        var segunda = service.listar(CONTA, 1, primeira.proximo(), SituacaoCobranca.ABERTA);
        assertThat(segunda.itens()).extracting(Cobrancas.Resultado::id).containsExactly(ordenados.getLast());
        assertThat(segunda.proximo()).isNull();
        assertThatThrownBy(() -> primeira.itens().clear()).isInstanceOf(UnsupportedOperationException.class);
    }

    @ParameterizedTest
    @ValueSource(ints = {0, 21})
    void listar_deveRecusarLimiteForaDeUmAVinte(int limite) {
        assertThatThrownBy(() -> service.listar(CONTA, limite, null, SituacaoCobranca.ABERTA))
                .isInstanceOf(IllegalArgumentException.class);
    }

    @Test
    void consultas_devemExigirContaIdEFiltro() {
        assertThatThrownBy(() -> service.buscar(null, UUID.randomUUID())).isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> service.buscar(CONTA, null)).isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> service.listar(null, 20, null, SituacaoCobranca.ABERTA))
                .isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> service.listar(CONTA, 20, null, null)).isInstanceOf(IllegalArgumentException.class);
    }

    @Test
    void consulta_deveManterDataDeReferenciaSeRelogioVirarDuranteLeitura() {
        criarEm(LocalDate.of(2026, 11, 27));
        criarEm(LocalDate.of(2026, 11, 27));
        var chamadas = new AtomicInteger();
        var viraDuranteConsulta = new Clock() {
            @Override
            public ZoneId getZone() { return ZoneOffset.UTC; }
            @Override
            public Clock withZone(ZoneId zone) { return Clock.fixed(instant(), zone); }
            @Override
            public Instant instant() {
                return chamadas.getAndIncrement() == 0 ? Instant.parse("2026-11-28T02:59:59Z")
                        : Instant.parse("2026-11-28T03:00:00Z");
            }
        };
        var consulta = new CobrancasService(repository, clientes, viraDuranteConsulta, SEM_LIMITE);
        assertThat(consulta.listar(CONTA, 20, null, SituacaoCobranca.ABERTA).itens())
                .hasSize(2).allSatisfy(item -> assertThat(item.situacao()).isEqualTo(SituacaoCobranca.ABERTA));
    }

    private Cobranca criarEm(LocalDate vencimento) {
        return service.criar(CONTA, UUID.randomUUID(), new PedidoCobranca(CLIENTE, "Serviço mensal",
                new BigDecimal("250.00"), "BRL", vencimento));
    }

    @Test
    void receber_deveRegistrarIntegralAutorEInstanteSemAlterarCriacaoOriginal() {
        var pedido = new PedidoCobranca(CLIENTE, "Serviço mensal", new BigDecimal("250"), "BRL", LocalDate.of(2026, 11, 20));
        var criada = service.criar(CONTA, CHAVE, pedido);
        var preciso = new CobrancasService(repository, clientes,
                Clock.fixed(Instant.parse("2026-11-27T18:00:00.987654321Z"), ZoneOffset.UTC), SEM_LIMITE);
        var recebida = preciso.registrarRecebimento(CONTA, criada.id(), LocalDate.of(2026, 11, 26));
        assertThat(recebida.id()).isEqualTo(criada.id());
        assertThat(recebida.valor()).isEqualByComparingTo("250.00");
        assertThat(recebida.moeda()).isEqualTo("BRL");
        assertThat(recebida.situacao()).isEqualTo(SituacaoCobranca.PAGA);
        assertThat(recebida.recebimento()).isEqualTo(new Cobrancas.RecebimentoResultado(
                LocalDate.of(2026, 11, 26), Instant.parse("2026-11-27T18:00:00.987654Z"), "MANUAL"));
        assertThat(repository.recebimentos).hasSize(1);
        assertThat(repository.recebimentos.get(criada.id()).autorContaId()).isEqualTo(CONTA);
        assertThat(preciso.listar(CONTA, 20, null, SituacaoCobranca.PAGA).itens()).containsExactly(recebida);
        assertThat(preciso.listar(CONTA, 20, null, SituacaoCobranca.ABERTA).itens()).isEmpty();
        assertThat(preciso.listar(CONTA, 20, null, SituacaoCobranca.VENCIDA).itens()).isEmpty();
        assertThat(service.criar(CONTA, CHAVE, pedido)).isEqualTo(criada);
    }

    @Test
    void receber_replayPreservaRegistroMesmoSeRelogioAvancarOuRetroceder() {
        var criada = service.criar(CONTA, CHAVE, pedido(CLIENTE));
        var data = LocalDate.of(2026, 11, 26);
        var original = service.registrarRecebimento(CONTA, criada.id(), data);
        for (var deslocamento : List.of(Duration.ofDays(2), Duration.ofDays(-2))) {
            var outroRelogio = new CobrancasService(repository, clientes, Clock.offset(RELOGIO, deslocamento), SEM_LIMITE);
            assertThat(outroRelogio.registrarRecebimento(CONTA, criada.id(), data)).isEqualTo(original);
        }
        assertThat(repository.recebimentos).hasSize(1);
    }

    @Test
    void receber_dataDivergenteNaoSobrescreveHistorico() {
        var criada = service.criar(CONTA, CHAVE, pedido(CLIENTE));
        var original = service.registrarRecebimento(CONTA, criada.id(), LocalDate.of(2026, 11, 26));
        assertThatThrownBy(() -> service.registrarRecebimento(CONTA, criada.id(), LocalDate.of(2026, 11, 25)))
                .isInstanceOf(ConflitoRecebimentoException.class);
        assertThat(service.buscar(CONTA, criada.id())).isEqualTo(original);
        assertThat(repository.recebimentos).hasSize(1);
    }

    @Test
    void receber_cobrancaAusenteOuAlheiaTemMesmoErroSemGravacao() {
        var alheia = service.criar(OUTRA, CHAVE, pedido(CLIENTE_B));
        for (var id : List.of(alheia.id(), UUID.randomUUID())) {
            assertThatThrownBy(() -> service.registrarRecebimento(CONTA, id, LocalDate.of(2026, 11, 26)))
                    .isInstanceOf(CobrancaNaoEncontradaException.class).hasMessage("cobrança não encontrada");
        }
        assertThat(repository.recebimentos).isEmpty();
    }

    @Test
    void receber_dataFuturaNaoGravaNemMudaSituacao() {
        var criada = service.criar(CONTA, CHAVE, pedido(CLIENTE));
        assertThatThrownBy(() -> service.registrarRecebimento(CONTA, criada.id(), LocalDate.of(2026, 11, 28)))
                .isInstanceOf(IllegalArgumentException.class).hasMessageContaining("futura");
        assertThat(repository.recebimentos).isEmpty();
        assertThat(service.buscar(CONTA, criada.id()).situacao()).isEqualTo(SituacaoCobranca.ABERTA);
    }

    @ParameterizedTest
    @ValueSource(strings = {"conta", "id", "data"})
    void receber_exigeContaCobrancaEData(String ausente) {
        var criada = service.criar(CONTA, CHAVE, pedido(CLIENTE));
        assertThatThrownBy(() -> service.registrarRecebimento(ausente.equals("conta") ? null : CONTA,
                ausente.equals("id") ? null : criada.id(), ausente.equals("data") ? null : LocalDate.of(2026, 11, 26)))
                .isInstanceOf(IllegalArgumentException.class);
        assertThat(repository.recebimentos).isEmpty();
    }

    @Test
    void receber_falhaDePersistenciaNaoEhOcultadaComoSucesso() {
        var falha = new IllegalStateException("escrita indisponível no ensaio");
        var repositorioComFalha = new Memoria() {
            @Override
            public void inserirRecebimento(UUID conta, UUID cobranca, Recebimento recebimento) { throw falha; }
        };
        var semEscrita = new CobrancasService(repositorioComFalha, clientes, RELOGIO, SEM_LIMITE);
        var criada = semEscrita.criar(CONTA, CHAVE, pedido(CLIENTE));
        assertThatThrownBy(() -> semEscrita.registrarRecebimento(CONTA, criada.id(), LocalDate.of(2026, 11, 26)))
                .isSameAs(falha);
        assertThat(semEscrita.buscar(CONTA, criada.id()).recebimento()).isNull();
    }

    @Test
    void resumo_deveSomarAbertasVencidasERecebidasNoMesSomenteDaConta() {
        criarCom(LocalDate.of(2026, 11, 26), "100.00");
        criarCom(LocalDate.of(2026, 11, 27), "50.50");
        criarCom(LocalDate.of(2026, 12, 5), "25.00");
        receberNaFixture(criarCom(LocalDate.of(2026, 11, 20), "250.00"));
        var antiga = criarCom(LocalDate.of(2026, 10, 1), "999.00");
        repository.recebimentos.put(antiga.id(), new Recebimento(CONTA, LocalDate.of(2026, 10, 31), RELOGIO.instant()));
        service.criar(OUTRA, UUID.randomUUID(), pedido(CLIENTE_B));
        assertThat(service.resumo(CONTA)).isEqualTo(new Cobrancas.Resumo(
                new Cobrancas.Total(3, new BigDecimal("175.50")),
                new Cobrancas.Total(1, new BigDecimal("100.00")),
                new Cobrancas.Total(1, new BigDecimal("250.00"))));
    }

    @Test
    void resumo_deveUsarDiaEMesDeSaoPauloNaVirada() {
        var virada = new CobrancasService(repository, clientes,
                Clock.fixed(Instant.parse("2026-12-01T02:00:00Z"), ZoneOffset.UTC), SEM_LIMITE);
        criarCom(LocalDate.of(2026, 11, 30), "10.00");
        receberNaFixture(criarCom(LocalDate.of(2026, 11, 1), "40.00"));
        var resumo = virada.resumo(CONTA);
        assertThat(resumo.vencidas()).isEqualTo(new Cobrancas.Total(0, new BigDecimal("0.00")));
        assertThat(resumo.recebidoNoMes()).isEqualTo(new Cobrancas.Total(1, new BigDecimal("40.00")));
    }

    @Test
    void resumo_deveExigirConta() {
        assertThatThrownBy(() -> service.resumo(null)).isInstanceOf(IllegalArgumentException.class);
    }

    private Cobranca criarCom(LocalDate vencimento, String valor) {
        return service.criar(CONTA, UUID.randomUUID(), new PedidoCobranca(CLIENTE, "Serviço mensal",
                new BigDecimal(valor), "BRL", vencimento));
    }

    @Test
    void cancelar_deveGuardarAutorEInstanteETirarDasAbertasVencidasETotais() {
        var vencida = criarCom(LocalDate.of(2026, 11, 20), "80.00");
        criarCom(LocalDate.of(2026, 11, 30), "20.00");
        var preciso = new CobrancasService(repository, clientes,
                Clock.fixed(Instant.parse("2026-11-27T18:00:00.987654321Z"), ZoneOffset.UTC), SEM_LIMITE);
        var cancelada = preciso.cancelar(CONTA, vencida.id());
        assertThat(cancelada.situacao()).isEqualTo(SituacaoCobranca.CANCELADA);
        assertThat(cancelada.recebimento()).isNull();
        assertThat(cancelada.cancelamento())
                .isEqualTo(new Cobrancas.CancelamentoResultado(Instant.parse("2026-11-27T18:00:00.987654Z")));
        assertThat(cancelada.valor()).isEqualByComparingTo("80.00");
        assertThat(repository.cancelamentos.get(vencida.id()).autorContaId()).isEqualTo(CONTA);
        assertThat(service.listar(CONTA, 20, null, SituacaoCobranca.ABERTA).itens())
                .extracting(Cobrancas.Resultado::id).doesNotContain(vencida.id()).hasSize(1);
        assertThat(service.listar(CONTA, 20, null, SituacaoCobranca.VENCIDA).itens()).isEmpty();
        assertThat(service.listar(CONTA, 20, null, SituacaoCobranca.CANCELADA).itens()).containsExactly(cancelada);
        assertThat(service.buscar(CONTA, vencida.id())).isEqualTo(cancelada);
        assertThat(service.resumo(CONTA)).isEqualTo(new Cobrancas.Resumo(
                new Cobrancas.Total(1, new BigDecimal("20.00")), new Cobrancas.Total(0, new BigDecimal("0.00")),
                new Cobrancas.Total(0, new BigDecimal("0.00"))));
    }

    @Test
    void cancelar_repetidoDevolveORegistroOriginalMesmoComRelogioAdiante() {
        var criada = service.criar(CONTA, CHAVE, pedido(CLIENTE));
        var original = service.cancelar(CONTA, criada.id());
        var depois = new CobrancasService(repository, clientes, Clock.offset(RELOGIO, Duration.ofDays(2)), SEM_LIMITE);
        assertThat(depois.cancelar(CONTA, criada.id())).isEqualTo(original);
        assertThat(repository.cancelamentos).hasSize(1);
    }

    @Test
    void cancelar_cobrancaRecebidaConflitaSemGravar() {
        var paga = criarEm(LocalDate.of(2026, 11, 26));
        receberNaFixture(paga);
        assertThatThrownBy(() -> service.cancelar(CONTA, paga.id()))
                .isInstanceOf(CobrancaJaRecebidaException.class)
                .hasMessage("Esta cobrança já foi recebida e não pode ser cancelada.");
        assertThat(repository.cancelamentos).isEmpty();
    }

    @Test
    void receber_cobrancaCanceladaConflitaSemGravar() {
        var criada = service.criar(CONTA, CHAVE, pedido(CLIENTE));
        service.cancelar(CONTA, criada.id());
        assertThatThrownBy(() -> service.registrarRecebimento(CONTA, criada.id(), LocalDate.of(2026, 11, 26)))
                .isInstanceOf(CobrancaCanceladaException.class).hasMessage("Esta cobrança foi cancelada.");
        assertThat(repository.recebimentos).isEmpty();
    }

    @Test
    void cancelar_alheiaOuInexistenteRecebeMesmoErroSemGravar() {
        var alheia = service.criar(OUTRA, UUID.randomUUID(), pedido(CLIENTE_B));
        assertThatThrownBy(() -> service.cancelar(CONTA, alheia.id())).isInstanceOf(CobrancaNaoEncontradaException.class);
        assertThatThrownBy(() -> service.cancelar(CONTA, UUID.randomUUID()))
                .isInstanceOf(CobrancaNaoEncontradaException.class);
        assertThat(repository.cancelamentos).isEmpty();
    }

    @Test
    void cancelarEReceber_devemTravarACobrancaAntesDeLerOEstado() {
        var a = service.criar(CONTA, UUID.randomUUID(), pedido(CLIENTE));
        var b = service.criar(CONTA, UUID.randomUUID(), pedido(CLIENTE));
        repository.eventos.clear();
        service.cancelar(CONTA, a.id());
        assertThat(repository.eventos).first().isEqualTo("bloquear " + a.id());
        repository.eventos.clear();
        service.registrarRecebimento(CONTA, b.id(), LocalDate.of(2026, 11, 26));
        assertThat(repository.eventos).first().isEqualTo("bloquear " + b.id());
    }

    @Test
    void cancelar_deveExigirContaECobranca() {
        assertThatThrownBy(() -> service.cancelar(null, UUID.randomUUID())).isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> service.cancelar(CONTA, null)).isInstanceOf(IllegalArgumentException.class);
    }

    private static final Cobrancas.Alteracao TRIMESTRAL = new Cobrancas.Alteracao(
            " Serviço trimestral ", new BigDecimal("300.5"), LocalDate.of(2026, 12, 20));

    @Test
    void alterar_deveTrocarDescricaoValorEVencimentoMantendoClienteECriacao() {
        var criada = service.criar(CONTA, CHAVE, pedido(CLIENTE));
        var preciso = new CobrancasService(repository, clientes,
                Clock.fixed(Instant.parse("2026-11-27T19:00:00.987654321Z"), ZoneOffset.UTC), SEM_LIMITE);
        var alterada = preciso.alterar(CONTA, criada.id(), TRIMESTRAL);
        assertThat(alterada.descricao()).isEqualTo("Serviço trimestral");
        assertThat(alterada.valor()).isEqualTo(new BigDecimal("300.50"));
        assertThat(alterada.vencimento()).isEqualTo(LocalDate.of(2026, 12, 20));
        assertThat(alterada.clienteId()).isEqualTo(CLIENTE);
        assertThat(alterada.criadaEm()).isEqualTo(criada.criadaEm());
        assertThat(alterada.alteradaEm()).isEqualTo(Instant.parse("2026-11-27T19:00:00.987654Z"));
        assertThat(alterada.situacao()).isEqualTo(SituacaoCobranca.ABERTA);
        assertThat(service.buscar(CONTA, criada.id())).isEqualTo(alterada);
        assertThat(service.resumo(CONTA).emAberto()).isEqualTo(new Cobrancas.Total(1, new BigDecimal("300.50")));
    }

    @Test
    void alterar_vencimentoNoPassadoTornaVencidaPeloDiaDeSaoPaulo() {
        var criada = service.criar(CONTA, CHAVE, pedido(CLIENTE));
        var alterada = service.alterar(CONTA, criada.id(),
                new Cobrancas.Alteracao("Serviço mensal", new BigDecimal("250"), LocalDate.of(2026, 11, 26)));
        assertThat(alterada.situacao()).isEqualTo(SituacaoCobranca.VENCIDA);
        assertThat(service.listar(CONTA, 20, null, SituacaoCobranca.VENCIDA).itens()).containsExactly(alterada);
    }

    @Test
    void alterar_semMudancaNaoGravaNemMarcaAlteracao() {
        var criada = service.criar(CONTA, CHAVE, pedido(CLIENTE));
        repository.eventos.clear();
        var mesma = service.alterar(CONTA, criada.id(),
                new Cobrancas.Alteracao("Serviço mensal", new BigDecimal("250.00"), LocalDate.of(2026, 12, 10)));
        assertThat(mesma.alteradaEm()).isNull();
        assertThat(repository.eventos).noneMatch(evento -> evento.startsWith("atualizar"));
    }

    @Test
    void alterar_recebidaOuCanceladaConflitaSemGravar() {
        var paga = criarEm(LocalDate.of(2026, 11, 26));
        receberNaFixture(paga);
        assertThatThrownBy(() -> service.alterar(CONTA, paga.id(), TRIMESTRAL))
                .isInstanceOf(CobrancaJaRecebidaException.class)
                .hasMessage("Esta cobrança já foi recebida e não pode ser alterada.");
        var cancelada = criarEm(LocalDate.of(2026, 11, 26));
        service.cancelar(CONTA, cancelada.id());
        assertThatThrownBy(() -> service.alterar(CONTA, cancelada.id(), TRIMESTRAL))
                .isInstanceOf(CobrancaCanceladaException.class);
        assertThat(repository.eventos).noneMatch(evento -> evento.startsWith("atualizar"));
    }

    @Test
    void alterar_alheiaInexistenteOuInvalidaNaoGrava() {
        var alheia = service.criar(OUTRA, UUID.randomUUID(), pedido(CLIENTE_B));
        assertThatThrownBy(() -> service.alterar(CONTA, alheia.id(), TRIMESTRAL))
                .isInstanceOf(CobrancaNaoEncontradaException.class);
        var propria = service.criar(CONTA, CHAVE, pedido(CLIENTE));
        assertThatThrownBy(() -> service.alterar(CONTA, propria.id(),
                new Cobrancas.Alteracao("Serviço", BigDecimal.ZERO, LocalDate.of(2026, 12, 10))))
                .isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> service.alterar(CONTA, propria.id(), null)).isInstanceOf(IllegalArgumentException.class);
        assertThat(repository.eventos).noneMatch(evento -> evento.startsWith("atualizar"));
        assertThat(service.buscar(CONTA, propria.id()).valor()).isEqualTo(new BigDecimal("250.00"));
    }

    @Test
    void alterar_deveTravarACobrancaAntesDeLerOEstado() {
        var criada = service.criar(CONTA, CHAVE, pedido(CLIENTE));
        repository.eventos.clear();
        service.alterar(CONTA, criada.id(), TRIMESTRAL);
        assertThat(repository.eventos).first().isEqualTo("bloquear " + criada.id());
    }

    @Test
    void criar_repetidoComPedidoOriginalDepoisDaAlteracaoConflita() {
        var criada = service.criar(CONTA, CHAVE, pedido(CLIENTE));
        service.alterar(CONTA, criada.id(), TRIMESTRAL);
        assertThatThrownBy(() -> service.criar(CONTA, CHAVE, pedido(CLIENTE)))
                .isInstanceOf(ConflitoIdempotenciaException.class);
    }

    private void receberNaFixture(Cobranca cobranca) {
        repository.recebimentos.put(cobranca.id(), new Recebimento(CONTA,
                LocalDate.of(2026, 11, 27), RELOGIO.instant()));
    }

    private class Memoria implements CobrancaRepository {
        private final Map<Chave, Cobranca> dados = new HashMap<>();
        private final Map<UUID, Recebimento> recebimentos = new HashMap<>();
        private final Map<UUID, Cancelamento> cancelamentos = new HashMap<>();
        private final List<String> eventos = new ArrayList<>();
        @Override
        public void bloquearChave(UUID contaId, UUID chave) { }

        @Override
        public void bloquearCobranca(UUID contaId, UUID cobrancaId) { eventos.add("bloquear " + cobrancaId); }

        @Override
        public void inserirCancelamento(UUID contaId, UUID cobrancaId, Cancelamento cancelamento) {
            cancelamentos.putIfAbsent(cobrancaId, cancelamento);
        }

        private final Map<UUID, Instant> alteracoes = new HashMap<>();

        @Override
        public void atualizar(UUID contaId, UUID cobrancaId, PedidoCobranca pedido, Instant alteradaEm) {
            eventos.add("atualizar " + cobrancaId);
            dados.replaceAll((chave, c) -> c.contaId().equals(contaId) && c.id().equals(cobrancaId)
                    ? new Cobranca(c.id(), c.contaId(), pedido, c.criadaEm()) : c);
            alteracoes.put(cobrancaId, alteradaEm);
        }
        @Override
        public Optional<Cobranca> buscarPorChave(UUID contaId, UUID chave) {
            return Optional.ofNullable(dados.get(new Chave(contaId, chave)));
        }
        @Override
        public void inserir(UUID chave, Cobranca cobranca) {
            dados.put(new Chave(cobranca.contaId(), chave), cobranca);
        }

        @Override
        public void inserirRecebimento(UUID contaId, UUID cobrancaId, Recebimento recebimento) {
            recebimentos.putIfAbsent(cobrancaId, recebimento);
        }

        @Override
        public Optional<CobrancaLeitura> buscarPorId(UUID contaId, UUID cobrancaId) {
            eventos.add("ler " + cobrancaId);
            return dados.values().stream().filter(c -> c.contaId().equals(contaId) && c.id().equals(cobrancaId))
                    .findFirst().map(this::leitura);
        }

        @Override
        public List<CobrancaLeitura> listar(UUID contaId, int limite, UUID apos, SituacaoCobranca situacao, LocalDate hoje) {
            return dados.values().stream().filter(c -> c.contaId().equals(contaId))
                    .filter(c -> apos == null || c.id().toString().compareTo(apos.toString()) > 0)
                    .filter(c -> switch (situacao) {
                        case ABERTA -> pendente(c);
                        case VENCIDA -> pendente(c) && c.pedido().vencimento().isBefore(hoje);
                        case PAGA -> recebimentos.containsKey(c.id());
                        case CANCELADA -> cancelamentos.containsKey(c.id());
                    }).sorted(Comparator.comparing(c -> c.id().toString())).limit(limite).map(this::leitura).toList();
        }

        @Override
        public Cobrancas.Resumo resumo(UUID contaId, LocalDate hoje, LocalDate inicioMes, LocalDate fimMes) {
            var daConta = dados.values().stream().filter(c -> c.contaId().equals(contaId)).toList();
            var abertas = daConta.stream().filter(this::pendente).toList();
            var vencidas = abertas.stream().filter(c -> c.pedido().vencimento().isBefore(hoje)).toList();
            var recebidas = daConta.stream().filter(c -> recebimentos.containsKey(c.id()))
                    .filter(c -> {
                        var data = recebimentos.get(c.id()).dataRecebimento();
                        return !data.isBefore(inicioMes) && !data.isAfter(fimMes);
                    }).toList();
            return new Cobrancas.Resumo(total(abertas), total(vencidas), total(recebidas));
        }

        private Cobrancas.Total total(List<Cobranca> cobrancas) {
            return new Cobrancas.Total(cobrancas.size(), cobrancas.stream().map(c -> c.pedido().valor())
                    .reduce(BigDecimal.ZERO, BigDecimal::add).setScale(2));
        }

        private boolean pendente(Cobranca cobranca) {
            return !recebimentos.containsKey(cobranca.id()) && !cancelamentos.containsKey(cobranca.id());
        }

        private CobrancaLeitura leitura(Cobranca cobranca) {
            return new CobrancaLeitura(cobranca, cadastro.get(cobranca.pedido().clienteId()).nome(),
                    recebimentos.get(cobranca.id()), cancelamentos.get(cobranca.id()), alteracoes.get(cobranca.id()));
        }
    }
}
