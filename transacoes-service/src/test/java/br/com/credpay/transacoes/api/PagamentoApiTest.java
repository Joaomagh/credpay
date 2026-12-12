package br.com.credpay.transacoes.api;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.request;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.time.Clock;
import java.time.Instant;
import java.util.Optional;
import java.util.UUID;
import java.util.concurrent.atomic.AtomicLong;

import br.com.credpay.transacoes.application.ChavesApi;
import br.com.credpay.transacoes.application.ConflitoIdempotenciaException;
import br.com.credpay.transacoes.application.EstornoNaoPermitidoException;
import br.com.credpay.transacoes.application.CotaContaExcedidaException;
import br.com.credpay.transacoes.application.LimitesConta;
import br.com.credpay.transacoes.application.PagamentoNaoEncontradoException;
import br.com.credpay.transacoes.application.Pagamentos;
import br.com.credpay.transacoes.domain.ChaveIdempotencia;
import br.com.credpay.transacoes.domain.Pagamento;
import br.com.credpay.transacoes.domain.PedidoPagamento;
import br.com.credpay.transacoes.domain.SituacaoPagamento;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.boot.webmvc.test.autoconfigure.MockMvcPrint;
import org.springframework.boot.webmvc.test.autoconfigure.WebMvcTest;
import org.springframework.context.annotation.Import;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.mock.web.MockHttpSession;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.context.SecurityContextImpl;
import org.springframework.security.web.context.HttpSessionSecurityContextRepository;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder;

@WebMvcTest(PagamentoController.class)
@Import({SessaoDemoConfiguration.class, ApiV1SecurityConfiguration.class, SessaoDemoController.class,
        JacksonConfiguration.class})
@ActiveProfiles("sessao-demo")
@AutoConfigureMockMvc(print = MockMvcPrint.NONE)
class PagamentoApiTest {

    private static final UUID CONTA = UUID.fromString("0774a5ae-25d6-4b23-9980-70bdd6b44ab0");
    private static final UUID PAGAMENTO = UUID.fromString("9b0a7c35-58c3-4d43-9c55-0a0c8a2f9d11");
    private static final String CHAVE = "cp_test_" + "a".repeat(43);
    private static final Instant CRIADO = Instant.parse("2026-12-11T13:00:00.123456Z");
    private static final AtomicLong MINUTO = new AtomicLong();

    @Autowired
    private MockMvc mvc;

    @MockitoBean
    private Pagamentos pagamentos;

    @MockitoBean
    private ChavesApi chaves;

    @MockitoBean
    private JdbcTemplate jdbc;

    @MockitoBean(name = "clock")
    private Clock relogio;

    @BeforeEach
    void preparar() {
        when(relogio.instant()).thenReturn(Instant.parse("2026-12-11T12:00:00Z").plusSeconds(MINUTO.incrementAndGet() * 60));
        when(chaves.autenticar(any())).thenReturn(Optional.empty());
        when(chaves.autenticar(CHAVE)).thenReturn(Optional.of(CONTA));
    }

    private static Pagamento pagamento(String referencia) {
        return new Pagamento(PAGAMENTO, CONTA, new PedidoPagamento(5000, referencia), SituacaoPagamento.PENDENTE, CRIADO);
    }

    private static MockHttpServletRequestBuilder criacao(String corpo) {
        return post("/v1/pagamentos").header("Authorization", "Bearer " + CHAVE).header("Idempotency-Key", "pedido-1042")
                .contentType(MediaType.APPLICATION_JSON).content(corpo);
    }

    @Test
    void criarComChaveDeApiResponde202PendenteSemSessaoNemCsrf() throws Exception {
        when(pagamentos.criar(CONTA, new ChaveIdempotencia("pedido-1042"), new PedidoPagamento(5000, "pedido-1042")))
                .thenReturn(pagamento("pedido-1042"));

        mvc.perform(criacao("{\"valor\":5000,\"referenciaExterna\":\"pedido-1042\"}"))
                .andExpect(status().isAccepted())
                .andExpect(header().string("Location", "/v1/pagamentos/" + PAGAMENTO))
                .andExpect(header().string("Cache-Control", "no-store"))
                .andExpect(header().doesNotExist("Set-Cookie"))
                .andExpect(request().sessionAttributeDoesNotExist(
                        HttpSessionSecurityContextRepository.SPRING_SECURITY_CONTEXT_KEY))
                .andExpect(jsonPath("$.id").value(PAGAMENTO.toString()))
                .andExpect(jsonPath("$.status").value("PENDENTE"))
                .andExpect(jsonPath("$.valor").value(5000))
                .andExpect(jsonPath("$.moeda").value("BRL"))
                .andExpect(jsonPath("$.referenciaExterna").value("pedido-1042"))
                .andExpect(jsonPath("$.criadoEm").value("2026-12-11T13:00:00.123456Z"));
    }

