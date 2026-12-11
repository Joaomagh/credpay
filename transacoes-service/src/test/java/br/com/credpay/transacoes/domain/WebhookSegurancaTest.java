package br.com.credpay.transacoes.domain;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.net.InetAddress;
import java.nio.charset.StandardCharsets;
import java.security.SecureRandom;
import java.util.HexFormat;

import javax.crypto.Mac;
import javax.crypto.spec.SecretKeySpec;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

class WebhookSegurancaTest {

    @Test
    void urlHttpsPublicaEAceita() {
        assertThat(UrlWebhook.de("https://pedidos.exemplo.com.br/webhooks/credpay", false).valor())
                .isEqualTo("https://pedidos.exemplo.com.br/webhooks/credpay");
    }

    @ParameterizedTest
    @ValueSource(strings = {"http://pedidos.exemplo.com/w", "ftp://exemplo.com/w", "https://usuario:senha@exemplo.com/w",
            "https:///sem-host", "https://exemplo.com/w#fragmento", "https://127.0.0.1/w", "https://10.0.0.5/w",
            "https://[::1]/w", "https://169.254.169.254/latest", "https://localhost/w", "nao e url", "",
            "https://exemplo.com:0/w"})
    void urlForaDaRegraERecusada(String url) {
        assertThatThrownBy(() -> UrlWebhook.de(url, false)).isInstanceOf(IllegalArgumentException.class)
                .hasMessage("url do webhook deve ser https, pública, sem usuário/senha e com até 2048 caracteres");
    }

    @Test
    void urlMuitoLongaOuNulaERecusada() {
        assertThatThrownBy(() -> UrlWebhook.de("https://exemplo.com/" + "a".repeat(2030), false))
                .isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> UrlWebhook.de(null, false)).isInstanceOf(IllegalArgumentException.class);
    }

    @Test
    void redeLocalSoComPermissaoExplicita() {
        assertThat(UrlWebhook.de("http://pedidos:8081/webhooks", true).valor()).isEqualTo("http://pedidos:8081/webhooks");
        assertThat(UrlWebhook.de("http://localhost:8081/w", true).valor()).isEqualTo("http://localhost:8081/w");
    }

    @ParameterizedTest
    @ValueSource(strings = {"127.0.0.1", "10.1.2.3", "172.16.0.1", "192.168.1.1", "169.254.169.254", "0.0.0.0",
            "100.64.0.1", "224.0.0.1", "255.255.255.255", "198.18.0.1", "::1", "::", "fe80::1", "fc00::1", "fd12::1",
            "::ffff:127.0.0.1", "::ffff:10.0.0.1", "ff02::1", "192.0.0.1", "240.0.0.1"})
    void enderecoInternoNaoEPublico(String ip) throws Exception {
        assertThat(EnderecoPublico.permitido(InetAddress.getByName(ip))).as(ip).isFalse();
    }

    @ParameterizedTest
    @ValueSource(strings = {"8.8.8.8", "1.1.1.1", "200.160.2.3", "2606:4700:4700::1111", "100.128.0.1", "172.32.0.1"})
    void enderecoPublicoEPermitido(String ip) throws Exception {
        assertThat(EnderecoPublico.permitido(InetAddress.getByName(ip))).as(ip).isTrue();
    }

    @Test
    void segredoTemFormatoFixoENaoApareceNoToString() {
        var segredo = SegredoWebhook.gerar(new SecureRandom());

        assertThat(segredo.valor()).matches("whsec_[A-Za-z0-9_-]{43}");
        assertThat(segredo.toString()).doesNotContain(segredo.valor().substring(6));
        assertThat(SegredoWebhook.gerar(new SecureRandom())).isNotEqualTo(segredo);
    }

    @Test
    void assinaturaEHmacSha256DeInstantePontoCorpo() throws Exception {
        var segredo = new SegredoWebhook("whsec_" + "k".repeat(43));
        var corpo = "{\"evento\":\"pagamento.aprovado\"}";
        var mac = Mac.getInstance("HmacSHA256");
        mac.init(new SecretKeySpec(segredo.valor().getBytes(StandardCharsets.UTF_8), "HmacSHA256"));
        var esperado = HexFormat.of().formatHex(mac.doFinal(("1765454400." + corpo).getBytes(StandardCharsets.UTF_8)));

        assertThat(segredo.cabecalhoAssinatura(1765454400L, corpo)).isEqualTo("t=1765454400,v1=" + esperado);
    }

    @Test
    void segredoForaDoFormatoERecusado() {
        assertThatThrownBy(() -> new SegredoWebhook("curto")).isInstanceOf(IllegalArgumentException.class);
    }
}
