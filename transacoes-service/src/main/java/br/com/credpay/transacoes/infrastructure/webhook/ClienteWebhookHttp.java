package br.com.credpay.transacoes.infrastructure.webhook;

import java.io.IOException;
import java.net.InetAddress;
import java.net.UnknownHostException;
import java.time.Duration;
import java.util.Arrays;

import br.com.credpay.transacoes.application.ClienteWebhook;
import br.com.credpay.transacoes.application.EnvioWebhook;
import br.com.credpay.transacoes.domain.EnderecoPublico;
import org.apache.hc.client5.http.DnsResolver;
import org.apache.hc.client5.http.SystemDefaultDnsResolver;
import org.apache.hc.client5.http.classic.methods.HttpPost;
import org.apache.hc.client5.http.config.ConnectionConfig;
import org.apache.hc.client5.http.config.RequestConfig;
import org.apache.hc.client5.http.impl.classic.CloseableHttpClient;
import org.apache.hc.client5.http.impl.classic.HttpClients;
import org.apache.hc.client5.http.impl.io.PoolingHttpClientConnectionManagerBuilder;
import org.apache.hc.core5.http.ContentType;
import org.apache.hc.core5.http.io.entity.StringEntity;
import org.apache.hc.core5.util.Timeout;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/**
 * Envio do webhook com defesa contra SSRF no ponto em que importa: o resolvedor de DNS recusa o host se qualquer
 * endereço dele for interno, e a conexão usa exatamente os endereços validados (sem segunda consulta que um
 * DNS rebinding pudesse trocar). Sem redirecionamento, sem nova tentativa automática, sem cookies, tempo curto.
 */
class ClienteWebhookHttp implements ClienteWebhook, AutoCloseable {
    private static final Logger LOG = LoggerFactory.getLogger(ClienteWebhookHttp.class);

    private final CloseableHttpClient http;

    ClienteWebhookHttp(boolean permitirRedeLocal, Duration tempoLimite) {
        var limite = Timeout.of(tempoLimite);
        DnsResolver resolvedor = new DnsResolver() {
            @Override
            public InetAddress[] resolve(String host) throws UnknownHostException {
                var enderecos = SystemDefaultDnsResolver.INSTANCE.resolve(host);
                if (!permitirRedeLocal && Arrays.stream(enderecos).anyMatch(e -> !EnderecoPublico.permitido(e))) {
                    throw new UnknownHostException("destino do webhook não é público");
                }
                return enderecos;
            }

            @Override
            public String resolveCanonicalHostname(String host) throws UnknownHostException {
                return SystemDefaultDnsResolver.INSTANCE.resolveCanonicalHostname(host);
            }
        };
        var conexoes = PoolingHttpClientConnectionManagerBuilder.create()
                .setDnsResolver(resolvedor)
                .setDefaultConnectionConfig(ConnectionConfig.custom()
                        .setConnectTimeout(limite).setSocketTimeout(limite).build())
                .setMaxConnTotal(20).setMaxConnPerRoute(2)
                .build();
        this.http = HttpClients.custom()
                .setConnectionManager(conexoes)
                .setDefaultRequestConfig(RequestConfig.custom().setRedirectsEnabled(false)
                        .setResponseTimeout(limite).setConnectionRequestTimeout(limite).build())
                .disableRedirectHandling().disableAutomaticRetries().disableCookieManagement().disableAuthCaching()
                .setUserAgent("CredPay-Webhook/1")
                .build();
    }

    @Override
    public int enviar(EnvioWebhook envio) {
        var post = new HttpPost(envio.url());
        post.setHeader("CredPay-Evento", envio.evento());
        post.setHeader("CredPay-Entrega", envio.entregaId().toString());
        post.setHeader("CredPay-Assinatura", envio.assinatura());
        post.setEntity(new StringEntity(envio.corpo(), ContentType.APPLICATION_JSON));
        // Fecha sem ler o corpo da resposta: um destino malicioso não consegue prender a conexão com corpo infinito.
        try (var resposta = http.executeOpen(null, post, null)) {
            return resposta.getCode();
        } catch (IOException | IllegalArgumentException falha) {
            LOG.warn("Webhook {} sem resposta: {}", envio.entregaId(), falha.getClass().getSimpleName());
            return 0;
        }
    }

    @Override
    public void close() throws IOException {
        http.close();
    }
}
