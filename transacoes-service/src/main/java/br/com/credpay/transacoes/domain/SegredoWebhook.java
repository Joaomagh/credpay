package br.com.credpay.transacoes.domain;

import java.nio.charset.StandardCharsets;
import java.security.GeneralSecurityException;
import java.security.SecureRandom;
import java.util.Base64;
import java.util.HexFormat;
import java.util.regex.Pattern;

import javax.crypto.Mac;
import javax.crypto.spec.SecretKeySpec;

/**
 * Segredo compartilhado com quem recebe o webhook. Quem recebe recalcula o HMAC de "instante.corpo" e compara;
 * o instante no cabeçalho permite recusar reenvios antigos (replay).
 */
public record SegredoWebhook(String valor) {
    private static final Pattern FORMATO = Pattern.compile("whsec_[A-Za-z0-9_-]{43}");

    public SegredoWebhook {
        if (valor == null || !FORMATO.matcher(valor).matches()) {
            throw new IllegalArgumentException("segredo de webhook inválido");
        }
    }

    public static SegredoWebhook gerar(SecureRandom aleatorio) {
        var bytes = new byte[32];
        aleatorio.nextBytes(bytes);
        return new SegredoWebhook("whsec_" + Base64.getUrlEncoder().withoutPadding().encodeToString(bytes));
    }

    public String cabecalhoAssinatura(long instanteEpoch, String corpo) {
        try {
            var mac = Mac.getInstance("HmacSHA256");
            mac.init(new SecretKeySpec(valor.getBytes(StandardCharsets.UTF_8), "HmacSHA256"));
            var assinatura = mac.doFinal((instanteEpoch + "." + corpo).getBytes(StandardCharsets.UTF_8));
            return "t=" + instanteEpoch + ",v1=" + HexFormat.of().formatHex(assinatura);
        } catch (GeneralSecurityException indisponivel) {
            throw new IllegalStateException("HmacSHA256 indisponível", indisponivel);
        }
    }

    @Override
    public String toString() { return "SegredoWebhook[whsec_…]"; }
}
