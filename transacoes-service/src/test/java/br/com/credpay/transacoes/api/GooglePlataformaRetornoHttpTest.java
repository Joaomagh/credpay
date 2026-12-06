package br.com.credpay.transacoes.api;

import static org.assertj.core.api.Assertions.assertThat;

import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.time.Duration;
import java.util.UUID;

import org.junit.jupiter.api.Test;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.web.server.LocalServerPort;
import org.springframework.test.annotation.DirtiesContext;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.testcontainers.junit.jupiter.Container;
import org.testcontainers.junit.jupiter.Testcontainers;
import org.testcontainers.postgresql.PostgreSQLContainer;

/**
 * Atrás do proxy público, o retorno do Google precisa redirecionar para um caminho relativo. Um Location absoluto
 * montado pelo Tomcat usaria o host interno e http (TLS termina na plataforma) e seria recusado pelo proxy.
 */
@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT,
        properties = {"management.server.port=0", "spring.rabbitmq.host=127.0.0.1", "spring.rabbitmq.port=1",
            "CREDPAY_GOOGLE_CLIENT_ID=cliente-ficticio.apps.googleusercontent.com",
            "CREDPAY_GOOGLE_CLIENT_SECRET=segredo-ficticio-de-teste",
            "CREDPAY_GOOGLE_REDIRECT_URI=https://credpay.example.invalid/auth/retorno/google"})
@ActiveProfiles({"public-platform", "google-login"})
@DirtiesContext(classMode = DirtiesContext.ClassMode.AFTER_CLASS)
@Testcontainers
class GooglePlataformaRetornoHttpTest {

    private static final String ORIGEM = UUID.randomUUID().toString().replace("-", "")
            + UUID.randomUUID().toString().replace("-", "");

    @Container
    static final PostgreSQLContainer POSTGRES = new PostgreSQLContainer(
            "postgres@sha256:665dc7b37ac52a17e298511414c21d23ffa4e6a6ef6225b3e5d59c7afb35e994")
            .withDatabaseName("credpay_google_platform_test").withUsername("test").withPassword("test");

    @DynamicPropertySource
    static void configurar(DynamicPropertyRegistry registry) {
        registry.add("spring.datasource.url", POSTGRES::getJdbcUrl);
        registry.add("spring.datasource.username", POSTGRES::getUsername);
        registry.add("spring.datasource.password", POSTGRES::getPassword);
        registry.add("CREDPAY_ORIGIN_TOKEN", () -> ORIGEM);
    }

    @LocalServerPort
    private int porta;

    private final HttpClient http = HttpClient.newBuilder().connectTimeout(Duration.ofSeconds(5))
            .followRedirects(HttpClient.Redirect.NEVER).build();

    @Test
    void retornoGoogleRecusadoDeveVoltarParaEntradaComCaminhoRelativo() throws Exception {
        var resposta = http.send(HttpRequest.newBuilder(
                        URI.create("http://127.0.0.1:" + porta + "/auth/retorno/google?state=ficticio&code=ficticio"))
                .header("X-CredPay-Origin", ORIGEM).header("X-Forwarded-Proto", "https").GET().build(),
                HttpResponse.BodyHandlers.discarding());

        assertThat(resposta.statusCode()).isEqualTo(302);
        assertThat(resposta.headers().firstValue("Location")).contains("/entrar?falha=google");
        assertThat(resposta.headers().allValues("Set-Cookie")).hasSizeLessThanOrEqualTo(1);
    }

    @Test
    void metodosDevemInformarGoogleAtivo() throws Exception {
        var resposta = http.send(HttpRequest.newBuilder(URI.create("http://127.0.0.1:" + porta + "/auth/metodos"))
                .header("X-CredPay-Origin", ORIGEM).header("X-Forwarded-Proto", "https").GET().build(),
                HttpResponse.BodyHandlers.ofString());

        assertThat(resposta.statusCode()).isEqualTo(200);
        assertThat(resposta.body()).contains("\"google\":true");
    }
}