    @Test
    void semChaveDeApiE401AntesDoServico() throws Exception {
        mvc.perform(post("/v1/pagamentos").header("Idempotency-Key", "pedido-1042")
                        .contentType(MediaType.APPLICATION_JSON).content("{\"valor\":5000}"))
                .andExpect(status().isUnauthorized());
        verifyNoInteractions(pagamentos);
    }

    @ParameterizedTest
    @ValueSource(strings = {"Bearer cp_test_desconhecida", "Basic dXN1YXJpbzpzZW5oYQ==", "cp_test_aaaa", "Bearer", "Bearer  "})
    void chaveInvalidaOuEsquemaErradoE401(String autorizacao) throws Exception {
        mvc.perform(post("/v1/pagamentos").header("Authorization", autorizacao).header("Idempotency-Key", "k")
                        .contentType(MediaType.APPLICATION_JSON).content("{\"valor\":5000}"))
                .andExpect(status().isUnauthorized());
        mvc.perform(get("/v1/pagamentos/" + PAGAMENTO).header("Authorization", autorizacao))
                .andExpect(status().isUnauthorized());
        verifyNoInteractions(pagamentos);
    }

    @Test
    void sessaoDoPainelNaoAutenticaAApi() throws Exception {
        var conta = new ContaDemoPrincipal(CONTA, "conta-painel", "hash-ficticio");
        var sessao = new MockHttpSession();
        sessao.setAttribute(HttpSessionSecurityContextRepository.SPRING_SECURITY_CONTEXT_KEY, new SecurityContextImpl(
                UsernamePasswordAuthenticationToken.authenticated(conta, null, conta.getAuthorities())));

        mvc.perform(get("/v1/pagamentos/" + PAGAMENTO).session(sessao)).andExpect(status().isUnauthorized());
        verifyNoInteractions(pagamentos);
    }

    @Test
    void chaveDeApiNaoAbreRotasDoPainel() throws Exception {
        mvc.perform(get("/cobrancas").header("Authorization", "Bearer " + CHAVE)).andExpect(status().isUnauthorized());
    }

    @Test
    void consultarDevolveOPagamentoDaContaDaChave() throws Exception {
        when(pagamentos.buscar(CONTA, PAGAMENTO)).thenReturn(pagamento(null));

        mvc.perform(get("/v1/pagamentos/" + PAGAMENTO).header("Authorization", "Bearer " + CHAVE))
                .andExpect(status().isOk())
                .andExpect(header().string("Cache-Control", "no-store"))
                .andExpect(jsonPath("$.status").value("PENDENTE"))
                .andExpect(jsonPath("$.valor").value(5000))
                .andExpect(jsonPath("$.referenciaExterna").isEmpty())
                .andExpect(jsonPath("$.decididoEm").isEmpty());
    }

