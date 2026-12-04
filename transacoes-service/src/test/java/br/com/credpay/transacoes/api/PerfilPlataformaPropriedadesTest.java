package br.com.credpay.transacoes.api;

import static org.assertj.core.api.Assertions.assertThat;

import org.junit.jupiter.api.Test;
import org.springframework.boot.SpringApplication;
import org.springframework.boot.WebApplicationType;
import org.springframework.context.annotation.Configuration;

/**
 * Carrega os arquivos reais de configuração com a ordem de perfis do grupo (public-platform, depois sessao-demo).
 * Na plataforma a aplicação precisa escutar em todas as interfaces; loopback deixa a porta inalcançável no container.
 */
class PerfilPlataformaPropriedadesTest {

    @Configuration(proxyBeanMethods = false)
    static class SemBeans { }

    @Test
    void perfilDePlataformaDeveEscutarForaDoLoopback_eManterManagementPrivado() {
        var aplicacao = new SpringApplication(SemBeans.class);
        aplicacao.setWebApplicationType(WebApplicationType.NONE);
        aplicacao.setAdditionalProfiles("public-platform");
        try (var contexto = aplicacao.run()) {
            var ambiente = contexto.getEnvironment();
            assertThat(ambiente.getActiveProfiles()).containsExactly("public-platform", "sessao-demo");
            assertThat(ambiente.getProperty("server.address")).isEqualTo("0.0.0.0");
            assertThat(ambiente.getProperty("management.server.address")).isEqualTo("127.0.0.1");
            assertThat(ambiente.getProperty("server.ssl.enabled")).isEqualTo("false");
            assertThat(ambiente.getProperty("credpay.demo.cotas.clientes")).isEqualTo("10");
            assertThat(ambiente.getProperty("credpay.demo.cotas.cobrancas")).isEqualTo("30");
            assertThat(ambiente.getProperty("credpay.demo.expurgo.inatividade")).isEqualTo("P7D");
        }
    }

    @Test
    void perfilDeSessaoLocalDeveContinuarEmLoopback() {
        var aplicacao = new SpringApplication(SemBeans.class);
        aplicacao.setWebApplicationType(WebApplicationType.NONE);
        aplicacao.setAdditionalProfiles("sessao-demo");
        try (var contexto = aplicacao.run()) {
            assertThat(contexto.getEnvironment().getProperty("server.address")).isEqualTo("127.0.0.1");
        }
    }
}
