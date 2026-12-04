package br.com.credpay.transacoes.api;

import static org.assertj.core.api.Assertions.assertThat;

import java.net.URI;
import java.net.URLEncoder;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.util.UUID;

import tools.jackson.databind.ObjectMapper;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.web.server.LocalManagementPort;
import org.springframework.boot.test.web.server.LocalServerPort;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.test.annotation.DirtiesContext;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.testcontainers.junit.jupiter.Container;
import org.testcontainers.junit.jupiter.Testcontainers;
import org.testcontainers.postgresql.PostgreSQLContainer;

/**
 * Perfil public-platform com PostgreSQL real e nenhum broker acessível: a aplicação precisa iniciar, aceitar somente
 * o proxy com HTTPS declarado pela borda, emitir cookie Secure e manter o simulador legado fechado.
 */
@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT,
        properties = {"management.server.port=0", "spring.rabbitmq.host=127.0.0.1", "spring.rabbitmq.port=1"})
@ActiveProfiles("public-platform")
@DirtiesContext(classMode = DirtiesContext.ClassMode.AFTER_CLASS)
@Testcontainers
class PerfilPlataformaHttpTest {

    private static final String ORIGEM = UUID.randomUUID().toString().replace("-", "")
            + UUID.randomUUID().toString().replace("-", "");

    @Container
    static final PostgreSQLContainer POSTGRES = new PostgreSQLContainer(
            "postgres@sha256:665dc7b37ac52a17e298511414c21d23ffa4e6a6ef6225b3e5d59c7afb35e994")
            .withDatabaseName("credpay_platform_test").withUsername("test").withPassword("test");

    @DynamicPropertySource
    static void configurar(DynamicPropertyRegistry registry) {
        registry.add("spring.datasource.url", POSTGRES::getJdbcUrl);
        registry.add("spring.datasource.username", POSTGRES::getUsername);
        registry.add("spring.datasource.password", POSTGRES::getPassword);
        registry.add("CREDPAY_ORIGIN_TOKEN", () -> ORIGEM);
    }

    @LocalServerPort
    private int porta;

    @LocalManagementPort
    private int management;

    @Autowired
    private JdbcTemplate jdbc;

    @Autowired
    private PasswordEncoder encoder;

    @Autowired
    private ObjectMapper json;

    private final HttpClient http = HttpClient.newBuilder().connectTimeout(Duration.ofSeconds(5)).build();

    @Test
    void acessoDiretoSemProxyOuSemHttpsNaBordaDeveSerRecusado() throws Exception {
        var semToken = HttpRequest.newBuilder(URI.create("http://127.0.0.1:" + porta + "/auth/csrf"))
                .header("X-Forwarded-Proto", "https").timeout(Duration.ofSeconds(5)).GET().build();
        assertThat(enviar(semToken).statusCode()).isEqualTo(403);
        var semHttps = HttpRequest.newBuilder(URI.create("http://127.0.0.1:" + porta + "/auth/csrf"))
                .header("X-CredPay-Origin", ORIGEM).timeout(Duration.ofSeconds(5)).GET().build();
        var resposta = enviar(semHttps);
        assertThat(resposta.statusCode()).isEqualTo(403);
        assertThat(resposta.headers().allValues("Set-Cookie")).isEmpty();
    }