    @Test
    void consultaDePagamentoDecididoTrazSituacaoEInstante() throws Exception {
        when(pagamentos.buscar(CONTA, PAGAMENTO)).thenReturn(pagamento(null).decidir(CRIADO.plusSeconds(2)));

        mvc.perform(get("/v1/pagamentos/" + PAGAMENTO).header("Authorization", "Bearer " + CHAVE))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("APROVADO"))
                .andExpect(jsonPath("$.decididoEm").value("2026-12-11T13:00:02.123456Z"));
    }

    @Test
    void pagamentoDeOutraContaOuInexistenteE404() throws Exception {
        when(pagamentos.buscar(CONTA, PAGAMENTO)).thenThrow(new PagamentoNaoEncontradoException());

        mvc.perform(get("/v1/pagamentos/" + PAGAMENTO).header("Authorization", "Bearer " + CHAVE))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.detail").value("pagamento não encontrado"));
    }

    @Test
    void estornoDevolveOPagamentoEstornadoComInstante() throws Exception {
        var decidido = pagamento(null).decidir(CRIADO.plusSeconds(2));
        when(pagamentos.estornar(CONTA, PAGAMENTO)).thenReturn(decidido.estornar(CRIADO.plusSeconds(60)));

        mvc.perform(post("/v1/pagamentos/" + PAGAMENTO + "/estorno").header("Authorization", "Bearer " + CHAVE))
                .andExpect(status().isOk())
                .andExpect(header().string("Cache-Control", "no-store"))
                .andExpect(jsonPath("$.status").value("ESTORNADO"))
                .andExpect(jsonPath("$.decididoEm").value("2026-12-11T13:00:02.123456Z"))
                .andExpect(jsonPath("$.estornadoEm").value("2026-12-11T13:01:00.123456Z"));
    }

    @Test
    void estornoDePagamentoNaoAprovadoE409() throws Exception {
        when(pagamentos.estornar(CONTA, PAGAMENTO)).thenThrow(new EstornoNaoPermitidoException(SituacaoPagamento.RECUSADO));

        mvc.perform(post("/v1/pagamentos/" + PAGAMENTO + "/estorno").header("Authorization", "Bearer " + CHAVE))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.detail").value("Só pagamento aprovado pode ser estornado; este está RECUSADO."));
    }

    @Test
    void estornoDeOutraContaE404ESemChaveE401() throws Exception {
        when(pagamentos.estornar(CONTA, PAGAMENTO)).thenThrow(new PagamentoNaoEncontradoException());

        mvc.perform(post("/v1/pagamentos/" + PAGAMENTO + "/estorno").header("Authorization", "Bearer " + CHAVE))
                .andExpect(status().isNotFound());
        mvc.perform(post("/v1/pagamentos/" + PAGAMENTO + "/estorno")).andExpect(status().isUnauthorized());
        mvc.perform(post("/v1/pagamentos/nao-e-uuid/estorno").header("Authorization", "Bearer " + CHAVE))
                .andExpect(status().isBadRequest());
    }

    @Test
    void identificadorForaDoFormatoE400() throws Exception {
        mvc.perform(get("/v1/pagamentos/nao-e-uuid").header("Authorization", "Bearer " + CHAVE))
                .andExpect(status().isBadRequest());
        verifyNoInteractions(pagamentos);
    }

    @Test
    void mesmaChaveComOutroPayloadE409() throws Exception {
        when(pagamentos.criar(any(), any(), any())).thenThrow(new ConflitoIdempotenciaException());

        mvc.perform(criacao("{\"valor\":5001}")).andExpect(status().isConflict());
    }

    @Test
    void cotaCheiaE409ComCotaELimite() throws Exception {
        when(pagamentos.criar(any(), any(), any())).thenThrow(
                new CotaContaExcedidaException(LimitesConta.Recurso.PAGAMENTOS, 100));

        mvc.perform(criacao("{\"valor\":5000}")).andExpect(status().isConflict())
                .andExpect(jsonPath("$.cota").value("pagamentos"))
                .andExpect(jsonPath("$.limite").value(100))
                .andExpect(jsonPath("$.detail").value("Limite da demonstração: até 100 pagamentos por conta."));
    }

    @ParameterizedTest
    @ValueSource(strings = {"{\"valor\":50.5}", "{\"valor\":\"5000\"}", "{\"valor\":5000.0}", "{}", "{\"valor\":null}",
            "{\"valor\":5000,\"extra\":1}", "{\"valor\":99999999999999999999}", "[]", "{\"valor\":true}",
            "{\"valor\":5000,\"referenciaExterna\":10}"})
    void corpoForaDoContratoE400SemChamarServico(String corpo) throws Exception {
        mvc.perform(criacao(corpo)).andExpect(status().isBadRequest());
        verifyNoInteractions(pagamentos);
    }

    @ParameterizedTest
    @ValueSource(strings = {"{\"valor\":0}", "{\"valor\":100000001}", "{\"valor\":5000,\"referenciaExterna\":\"com espaço\"}"})
    void valorOuReferenciaForaDasRegrasE422(String corpo) throws Exception {
        mvc.perform(criacao(corpo)).andExpect(status().isUnprocessableContent());
        verifyNoInteractions(pagamentos);
    }

    @Test
    void idempotencyKeyAusenteOuInvalidaE400() throws Exception {
        mvc.perform(post("/v1/pagamentos").header("Authorization", "Bearer " + CHAVE)
                        .contentType(MediaType.APPLICATION_JSON).content("{\"valor\":5000}"))
                .andExpect(status().isBadRequest());
        mvc.perform(post("/v1/pagamentos").header("Authorization", "Bearer " + CHAVE).header("Idempotency-Key", "a b")
                        .contentType(MediaType.APPLICATION_JSON).content("{\"valor\":5000}"))
                .andExpect(status().isBadRequest());
        verifyNoInteractions(pagamentos);
    }

    @Test
    void rotaOuMetodoForaDaApiENegado() throws Exception {
        mvc.perform(delete("/v1/pagamentos/" + PAGAMENTO).header("Authorization", "Bearer " + CHAVE))
                .andExpect(status().isForbidden());
        mvc.perform(get("/v1/outra").header("Authorization", "Bearer " + CHAVE)).andExpect(status().isForbidden());
        verifyNoInteractions(pagamentos);
    }

    @Test
    void criacaoConsomeLimitePorContaEInformaEspera() throws Exception {
        when(pagamentos.criar(any(), any(), any())).thenReturn(pagamento(null));
        for (int tentativa = 0; tentativa < 12; tentativa++) {
            mvc.perform(criacao("{\"valor\":5000}")).andExpect(status().isAccepted());
        }
        mvc.perform(criacao("{\"valor\":5000}"))
                .andExpect(status().isTooManyRequests())
                .andExpect(header().string("Retry-After", "60"));
    }

    @Test
    void autenticacaoUsaOTextoExatoDaChave() throws Exception {
        when(pagamentos.buscar(CONTA, PAGAMENTO)).thenReturn(pagamento(null));

        mvc.perform(get("/v1/pagamentos/" + PAGAMENTO).header("Authorization", "Bearer " + CHAVE)).andExpect(status().isOk());

        verify(chaves).autenticar(CHAVE);
    }
}
