package br.com.credpay.transacoes.api;

import java.util.Map;

import org.springframework.beans.factory.config.BeanFactoryPostProcessor;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.context.annotation.Profile;
import org.springframework.core.env.Environment;

/**
 * Perfil público para plataformas que terminam o HTTPS na própria borda (Render) e entregam HTTP à aplicação.
 * TLS na aplicação fica desligado por contrato; a confiança vem do token de origem do Worker e da borda declarar
 * somente https em X-Forwarded-Proto. Cookie, sessão e management seguem as mesmas regras do perfil public-demo.
 */
@Configuration(proxyBeanMethods = false)
@Profile("public-platform")
class TransportePlataformaConfiguration {

    @Bean
    static BeanFactoryPostProcessor verificarPlataformaAntesDoServidor(Environment ambiente) {
        return beanFactory -> validar(ambiente);
    }

    static void validar(Environment ambiente) {
        TransportePublicoConfiguration.validarSessaoPublica(ambiente, Map.entry("server.ssl.enabled", "false"));
        TransportePublicoConfiguration.validarPortasEOrigem(ambiente);
    }
}
