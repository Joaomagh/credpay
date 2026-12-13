package br.com.credpay.transacoes.api;

import java.time.Clock;
import java.util.UUID;
import java.util.Locale;
import java.util.function.Consumer;
import java.util.stream.Stream;

import br.com.credpay.transacoes.application.AtividadeContas;
import br.com.credpay.transacoes.application.CadastroContaExterna;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.boot.web.servlet.DelegatingFilterProxyRegistrationBean;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.context.annotation.Profile;
import org.springframework.core.env.Environment;
import org.springframework.core.env.Profiles;
import org.springframework.http.HttpMethod;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.security.authentication.dao.DaoAuthenticationProvider;
import org.springframework.security.config.annotation.web.builders.HttpSecurity;
import org.springframework.security.config.annotation.web.configuration.EnableWebSecurity;
import org.springframework.security.config.annotation.web.configurers.AbstractHttpConfigurer;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.userdetails.UsernameNotFoundException;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.security.crypto.password.Pbkdf2PasswordEncoder;
import org.springframework.security.crypto.password.Pbkdf2PasswordEncoder.SecretKeyFactoryAlgorithm;
import org.springframework.security.web.SecurityFilterChain;
import org.springframework.security.web.access.intercept.AuthorizationFilter;
import org.springframework.security.web.authentication.UsernamePasswordAuthenticationFilter;
import org.springframework.security.web.csrf.CsrfFilter;
import org.springframework.security.web.servlet.util.matcher.PathPatternRequestMatcher;
import org.springframework.security.oauth2.client.registration.ClientRegistrationRepository;
import org.springframework.security.oauth2.client.web.HttpSessionOAuth2AuthorizedClientRepository;

@Configuration(proxyBeanMethods = false)
@Profile("sessao-demo")
@EnableWebSecurity
class SessaoDemoConfiguration {

    private static final String LOGIN = "/auth/login";

    @Bean
    @Profile({"public-demo", "public-platform"})
    SessaoDemoPublica sessaoPublica(@Qualifier("clock") Clock relogio, Environment ambiente) {
        var tlsNaBorda = ambiente.acceptsProfiles(Profiles.of("public-platform"));
        if (tlsNaBorda) {
            TransportePlataformaConfiguration.validar(ambiente);
        } else {
            TransportePublicoConfiguration.validar(ambiente);
        }
        return new SessaoDemoPublica(relogio, ambiente.getProperty("CREDPAY_ORIGIN_TOKEN"), tlsNaBorda);
    }

    @Bean
    PasswordEncoder senhaEncoder() {
        return new Pbkdf2PasswordEncoder("", 16, 600_000, SecretKeyFactoryAlgorithm.PBKDF2WithHmacSHA256);
    }

    @Bean
    DelegatingFilterProxyRegistrationBean registrarFiltrosDaSessao() {
        var registro = new DelegatingFilterProxyRegistrationBean("springSecurityFilterChain");
        registro.setOrder(-100);
        return registro;
    }

