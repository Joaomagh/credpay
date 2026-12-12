package br.com.credpay.transacoes.api;

import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.security.SecureRandom;
import java.time.Clock;
import java.time.Instant;
import java.util.Optional;
import java.util.UUID;
import java.util.concurrent.atomic.AtomicLong;

import br.com.credpay.transacoes.application.ChavesApi;
import br.com.credpay.transacoes.application.Pagamentos;
import br.com.credpay.transacoes.domain.ChaveApi;
import tools.jackson.databind.ObjectMapper;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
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

@WebMvcTest(ChaveApiController.class)
@Import({SessaoDemoConfiguration.class, ApiV1SecurityConfiguration.class, SessaoDemoController.class,
        JacksonConfiguration.class})
@ActiveProfiles("sessao-demo")
@AutoConfigureMockMvc(print = MockMvcPrint.NONE)
class ChaveApiControllerTest {

    private static final UUID CONTA = UUID.fromString("0774a5ae-25d6-4b23-9980-70bdd6b44ab0");
    private static final AtomicLong MINUTO = new AtomicLong();

    @Autowired
    private MockMvc mvc;

    @Autowired
    private ObjectMapper json;

    @MockitoBean
    private ChavesApi chaves;

    @MockitoBean
    private Pagamentos pagamentos;

    @MockitoBean
    private JdbcTemplate jdbc;

    @MockitoBean(name = "clock")
    private Clock relogio;

    @BeforeEach
    void preparar() {
        when(relogio.instant()).thenReturn(Instant.parse("2026-12-11T12:00:00Z").plusSeconds(MINUTO.incrementAndGet() * 60));
    }

    @Test
    void sessaoComCsrfGeraChaveMostradaUmaVezSemCache() throws Exception {
        var chave = ChaveApi.gerar(new SecureRandom());
        when(chaves.gerar(CONTA)).thenReturn(chave);
        var sessao = sessao();

        mvc.perform(post("/conta/chaves-api").session(sessao).header("X-CSRF-TOKEN", csrf(sessao))
                        .contentType(MediaType.APPLICATION_JSON).content("{}"))
                .andExpect(status().isCreated())
                .andExpect(header().string("Cache-Control", "no-store"))
                .andExpect(jsonPath("$.chave").value(chave.valor()))
                .andExpect(jsonPath("$.prefixo").value(chave.prefixo()))
                .andExpect(jsonPath("$.hash").doesNotExist());
    }

    @Test
    void semCsrfE403AntesDeGerar() throws Exception {
        mvc.perform(post("/conta/chaves-api").session(sessao()).contentType(MediaType.APPLICATION_JSON).content("{}"))
                .andExpect(status().isForbidden());
        verifyNoInteractions(chaves);
    }

    @Test
    void sessaoAnonimaComCsrfE401() throws Exception {
        var anonima = new MockHttpSession();
        mvc.perform(post("/conta/chaves-api").session(anonima).header("X-CSRF-TOKEN", csrf(anonima))
                        .contentType(MediaType.APPLICATION_JSON).content("{}"))
                .andExpect(status().isUnauthorized());
        verifyNoInteractions(chaves);
    }

    @Test
    void chaveDeApiNaoGeraOutraChave() throws Exception {
        var texto = "cp_test_" + "a".repeat(43);
        when(chaves.autenticar(texto)).thenReturn(Optional.of(CONTA));
        var anonima = new MockHttpSession();

        mvc.perform(post("/conta/chaves-api").session(anonima).header("X-CSRF-TOKEN", csrf(anonima))
                        .header("Authorization", "Bearer " + texto)
                        .contentType(MediaType.APPLICATION_JSON).content("{}"))
                .andExpect(status().isUnauthorized());
        verifyNoInteractions(chaves);
    }

    @Test
    void corpoComCamposEscolhidosPeloClienteE400() throws Exception {
        var sessao = sessao();

        mvc.perform(post("/conta/chaves-api").session(sessao).header("X-CSRF-TOKEN", csrf(sessao))
                        .contentType(MediaType.APPLICATION_JSON).content("{\"chave\":\"cp_test_minha\"}"))
                .andExpect(status().isBadRequest());
        verifyNoInteractions(chaves);
    }

    private MockHttpSession sessao() {
        var conta = new ContaDemoPrincipal(CONTA, "conta-chave", "hash-ficticio");
        var sessao = new MockHttpSession();
        sessao.setAttribute(HttpSessionSecurityContextRepository.SPRING_SECURITY_CONTEXT_KEY, new SecurityContextImpl(
                UsernamePasswordAuthenticationToken.authenticated(conta, null, conta.getAuthorities())));
        return sessao;
    }

    private String csrf(MockHttpSession sessao) throws Exception {
        var resposta = mvc.perform(get("/auth/csrf").session(sessao)).andExpect(status().isOk()).andReturn();
        return json.readTree(resposta.getResponse().getContentAsString()).path("token").asText();
    }
}
