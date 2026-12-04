package br.com.credpay.transacoes.api;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.math.BigDecimal;
import java.time.Instant;
import java.time.LocalDate;
import java.util.UUID;

import br.com.credpay.transacoes.application.CotaContaExcedidaException;
import br.com.credpay.transacoes.application.LimitesConta;
import br.com.credpay.transacoes.application.Cobrancas;
import br.com.credpay.transacoes.application.ClienteNaoEncontradoException;
import br.com.credpay.transacoes.application.ConflitoIdempotenciaException;
import br.com.credpay.transacoes.domain.Cobranca;
import br.com.credpay.transacoes.domain.PedidoCobranca;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.boot.webmvc.test.autoconfigure.MockMvcPrint;
import org.springframework.boot.webmvc.test.autoconfigure.WebMvcTest;
import org.springframework.context.annotation.ComponentScan;
import org.springframework.context.annotation.FilterType;
import org.springframework.context.annotation.Import;
import org.springframework.http.MediaType;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder;

@WebMvcTest(controllers = CobrancaController.class, excludeFilters = @ComponentScan.Filter(
        type = FilterType.ASSIGNABLE_TYPE, classes = SessaoDemoConfiguration.class))
@ActiveProfiles("sessao-demo")
@AutoConfigureMockMvc(print = MockMvcPrint.NONE)
@Import(JacksonConfiguration.class)
class CobrancaControllerTest {
    private static final UUID CONTA = UUID.fromString("11111111-1111-4111-8111-111111111111");
    private static final UUID CLIENTE = UUID.fromString("22222222-2222-4222-8222-222222222222");
    private static final UUID CHAVE = UUID.fromString("33333333-3333-4333-8333-333333333333");
    private static final UUID ID = UUID.fromString("44444444-4444-4444-8444-444444444444");
    private static final String CORPO = """
            {"clienteId":"22222222-2222-4222-8222-222222222222","descricao":"Serviço mensal",
             "valor":12345678901234567.89,"moeda":"BRL","vencimento":"2026-11-28"}
            """;

    @Autowired
    private MockMvc mvc;
    @MockitoBean
    private Cobrancas cobrancas;

    @Test
    void criaRecursoSemExporContaOuPerderPrecisao() throws Exception {
        var pedido = pedido();
        when(cobrancas.criar(CONTA, CHAVE, pedido)).thenReturn(new Cobranca(ID, CONTA, pedido,
                Instant.parse("2026-11-28T12:00:00.123456Z")));
        mvc.perform(criar(CORPO)).andExpect(status().isCreated())
                .andExpect(header().string("Location", "/cobrancas/" + ID))
                .andExpect(header().string("Cache-Control", "no-store"))
                .andExpect(jsonPath("$.id").value(ID.toString()))
                .andExpect(jsonPath("$.clienteId").value(CLIENTE.toString()))
                .andExpect(jsonPath("$.descricao").value("Serviço mensal"))
                .andExpect(jsonPath("$.vencimento").value("2026-11-28"))
                .andExpect(jsonPath("$.criadaEm").value("2026-11-28T12:00:00.123456Z"))
                .andExpect(jsonPath("$.contaId").doesNotExist())
                .andExpect(result -> assertThat(result.getResponse().getContentAsString()
                        .contains("\"valor\":12345678901234567.89")).isTrue());
    }

    @Test
    void exigeContaAutenticadaSemEscolherProprietarioNoCorpo() throws Exception {
        mvc.perform(post("/cobrancas").contentType(MediaType.APPLICATION_JSON).content(CORPO)
                        .header("Idempotency-Key", CHAVE)).andExpect(status().isUnauthorized());
        verifyNoInteractions(cobrancas);
    }

    @Test
    void rejeitaContaEsperadaDiferenteDaSessao() throws Exception {
        mvc.perform(criar(CORPO).header("X-CredPay-Conta", UUID.randomUUID())).andExpect(status().isUnauthorized());
        verifyNoInteractions(cobrancas);
    }

    @Test
    void exigeChaveIdempotente() throws Exception {
        mvc.perform(post("/cobrancas").principal(autenticacao()).contentType(MediaType.APPLICATION_JSON).content(CORPO))
                .andExpect(status().isBadRequest());
        verifyNoInteractions(cobrancas);
    }

    @ParameterizedTest
    @ValueSource(strings = {"", "nao-uuid", "1-1-1-1-1"})
    void rejeitaChaveInvalida(String chave) throws Exception {
        mvc.perform(post("/cobrancas").principal(autenticacao()).contentType(MediaType.APPLICATION_JSON)
                        .content(CORPO).header("Idempotency-Key", chave)).andExpect(status().isBadRequest());
        verifyNoInteractions(cobrancas);
    }

