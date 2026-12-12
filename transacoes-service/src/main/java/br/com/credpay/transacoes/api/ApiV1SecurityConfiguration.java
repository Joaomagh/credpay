package br.com.credpay.transacoes.api;

import java.time.Clock;
import java.util.Collections;
import java.util.List;
import java.util.UUID;

import br.com.credpay.transacoes.application.ChavesApi;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.context.annotation.Profile;
import org.springframework.core.annotation.Order;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpMethod;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.config.annotation.web.builders.HttpSecurity;
import org.springframework.security.config.annotation.web.configurers.AbstractHttpConfigurer;
import org.springframework.security.config.http.SessionCreationPolicy;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.security.web.SecurityFilterChain;
import org.springframework.security.web.access.intercept.AuthorizationFilter;
import org.springframework.security.web.authentication.AnonymousAuthenticationFilter;
import org.springframework.security.web.context.RequestAttributeSecurityContextRepository;

/**
 * API de integração /v1: sem sessão, sem cookie e sem CSRF. Quem chama é outro sistema, que se identifica
 * com a chave de API no cabeçalho Authorization. A sessão do painel não vale aqui, e a chave não vale no painel.
 */
@Configuration(proxyBeanMethods = false)
@Profile("sessao-demo")
class ApiV1SecurityConfiguration {

    private static final String PREFIXO_BEARER = "Bearer ";

    @Bean
    @Order(1)
    SecurityFilterChain filtrosDaApi(HttpSecurity http, ChavesApi chaves, @Qualifier("clock") Clock relogio,
                                     ObjectProvider<SessaoDemoPublica> politicaPublica) {
        var publica = politicaPublica.getIfAvailable();
        var limites = new LimitesDemo(relogio);
        http.securityMatcher("/v1/**")
                .sessionManagement(sessao -> sessao.sessionCreationPolicy(SessionCreationPolicy.STATELESS))
                .securityContext(contexto -> contexto.securityContextRepository(
                        new RequestAttributeSecurityContextRepository()))
                .csrf(AbstractHttpConfigurer::disable)
                .requestCache(AbstractHttpConfigurer::disable)
                .logout(AbstractHttpConfigurer::disable)
                .authorizeHttpRequests(acesso -> acesso
                        .requestMatchers(HttpMethod.POST, "/v1/pagamentos").authenticated()
                        .requestMatchers(HttpMethod.GET, "/v1/pagamentos/{id}").authenticated()
                        .requestMatchers(HttpMethod.POST, "/v1/pagamentos/{id}/estorno").authenticated()
                        .anyRequest().denyAll())
                .exceptionHandling(erros -> erros.authenticationEntryPoint((req, resp, erro) -> {
                    resp.setHeader(HttpHeaders.WWW_AUTHENTICATE, "Bearer");
                    resp.setStatus(HttpServletResponse.SC_UNAUTHORIZED);
                }))
                .addFilterBefore((req, resp, chain) -> {
                    var requisicao = (HttpServletRequest) req;
                    if (publica != null && !publica.permitirOrigem(requisicao, (HttpServletResponse) resp)) {
                        return;
                    }
                    contaDaChave(requisicao, chaves).ifPresent(conta -> {
                        var contexto = SecurityContextHolder.createEmptyContext();
                        contexto.setAuthentication(UsernamePasswordAuthenticationToken.authenticated(
                                new ContaChaveApi(conta), null, List.of()));
                        SecurityContextHolder.setContext(contexto);
                    });
                    chain.doFilter(req, resp);
                }, AnonymousAuthenticationFilter.class)
                .addFilterAfter(limites::depoisDaAutorizacao, AuthorizationFilter.class);
        return http.build();
    }

    /** Exatamente um cabeçalho Authorization no esquema Bearer; qualquer outra forma fica anônima e recebe 401. */
    private static java.util.Optional<UUID> contaDaChave(HttpServletRequest requisicao, ChavesApi chaves) {
        var valores = Collections.list(requisicao.getHeaders(HttpHeaders.AUTHORIZATION));
        if (valores.size() != 1 || !valores.getFirst().startsWith(PREFIXO_BEARER)) {
            return java.util.Optional.empty();
        }
        return chaves.autenticar(valores.getFirst().substring(PREFIXO_BEARER.length()));
    }

    /** Principal da API: só a conta dona da chave, sem o texto da chave. */
    record ContaChaveApi(UUID contaId) implements ContaAutenticada { }
}
