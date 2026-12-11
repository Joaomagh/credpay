package br.com.credpay.transacoes.domain;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.security.SecureRandom;
import java.util.Base64;
import java.util.HexFormat;
import java.util.Optional;
import java.util.regex.Pattern;

/**
 * Chave de API fictícia: {@code cp_test_} seguido de 256 bits aleatórios em base64url. O texto completo só existe
 * na resposta de criação; o banco guarda o hash SHA-256 e o prefixo de 12 caracteres para identificação.
 */
public record ChaveApi(String valor, String prefixo, String hash) {

    private static final String INICIO = "cp_test_";
    private static final Pattern FORMATO = Pattern.compile("cp_test_[A-Za-z0-9_-]{43}");

    public static ChaveApi gerar(SecureRandom aleatorio) {
        var bytes = new byte[32];
        aleatorio.nextBytes(bytes);
        var valor = INICIO + Base64.getUrlEncoder().withoutPadding().encodeToString(bytes);
        return new ChaveApi(valor, valor.substring(0, 12), sha256(valor));
    }

    /** Hash para consulta; texto fora do formato não chega ao banco. */
    public static Optional<String> hashDe(String texto) {
        return texto != null && FORMATO.matcher(texto).matches() ? Optional.of(sha256(texto)) : Optional.empty();
    }

    private static String sha256(String texto) {
        try {
            return HexFormat.of().formatHex(
                    MessageDigest.getInstance("SHA-256").digest(texto.getBytes(StandardCharsets.US_ASCII)));
        } catch (NoSuchAlgorithmException semSha256) {
            throw new IllegalStateException("SHA-256 indisponível na JVM", semSha256);
        }
    }

    @Override
    public String toString() { return "ChaveApi[" + prefixo + "…]"; }
}
