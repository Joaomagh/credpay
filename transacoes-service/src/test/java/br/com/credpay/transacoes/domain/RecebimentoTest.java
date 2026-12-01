package br.com.credpay.transacoes.domain;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.time.Instant;
import java.time.LocalDate;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

class RecebimentoTest {
    private static final UUID AUTOR = UUID.fromString("11111111-1111-4111-8111-111111111111");
    private static final Instant INSTANTE = Instant.parse("2026-11-28T03:00:00.123456789Z");
    private static final LocalDate DATA = LocalDate.of(2026, 11, 28);

    @Test
    void preservaAutorDataENormalizaInstanteAMicrossegundos() {
        var recebimento = new Recebimento(AUTOR, DATA, INSTANTE);
        assertThat(recebimento.autorContaId()).isEqualTo(AUTOR);
        assertThat(recebimento.dataRecebimento()).isEqualTo(DATA);
        assertThat(recebimento.registradoEm()).isEqualTo(Instant.parse("2026-11-28T03:00:00.123456Z"));
    }

    @ParameterizedTest
    @ValueSource(strings = {"autor", "data", "instante"})
    void exigeAutorDataEInstante(String ausente) {
        assertThatThrownBy(() -> new Recebimento(ausente.equals("autor") ? null : AUTOR,
                ausente.equals("data") ? null : DATA, ausente.equals("instante") ? null : INSTANTE))
                .isInstanceOf(IllegalArgumentException.class);
    }

    @ParameterizedTest
    @ValueSource(ints = {0, 10000})
    void recusaAnoForaDaFaixaCivil(int ano) {
        assertThatThrownBy(() -> new Recebimento(AUTOR, LocalDate.of(ano, 1, 1), INSTANTE))
                .isInstanceOf(IllegalArgumentException.class).hasMessageContaining("0001 a 9999");
    }

    @Test
    void recusaDataFuturaAntesDaViradaDoDiaEmSaoPaulo() {
        assertThatThrownBy(() -> new Recebimento(AUTOR, DATA, Instant.parse("2026-11-28T02:59:59Z")))
                .isInstanceOf(IllegalArgumentException.class).hasMessageContaining("futura");
    }

    @Test
    void aceitaHojeAposAViradaERetroativoSemAlterarDataInformada() {
        assertThat(new Recebimento(AUTOR, DATA, Instant.parse("2026-11-28T03:00:00Z")).dataRecebimento()).isEqualTo(DATA);
        var retroativa = LocalDate.of(1, 1, 1);
        assertThat(new Recebimento(AUTOR, retroativa, INSTANTE).dataRecebimento()).isEqualTo(retroativa);
    }
}
