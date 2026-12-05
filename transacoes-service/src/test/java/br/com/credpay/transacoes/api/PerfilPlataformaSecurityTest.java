package br.com.credpay.transacoes.api;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.time.Clock;
import java.time.Instant;
import java.util.List;
import java.util.UUID;

import br.com.credpay.transacoes.application.AtividadeContas;
import br.com.credpay.transacoes.application.BuscarTransacao;
import br.com.credpay.transacoes.application.CriarTransacao;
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
import org.springframework.jdbc.core.RowMapper;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.mock.web.MockHttpSession;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.context.SecurityContextImpl;
import org.springframework.security.web.context.HttpSessionSecurityContextRepository;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder;

/**
 * No perfil público de plataforma o simulador legado continua no código, mas fica inacessível pelo servidor:
 * esconder a navegação não basta.
 */
@WebMvcTest(value = TransacaoController.class, properties = "CREDPAY_ORIGIN_TOKEN=" + PerfilPlataformaSecurityTest.ORIGEM)
@Import({SessaoDemoConfiguration.class, SessaoDemoController.class})
@ActiveProfiles("public-platform")
@AutoConfigureMockMvc(print = MockMvcPrint.NONE)
class PerfilPlataformaSecurityTest {

    static final String ORIGEM = "origem-ficticia-de-teste-com-mais-de-43-caracteres_0123456789";
    private static final UUID CONTA = UUID.fromString("0774a5ae-25d6-4b23-9980-70bdd6b44ab0");
    private static final Instant AGORA = Instant.parse("2026-12-04T12:00:00Z");

    @Autowired
    private MockMvc mvc;

    @Autowired
    private ObjectMapper json;

    @MockitoBean
    private CriarTransacao criarTransacao;

    @MockitoBean
    private BuscarTransacao buscarTransacao;

    @MockitoBean
    private JdbcTemplate jdbc;

    @MockitoBean(name = "clock")
    private Clock relogio;

    @MockitoBean
    private AtividadeContas atividade;

    @Autowired
    private PasswordEncoder encoder;

    @BeforeEach
    void relogioFixo() {
        when(relogio.instant()).thenReturn(AGORA);
    }

    @Test
    void sessaoValidaPeloProxyDeveFuncionarNasRotasDeConta() throws Exception {
        mvc.perform(viaProxy(get("/auth/sessao")).session(sessao())).andExpect(status().isOk());
    }

    @Test
    @SuppressWarnings("unchecked")
    void loginComSucessoDeveRegistrarUltimoAcessoDaConta_eFalhaNao() throws Exception {
        var conta = new ContaDemoPrincipal(CONTA, "pessoa@example.com", encoder.encode("senha-ficticia-correta"));
        when(jdbc.query(anyString(), any(RowMapper.class), any(), any())).thenReturn(List.of(conta));

        var errada = new MockHttpSession();
        mvc.perform(viaProxy(post("/auth/login")).session(errada).header("X-CSRF-TOKEN", csrf(errada))
                        .contentType(MediaType.APPLICATION_FORM_URLENCODED)
                        .param("usuario", "pessoa@example.com").param("senha", "senha-ficticia-errada"))
                .andExpect(status().isUnauthorized());
        verifyNoInteractions(atividade);

        var sessao = new MockHttpSession();
        mvc.perform(viaProxy(post("/auth/login")).session(sessao).header("X-CSRF-TOKEN", csrf(sessao))
                        .contentType(MediaType.APPLICATION_FORM_URLENCODED)
                        .param("usuario", "pessoa@example.com").param("senha", "senha-ficticia-correta"))
                .andExpect(status().isNoContent());
        verify(atividade).registrarAcesso(CONTA, AGORA);
    }

    @Test
    void limitePorIpDeveSeguirOVisitanteInformadoPeloProxy() throws Exception {
        for (int pedido = 0; pedido < 30; pedido++) {
            mvc.perform(viaProxy(get("/auth/csrf")).header("X-CredPay-Cliente-IP", "203.0.113.7"))
                    .andExpect(status().isOk());
        }
        mvc.perform(viaProxy(get("/auth/csrf")).header("X-CredPay-Cliente-IP", "203.0.113.7"))
                .andExpect(status().isTooManyRequests());
        mvc.perform(viaProxy(get("/auth/csrf")).header("X-CredPay-Cliente-IP", "198.51.100.9"))
                .andExpect(status().isOk());
    }

    @Test
    void simuladorLegadoDeveSerRecusadoMesmoComSessaoECsrf() throws Exception {
        var sessao = sessao();
        var csrf = csrf(sessao);
        mvc.perform(viaProxy(post("/transacoes")).session(sessao).header("X-CSRF-TOKEN", csrf)
                        .header("Idempotency-Key", UUID.randomUUID().toString())
                        .contentType(MediaType.APPLICATION_JSON).content("{\"valor\":\"10.00\",\"moeda\":\"BRL\"}"))
                .andExpect(status().isForbidden());
        mvc.perform(viaProxy(get("/transacoes/" + UUID.randomUUID())).session(sessao))
                .andExpect(status().isForbidden());
        verifyNoInteractions(criarTransacao, buscarTransacao);
    }

    private MockHttpServletRequestBuilder viaProxy(MockHttpServletRequestBuilder pedido) {
        return pedido.header("X-CredPay-Origin", ORIGEM).header("X-Forwarded-Proto", "https");
    }

    private MockHttpSession sessao() {
        var conta = new ContaDemoPrincipal(CONTA, "cliente-conta", "hash-ficticio");
        var autenticacao = UsernamePasswordAuthenticationToken.authenticated(conta, null, conta.getAuthorities());
        var sessao = new MockHttpSession();
        sessao.setAttribute(HttpSessionSecurityContextRepository.SPRING_SECURITY_CONTEXT_KEY,
                new SecurityContextImpl(autenticacao));
        sessao.setAttribute("credpay.public.loginAt", AGORA);
        return sessao;
    }

    private String csrf(MockHttpSession sessao) throws Exception {
        var resposta = mvc.perform(viaProxy(get("/auth/csrf")).session(sessao)).andExpect(status().isOk()).andReturn();
        return json.readTree(resposta.getResponse().getContentAsString()).path("token").asText();
    }
}
