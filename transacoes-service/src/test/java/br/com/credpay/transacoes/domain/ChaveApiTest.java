package br.com.credpay.transacoes.domain;

import static org.assertj.core.api.Assertions.assertThat;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.SecureRandom;
import java.util.HexFormat;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.NullSource;
import org.junit.jupiter.params.provider.ValueSource;

class ChaveApiTest {

    @Test
    void chaveGeradaTemPrefixoDeTesteE256BitsAleatorios() {
        var chave = ChaveApi.gerar(new SecureRandom());

        assertThat(chave.valor()).startsWith("cp_test_").hasSize(8 + 43).matches("cp_test_[A-Za-z0-9_-]{43}");
        assertThat(chave.prefixo()).isEqualTo(chave.valor().substring(0, 12));
        assertThat(ChaveApi.gerar(new SecureRandom()).valor()).isNotEqualTo(chave.valor());
    }

    @Test
    void bancoGuardaSomenteOHashSha256DaChave() throws Exception {
        var chave = ChaveApi.gerar(new SecureRandom());
        var esperado = HexFormat.of().formatHex(
                MessageDigest.getInstance("SHA-256").digest(chave.valor().getBytes(StandardCharsets.US_ASCII)));

        assertThat(chave.hash()).isEqualTo(esperado).hasSize(64).doesNotContain(chave.valor());
        assertThat(ChaveApi.hashDe(chave.valor())).contains(esperado);
    }

    @ParameterizedTest
    @NullSource
    @ValueSource(strings = {"", "cp_live_aaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaa", "cp_test_curta",
            "cp_test_aaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaa!", "Bearer cp_test_aaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaa"})
    void textoForaDoFormatoNaoGeraHashNemConsultaOBanco(String texto) {
        assertThat(ChaveApi.hashDe(texto)).isEmpty();
    }

    @Test
    void textoDaChaveNaoApareceNoToString() {
        var chave = ChaveApi.gerar(new SecureRandom());

        assertThat(chave.toString()).doesNotContain(chave.valor().substring(12)).contains(chave.prefixo());
    }
}
