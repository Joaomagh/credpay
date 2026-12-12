package br.com.credpay.transacoes.domain;

import java.net.InetAddress;
import java.net.URI;
import java.net.URISyntaxException;
import java.net.UnknownHostException;
import java.util.Locale;
import java.util.regex.Pattern;

/**
 * Primeira barreira contra SSRF, no cadastro: só https, sem usuário/senha, sem host interno escrito na URL.
 * A barreira definitiva fica no envio, que resolve o DNS e só conecta em endereço público.
 */
public record UrlWebhook(String valor) {
    private static final int TAMANHO_MAXIMO = 2048;
    private static final Pattern IPV4 = Pattern.compile("\\d{1,3}(\\.\\d{1,3}){3}");
    private static final String MENSAGEM =
            "url do webhook deve ser https, pública, sem usuário/senha e com até 2048 caracteres";

    public static UrlWebhook de(String url, boolean permitirRedeLocal) {
        if (url == null || url.isEmpty() || url.length() > TAMANHO_MAXIMO) { throw invalida(); }
        URI uri;
        try {
            uri = new URI(url);
        } catch (URISyntaxException formato) {
            throw invalida();
        }
        var esquema = uri.getScheme() == null ? "" : uri.getScheme().toLowerCase(Locale.ROOT);
        var host = uri.getHost();
        var esquemaValido = "https".equals(esquema) || (permitirRedeLocal && "http".equals(esquema));
        if (!esquemaValido || host == null || uri.getRawUserInfo() != null || uri.getRawFragment() != null
                || uri.getPort() == 0 || uri.getPort() > 65_535) {
            throw invalida();
        }
        if (!permitirRedeLocal && hostInterno(host.toLowerCase(Locale.ROOT))) { throw invalida(); }
        return new UrlWebhook(url);
    }

    private static boolean hostInterno(String host) {
        if ("localhost".equals(host) || host.endsWith(".localhost")) { return true; }
        if (!IPV4.matcher(host).matches() && !host.startsWith("[")) { return false; }
        try {
            // Literal de IP: getByName não consulta DNS para literais.
            return !EnderecoPublico.permitido(InetAddress.getByName(host.replace("[", "").replace("]", "")));
        } catch (UnknownHostException literalInvalido) {
            return true;
        }
    }

    private static IllegalArgumentException invalida() { return new IllegalArgumentException(MENSAGEM); }
}
