package br.com.credpay.transacoes.api;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.math.BigDecimal;
import java.time.Instant;
import java.time.LocalDate;
import java.util.UUID;

import br.com.credpay.transacoes.application.Cobrancas;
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
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;

@WebMvcTest(controllers = CobrancaController.class, excludeFilters = @ComponentScan.Filter(
        type = FilterType.ASSIGNABLE_TYPE, classes = SessaoDemoConfiguration.class))
@ActiveProfiles("sessao-demo")
@AutoConfigureMockMvc(print = MockMvcPrint.NONE)
@Import(JacksonConfiguration.class)
class ConsultaCobrancaControllerTest {
    private static final UUID CONTA = UUID.fromString("11111111-1111-4111-8111-111111111111");
    private static final UUID CLIENTE = UUID.fromString("22222222-2222-4222-8222-222222222222");
    private static final UUID ID = UUID.fromString("44444444-4444-4444-8444-444444444444");
    @Autowired private MockMvc mvc;
    @MockitoBean private Cobrancas cobrancas;

    @Test
    void consultaDetalheComPrecisaoESemIdentidadeTecnica() throws Exception {
        when(cobrancas.buscar(CONTA, ID)).thenReturn(resultado());
        mvc.perform(get("/cobrancas/" + ID).principal(autenticacao()))
                .andExpect(status().isOk()).andExpect(header().string("Cache-Control", "no-store"))
                .andExpect(jsonPath("$.clienteNome").value("Cliente de ensaio"))
                .andExpect(jsonPath("$.situacao").value("VENCIDA"))
                .andExpect(jsonPath("$.recebimento").isEmpty())
                .andExpect(jsonPath("$.contaId").doesNotExist())
                .andExpect(result -> assertThat(result.getResponse().getContentAsString())
                        .contains("\"valor\":12345678901234567.89"));
    }

    @Test
    void listaPadraoEComFiltrosCursorELimite() throws Exception {
        when(cobrancas.listar(CONTA, 20, null, br.com.credpay.transacoes.domain.SituacaoCobranca.ABERTA))
                .thenReturn(new Cobrancas.Pagina(java.util.List.of(resultado()), ID));
        mvc.perform(get("/cobrancas").principal(autenticacao())).andExpect(status().isOk())
                .andExpect(header().string("Cache-Control", "no-store"))
                .andExpect(jsonPath("$.itens[0].id").value(ID.toString()))
                .andExpect(jsonPath("$.proximo").value(ID.toString()));
        when(cobrancas.listar(CONTA, 1, ID, br.com.credpay.transacoes.domain.SituacaoCobranca.PAGA))
                .thenReturn(new Cobrancas.Pagina(java.util.List.of(), null));
        mvc.perform(get("/cobrancas").principal(autenticacao()).queryParam("limite", "1")
                        .queryParam("apos", ID.toString()).queryParam("situacao", "PAGA"))
                .andExpect(status().isOk()).andExpect(jsonPath("$.itens").isEmpty());
        verify(cobrancas).listar(CONTA, 1, ID, br.com.credpay.transacoes.domain.SituacaoCobranca.PAGA);
    }

    @ParameterizedTest
    @ValueSource(strings = {"limite=0", "limite=21", "limite=01", "limite=+1", "limite=abc",
            "limite=", "situacao=paga", "situacao=", "situacao=OUTRA", "apos=1-1-1-1-1",
            "contaId=qualquer", "limite=1&limite=2", "situacao=PAGA&situacao=ABERTA"})
    void rejeitaParametrosAmbiguosOuForaDoContrato(String query) throws Exception {
        mvc.perform(get("/cobrancas?" + query).principal(autenticacao())).andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.detail").value(
                        "Use somente situacao (ABERTA, VENCIDA, PAGA ou CANCELADA), limite de 1 a 20 e apos UUID, sem repetição."));
        verifyNoInteractions(cobrancas);
    }

    @Test
    void exigeSessaoEConfereContaEsperadaNasDuasRotas() throws Exception {
        for (var path : java.util.List.of("/cobrancas", "/cobrancas/" + ID)) {
            mvc.perform(get(path)).andExpect(status().isUnauthorized());
            mvc.perform(get(path).principal(autenticacao()).header("X-CredPay-Conta", CLIENTE))
                    .andExpect(status().isUnauthorized());
        }
        verifyNoInteractions(cobrancas);
    }

    @Test
    void resumoDevolveTotaisDaContaSemCache() throws Exception {
        when(cobrancas.resumo(CONTA)).thenReturn(new Cobrancas.Resumo(
                new Cobrancas.Total(3, new BigDecimal("175.50")), new Cobrancas.Total(1, new BigDecimal("100.00")),
                new Cobrancas.Total(0, new BigDecimal("0.00"))));
        mvc.perform(get("/cobrancas/resumo").principal(autenticacao()))
                .andExpect(status().isOk()).andExpect(header().string("Cache-Control", "no-store"))
                .andExpect(jsonPath("$.emAberto.quantidade").value(3))
                .andExpect(jsonPath("$.vencidas.quantidade").value(1))
                .andExpect(jsonPath("$.contaId").doesNotExist())
                .andExpect(result -> assertThat(result.getResponse().getContentAsString())
                        .contains("\"valor\":175.50").contains("\"valor\":0.00"));
    }

    @Test
    void resumoExigeSessaoContaEsperadaESemQuery() throws Exception {
        mvc.perform(get("/cobrancas/resumo")).andExpect(status().isUnauthorized());
        mvc.perform(get("/cobrancas/resumo").principal(autenticacao()).header("X-CredPay-Conta", CLIENTE))
                .andExpect(status().isUnauthorized());
        mvc.perform(get("/cobrancas/resumo").principal(autenticacao()).queryParam("contaId", CLIENTE.toString()))
                .andExpect(status().isBadRequest());
        verifyNoInteractions(cobrancas);
    }

    @Test
    void recursoAusenteOuAlheioRecebeMesmo404() throws Exception {
        when(cobrancas.buscar(CONTA, ID))
                .thenThrow(new br.com.credpay.transacoes.application.CobrancaNaoEncontradaException());
        mvc.perform(get("/cobrancas/" + ID).principal(autenticacao())).andExpect(status().isNotFound())
                .andExpect(jsonPath("$.detail").value("cobrança não encontrada"));
        verify(cobrancas).buscar(CONTA, ID);
    }

    @Test
    void detalheRejeitaIdOuQueryInvalidos() throws Exception {
        mvc.perform(get("/cobrancas/1-1-1-1-1").principal(autenticacao())).andExpect(status().isBadRequest());
        mvc.perform(get("/cobrancas/" + ID).principal(autenticacao()).queryParam("contaId", CONTA.toString()))
                .andExpect(status().isBadRequest());
        verifyNoInteractions(cobrancas);
    }

    private Cobrancas.Resultado resultado() {
        return new Cobrancas.Resultado(ID, CLIENTE, "Cliente de ensaio", "Serviço mensal",
                new BigDecimal("12345678901234567.89"), "BRL", LocalDate.of(2026, 11, 28),
                Instant.parse("2026-11-28T12:00:00.123456Z"),
                br.com.credpay.transacoes.domain.SituacaoCobranca.VENCIDA, null, null, null);
    }

    private UsernamePasswordAuthenticationToken autenticacao() {
        var conta = new ContaDemoPrincipal(CONTA, "conta-ensaio", "hash-ficticio");
        return new UsernamePasswordAuthenticationToken(conta, "", conta.getAuthorities());
    }
}
