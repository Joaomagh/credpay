package br.com.credpay.transacoes.api;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.time.Clock;
import java.time.Instant;
import java.util.Optional;
import java.util.UUID;
import java.util.concurrent.atomic.AtomicLong;

import br.com.credpay.transacoes.application.ChavesApi;
import br.com.credpay.transacoes.application.WebhooksConta;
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
import tools.jackson.databind.ObjectMapper;

@WebMvcTest({WebhookContaController.class, ChaveApiController.class})
@Import({SessaoDemoConfiguration.class, ApiV1SecurityConfiguration.class, SessaoDemoController.class,
        JacksonConfiguration.class})
@ActiveProfiles("sessao-demo")
@AutoConfigureMockMvc(print = MockMvcPrint.NONE)
class IntegracoesContaControllerTest {

    private static final UUID CONTA = UUID.fromString("0774a5ae-25d6-4b23-9980-70bdd6b44ab0");
    private static final Instant QUANDO = Instant.parse("2026-12-11T16:00:00.123456Z");
    private static final String SEGREDO = "whsec_" + "s".repeat(43);
    private static final AtomicLong MINUTO = new AtomicLong();

    @Autowired
    private MockMvc mvc;

    @Autowired
    private ObjectMapper json;

    @MockitoBean
    private WebhooksConta webhooks;

    @MockitoBean
    private ChavesApi chaves;

    @MockitoBean
    private JdbcTemplate jdbc;

    @MockitoBean(name = "clock")
    private Clock relogio;

    @BeforeEach
    void preparar() {
        when(relogio.instant()).thenReturn(Instant.parse("2026-12-11T12:00:00Z").plusSeconds(MINUTO.incrementAndGet() * 60));
    }

    @Test
    void configurarWebhookDevolveSegredoUmaVezSemCache() throws Exception {
        when(webhooks.configurar(CONTA, "https://pedidos.exemplo.com/w"))
                .thenReturn(new WebhooksConta.Configurado("https://pedidos.exemplo.com/w", SEGREDO, QUANDO));
        var sessao = sessao();

        mvc.perform(post("/conta/webhook").session(sessao).header("X-CSRF-TOKEN", csrf(sessao))
                        .contentType(MediaType.APPLICATION_JSON).content("{\"url\":\"https://pedidos.exemplo.com/w\"}"))
                .andExpect(status().isOk())
                .andExpect(header().string("Cache-Control", "no-store"))
                .andExpect(jsonPath("$.url").value("https://pedidos.exemplo.com/w"))
                .andExpect(jsonPath("$.segredo").value(SEGREDO))
                .andExpect(jsonPath("$.atualizadoEm").value("2026-12-11T16:00:00.123456Z"));
    }

    @Test
    void urlForaDaRegraE422() throws Exception {
        when(webhooks.configurar(any(), any())).thenThrow(new IllegalArgumentException(
                "url do webhook deve ser https, pública, sem usuário/senha e com até 2048 caracteres"));
        var sessao = sessao();

        mvc.perform(post("/conta/webhook").session(sessao).header("X-CSRF-TOKEN", csrf(sessao))
                        .contentType(MediaType.APPLICATION_JSON).content("{\"url\":\"http://10.0.0.1/w\"}"))
                .andExpect(status().isUnprocessableContent())
                .andExpect(jsonPath("$.detail").value(
                        "url do webhook deve ser https, pública, sem usuário/senha e com até 2048 caracteres"));
    }

    @ParameterizedTest
    @ValueSource(strings = {"{}", "{\"url\":10}", "{\"url\":\"https://e.com\",\"segredo\":\"meu\"}", "[]"})
    void corpoForaDoContratoE400(String corpo) throws Exception {
        var sessao = sessao();

        mvc.perform(post("/conta/webhook").session(sessao).header("X-CSRF-TOKEN", csrf(sessao))
                        .contentType(MediaType.APPLICATION_JSON).content(corpo))
                .andExpect(status().isBadRequest());
        verifyNoInteractions(webhooks);
    }

    @Test
    void configurarExigeCsrfESessao() throws Exception {
        mvc.perform(post("/conta/webhook").session(sessao()).contentType(MediaType.APPLICATION_JSON)
                .content("{\"url\":\"https://e.com/w\"}")).andExpect(status().isForbidden());
        var anonima = new MockHttpSession();
        mvc.perform(post("/conta/webhook").session(anonima).header("X-CSRF-TOKEN", csrf(anonima))
                .contentType(MediaType.APPLICATION_JSON).content("{\"url\":\"https://e.com/w\"}"))
                .andExpect(status().isUnauthorized());
        verifyNoInteractions(webhooks);
    }

    @Test
    void consultarWebhookMostraUrlSemSegredo() throws Exception {
        when(webhooks.consultar(CONTA)).thenReturn(Optional.of(new WebhooksConta.Resumo("https://e.com/w", QUANDO)));

        mvc.perform(get("/conta/webhook").session(sessao()))
                .andExpect(status().isOk())
                .andExpect(header().string("Cache-Control", "no-store"))
                .andExpect(jsonPath("$.url").value("https://e.com/w"))
                .andExpect(jsonPath("$.segredo").doesNotExist());
    }

    @Test
    void contaSemWebhookOuChaveE404() throws Exception {
        when(webhooks.consultar(CONTA)).thenReturn(Optional.empty());
        when(chaves.consultar(CONTA)).thenReturn(Optional.empty());

        mvc.perform(get("/conta/webhook").session(sessao())).andExpect(status().isNotFound());
        mvc.perform(get("/conta/chaves-api").session(sessao())).andExpect(status().isNotFound());
    }

    @Test
    void consultarChaveMostraSoPrefixoEData() throws Exception {
        when(chaves.consultar(CONTA)).thenReturn(Optional.of(new ChavesApi.Resumo("cp_test_AbCd", QUANDO)));

        mvc.perform(get("/conta/chaves-api").session(sessao()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.prefixo").value("cp_test_AbCd"))
                .andExpect(jsonPath("$.criadaEm").value("2026-12-11T16:00:00.123456Z"))
                .andExpect(jsonPath("$.chave").doesNotExist());
    }

    @Test
    void consultasExigemSessao() throws Exception {
        mvc.perform(get("/conta/webhook")).andExpect(status().isUnauthorized());
        mvc.perform(get("/conta/chaves-api")).andExpect(status().isUnauthorized());
    }

    private MockHttpSession sessao() {
        var conta = new ContaDemoPrincipal(CONTA, "conta-integracoes", "hash-ficticio");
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