    @Bean
    SecurityFilterChain filtrosDaSessao(HttpSecurity http, JdbcTemplate jdbc, PasswordEncoder encoder,
            @Qualifier("clock") Clock relogio,
            ObjectProvider<SessaoDemoPublica> politicaPublica,
            ObjectProvider<ClientRegistrationRepository> registrosGoogle,
            ObjectProvider<CadastroContaExterna> cadastroExterno, ObjectProvider<AtividadeContas> atividadeContas,
            Environment ambiente) {
        // No perfil público de plataforma o simulador legado não é exposto; demais rotas seguem iguais.
        var legado = !ambiente.acceptsProfiles(Profiles.of("public-platform"));
        var consultasAutenticadas = legado
                ? new String[] {"/auth/sessao", "/transacoes/{id}", "/clientes", "/clientes/{id}", "/cobrancas",
                    "/cobrancas/{id}", "/conta/chaves-api", "/conta/webhook"}
                : new String[] {"/auth/sessao", "/clientes", "/clientes/{id}", "/cobrancas", "/cobrancas/{id}",
                    "/conta/chaves-api", "/conta/webhook"};
        // Toda escrita da tela precisa estar aqui: o que faltar cai no denyAll e responde 403.
        var escritasDoProduto = new String[] {"/clientes", "/clientes/{id}/alteracao", "/cobrancas",
            "/cobrancas/{id}/recebimento", "/cobrancas/{id}/cancelamento", "/cobrancas/{id}/alteracao",
            "/conta/chaves-api", "/conta/webhook"};
        var escritasAutenticadas = legado
                ? Stream.concat(Stream.of("/transacoes"), Stream.of(escritasDoProduto)).toArray(String[]::new)
                : escritasDoProduto;
        var autenticador = new DaoAuthenticationProvider(usuario -> {
            var entrada = usuario.contains("@") ? usuario.trim().toLowerCase(Locale.ROOT) : usuario;
            return jdbc.query("""
                    SELECT id, COALESCE(email, usuario) AS usuario, senha_hash FROM contas
                    WHERE (usuario = ? OR email = ?) AND senha_hash IS NOT NULL
                    """, (rs, linha) -> new ContaDemoPrincipal(rs.getObject("id", UUID.class),
                            rs.getString("usuario"), rs.getString("senha_hash")), entrada, entrada)
                    .stream().findFirst().orElseThrow(() -> new UsernameNotFoundException("Conta inválida"));
        });
        autenticador.setPasswordEncoder(encoder);

        var login = PathPatternRequestMatcher.pathPattern(HttpMethod.POST, LOGIN);
        var publica = politicaPublica.getIfAvailable();
        // Na plataforma pública toda requisição chega pelo proxy, que já foi autenticado pelo token de origem
        // antes dos limites; só então o IP do visitante informado por ele é confiável.
        var limites = publica != null && !legado ? LimitesDemo.viaProxyConfiavel(relogio) : new LimitesDemo(relogio);
        // Último acesso alimenta o expurgo de contas inativas da demo pública; só logins bem-sucedidos contam.
        var atividade = atividadeContas.getIfAvailable();
        Consumer<Authentication> registrarAcesso = autenticacao -> {
            var conta = ContaDemoPrincipal.idDaConta(autenticacao);
            if (atividade != null && conta != null) { atividade.registrarAcesso(conta, relogio.instant()); }
        };
        http.authenticationProvider(autenticador)
                .requestCache(AbstractHttpConfigurer::disable)
                .authorizeHttpRequests(acesso -> acesso
                        .requestMatchers(HttpMethod.GET, "/auth/csrf", "/auth/metodos", "/actuator/health").permitAll()
                        .requestMatchers(HttpMethod.POST, "/auth/registro").anonymous()
                        .requestMatchers(HttpMethod.GET, consultasAutenticadas).authenticated()
                        .requestMatchers(HttpMethod.POST, escritasAutenticadas).authenticated()
                        .anyRequest().denyAll())
                .exceptionHandling(erros -> erros.authenticationEntryPoint(
                        (req, resp, erro) -> resp.setStatus(HttpServletResponse.SC_UNAUTHORIZED)))
                .formLogin(form -> form.loginPage(LOGIN).loginProcessingUrl(LOGIN)
                        .usernameParameter("usuario").passwordParameter("senha")
                        .successHandler((req, resp, conta) -> {
                            registrarAcesso.accept(conta);
                            if (publica != null) { publica.registrarLogin(req); }
                            resp.setStatus(HttpServletResponse.SC_NO_CONTENT);
                        })
                        .failureHandler((req, resp, erro) -> resp.setStatus(HttpServletResponse.SC_UNAUTHORIZED)))
                .logout(saida -> {
                    saida.logoutUrl("/auth/logout");
                    if (publica == null) { saida.deleteCookies("JSESSIONID"); }
                    saida.logoutSuccessHandler((req, resp, conta) -> {
                        if (publica != null) { publica.limparCookie(resp); }
                        resp.setStatus(HttpServletResponse.SC_NO_CONTENT);
                    });
                })
                .addFilterBefore((req, resp, chain) -> {
                    if (publica == null || publica.permitir((HttpServletRequest) req, (HttpServletResponse) resp)) {
                        limites.antesDeCsrf(req, resp, chain);
                    }
                }, CsrfFilter.class)
                .addFilterAfter(limites::depoisDaAutorizacao, AuthorizationFilter.class)
                .addFilterBefore((req, resp, chain) -> {
                    var requisicao = (HttpServletRequest) req;
                    if (login.matches(requisicao) && requisicao.getQueryString() != null) {
                        ((HttpServletResponse) resp).setStatus(HttpServletResponse.SC_BAD_REQUEST);
                        return;
                    }
                    chain.doFilter(req, resp);
                }, UsernamePasswordAuthenticationFilter.class);
        var registros = registrosGoogle.getIfAvailable();
        if (registros != null) {
            http.oauth2Login(google -> google.clientRegistrationRepository(registros)
                    .authorizedClientRepository(new HttpSessionOAuth2AuthorizedClientRepository())
                    .loginPage("/entrar")
                    .authorizationEndpoint(inicio -> inicio.baseUri("/auth/externo"))
                    .redirectionEndpoint(retorno -> retorno.baseUri("/auth/retorno/google"))
                    .userInfoEndpoint(info -> info.oidcUserService(
                            new ContaGoogleOidcUserService(cadastroExterno.getObject())))
                    .successHandler((req, resp, autenticacao) -> {
                        registrarAcesso.accept(autenticacao);
                        if (publica != null) { publica.registrarLogin(req); }
                        resp.sendRedirect("/entrar");
                    })
                    .failureHandler((req, resp, erro) -> resp.sendRedirect("/entrar?falha=google")));
        }
        return http.build();
    }
}