    @Test
    void jornadaDeContaDeveFuncionarSemBroker_eSimuladorDeveFicarFechado() throws Exception {
        var usuario = "plataforma-" + UUID.randomUUID();
        var senha = UUID.randomUUID().toString();
        var conta = UUID.randomUUID();
        jdbc.update("""
                INSERT INTO contas (id, usuario, senha_hash, ultimo_acesso)
                VALUES (?, ?, ?, TIMESTAMPTZ '2026-01-01 00:00:00+00')
                """, conta, usuario, encoder.encode(senha));

        var token = enviar(viaProxy("/auth/csrf", null).GET().build());
        assertThat(token.statusCode()).isEqualTo(200);
        var cookie = cookieSeguro(token);
        var csrf = json.readTree(token.body()).path("token").asText();
        var corpo = "usuario=" + URLEncoder.encode(usuario, StandardCharsets.UTF_8)
                + "&senha=" + URLEncoder.encode(senha, StandardCharsets.UTF_8);
        var login = enviar(viaProxy("/auth/login", cookie).header("X-CSRF-TOKEN", csrf)
                .header("Content-Type", "application/x-www-form-urlencoded")
                .POST(HttpRequest.BodyPublishers.ofString(corpo)).build());
        assertThat(login.statusCode()).isEqualTo(204);
        assertThat(jdbc.queryForObject(
                "SELECT ultimo_acesso > TIMESTAMPTZ '2026-01-01 00:00:00+00' FROM contas WHERE id = ?",
                Boolean.class, conta)).isTrue();
        var metodos = json.readTree(enviar(viaProxy("/auth/metodos", null).GET().build()).body());
        assertThat(metodos.path("demonstracao").path("inatividadeDias").asInt()).isEqualTo(7);
        cookie = cookieSeguro(login);

        var sessao = json.readTree(enviar(viaProxy("/auth/sessao", cookie).GET().build()).body());
        var csrfSessao = sessao.path("csrf").asText();
        var criacao = enviar(viaProxy("/clientes", cookie).header("Content-Type", "application/json")
                .header("X-CredPay-Conta", conta.toString()).header("X-CSRF-TOKEN", csrfSessao)
                .POST(HttpRequest.BodyPublishers.ofString("{\"nome\":\"Cliente Exemplo\"}")).build());
        assertThat(criacao.statusCode()).isEqualTo(201);
        var id = json.readTree(criacao.body()).path("id").asText();
        assertThat(enviar(viaProxy("/clientes/" + id, cookie).GET().build()).statusCode()).isEqualTo(200);

        for (int i = 2; i <= 10; i++) {
            jdbc.update("INSERT INTO clientes (id, conta_id, nome) VALUES (?, ?, ?)", UUID.randomUUID(), conta,
                    "Cliente " + i);
        }
        var excedente = enviar(viaProxy("/clientes", cookie).header("Content-Type", "application/json")
                .header("X-CredPay-Conta", conta.toString()).header("X-CSRF-TOKEN", csrfSessao)
                .POST(HttpRequest.BodyPublishers.ofString("{\"nome\":\"Cliente Excedente\"}")).build());
        assertThat(excedente.statusCode()).isEqualTo(409);
        assertThat(json.readTree(excedente.body()).path("cota").asText()).isEqualTo("clientes");
        assertThat(jdbc.queryForObject("SELECT count(*) FROM clientes WHERE conta_id = ?", Integer.class, conta))
                .isEqualTo(10);

        var legado = enviar(viaProxy("/transacoes", cookie).header("Content-Type", "application/json")
                .header("X-CSRF-TOKEN", csrfSessao).header("Idempotency-Key", UUID.randomUUID().toString())
                .POST(HttpRequest.BodyPublishers.ofString("{\"valor\":\"10.00\",\"moeda\":\"BRL\"}")).build());
        assertThat(legado.statusCode()).isEqualTo(403);
        assertThat(jdbc.queryForObject("SELECT count(*) FROM transacoes", Integer.class)).isZero();
    }

    @Test
    void healthPrivadoDeveFicarUpSemBroker() throws Exception {
        var pedido = HttpRequest.newBuilder(URI.create("http://127.0.0.1:" + management + "/actuator/health"))
                .timeout(Duration.ofSeconds(5)).GET().build();
        var resposta = enviar(pedido);
        assertThat(resposta.statusCode()).isEqualTo(200);
        assertThat(json.readTree(resposta.body()).path("status").asText()).isEqualTo("UP");
    }

    private HttpRequest.Builder viaProxy(String caminho, String cookie) {
        var pedido = HttpRequest.newBuilder(URI.create("http://127.0.0.1:" + porta + caminho))
                .header("X-CredPay-Origin", ORIGEM).header("X-Forwarded-Proto", "https")
                .timeout(Duration.ofSeconds(5));
        return cookie == null ? pedido : pedido.header("Cookie", cookie);
    }

    private HttpResponse<String> enviar(HttpRequest pedido) throws Exception {
        return http.send(pedido, HttpResponse.BodyHandlers.ofString());
    }

    /** O cliente HTTP não devolve cookie Secure em http://; o teste confere os atributos e reenvia manualmente. */
    private static String cookieSeguro(HttpResponse<String> resposta) {
        var cookie = resposta.headers().allValues("Set-Cookie").stream()
                .filter(valor -> valor.startsWith("JSESSIONID=")).findFirst().orElseThrow();
        assertThat(cookie).contains("Secure", "HttpOnly", "SameSite=Lax", "Path=/").doesNotContain("Domain=");
        return cookie.substring(0, cookie.indexOf(';'));
    }
}