    @ParameterizedTest
    @ValueSource(strings = {"contaId", "situacao", "criadaEm"})
    void rejeitaCamposQueNaoPertencemAoPedido(String campo) throws Exception {
        mvc.perform(criar(CORPO.strip().substring(0, CORPO.strip().length() - 1) + ",\"" + campo + "\":\"extra\"}"))
                .andExpect(status().isBadRequest());
        verifyNoInteractions(cobrancas);
    }

    @ParameterizedTest
    @ValueSource(strings = {"{}", "{", "[]"})
    void rejeitaCorpoIncompletoOuIlegivel(String corpo) throws Exception {
        mvc.perform(criar(corpo)).andExpect(status().isBadRequest());
        verifyNoInteractions(cobrancas);
    }

    @Test
    void naoConverteTextoEmDinheiro() throws Exception {
        mvc.perform(criar(CORPO.replace("12345678901234567.89", "\"10.00\""))).andExpect(status().isBadRequest());
        verifyNoInteractions(cobrancas);
    }

    @ParameterizedTest
    @ValueSource(strings = {"1-1-1-1-1", "nao-uuid"})
    void rejeitaClienteComUuidInvalido(String cliente) throws Exception {
        mvc.perform(criar(CORPO.replace(CLIENTE.toString(), cliente))).andExpect(status().isBadRequest());
        verifyNoInteractions(cobrancas);
    }

    @ParameterizedTest
    @ValueSource(strings = {"2026-02-30", "2026-1-1", "2026-11-28T12:00:00Z", "0000-01-01"})
    void exigeDataIsoValida(String data) throws Exception {
        mvc.perform(criar(CORPO.replace("2026-11-28", data))).andExpect(status().isBadRequest());
        verifyNoInteractions(cobrancas);
    }

    @ParameterizedTest
    @ValueSource(strings = {"0", "-1.00", "10.001", "100000000000000000.00"})
    void rejeitaValorForaDasRegrasSemGravar(String valor) throws Exception {
        mvc.perform(criar(CORPO.replace("12345678901234567.89", valor))).andExpect(status().isUnprocessableContent());
        verifyNoInteractions(cobrancas);
    }

    @Test
    void rejeitaDescricaoVaziaOuMoedaNaoSuportada() throws Exception {
        mvc.perform(criar(CORPO.replace("Serviço mensal", "  "))).andExpect(status().isUnprocessableContent());
        mvc.perform(criar(CORPO.replace("BRL", "USD"))).andExpect(status().isUnprocessableContent());
        verifyNoInteractions(cobrancas);
    }

    @Test
    void naoRevelaExistenciaDeClienteAlheio() throws Exception {
        when(cobrancas.criar(CONTA, CHAVE, pedido())).thenThrow(new ClienteNaoEncontradoException());
        mvc.perform(criar(CORPO)).andExpect(status().isNotFound());
        verify(cobrancas).criar(CONTA, CHAVE, pedido());
    }

    @Test
    void informaConflitoSemSobrescreverPedido() throws Exception {
        when(cobrancas.criar(CONTA, CHAVE, pedido())).thenThrow(new ConflitoIdempotenciaException());
        mvc.perform(criar(CORPO)).andExpect(status().isConflict()).andExpect(jsonPath("$.cota").doesNotExist());
    }

    @Test
    void informaCotaDaDemonstracaoComRecursoELimite() throws Exception {
        when(cobrancas.criar(CONTA, CHAVE, pedido()))
                .thenThrow(new CotaContaExcedidaException(LimitesConta.Recurso.COBRANCAS, 30));
        mvc.perform(criar(CORPO)).andExpect(status().isConflict())
                .andExpect(jsonPath("$.cota").value("cobrancas"))
                .andExpect(jsonPath("$.limite").value(30))
                .andExpect(jsonPath("$.detail").value("Limite da demonstração: até 30 cobranças por conta."));
    }

    @Test
    void rejeitaQueryECorpoAcimaDoLimite() throws Exception {
        mvc.perform(criar(CORPO).queryParam("contaId", CONTA.toString())).andExpect(status().isBadRequest());
        mvc.perform(criar(" ".repeat(8193))).andExpect(status().isContentTooLarge());
        verifyNoInteractions(cobrancas);
    }

    private MockHttpServletRequestBuilder criar(String corpo) {
        return post("/cobrancas").principal(autenticacao()).contentType(MediaType.APPLICATION_JSON)
                .content(corpo).header("Idempotency-Key", CHAVE);
    }

    private UsernamePasswordAuthenticationToken autenticacao() {
        var conta = new ContaDemoPrincipal(CONTA, "conta-ensaio", "hash-ficticio");
        return new UsernamePasswordAuthenticationToken(conta, "", conta.getAuthorities());
    }

    private PedidoCobranca pedido() {
        return new PedidoCobranca(CLIENTE, "Serviço mensal", new BigDecimal("12345678901234567.89"),
                "BRL", LocalDate.of(2026, 11, 28));
    }
}
