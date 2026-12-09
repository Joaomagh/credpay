package br.com.credpay.transacoes.api;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.math.BigDecimal;
import java.time.Instant;
import java.time.LocalDate;
import java.util.UUID;
import br.com.credpay.transacoes.application.Cobrancas;
import br.com.credpay.transacoes.application.CobrancaNaoEncontradaException;
import br.com.credpay.transacoes.application.ConflitoRecebimentoException;
import br.com.credpay.transacoes.domain.SituacaoCobranca;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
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
class RecebimentoControllerTest {
    private static final UUID CONTA = UUID.fromString("11111111-1111-4111-8111-111111111111");
    private static final UUID CLIENTE = UUID.fromString("22222222-2222-4222-8222-222222222222");
    private static final UUID ID = UUID.fromString("44444444-4444-4444-8444-444444444444");
    private static final LocalDate DATA = LocalDate.of(2026, 11, 3);
    private static final String CAMINHO = "/cobrancas/" + ID + "/recebimento";
    private static final String CORPO = "{\"dataRecebimento\":\"2026-11-03\"}";
    @Autowired private MockMvc mvc;
    @MockitoBean private Cobrancas cobrancas;

    @Test
    void registraIntegralComRespostaAtualSemIdentidadeTecnicaOuChaveAdicional() throws Exception {
        when(cobrancas.registrarRecebimento(CONTA, ID, DATA)).thenReturn(new Cobrancas.Resultado(
                ID, CLIENTE, "Cliente Exemplo", "Serviço mensal", new BigDecimal("12345678901234567.89"),
                "BRL", LocalDate.of(2026, 11, 28), Instant.parse("2026-11-02T12:00:00Z"), SituacaoCobranca.PAGA,
                new Cobrancas.RecebimentoResultado(DATA, Instant.parse("2026-11-04T12:00:00.123456Z"), "MANUAL"), null, null));
        mvc.perform(registrar(CORPO)).andExpect(status().isOk())
                .andExpect(header().string("Cache-Control", "no-store"))
                .andExpect(jsonPath("$.id").value(ID.toString()))
                .andExpect(jsonPath("$.situacao").value("PAGA"))
                .andExpect(jsonPath("$.recebimento.dataRecebimento").value("2026-11-03"))
                .andExpect(jsonPath("$.recebimento.registradoEm").value("2026-11-04T12:00:00.123456Z"))
                .andExpect(jsonPath("$.recebimento.origem").value("MANUAL"))
                .andExpect(jsonPath("$.contaId").doesNotExist())
                .andExpect(jsonPath("$.recebimento.autorContaId").doesNotExist())
                .andExpect(result -> assertThat(result.getResponse().getContentAsString())
                        .contains("\"valor\":12345678901234567.89"));
        verify(cobrancas).registrarRecebimento(CONTA, ID, DATA);
    }

    @Test
    void exigeSessaoEConfereContaEsperadaAntesDaEscrita() throws Exception {
        mvc.perform(post(CAMINHO).contentType(MediaType.APPLICATION_JSON).content(CORPO))
                .andExpect(status().isUnauthorized());
        mvc.perform(registrar(CORPO).header("X-CredPay-Conta", CLIENTE)).andExpect(status().isUnauthorized());
        verifyNoInteractions(cobrancas);
    }

    @ParameterizedTest
    @CsvSource({"ausente,404", "conflito,409", "cancelada,409", "futuro,422"})
    void traduzFalhasDeNegocioSemOcultarConflito(String caso, int esperado) throws Exception {
        RuntimeException falha = switch (caso) {
            case "ausente" -> new CobrancaNaoEncontradaException();
            case "conflito" -> new ConflitoRecebimentoException();
            case "cancelada" -> new br.com.credpay.transacoes.application.CobrancaCanceladaException();
            default -> new IllegalArgumentException("data de recebimento não pode ser futura");
        };
        when(cobrancas.registrarRecebimento(CONTA, ID, DATA)).thenThrow(falha);
        mvc.perform(registrar(CORPO)).andExpect(status().is(esperado))
                .andExpect(jsonPath("$.detail").value(falha.getMessage()));
        verify(cobrancas).registrarRecebimento(CONTA, ID, DATA);
    }

    @ParameterizedTest
    @ValueSource(strings = {"", "null", "{}", "{\"dataRecebimento\":123}", "{\"dataRecebimento\":true}",
            "{\"dataRecebimento\":\"2026-11-03\",\"valor\":10}",
            "{\"dataRecebimento\":\"2026-11-03\",\"autorContaId\":\"escolhido\"}"})
    void recusaCorpoSemDataOuCamposEscolhidosPeloCliente(String corpo) throws Exception {
        mvc.perform(registrar(corpo)).andExpect(status().isBadRequest());
        verifyNoInteractions(cobrancas);
    }

    @ParameterizedTest
    @ValueSource(strings = {"", "2026-02-30", "2026-1-1", "0000-01-01", "10000-01-01", " 2026-11-03", "2026-11-03T00:00:00Z"})
    void recusaDataForaDoContratoIso(String data) throws Exception {
        mvc.perform(registrar("{\"dataRecebimento\":\"" + data + "\"}")).andExpect(status().isBadRequest());
        verifyNoInteractions(cobrancas);
    }

    @ParameterizedTest
    @ValueSource(strings = {"1-1-1-1-1", "invalido"})
    void recusaIdForaDoFormatoCanonico(String id) throws Exception {
        mvc.perform(post("/cobrancas/" + id + "/recebimento").principal(autenticacao())
                .contentType(MediaType.APPLICATION_JSON).content(CORPO)).andExpect(status().isBadRequest());
        verifyNoInteractions(cobrancas);
    }

    @Test
    void recusaQueryECorpoAcimaDoLimite() throws Exception {
        mvc.perform(registrar(CORPO).queryParam("dataRecebimento", "2026-11-04"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.detail").value("Informe somente dataRecebimento em data ISO válida, sem query."));
        mvc.perform(registrar(" ".repeat(8193))).andExpect(status().isContentTooLarge());
        verifyNoInteractions(cobrancas);
    }

    private MockHttpServletRequestBuilder registrar(String corpo) {
        return post(CAMINHO).principal(autenticacao()).contentType(MediaType.APPLICATION_JSON).content(corpo);
    }

    private UsernamePasswordAuthenticationToken autenticacao() {
        var conta = new ContaDemoPrincipal(CONTA, "conta-ensaio", "hash-ficticio");
        return new UsernamePasswordAuthenticationToken(conta, "", conta.getAuthorities());
    }
}
