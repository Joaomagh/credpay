package br.com.credpay.transacoes.api;

import java.io.IOException;
import java.time.Clock;
import java.util.Collections;
import java.util.EnumMap;
import java.util.HashMap;
import java.util.Locale;
import java.util.Map;
import java.util.function.Function;
import java.util.regex.Pattern;

import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.ServletRequest;
import jakarta.servlet.ServletResponse;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpMethod;
import org.springframework.http.HttpStatus;
import org.springframework.security.web.servlet.util.matcher.PathPatternRequestMatcher;

final class LimitesDemo {

    private static final int SEGUNDOS_POR_JANELA = 60;
    static final String CABECALHO_IP_VISITANTE = "X-CredPay-Cliente-IP";
    private static final Pattern IPV4 = Pattern.compile(
            "^(?:(?:25[0-5]|2[0-4]\\d|1\\d\\d|[1-9]?\\d)\\.){3}(?:25[0-5]|2[0-4]\\d|1\\d\\d|[1-9]?\\d)$");
    private static final Pattern IPV6 = Pattern.compile("^(?=.*:)[0-9A-Fa-f:.]{2,45}$");

    private static final PathPatternRequestMatcher TOKEN =
            PathPatternRequestMatcher.pathPattern(HttpMethod.GET, "/auth/csrf");
    private static final PathPatternRequestMatcher LOGIN =
            PathPatternRequestMatcher.pathPattern(HttpMethod.POST, "/auth/login");
    private static final PathPatternRequestMatcher REGISTRO =
            PathPatternRequestMatcher.pathPattern(HttpMethod.POST, "/auth/registro");
    private static final PathPatternRequestMatcher INICIO_GOOGLE =
            PathPatternRequestMatcher.pathPattern(HttpMethod.GET, "/auth/externo/google");
    private static final PathPatternRequestMatcher RETORNO_GOOGLE =
            PathPatternRequestMatcher.pathPattern(HttpMethod.GET, "/auth/retorno/google");
    private static final PathPatternRequestMatcher CRIACAO =
            PathPatternRequestMatcher.pathPattern(HttpMethod.POST, "/transacoes");
    private static final PathPatternRequestMatcher CONSULTA =
            PathPatternRequestMatcher.pathPattern(HttpMethod.GET, "/transacoes/{id}");
    private static final PathPatternRequestMatcher CADASTRO_CLIENTE =
            PathPatternRequestMatcher.pathPattern(HttpMethod.POST, "/clientes");
    private static final PathPatternRequestMatcher CRIACAO_COBRANCA =
            PathPatternRequestMatcher.pathPattern(HttpMethod.POST, "/cobrancas");
    private static final PathPatternRequestMatcher REGISTRO_RECEBIMENTO =
            PathPatternRequestMatcher.pathPattern(HttpMethod.POST, "/cobrancas/{id}/recebimento");
    private static final PathPatternRequestMatcher CHAVE_API =
            PathPatternRequestMatcher.pathPattern(HttpMethod.POST, "/conta/chaves-api");
    private static final PathPatternRequestMatcher WEBHOOK =
            PathPatternRequestMatcher.pathPattern(HttpMethod.POST, "/conta/webhook");
    private static final PathPatternRequestMatcher CONSULTA_INTEGRACOES_CHAVE =
            PathPatternRequestMatcher.pathPattern(HttpMethod.GET, "/conta/chaves-api");
    private static final PathPatternRequestMatcher CONSULTA_INTEGRACOES_WEBHOOK =
            PathPatternRequestMatcher.pathPattern(HttpMethod.GET, "/conta/webhook");
    private static final PathPatternRequestMatcher CRIACAO_PAGAMENTO =
            PathPatternRequestMatcher.pathPattern(HttpMethod.POST, "/v1/pagamentos");
    private static final PathPatternRequestMatcher ESTORNO_PAGAMENTO =
            PathPatternRequestMatcher.pathPattern(HttpMethod.POST, "/v1/pagamentos/{id}/estorno");
    private static final PathPatternRequestMatcher CONSULTA_PAGAMENTO =
            PathPatternRequestMatcher.pathPattern(HttpMethod.GET, "/v1/pagamentos/{id}");
    private static final PathPatternRequestMatcher LISTA_CLIENTES =
            PathPatternRequestMatcher.pathPattern(HttpMethod.GET, "/clientes");
    private static final PathPatternRequestMatcher CONSULTA_CLIENTE =
            PathPatternRequestMatcher.pathPattern(HttpMethod.GET, "/clientes/{id}");
    private static final PathPatternRequestMatcher LISTA_COBRANCAS =
            PathPatternRequestMatcher.pathPattern(HttpMethod.GET, "/cobrancas");
    private static final PathPatternRequestMatcher CONSULTA_COBRANCA =
            PathPatternRequestMatcher.pathPattern(HttpMethod.GET, "/cobrancas/{id}");

    private final Clock relogio;
    private final Map<Operacao, Janela> janelas = new EnumMap<>(Operacao.class);

    private final Function<HttpServletRequest, String> origemDoVisitante;

    LimitesDemo(Clock relogio) {
        this(relogio, HttpServletRequest::getRemoteAddr);
    }

