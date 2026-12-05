package br.com.credpay.transacoes.api;

import static org.assertj.core.api.Assertions.assertThat;

import java.time.Clock;
import java.time.Instant;
import java.time.ZoneOffset;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.mock.web.MockFilterChain;
import org.springframework.mock.web.MockHttpServletRequest;
import org.springframework.mock.web.MockHttpServletResponse;

class LimitesDemoTest {

    @ParameterizedTest
    @CsvSource({"/cobrancas", "/cobrancas/11111111-1111-4111-8111-111111111111"})
    void consultasDeCobrancasCompartilhamOrcamentoDaConta(String caminho) throws Exception {
        var limites = new LimitesDemo(Clock.fixed(Instant.parse("2026-11-28T12:00:43Z"), ZoneOffset.UTC));
        var contaId = java.util.UUID.randomUUID();
        var conta = new ContaDemoPrincipal(contaId, "conta-ensaio", "hash-ficticio");
        var autenticacao = new org.springframework.security.authentication.UsernamePasswordAuthenticationToken(
                conta, "", conta.getAuthorities());
        for (int tentativa = 0; tentativa < 45; tentativa++) {
            assertThat(limites.consumir(LimitesDemo.Operacao.CONSULTA, contaId.toString())).isZero();
        }
        var pedido = new MockHttpServletRequest("GET", caminho);
        pedido.setUserPrincipal(autenticacao);
        var resposta = new MockHttpServletResponse();
        var proximo = new MockFilterChain();
        limites.depoisDaAutorizacao(pedido, resposta, proximo);
        assertThat(resposta.getStatus()).isEqualTo(429);
        assertThat(resposta.getHeader("Retry-After")).isEqualTo("17");
        assertThat(proximo.getRequest()).isNull();
    }

    @Test
    void cadastroDeveLimitarCincoPorIpAntesDeCsrf() throws Exception {
        var limites = new LimitesDemo(Clock.fixed(Instant.parse("2026-11-28T12:00:43Z"), ZoneOffset.UTC));
        for (int tentativa = 0; tentativa < 5; tentativa++) {
            var proximo = new MockFilterChain();
            limites.antesDeCsrf(new MockHttpServletRequest("POST", "/auth/registro"), new MockHttpServletResponse(), proximo);
            assertThat(proximo.getRequest()).isNotNull();
        }
        var resposta = new MockHttpServletResponse();
        var proximo = new MockFilterChain();
        limites.antesDeCsrf(new MockHttpServletRequest("POST", "/auth/registro"), resposta, proximo);
        assertThat(resposta.getStatus()).isEqualTo(429);
        assertThat(resposta.getHeader("Retry-After")).isEqualTo("17");
        assertThat(proximo.getRequest()).isNull();
    }

    @Test
    void atrasDoProxyConfiavelCadaVisitanteTemSeuProprioLimitePorIp() throws Exception {
        var limites = LimitesDemo.viaProxyConfiavel(
                Clock.fixed(Instant.parse("2026-11-28T12:00:43Z"), ZoneOffset.UTC));
        for (int tentativa = 0; tentativa < 5; tentativa++) {
            assertThat(registrar(limites, "203.0.113.7")).isEqualTo(200);
        }
        assertThat(registrar(limites, "203.0.113.7")).isEqualTo(429);
        assertThat(registrar(limites, "2001:db8::42")).isEqualTo(200);
    }

    @ParameterizedTest
    @ValueSource(strings = {"", "nao-e-ip", "203.0.113.7, 198.51.100.1", "1.2.3.4<script>"})
    void ipDoVisitanteInvalidoUsaOEnderecoDaConexao(String cabecalho) throws Exception {
        var limites = LimitesDemo.viaProxyConfiavel(
                Clock.fixed(Instant.parse("2026-11-28T12:00:43Z"), ZoneOffset.UTC));
        for (int tentativa = 0; tentativa < 5; tentativa++) {
            assertThat(registrar(limites, cabecalho)).isEqualTo(200);
        }
        assertThat(registrar(limites, "nao-e-ip-" + cabecalho)).isEqualTo(429);
        assertThat(registrar(limites, "198.51.100.1")).isEqualTo(200);
    }

    @Test
    void semProxyConfiavelOCabecalhoDoVisitanteEIgnorado() throws Exception {
        var limites = new LimitesDemo(Clock.fixed(Instant.parse("2026-11-28T12:00:43Z"), ZoneOffset.UTC));
        for (int tentativa = 0; tentativa < 5; tentativa++) {
            assertThat(registrar(limites, "203.0.113." + tentativa)).isEqualTo(200);
        }
        assertThat(registrar(limites, "203.0.113.99")).isEqualTo(429);
    }

    private static int registrar(LimitesDemo limites, String ipVisitante) throws Exception {
        var pedido = new MockHttpServletRequest("POST", "/auth/registro");
        pedido.addHeader("X-CredPay-Cliente-IP", ipVisitante);
        var resposta = new MockHttpServletResponse();
        limites.antesDeCsrf(pedido, resposta, new MockFilterChain());
        return resposta.getStatus();
    }

