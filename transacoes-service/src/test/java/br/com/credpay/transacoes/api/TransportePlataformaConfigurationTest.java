package br.com.credpay.transacoes.api;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.time.Clock;
import java.util.List;
import java.util.Map;
import java.util.UUID;

import org.junit.jupiter.api.Test;
import org.springframework.mock.env.MockEnvironment;
import org.springframework.mock.web.MockHttpServletRequest;
import org.springframework.mock.web.MockHttpServletResponse;

/**
 * Perfil public-platform: o HTTPS termina na borda da plataforma (Render) e chega à aplicação em HTTP.
 * A confiança exige o token de origem do Worker e X-Forwarded-Proto somente https.
 */
class TransportePlataformaConfigurationTest {

    private final String token = UUID.randomUUID().toString().replace("-", "")
            + UUID.randomUUID().toString().replace("-", "");
    private final SessaoDemoConfiguration configuracao = new SessaoDemoConfiguration();

    @Test
    void requisicaoDoProxyComHttpsNaBordaDeveSerAceita() {
        var politica = configuracao.sessaoPublica(Clock.systemUTC(), ambiente());
        var requisicao = requisicao();
        requisicao.addHeader("X-Forwarded-Proto", "https");
        assertThat(politica.permitir(requisicao, new MockHttpServletResponse())).isTrue();
        assertThat(requisicao.getSession(false)).isNull();
    }

    @Test
    void transporteSemHttpsDeclaradoPelaBordaDeveSerRecusado() {
        var politica = configuracao.sessaoPublica(Clock.systemUTC(), ambiente());
        for (var valores : List.of(List.<String>of(), List.of("http"), List.of("https, http"),
                List.of("https", "http"), List.of(""), List.of("HTTPS-falso"))) {
            var requisicao = requisicao();
            valores.forEach(valor -> requisicao.addHeader("X-Forwarded-Proto", valor));
            var resposta = new MockHttpServletResponse();
            assertThat(politica.permitir(requisicao, resposta)).as(valores.toString()).isFalse();
            assertThat(resposta.getStatus()).as(valores.toString()).isEqualTo(403);
        }
    }

    @Test
    void httpsNaBordaSemTokenDeOrigemDeveSerRecusado() {
        var politica = configuracao.sessaoPublica(Clock.systemUTC(), ambiente());
        var requisicao = new MockHttpServletRequest("GET", "/auth/csrf");
        requisicao.addHeader("X-Forwarded-Proto", "https");
        var resposta = new MockHttpServletResponse();
        assertThat(politica.permitir(requisicao, resposta)).isFalse();
        assertThat(resposta.getStatus()).isEqualTo(403);
    }

    @Test
    void configuracaoInseguraOuAmbiguaDeveAbortarSemExporToken() {
        var invalidos = List.of(
                Map.entry("server.ssl.enabled", "true"),
                Map.entry("server.servlet.session.cookie.secure", "false"),
                Map.entry("server.servlet.session.cookie.http-only", "false"),
                Map.entry("server.servlet.session.cookie.same-site", "none"),
                Map.entry("server.servlet.session.cookie.path", "/outra"),
                Map.entry("server.servlet.session.cookie.name", "OUTRA"),
                Map.entry("server.servlet.session.tracking-modes", "url"),
                Map.entry("server.servlet.session.cookie.domain", "example.invalid"),
                Map.entry("server.forward-headers-strategy", "native"),
                Map.entry("management.server.address", "0.0.0.0"),
                Map.entry("management.server.port", "10000"));
        for (var caso : invalidos) {
            var ambiente = ambiente().withProperty(caso.getKey(), caso.getValue());
            assertThatThrownBy(() -> configuracao.sessaoPublica(Clock.systemUTC(), ambiente))
                    .as(caso.getKey()).isInstanceOf(IllegalStateException.class)
                    .hasMessageContaining(caso.getKey()).hasMessageNotContaining(token);
        }
    }

    @Test
    void perfisPublicosSimultaneosDevemSerRecusados() {
        var ambiente = ambiente();
        ambiente.setActiveProfiles("public-platform", "public-demo", "sessao-demo");
        assertThatThrownBy(() -> configuracao.sessaoPublica(Clock.systemUTC(), ambiente))
                .isInstanceOf(IllegalStateException.class).hasMessageContaining("public-platform")
                .hasMessageNotContaining(token);
    }

    @Test
    void tokenDeOrigemAusenteDeveAbortar() {
        var ambiente = ambiente().withProperty("CREDPAY_ORIGIN_TOKEN", "curto");
        assertThatThrownBy(() -> configuracao.sessaoPublica(Clock.systemUTC(), ambiente))
                .isInstanceOf(IllegalStateException.class).hasMessageNotContaining("curto");
    }

    private MockHttpServletRequest requisicao() {
        var requisicao = new MockHttpServletRequest("GET", "/auth/csrf");
        requisicao.addHeader("X-CredPay-Origin", token);
        return requisicao;
    }

    private MockEnvironment ambiente() {
        var ambiente = new MockEnvironment().withProperty("CREDPAY_ORIGIN_TOKEN", token)
                .withProperty("server.port", "10000").withProperty("server.ssl.enabled", "false")
                .withProperty("server.servlet.session.cookie.secure", "true")
                .withProperty("server.servlet.session.cookie.http-only", "true")
                .withProperty("server.servlet.session.cookie.same-site", "lax")
                .withProperty("server.servlet.session.cookie.path", "/")
                .withProperty("server.servlet.session.cookie.name", "JSESSIONID")
                .withProperty("server.servlet.session.tracking-modes", "cookie")
                .withProperty("server.forward-headers-strategy", "none")
                .withProperty("management.server.address", "127.0.0.1")
                .withProperty("management.server.port", "9000");
        ambiente.setActiveProfiles("public-platform", "sessao-demo");
        return ambiente;
    }
}