    private LimitesDemo(Clock relogio, Function<HttpServletRequest, String> origemDoVisitante) {
        this.relogio = relogio;
        this.origemDoVisitante = origemDoVisitante;
    }

    /**
     * Atrás do proxy público, o endereço da conexão é o da plataforma e seria um limite único para todos.
     * O proxy repassa o IP do visitante; só use isto quando o filtro de origem já exigiu o token do proxy.
     */
    static LimitesDemo viaProxyConfiavel(Clock relogio) {
        return new LimitesDemo(relogio, LimitesDemo::ipInformadoPeloProxy);
    }

    private static String ipInformadoPeloProxy(HttpServletRequest requisicao) {
        var valores = Collections.list(requisicao.getHeaders(CABECALHO_IP_VISITANTE));
        if (valores.size() == 1) {
            var ip = valores.getFirst().trim();
            if (IPV4.matcher(ip).matches() || IPV6.matcher(ip).matches()) {
                return ip.toLowerCase(Locale.ROOT);
            }
        }
        return requisicao.getRemoteAddr();
    }

    void antesDeCsrf(ServletRequest requisicao, ServletResponse resposta, FilterChain proximo)
            throws IOException, ServletException {
        var http = (HttpServletRequest) requisicao;
        if (REGISTRO.matches(http)) {
            aplicar(Operacao.REGISTRO, origemDoVisitante.apply(http), http, (HttpServletResponse) resposta, proximo);
        } else if (TOKEN.matches(http)) {
            aplicar(Operacao.TOKEN, origemDoVisitante.apply(http), http, (HttpServletResponse) resposta, proximo);
        } else if (LOGIN.matches(http) || INICIO_GOOGLE.matches(http) || RETORNO_GOOGLE.matches(http)) {
            aplicar(Operacao.LOGIN, origemDoVisitante.apply(http), http, (HttpServletResponse) resposta, proximo);
        } else {
            proximo.doFilter(requisicao, resposta);
        }
    }

    void depoisDaAutorizacao(ServletRequest requisicao, ServletResponse resposta, FilterChain proximo)
            throws IOException, ServletException {
        var http = (HttpServletRequest) requisicao;
        Operacao operacao;
        if (CRIACAO.matches(http) || CADASTRO_CLIENTE.matches(http) || CRIACAO_COBRANCA.matches(http)
                || REGISTRO_RECEBIMENTO.matches(http) || CHAVE_API.matches(http) || CRIACAO_PAGAMENTO.matches(http)
                || ESTORNO_PAGAMENTO.matches(http)
                || WEBHOOK.matches(http)) {
            operacao = Operacao.CRIACAO;
        } else if (CONSULTA.matches(http) || LISTA_CLIENTES.matches(http) || CONSULTA_CLIENTE.matches(http)
                || LISTA_COBRANCAS.matches(http) || CONSULTA_COBRANCA.matches(http)
                || CONSULTA_PAGAMENTO.matches(http) || CONSULTA_INTEGRACOES_CHAVE.matches(http)
                || CONSULTA_INTEGRACOES_WEBHOOK.matches(http)) {
            operacao = Operacao.CONSULTA;
        } else {
            proximo.doFilter(requisicao, resposta);
            return;
        }
        var conta = ContaDemoPrincipal.idDaConta(http.getUserPrincipal());
        if (conta == null) {
            ((HttpServletResponse) resposta).setStatus(HttpStatus.UNAUTHORIZED.value());
            return;
        }
        aplicar(operacao, conta.toString(), http, (HttpServletResponse) resposta, proximo);
    }

    private void aplicar(Operacao operacao, String origem, HttpServletRequest requisicao, HttpServletResponse resposta,
                         FilterChain proximo) throws IOException, ServletException {
        var espera = consumir(operacao, origem);
        if (espera == 0) {
            proximo.doFilter(requisicao, resposta);
            return;
        }
        resposta.setStatus(HttpStatus.TOO_MANY_REQUESTS.value());
        resposta.setIntHeader(HttpHeaders.RETRY_AFTER, espera);
    }

    synchronized int consumir(Operacao operacao, String origem) {
        long agora = relogio.instant().getEpochSecond();
        long minuto = Math.floorDiv(agora, SEGUNDOS_POR_JANELA);
        var janela = janelas.get(operacao);
        if (janela == null || janela.minuto != minuto) {
            janela = new Janela(minuto);
            janelas.put(operacao, janela);
        }
        int consumido = janela.origens.getOrDefault(origem, 0);
        if (janela.total >= operacao.global || consumido >= operacao.porOrigem) {
            return SEGUNDOS_POR_JANELA - Math.floorMod(agora, SEGUNDOS_POR_JANELA);
        }
        janela.origens.put(origem, consumido + 1);
        janela.total++;
        return 0;
    }

    enum Operacao {
        TOKEN(30, 120), LOGIN(20, 60), REGISTRO(5, 10), CRIACAO(12, 120), CONSULTA(45, 300);

        private final int porOrigem;
        private final int global;

        Operacao(int porOrigem, int global) {
            this.porOrigem = porOrigem;
            this.global = global;
        }
    }

    private static final class Janela {
        private final long minuto;
        private final Map<String, Integer> origens = new HashMap<>();
        private int total;

        private Janela(long minuto) {
            this.minuto = minuto;
        }
    }
}