    @Test
    void cadastroDeveTerTetoGlobalSeparadoDoLogin() throws Exception {
        var limites = new LimitesDemo(Clock.fixed(Instant.parse("2026-11-28T12:00:43Z"), ZoneOffset.UTC));
        for (int origem = 0; origem < 10; origem++) {
            var request = new MockHttpServletRequest("POST", "/auth/registro");
            request.setRemoteAddr("192.0.2." + origem);
            limites.antesDeCsrf(request, new MockHttpServletResponse(), new MockFilterChain());
        }
        var resposta = new MockHttpServletResponse();
        var request = new MockHttpServletRequest("POST", "/auth/registro");
        request.setRemoteAddr("192.0.2.99");
        limites.antesDeCsrf(request, resposta, new MockFilterChain());
        assertThat(resposta.getStatus()).isEqualTo(429);
        var proximo = new MockFilterChain();
        limites.antesDeCsrf(new MockHttpServletRequest("POST", "/auth/login"), new MockHttpServletResponse(), proximo);
        assertThat(proximo.getRequest()).isNotNull();
    }

    @ParameterizedTest
    @CsvSource({"/auth/externo/google", "/auth/retorno/google"})
    void googleDeveCompartilharLimiteDeLoginPorOrigem(String caminho) throws Exception {
        var limites = new LimitesDemo(Clock.fixed(Instant.parse("2026-11-04T12:00:43Z"), ZoneOffset.UTC));
        var login = new MockHttpServletRequest("POST", "/auth/login");
        for (int tentativa = 0; tentativa < 20; tentativa++) {
            limites.antesDeCsrf(login, new MockHttpServletResponse(), new MockFilterChain());
        }
        var resposta = new MockHttpServletResponse();
        var proximo = new MockFilterChain();

        limites.antesDeCsrf(new MockHttpServletRequest("GET", caminho), resposta, proximo);

        assertThat(resposta.getStatus()).isEqualTo(429);
        assertThat(resposta.getHeader("Retry-After")).isEqualTo("17");
        assertThat(proximo.getRequest()).isNull();
    }

    @ParameterizedTest
    @CsvSource({"POST, /transacoes, CRIACAO, 120", "GET, /transacoes/123, CONSULTA, 300",
            "POST, /cobrancas/11111111-1111-4111-8111-111111111111/recebimento, CRIACAO, 120"})
    void deveRecusarIdentidadeAusenteSemAvancarOuConsumirCota(String metodo, String caminho,
                                                            LimitesDemo.Operacao operacao, int cota) throws Exception {
        var relogio = Clock.fixed(Instant.parse("2026-11-04T12:00:43Z"), ZoneOffset.UTC);
        var limites = new LimitesDemo(relogio);
        var requisicao = new MockHttpServletRequest(metodo, caminho);
        var resposta = new MockHttpServletResponse();
        var proximo = new MockFilterChain();

        limites.depoisDaAutorizacao(requisicao, resposta, proximo);

        assertThat(resposta.getStatus()).isEqualTo(401);
        assertThat(proximo.getRequest()).isNull();
        for (int origem = 0; origem < cota; origem++) {
            assertThat(limites.consumir(operacao, "conta-" + origem)).isZero();
        }
        assertThat(limites.consumir(operacao, "conta-extra")).isEqualTo(17);
    }

    @Test
    void deveLimitarOrigensDistintasPeloOrcamentoGlobalECalcularEspera() {
        var relogio = Clock.fixed(Instant.parse("2026-11-04T12:00:43Z"), ZoneOffset.UTC);
        var limites = new LimitesDemo(relogio);
        for (int origem = 0; origem < 60; origem++) {
            assertThat(limites.consumir(LimitesDemo.Operacao.LOGIN, "origem-" + origem)).isZero();
        }
        assertThat(limites.consumir(LimitesDemo.Operacao.LOGIN, "nova-origem")).isEqualTo(17);
        assertThat(limites.consumir(LimitesDemo.Operacao.TOKEN, "nova-origem")).isZero();
    }

    @ParameterizedTest
    @ValueSource(strings = {"/cobrancas", "/cobrancas/11111111-1111-4111-8111-111111111111/recebimento"})
    void cobrancaCompartilhaLimiteDeCriacaoDaConta(String caminho) throws Exception {
        var limites = new LimitesDemo(Clock.fixed(Instant.parse("2026-11-28T12:00:43Z"), ZoneOffset.UTC));
        var contaId = java.util.UUID.randomUUID();
        var conta = new ContaDemoPrincipal(contaId, "conta-ensaio", "hash-ficticio");
        var autenticacao = new org.springframework.security.authentication.UsernamePasswordAuthenticationToken(
                conta, "", conta.getAuthorities());
        for (int tentativa = 0; tentativa < 12; tentativa++) {
            assertThat(limites.consumir(LimitesDemo.Operacao.CRIACAO, contaId.toString())).isZero();
        }
        var pedido = new MockHttpServletRequest("POST", caminho);
        pedido.setUserPrincipal(autenticacao);
        var resposta = new MockHttpServletResponse();
        var proximo = new MockFilterChain();
        limites.depoisDaAutorizacao(pedido, resposta, proximo);
        assertThat(resposta.getStatus()).isEqualTo(429);
        assertThat(resposta.getHeader("Retry-After")).isEqualTo("17");
        assertThat(proximo.getRequest()).isNull();
    }
}
