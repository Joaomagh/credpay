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
import br.com.credpay.transacoes.application.CobrancaJaRecebidaException;
import br.com.credpay.transacoes.application.CobrancaNaoEncontradaException;
import br.com.credpay.transacoes.application.Cobrancas;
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
class AlteracaoControllerTest {
    private static final UUID CONTA = UUID.fromString("11111111-1111-4111-8111-111111111111");
    private static final UUID CLIENTE = UUID.fromString("22222222-2222-4222-8222-222222222222");
    private static final UUID ID = UUID.fromString("44444444-4444-4444-8444-444444444444");
    private static final String CAMINHO = "/cobrancas/" + ID + "/alteracao";
    @Autowired private MockMvc mvc;
    @MockitoBean private Cobrancas cobrancas;

    private static final String CORPO =
            "{\"descricao\":\"Serviço trimestral\",\"valor\":12345678901234567.80,\"vencimento\":\"2026-12-20\"}";
    private static final Cobrancas.Alteracao ALTERACAO = new Cobrancas.Alteracao(
            "Serviço trimestral", new BigDecimal("12345678901234567.80"), LocalDate.of(2026, 12, 20));

    @Test
    void alteraSomenteDescricaoValorEVencimentoEDevolveInstanteDaAlteracao() throws Exception {
        when(cobrancas.alterar(CONTA, ID, ALTERACAO)).thenReturn(new Cobrancas.Resultado(
                ID, CLIENTE, "Cliente Exemplo", "Serviço trimestral", new BigDecimal("12345678901234567.80"), "BRL",
                LocalDate.of(2026, 12, 20), Instant.parse("2026-11-02T12:00:00Z"), SituacaoCobranca.ABERTA, null, null,
                Instant.parse("2026-11-27T19:00:00.987654Z")));
        mvc.perform(alterar(CORPO)).andExpect(status().isOk())
                .andExpect(header().string("Cache-Control", "no-store"))
                .andExpect(jsonPath("$.alteradaEm").value("2026-11-27T19:00:00.987654Z"))
                .andExpect(jsonPath("$.contaId").doesNotExist())
                .andExpect(result -> assertThat(result.getResponse().getContentAsString())
                        .contains("\"valor\":12345678901234567.80"));
        verify(cobrancas).alterar(CONTA, ID, ALTERACAO);
    }

    @Test
    void exigeSessaoEConfereContaEsperadaAntesDaEscrita() throws Exception {
        mvc.perform(post(CAMINHO).contentType(MediaType.APPLICATION_JSON).content(CORPO))
                .andExpect(status().isUnauthorized());
        mvc.perform(alterar(CORPO).header("X-CredPay-Conta", CLIENTE)).andExpect(status().isUnauthorized());
        verifyNoInteractions(cobrancas);
    }

    @ParameterizedTest
    @CsvSource({"ausente,404", "recebida,409", "cancelada,409", "invalida,422"})
    void traduzFalhasDeNegocio(String caso, int esperado) throws Exception {
        RuntimeException falha = switch (caso) {
            case "ausente" -> new CobrancaNaoEncontradaException();
            case "recebida" -> new CobrancaJaRecebidaException("alterada");
            case "cancelada" -> new br.com.credpay.transacoes.application.CobrancaCanceladaException();
            default -> new IllegalArgumentException("valor BRL inválido");
        };
        when(cobrancas.alterar(CONTA, ID, ALTERACAO)).thenThrow(falha);
        mvc.perform(alterar(CORPO)).andExpect(status().is(esperado))
                .andExpect(jsonPath("$.detail").value(falha.getMessage()));
    }

    @ParameterizedTest
    @ValueSource(strings = {"", "null", "{}", "[]",
            "{\"descricao\":\"Serviço\",\"valor\":10.00}",
            "{\"descricao\":\"Serviço\",\"valor\":10.00,\"vencimento\":\"2026-02-30\"}",
            "{\"descricao\":\"Serviço\",\"valor\":10.00,\"vencimento\":\"2026-12-20\",\"clienteId\":\"x\"}",
            "{\"descricao\":\"Serviço\",\"valor\":10.00,\"vencimento\":\"2026-12-20\",\"moeda\":\"USD\"}"})
    void recusaCorpoIncompletoOuComCamposForaDaAlteracao(String corpo) throws Exception {
        mvc.perform(alterar(corpo)).andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.detail").value("Informe somente descricao, valor e vencimento em JSON válido, sem query."));
        verifyNoInteractions(cobrancas);
    }

    @Test
    void recusaQueryIdInvalidoECorpoAcimaDoLimite() throws Exception {
        mvc.perform(alterar(CORPO).queryParam("clienteId", CLIENTE.toString())).andExpect(status().isBadRequest());
        mvc.perform(post("/cobrancas/1-1-1-1-1/alteracao").principal(autenticacao())
                .contentType(MediaType.APPLICATION_JSON).content(CORPO)).andExpect(status().isBadRequest());
        mvc.perform(alterar(" ".repeat(8193))).andExpect(status().isContentTooLarge());
        verifyNoInteractions(cobrancas);
    }

    private MockHttpServletRequestBuilder alterar(String corpo) {
        return post(CAMINHO).principal(autenticacao()).contentType(MediaType.APPLICATION_JSON).content(corpo);
    }

    private UsernamePasswordAuthenticationToken autenticacao() {
        var conta = new ContaDemoPrincipal(CONTA, "conta-ensaio", "hash-ficticio");
        return new UsernamePasswordAuthenticationToken(conta, "", conta.getAuthorities());
    }
}
